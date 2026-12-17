package com.example.paylink.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.paylink.AccountsAndWallet.dto.CustomerResponse;
import com.example.paylink.AccountsAndWallet.model.AccountStatus;
import com.example.paylink.AccountsAndWallet.model.VerificationTier;
import com.example.paylink.AccountsAndWallet.service.CustomerAccountService;
import com.example.paylink.AccountsAndWallet.service.PaymentWalletService;
import com.example.paylink.payment.dto.request.BillInquiryRequest;
import com.example.paylink.payment.dto.request.CreatePaymentRequest;
import com.example.paylink.payment.config.PaymentProperties;
import com.example.paylink.payment.dto.response.PaymentResponse;
import com.example.paylink.payment.enums.PaymentStatus;
import com.example.paylink.payment.exception.InvalidPaymentTransitionException;
import com.example.paylink.payment.integration.biller.BillerInquiryResult;
import com.example.paylink.payment.integration.biller.BillerPaymentPort;
import com.example.paylink.payment.integration.biller.BillerPaymentRequest;
import com.example.paylink.payment.integration.biller.BillerPaymentResult;
import com.example.paylink.payment.integration.biller.BillerPaymentStatus;
import com.example.paylink.payment.integration.catalog.PaymentCatalogPort;
import com.example.paylink.payment.integration.catalog.PaymentCatalogServiceInfo;
import com.example.paylink.payment.integration.fees.FeeQuote;
import com.example.paylink.payment.integration.fees.PaymentFeePort;
import com.example.paylink.payment.model.Payment;
import com.example.paylink.payment.repository.PaymentRepository;
import com.example.paylink.payment.repository.PaymentStateTransitionRepository;
import com.example.paylink.payment.service.PaymentServiceImpl;
import com.example.paylink.payment.service.PaymentTransactionService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.Duration;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * Orchestration contract of {@link PaymentServiceImpl}: phase order, insufficient-balance and
 * hold-failure rejection, biller-call failure becoming UNKNOWN, idempotent replay after a
 * concurrent insert race, and duplicate callback handling.
 */
class PaymentServiceImplTest {

    private PaymentRepository paymentRepository;
    private PaymentStateTransitionRepository transitionRepository;
    private PaymentCatalogPort catalogPort;
    private PaymentFeePort feePort;
    private BillerPaymentPort billerPaymentPort;
    private PaymentTransactionService transactionService;
    private CustomerAccountService customerAccountService;
    private PaymentWalletService paymentWalletService;
    private PaymentProperties paymentProperties;
    private PaymentServiceImpl service;

    @BeforeEach
    void setUp() {
        paymentRepository = mock(PaymentRepository.class);
        transitionRepository = mock(PaymentStateTransitionRepository.class);
        catalogPort = mock(PaymentCatalogPort.class);
        feePort = mock(PaymentFeePort.class);
        billerPaymentPort = mock(BillerPaymentPort.class);
        transactionService = mock(PaymentTransactionService.class);
        customerAccountService = mock(CustomerAccountService.class);
        paymentWalletService = mock(PaymentWalletService.class);
        paymentProperties = new PaymentProperties();
        service = new PaymentServiceImpl(
                paymentRepository, transitionRepository, catalogPort, feePort,
                billerPaymentPort, transactionService, customerAccountService, paymentWalletService,
                paymentProperties);
    }

    private Payment payment(PaymentStatus state, String key) {
        Payment payment = new Payment(
                "cust-1", null, "wallet-1", "biller-1", "ElectroCo",
                "svc-1", "Electricity bills", null,
                new BigDecimal("100.00"), new BigDecimal("2.50"), new BigDecimal("102.50"),
                "EGP", key, "meterNumber=123", "fp");
        payment.transitionTo(state);
        return payment;
    }

    private CreatePaymentRequest request(String key) {
        return new CreatePaymentRequest(
                "cust-1", null, "biller-1", "svc-1", null,
                new BigDecimal("100.00"), null, "EGP", key, Map.of("meterNumber", "123"));
    }

    private BillerPaymentRequest billerRequest(Payment payment) {
        return new BillerPaymentRequest(payment.getReference(), "biller-1", "svc-1",
                new BigDecimal("100.00"), "EGP", Map.of("meterNumber", "123"));
    }

    @Test
    void successfulPaymentRunsPhasesInOrder() {
        Payment initiated = payment(PaymentStatus.INITIATED, "idem-orch-1");
        Payment sent = payment(PaymentStatus.SENT_TO_BILLER, "idem-orch-1");
        Payment completed = payment(PaymentStatus.COMPLETED, "idem-orch-1");
        when(transactionService.preparePayment(any()))
                .thenReturn(new PaymentTransactionService.PreparedPayment(
                        initiated, billerRequest(initiated), true));
        when(paymentWalletService.hasAvailableFunds(any(), any())).thenReturn(true);
        when(transactionService.holdFundsAndSend(anyString())).thenReturn(sent);
        when(billerPaymentPort.pay(any()))
                .thenReturn(BillerPaymentResult.completed("B-1", "OK", "paid"));
        when(transactionService.applyBillerResult(anyString(), any())).thenReturn(completed);

        PaymentResponse response = service.createPayment(request("idem-orch-1"));

        assertEquals(PaymentStatus.COMPLETED, response.status());
        InOrder order = inOrder(transactionService, paymentWalletService, billerPaymentPort);
        order.verify(transactionService).preparePayment(any());
        order.verify(paymentWalletService).hasAvailableFunds(any(), any());
        order.verify(transactionService).holdFundsAndSend(anyString());
        order.verify(billerPaymentPort).pay(any());
        order.verify(transactionService).applyBillerResult(anyString(), any());
    }

    @Test
    void insufficientBalanceRejectsWithoutHoldOrBillerCall() {
        Payment initiated = payment(PaymentStatus.INITIATED, "idem-orch-2");
        Payment rejected = payment(PaymentStatus.REJECTED, "idem-orch-2");
        when(transactionService.preparePayment(any()))
                .thenReturn(new PaymentTransactionService.PreparedPayment(
                        initiated, billerRequest(initiated), true));
        when(paymentWalletService.hasAvailableFunds(any(), any())).thenReturn(false);
        when(transactionService.rejectPayment(anyString(), anyString())).thenReturn(rejected);

        PaymentResponse response = service.createPayment(request("idem-orch-2"));

        assertEquals(PaymentStatus.REJECTED, response.status());
        verify(transactionService, never()).holdFundsAndSend(anyString());
        verify(billerPaymentPort, never()).pay(any());
    }

    @Test
    void holdFailureRejectsPayment() {
        Payment initiated = payment(PaymentStatus.INITIATED, "idem-orch-3");
        Payment rejected = payment(PaymentStatus.REJECTED, "idem-orch-3");
        when(transactionService.preparePayment(any()))
                .thenReturn(new PaymentTransactionService.PreparedPayment(
                        initiated, billerRequest(initiated), true));
        when(paymentWalletService.hasAvailableFunds(any(), any())).thenReturn(true);
        when(transactionService.holdFundsAndSend(anyString()))
                .thenThrow(new RuntimeException("Insufficient available balance"));
        when(transactionService.rejectPayment(anyString(), anyString())).thenReturn(rejected);

        PaymentResponse response = service.createPayment(request("idem-orch-3"));

        assertEquals(PaymentStatus.REJECTED, response.status());
        verify(billerPaymentPort, never()).pay(any());
    }

    @Test
    void billerIntegrationExceptionBecomesUnknownNeverFailed() {
        Payment initiated = payment(PaymentStatus.INITIATED, "idem-orch-4");
        Payment sent = payment(PaymentStatus.SENT_TO_BILLER, "idem-orch-4");
        Payment unknown = payment(PaymentStatus.UNKNOWN, "idem-orch-4");
        when(transactionService.preparePayment(any()))
                .thenReturn(new PaymentTransactionService.PreparedPayment(
                        initiated, billerRequest(initiated), true));
        when(paymentWalletService.hasAvailableFunds(any(), any())).thenReturn(true);
        when(transactionService.holdFundsAndSend(anyString())).thenReturn(sent);
        when(billerPaymentPort.pay(any())).thenThrow(new RuntimeException("connection reset"));
        when(transactionService.applyBillerResult(anyString(), any())).thenReturn(unknown);

        PaymentResponse response = service.createPayment(request("idem-orch-4"));

        assertEquals(PaymentStatus.UNKNOWN, response.status());
        ArgumentCaptor<BillerPaymentResult> captor = ArgumentCaptor.forClass(BillerPaymentResult.class);
        verify(transactionService).applyBillerResult(anyString(), captor.capture());
        assertEquals(BillerPaymentStatus.TIMEOUT, captor.getValue().status());
    }

    @Test
    void slowBillerBecomesUnknownAtConfiguredTimeout() {
        Payment initiated = payment(PaymentStatus.INITIATED, "idem-timeout");
        Payment sent = payment(PaymentStatus.SENT_TO_BILLER, "idem-timeout");
        Payment unknown = payment(PaymentStatus.UNKNOWN, "idem-timeout");
        when(transactionService.preparePayment(any()))
                .thenReturn(new PaymentTransactionService.PreparedPayment(
                        initiated, billerRequest(initiated), true));
        when(paymentWalletService.hasAvailableFunds(any(), any())).thenReturn(true);
        when(transactionService.holdFundsAndSend(anyString())).thenReturn(sent);
        when(transactionService.applyBillerResult(anyString(), any())).thenReturn(unknown);
        paymentProperties.setBillerTimeout(Duration.ofMillis(20));
        when(billerPaymentPort.pay(any())).thenAnswer(invocation -> {
            Thread.sleep(250);
            return BillerPaymentResult.completed("late", "OK", "late");
        });

        PaymentResponse response = service.createPayment(request("idem-timeout"));

        assertEquals(PaymentStatus.UNKNOWN, response.status());
        verify(transactionService).applyBillerResult(anyString(), argThat(
                result -> result.status() == BillerPaymentStatus.TIMEOUT));
    }

    @Test
    void preparedReplayOrRejectionSkipsHoldAndBiller() {
        Payment rejected = payment(PaymentStatus.REJECTED, "idem-orch-5");
        when(transactionService.preparePayment(any()))
                .thenReturn(new PaymentTransactionService.PreparedPayment(rejected, null, false));

        PaymentResponse response = service.createPayment(request("idem-orch-5"));

        assertEquals(PaymentStatus.REJECTED, response.status());
        verify(transactionService, never()).holdFundsAndSend(anyString());
        verify(billerPaymentPort, never()).pay(any());
    }

    @Test
    void concurrentDuplicateInsertReturnsWinningPayment() {
        Payment existing = payment(PaymentStatus.COMPLETED, "idem-orch-6");
        when(transactionService.preparePayment(any()))
                .thenThrow(new DataIntegrityViolationException("duplicate key"));
        when(paymentRepository.findByCustomerIdAndIdempotencyKey("cust-1", "idem-orch-6"))
                .thenReturn(Optional.of(existing));

        PaymentResponse response = service.createPayment(request("idem-orch-6"));

        assertEquals(existing.getPaymentId(), response.paymentId());
        assertEquals(PaymentStatus.COMPLETED, response.status());
    }

    @Test
    void duplicateCallbackOnTerminalPaymentIsIgnored() {
        Payment completed = payment(PaymentStatus.COMPLETED, "idem-cb-1");
        when(paymentRepository.findByReference(completed.getReference()))
                .thenReturn(Optional.of(completed));

        PaymentResponse response = service.handleBillerCallback(
                completed.getReference(), true, "B-1", "OK", "paid again");

        assertEquals(PaymentStatus.COMPLETED, response.status());
        verify(transactionService, never()).applyBillerResult(anyString(), any());
    }

    @Test
    void callbackBeforeSendingIsRejected() {
        Payment initiated = payment(PaymentStatus.INITIATED, "idem-cb-2");
        when(paymentRepository.findByReference(initiated.getReference()))
                .thenReturn(Optional.of(initiated));

        assertThrows(InvalidPaymentTransitionException.class, () ->
                service.handleBillerCallback(initiated.getReference(), true, "B-1", "OK", "paid"));
    }

    @Test
    void retryOnNonUnknownPaymentDoesNotCallBiller() {
        Payment sent = payment(PaymentStatus.SENT_TO_BILLER, "idem-retry-1");
        when(paymentRepository.findByReference(sent.getReference())).thenReturn(Optional.of(sent));

        PaymentResponse response = service.retryUnknownPayment(sent.getReference());

        assertEquals(PaymentStatus.SENT_TO_BILLER, response.status());
        verify(billerPaymentPort, never()).queryStatus(any());
    }

    @Test
    void inquiryQuotesPrincipalFeeAndTotal() {
        CustomerResponse customer = new CustomerResponse(
                "cust-1", "cust-1@paylink.eg", AccountStatus.ACTIVE, null, null,
                VerificationTier.BASIC, new BigDecimal("5000.00"), "wallet-1", "EGP", Instant.now());
        when(customerAccountService.getCustomerById("cust-1")).thenReturn(customer);
        when(customerAccountService.isCustomerBlocked("cust-1")).thenReturn(false);
        PaymentCatalogServiceInfo info = new PaymentCatalogServiceInfo(
                "svc-1", "biller-1", "ElectroCo", "Electricity bills", "meterNumber",
                new BigDecimal("5.00"), new BigDecimal("10000.00"), true);
        when(catalogPort.getService("biller-1", "svc-1")).thenReturn(info);
        when(billerPaymentPort.inquire(any(), any(), any()))
                .thenReturn(new BillerInquiryResult(new BigDecimal("100.00"), "EGP", "B-INQ-1", "due", true));
        when(feePort.quote(any(), any(), any()))
                .thenReturn(new FeeQuote(new BigDecimal("2.50"), new BigDecimal("1.00"), new BigDecimal("1.50")));

        var response = service.inquireBill(new BillInquiryRequest(
                "cust-1", "biller-1", "svc-1", Map.of("meterNumber", "123")));

        assertEquals(new BigDecimal("100.00"), response.principalAmount());
        assertEquals(new BigDecimal("2.50"), response.serviceFee());
        assertEquals(new BigDecimal("102.50"), response.totalAmount());
    }
}
