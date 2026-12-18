package com.example.paylink.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.example.paylink.AccountsAndWallet.dto.CardTopUpRequest;
import com.example.paylink.AccountsAndWallet.dto.CustomerResponse;
import com.example.paylink.AccountsAndWallet.dto.LedgerEntryResponse;
import com.example.paylink.AccountsAndWallet.dto.RegisterCustomerRequest;
import com.example.paylink.AccountsAndWallet.dto.WalletBalanceResponse;
import com.example.paylink.AccountsAndWallet.model.LedgerEntryType;
import com.example.paylink.AccountsAndWallet.service.CustomerAccountService;
import com.example.paylink.AccountsAndWallet.service.WalletLedgerService;
import com.example.paylink.AccountsAndWallet.service.WalletTopUpService;
import com.example.paylink.payment.dto.request.CreatePaymentRequest;
import com.example.paylink.payment.dto.response.PaymentResponse;
import com.example.paylink.payment.enums.PaymentStatus;
import com.example.paylink.payment.integration.biller.BillerPaymentPort;
import com.example.paylink.payment.integration.biller.BillerPaymentResult;
import com.example.paylink.payment.integration.catalog.PaymentCatalogPort;
import com.example.paylink.payment.integration.catalog.PaymentCatalogServiceInfo;
import com.example.paylink.payment.integration.fees.FeeQuote;
import com.example.paylink.payment.integration.fees.PaymentFeePort;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@ActiveProfiles("test")
class ConcurrentPaymentWalletIntegrationTest {

    @Autowired
    private CustomerAccountService customerAccountService;

    @Autowired
    private WalletTopUpService walletTopUpService;

    @Autowired
    private WalletLedgerService walletLedgerService;

    @Autowired
    private com.example.paylink.payment.service.PaymentService paymentService;

    @MockitoBean
    private PaymentCatalogPort catalogPort;

    @MockitoBean
    private PaymentFeePort feePort;

    @MockitoBean
    private BillerPaymentPort billerPaymentPort;

    @Test
    void concurrentPaymentRequestsAgainstSingleWalletAllowOnlyOneCharge() throws Exception {
        CustomerResponse customer = customerAccountService.registerCustomer(
                new RegisterCustomerRequest("concurrent-payment-" + UUID.randomUUID() + "@paylink.eg"));

        walletTopUpService.topUpBySimulatedCard(
                customer.customerId(),
                new CardTopUpRequest(
                        new BigDecimal("500.00"),
                        "EGP",
                        "topup-" + UUID.randomUUID(),
                        "tok_ok",
                        "4242",
                        false));

        PaymentCatalogServiceInfo service = new PaymentCatalogServiceInfo(
                "service-electricity",
                "biller-electro",
                "ElectroCo",
                "Electricity bills",
                "meterNumber",
                new BigDecimal("5.00"),
                new BigDecimal("10000.00"),
                true);
        when(catalogPort.getService("biller-electro", "service-electricity")).thenReturn(service);
        when(catalogPort.validateServiceAndAmount(any(), any(), any())).thenReturn(service);
        when(feePort.quote(any(), any(), any()))
                .thenReturn(new FeeQuote(
                        new BigDecimal("2.50"),
                        new BigDecimal("1.00"),
                        new BigDecimal("1.50")));
        when(feePort.calculateAgentCommission(any())).thenReturn(BigDecimal.ZERO);
        when(feePort.calculatePlatformShare(any(), any())).thenReturn(new BigDecimal("2.50"));
        when(billerPaymentPort.pay(any()))
                .thenReturn(BillerPaymentResult.completed("electro-" + UUID.randomUUID(), "OK", "paid"));

        CountDownLatch startGate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Throwable> failures = Collections.synchronizedList(new ArrayList<>());

        Future<PaymentResponse> first = pool.submit(() -> submitConcurrently(
                customer.customerId(), startGate, failures, "idem-" + UUID.randomUUID()));
        Future<PaymentResponse> second = pool.submit(() -> submitConcurrently(
                customer.customerId(), startGate, failures, "idem-" + UUID.randomUUID()));

        startGate.countDown();
        PaymentResponse firstResult = first.get();
        PaymentResponse secondResult = second.get();
        pool.shutdown();

        List<PaymentResponse> results = List.of(firstResult, secondResult);
        long completed = results.stream()
                .filter(result -> result.status() == PaymentStatus.COMPLETED)
                .count();
        long rejected = results.stream()
                .filter(result -> result.status() == PaymentStatus.REJECTED)
                .count();

        assertTrue(failures.isEmpty(), "Concurrent requests must return payment responses: " + failures);
        assertEquals(1, completed, "Exactly one payment may charge the wallet");
        assertEquals(1, rejected, "The second payment must be rejected");

        WalletBalanceResponse balance =
                walletLedgerService.getCustomerWalletBalance(customer.customerId());
        assertEquals(new BigDecimal("197.50"), balance.availableBalance());
        assertEquals(new BigDecimal("0.00"), balance.heldBalance());
        assertTrue(balance.availableBalance().compareTo(BigDecimal.ZERO) >= 0);

        List<LedgerEntryResponse> history =
                walletLedgerService.getCustomerTransactionHistory(customer.customerId());
        assertEquals(3, history.size(), "Top-up plus exactly one payment hold/charge lifecycle");
        assertEquals(LedgerEntryType.TOP_UP, history.get(0).entryType());
        assertEquals(LedgerEntryType.HOLD, history.get(1).entryType());
        assertEquals(LedgerEntryType.FINAL_CHARGE, history.get(2).entryType());
    }

    private PaymentResponse submitConcurrently(
            String customerId,
            CountDownLatch startGate,
            List<Throwable> failures,
            String idempotencyKey) {
        try {
            startGate.await();
            return paymentService.createPayment(new CreatePaymentRequest(
                    customerId,
                    null,
                    "biller-electro",
                    "service-electricity",
                    null,
                    new BigDecimal("300.00"),
                    null,
                    "EGP",
                    idempotencyKey,
                    Map.of("meterNumber", "123")));
        } catch (Throwable failure) {
            failures.add(failure);
            throw new IllegalStateException(failure);
        }
    }
}
