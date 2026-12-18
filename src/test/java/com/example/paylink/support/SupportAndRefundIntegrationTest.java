package com.example.paylink.support;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.example.paylink.AccountsAndWallet.dto.AgentResponse;
import com.example.paylink.AccountsAndWallet.dto.CardTopUpRequest;
import com.example.paylink.AccountsAndWallet.dto.CustomerResponse;
import com.example.paylink.AccountsAndWallet.dto.RegisterAgentRequest;
import com.example.paylink.AccountsAndWallet.dto.RegisterCustomerRequest;
import com.example.paylink.AccountsAndWallet.dto.WalletBalanceResponse;
import com.example.paylink.AccountsAndWallet.model.AccountStatus;
import com.example.paylink.AccountsAndWallet.service.AgentAccountService;
import com.example.paylink.AccountsAndWallet.service.CustomerAccountService;
import com.example.paylink.AccountsAndWallet.service.WalletLedgerService;
import com.example.paylink.AccountsAndWallet.service.WalletTopUpService;
import com.example.paylink.payment.dto.request.CreatePaymentRequest;
import com.example.paylink.payment.dto.response.PaymentResponse;
import com.example.paylink.payment.enums.PaymentStatus;
import com.example.paylink.payment.exception.InvalidPaymentTransitionException;
import com.example.paylink.payment.integration.biller.BillerPaymentPort;
import com.example.paylink.payment.integration.biller.BillerPaymentResult;
import com.example.paylink.payment.service.PaymentService;
import com.example.paylink.support.dto.CreateRefundRequest;
import com.example.paylink.support.dto.RefundDecisionRequest;
import com.example.paylink.support.dto.RefundRequestResponse;
import com.example.paylink.support.model.RefundRequestStatus;
import com.example.paylink.support.service.RefundService;
import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest
@ActiveProfiles("test")
class SupportAndRefundIntegrationTest {

    @Autowired
    private CustomerAccountService customerAccountService;

    @Autowired
    private AgentAccountService agentAccountService;

    @Autowired
    private WalletTopUpService walletTopUpService;

    @Autowired
    private WalletLedgerService walletLedgerService;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private RefundService refundService;

    @MockitoBean
    private BillerPaymentPort billerPaymentPort;

    @Test
    void supportCanBlockAndUnblockCustomerAndAgentAccounts() {
        CustomerResponse customer = customerAccountService.registerCustomer(
                new RegisterCustomerRequest("sup-cust-" + UUID.randomUUID() + "@paylink.eg"));
        CustomerResponse blockedCust = customerAccountService.blockCustomer(
                customer.customerId(), "Suspicious activity", null, "support-1");
        assertEquals(AccountStatus.BLOCKED, blockedCust.accountStatus());
        assertTrue(customerAccountService.isCustomerBlocked(customer.customerId()));

        CustomerResponse unblockedCust = customerAccountService.unblockCustomer(
                customer.customerId(), "Identity verified", "support-1");
        assertEquals(AccountStatus.ACTIVE, unblockedCust.accountStatus());

        AgentResponse agent = agentAccountService.registerAgent(
                new RegisterAgentRequest("TERM-SUP-" + UUID.randomUUID(), "GOLD"));
        AgentResponse blockedAgent = agentAccountService.blockAgent(
                agent.agentId(), "Terminal lost", null, "support-1");
        assertEquals(AccountStatus.BLOCKED, blockedAgent.accountStatus());
        AgentResponse unblockedAgent = agentAccountService.unblockAgent(
                agent.agentId(), "Terminal recovered", "support-1");
        assertEquals(AccountStatus.ACTIVE, unblockedAgent.accountStatus());
    }

    @Test
    void completedPaymentCanBeRefundedBySupportWhileUnknownCannot() {
        CustomerResponse customer = customerAccountService.registerCustomer(
                new RegisterCustomerRequest("refund-cust-" + UUID.randomUUID() + "@paylink.eg"));
        walletTopUpService.topUpBySimulatedCard(
                customer.customerId(),
                new CardTopUpRequest(new BigDecimal("500.00"), "EGP",
                        "topup-" + UUID.randomUUID(), "tok_ok", "4242", false));

        when(billerPaymentPort.pay(any()))
                .thenReturn(BillerPaymentResult.completed("ECO-REF-1", "OK", "Paid"));

        PaymentResponse completed = paymentService.createPayment(new CreatePaymentRequest(
                customer.customerId(), null, "ELECTROCO", "ELECTRICITY_BILL", null,
                new BigDecimal("100.00"), null, "EGP", "idem-" + UUID.randomUUID(),
                Map.of("meterNumber", "12345")));
        assertEquals(PaymentStatus.COMPLETED, completed.status());

        WalletBalanceResponse afterPay = walletLedgerService.getCustomerWalletBalance(customer.customerId());
        assertEquals(new BigDecimal("397.50"), afterPay.availableBalance());

        RefundRequestResponse refundReq = refundService.requestRefund(
                completed.paymentId(),
                new CreateRefundRequest(customer.customerId(), "Wrong meter entered"));
        assertEquals(RefundRequestStatus.PENDING, refundReq.status());

        RefundRequestResponse approved = refundService.approveRefund(
                refundReq.refundRequestId(),
                new RefundDecisionRequest("support-1", "Confirmed with customer"));
        assertEquals(RefundRequestStatus.APPROVED, approved.status());

        PaymentResponse reloaded = paymentService.getPaymentById(completed.paymentId());
        assertEquals(PaymentStatus.REFUNDED, reloaded.status());

        WalletBalanceResponse afterRefund = walletLedgerService.getCustomerWalletBalance(customer.customerId());
        assertEquals(new BigDecimal("500.00"), afterRefund.availableBalance());

        // Now verify UNKNOWN payment cannot be requested for refund
        when(billerPaymentPort.pay(any()))
                .thenReturn(BillerPaymentResult.timeout(null, "TIMEOUT", "No response"));
        PaymentResponse unknown = paymentService.createPayment(new CreatePaymentRequest(
                customer.customerId(), null, "ELECTROCO", "ELECTRICITY_BILL", null,
                new BigDecimal("50.00"), null, "EGP", "idem-" + UUID.randomUUID(),
                Map.of("meterNumber", "12345")));
        assertEquals(PaymentStatus.UNKNOWN, unknown.status());

        assertThrows(InvalidPaymentTransitionException.class, () ->
                refundService.requestRefund(unknown.paymentId(),
                        new CreateRefundRequest(customer.customerId(), "Try refund unknown")));
    }
}
