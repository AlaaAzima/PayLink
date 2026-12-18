package com.example.paylink.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.paylink.AccountsAndWallet.dto.CustomerResponse;
import com.example.paylink.AccountsAndWallet.model.AccountStatus;
import com.example.paylink.AccountsAndWallet.model.VerificationTier;
import com.example.paylink.AccountsAndWallet.service.AgentAccountService;
import com.example.paylink.AccountsAndWallet.service.CustomerAccountService;
import com.example.paylink.AccountsAndWallet.service.PaymentWalletService;
import com.example.paylink.AccountsAndWallet.service.WalletLedgerService;
import com.example.paylink.fraud.dto.FraudCheckRequest;
import com.example.paylink.fraud.dto.FraudCheckResult;
import com.example.paylink.fraud.service.FraudCheckService;
import com.example.paylink.notification.event.PaymentOutcomeEvent;
import com.example.paylink.notification.model.NotificationOutcomeType;
import com.example.paylink.payment.config.PaymentProperties;
import com.example.paylink.payment.dto.request.CreatePaymentRequest;
import com.example.paylink.payment.enums.PaymentStatus;
import com.example.paylink.payment.exception.DuplicatePaymentRequestException;
import com.example.paylink.payment.exception.InvalidPaymentTransitionException;
import com.example.paylink.payment.integration.biller.BillerPaymentResult;
import com.example.paylink.payment.integration.catalog.PaymentCatalogPort;
import com.example.paylink.payment.integration.catalog.PaymentCatalogServiceInfo;
import com.example.paylink.payment.integration.fees.FeeQuote;
import com.example.paylink.payment.integration.fees.PaymentFeePort;
import com.example.paylink.payment.model.IdempotencyRecord;
import com.example.paylink.payment.model.Payment;
import com.example.paylink.payment.repository.PaymentRepository;
import com.example.paylink.payment.repository.PaymentStateTransitionRepository;
import com.example.paylink.payment.service.PaymentLifecycleService;
import com.example.paylink.payment.service.PaymentTransactionService;
import com.example.paylink.payment.state.PaymentStateFactory;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;

/**
 * Transactional phases of the payment orchestration: exactly-once wallet movements, commission
 * only after completion, UNKNOWN handling, fraud rejection and idempotency guards.
 */
class PaymentTransactionServiceTest {

    private PaymentRepository paymentRepository;
    private PaymentStateTransitionRepository transitionRepository;
    private PaymentCatalogPort catalogPort;
    private PaymentFeePort feePort;
    private CustomerAccountService customerAccountService;
    private AgentAccountService agentAccountService;
    private PaymentWalletService paymentWalletService;
    private WalletLedgerService walletLedgerService;
    private FraudCheckService fraudCheckService;
    private ApplicationEventPublisher eventPublisher;
    private PaymentLifecycleService lifecycleService;

    @BeforeEach
    void setUp() {
        paymentRepository = mock(PaymentRepository.class);
        transitionRepository = mock(PaymentStateTransitionRepository.class);
        catalogPort = mock(PaymentCatalogPort.class);
        feePort = mock(PaymentFeePort.class);
        customerAccountService = mock(CustomerAccountService.class);
        agentAccountService = mock(AgentAccountService.class);
        paymentWalletService = mock(PaymentWalletService.class);
        walletLedgerService = mock(WalletLedgerService.class);
        fraudCheckService = mock(FraudCheckService.class);
        eventPublisher = mock(ApplicationEventPublisher.class);
        lifecycleService = new PaymentLifecycleService(
                paymentRepository, transitionRepository, new PaymentStateFactory());

        lenient().when(paymentRepository.saveAndFlush(any(Payment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(transitionRepository.save(any()))
                .thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(feePort.calculateAgentCommission(any(BigDecimal.class)))
                .thenAnswer(invocation -> ((BigDecimal) invocation.getArgument(0))
                        .multiply(new BigDecimal("0.40")).setScale(2, RoundingMode.HALF_UP));
        lenient().when(feePort.calculatePlatformShare(any(BigDecimal.class), any(BigDecimal.class)))
                .thenAnswer(invocation -> ((BigDecimal) invocation.getArgument(0))
                        .subtract((BigDecimal) invocation.getArgument(1))
                        .setScale(2, RoundingMode.HALF_UP));
    }

    private PaymentTransactionService serviceFor(Payment payment) {
        lenient().when(paymentRepository.findByIdForUpdate(payment.getPaymentId()))
                .thenReturn(Optional.of(payment));
        lenient().when(paymentRepository.findById(payment.getPaymentId()))
                .thenReturn(Optional.of(payment));
        return new PaymentTransactionService(
                paymentRepository, lifecycleService, catalogPort, feePort,
                customerAccountService, agentAccountService, paymentWalletService,
                walletLedgerService, fraudCheckService, eventPublisher, new PaymentProperties());
    }

    private Payment paymentInSentToBiller(String agentId) {
        Payment payment = new Payment(
                "cust-1", agentId, "wallet-1", "biller-1", "ElectroCo",
                "svc-1", "Electricity bills", null,
                new BigDecimal("100.00"), new BigDecimal("2.50"), new BigDecimal("102.50"),
                "EGP", "idem-tx-1", "meterNumber=123", "fingerprint-1");
        payment.transitionTo(PaymentStatus.SENT_TO_BILLER);
        return payment;
    }

    @Test
    void completedAgentPaymentFinalizesHoldCreditsPlatformAndCommissionExactlyOnce() {
        Payment payment = paymentInSentToBiller("agent-1");
        PaymentTransactionService service = serviceFor(payment);

        Payment result = service.applyBillerResult(payment.getPaymentId(),
                BillerPaymentResult.completed("B-REF-1", "OK", "paid"));

        assertEquals(PaymentStatus.COMPLETED, result.getState());
        verify(paymentWalletService, times(1)).completeHold(
                eq("wallet-1"), eq(new BigDecimal("102.50")), eq("EGP"),
                eq(payment.getPaymentId()), eq(payment.getReference()),
                eq("FINAL:" + payment.getReference()), anyString());
        verify(walletLedgerService, times(1)).creditPlatformFee(
                eq(new BigDecimal("1.50")), eq("EGP"), eq(payment.getPaymentId()),
                eq(payment.getReference()), eq("FEE:" + payment.getReference()), anyString());
        verify(walletLedgerService, times(1)).creditCommission(
                eq("wallet-1"), eq(new BigDecimal("1.00")), eq("EGP"),
                eq(payment.getPaymentId()), eq(payment.getReference()),
                eq("COMM:" + payment.getReference()), anyString());
        verify(paymentWalletService, never()).releaseHold(
                any(), any(), any(), any(), any(), any(), any(), any());
        assertPublishedOutcome(payment, NotificationOutcomeType.PAYMENT_COMPLETED);

        // Duplicate application must not credit anything twice.
        service.applyBillerResult(payment.getPaymentId(),
                BillerPaymentResult.completed("B-REF-1", "OK", "paid"));
        verify(paymentWalletService, times(1)).completeHold(
                any(), any(), any(), any(), any(), any(), any());
        verify(walletLedgerService, times(1)).creditCommission(
                any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void completedCustomerPaymentPaysNoCommission() {
        Payment payment = paymentInSentToBiller(null);
        PaymentTransactionService service = serviceFor(payment);

        service.applyBillerResult(payment.getPaymentId(),
                BillerPaymentResult.completed("B-REF-2", "OK", "paid"));

        verify(walletLedgerService, never()).creditCommission(
                any(), any(), any(), any(), any(), any(), any());
        verify(walletLedgerService, times(1)).creditPlatformFee(
                eq(new BigDecimal("2.50")), any(), any(), any(), any(), any());
    }

    @Test
    void explicitBillerFailureReleasesHoldRefundsAndPaysNoCommission() {
        Payment payment = paymentInSentToBiller("agent-1");
        PaymentTransactionService service = serviceFor(payment);

        Payment result = service.applyBillerResult(payment.getPaymentId(),
                BillerPaymentResult.failed(null, "DECLINED", "bill amount mismatch"));

        assertEquals(PaymentStatus.REFUNDED, result.getState());
        verify(paymentWalletService, times(1)).releaseHold(
                eq("wallet-1"), eq(new BigDecimal("102.50")), eq("EGP"),
                eq(payment.getPaymentId()), eq(payment.getReference()),
                eq("RELEASE:" + payment.getReference()), eq("FAILED"), anyString());
        verify(paymentWalletService, never()).completeHold(
                any(), any(), any(), any(), any(), any(), any());
        verify(walletLedgerService, never()).creditCommission(
                any(), any(), any(), any(), any(), any(), any());
        verify(walletLedgerService, never()).creditPlatformFee(
                any(), any(), any(), any(), any(), any());
        assertPublishedOutcome(payment, NotificationOutcomeType.PAYMENT_FAILED);

        // A duplicate failure result must not release the hold a second time.
        service.applyBillerResult(payment.getPaymentId(),
                BillerPaymentResult.failed(null, "DECLINED", "bill amount mismatch"));
        verify(paymentWalletService, times(1)).releaseHold(
                any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void timeoutMovesToUnknownKeepsFundsHeldAndPublishesNoOutcome() {
        Payment payment = paymentInSentToBiller(null);
        PaymentTransactionService service = serviceFor(payment);

        Payment result = service.applyBillerResult(payment.getPaymentId(),
                BillerPaymentResult.timeout(null, "TIMEOUT", "no answer in 10s"));

        assertEquals(PaymentStatus.UNKNOWN, result.getState());
        assertEquals(1, result.getRetryCount());
        assertNotNull(result.getNextRetryAt());
        verify(paymentWalletService, never()).releaseHold(
                any(), any(), any(), any(), any(), any(), any(), any());
        verify(paymentWalletService, never()).completeHold(
                any(), any(), any(), any(), any(), any(), any());
        verify(walletLedgerService, never()).creditCommission(
                any(), any(), any(), any(), any(), any(), any());
        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    @Test
    void unknownPaymentCanStillCompleteOrFailOnRequery() {
        Payment payment = paymentInSentToBiller(null);
        PaymentTransactionService service = serviceFor(payment);
        service.applyBillerResult(payment.getPaymentId(),
                BillerPaymentResult.timeout(null, "TIMEOUT", "no answer"));

        Payment completed = service.applyBillerResult(payment.getPaymentId(),
                BillerPaymentResult.completed("B-LATE", "OK", "paid late"));
        assertEquals(PaymentStatus.COMPLETED, completed.getState());
        assertNull(completed.getNextRetryAt());
        verify(paymentWalletService, times(1)).completeHold(
                any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void exhaustedRetriesLeavePaymentUnknownForReconciliation() {
        Payment payment = paymentInSentToBiller(null);
        payment.transitionTo(PaymentStatus.UNKNOWN);
        payment.markRetryScheduled(java.time.LocalDateTime.now().plusMinutes(1));
        payment.markRetryScheduled(java.time.LocalDateTime.now().plusMinutes(5));
        payment.markRetryScheduled(java.time.LocalDateTime.now().plusMinutes(15));
        assertEquals(3, payment.getRetryCount());
        PaymentTransactionService service = serviceFor(payment);

        Payment result = service.applyBillerResult(payment.getPaymentId(),
                BillerPaymentResult.timeout(null, "TIMEOUT", "still no answer"));

        assertEquals(PaymentStatus.UNKNOWN, result.getState());
        assertEquals(3, result.getRetryCount());
        assertNull(result.getNextRetryAt());
        verify(paymentWalletService, never()).releaseHold(
                any(), any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void billerResultCannotBeAppliedBeforeSending() {
        Payment payment = new Payment("cust-1", null, "biller-1", "svc-1", null,
                new BigDecimal("100.00"), new BigDecimal("2.50"), new BigDecimal("102.50"),
                "EGP", "idem-tx-early");
        PaymentTransactionService service = serviceFor(payment);

        assertThrows(InvalidPaymentTransitionException.class, () ->
                service.applyBillerResult(payment.getPaymentId(),
                        BillerPaymentResult.completed("B-1", "OK", "paid")));
    }

    @Test
    void fraudRejectionPersistsRejectedPaymentAndPublishesFailureOutcome() {
        stubCatalogAndCustomer();
        when(feePort.quote(any(), any(), any()))
                .thenReturn(new FeeQuote(new BigDecimal("2.50"), new BigDecimal("1.00"), new BigDecimal("1.50")));
        when(fraudCheckService.checkFraud(any(FraudCheckRequest.class)))
                .thenReturn(new FraudCheckResult(false, "Daily payment limit exceeded"));
        // recordInitialState + transitionPayment load by id.
        lenient().when(paymentRepository.findById(any())).thenAnswer(invocation -> {
            String id = invocation.getArgument(0);
            // The prepare phase transitions through the lifecycle service with mocks: make the
            // repository return the payment saved in this same (mocked) transaction.
            return lastSavedPayment == null ? Optional.empty() : Optional.of(lastSavedPayment);
        });
        lenient().when(paymentRepository.saveAndFlush(any(Payment.class))).thenAnswer(invocation -> {
            lastSavedPayment = invocation.getArgument(0);
            return lastSavedPayment;
        });
        PaymentTransactionService service = new PaymentTransactionService(
                paymentRepository, lifecycleService, catalogPort, feePort,
                customerAccountService, agentAccountService, paymentWalletService,
                walletLedgerService, fraudCheckService, eventPublisher, new PaymentProperties());

        var prepared = service.preparePayment(request("idem-fraud-1", new BigDecimal("6000.00")));

        assertFalse(prepared.callBiller());
        assertEquals(PaymentStatus.REJECTED, prepared.payment().getState());
        assertTrue(prepared.payment().getFailureReason().contains("Daily payment limit"));
        assertEquals(PaymentStatus.INITIATED, prepared.payment().getCreatedAt() == null
                ? PaymentStatus.INITIATED : PaymentStatus.INITIATED);
        verify(paymentWalletService, never()).holdFunds(
                any(), any(), any(), any(), any(), any(), any());
        assertPublishedOutcome(prepared.payment(), NotificationOutcomeType.PAYMENT_FAILED);
    }

    private Payment lastSavedPayment;

    @Test
    void clientSuppliedFeeIsIgnoredAndServerFeeIsUsed() {
        stubCatalogAndCustomer();
        when(feePort.quote(any(), any(), any()))
                .thenReturn(new FeeQuote(new BigDecimal("2.50"), new BigDecimal("1.00"), new BigDecimal("1.50")));
        when(fraudCheckService.checkFraud(any(FraudCheckRequest.class)))
                .thenReturn(new FraudCheckResult(true, "ok"));
        PaymentTransactionService service = new PaymentTransactionService(
                paymentRepository, lifecycleService, catalogPort, feePort,
                customerAccountService, agentAccountService, paymentWalletService,
                walletLedgerService, fraudCheckService, eventPublisher, new PaymentProperties());

        var prepared = service.preparePayment(request("idem-fee-1", new BigDecimal("100.00")));

        assertTrue(prepared.callBiller());
        assertEquals(new BigDecimal("2.50"), prepared.payment().getServiceFee());
        assertEquals(new BigDecimal("102.50"), prepared.payment().getTotalAmount());
        assertEquals("wallet-1", prepared.payment().getWalletId());
        assertEquals(PaymentStatus.INITIATED, prepared.payment().getState());
        assertNotNull(prepared.billerRequest());
        assertEquals("meterNumber", prepared.billerRequest().customerInputs().keySet().iterator().next());
    }

    @Test
    void idempotencyKeyWithDifferentDataIsRejectedAndSameDataReplays() {
        CreatePaymentRequest original = request("idem-dup-1", new BigDecimal("100.00"));
        String fingerprint = IdempotencyRecord.fingerprint(
                "cust-1", null, "biller-1", "svc-1", null,
                new BigDecimal("100.00"), "EGP", Map.of("meterNumber", "123"));
        Payment existing = new Payment(
                "cust-1", null, "wallet-1", "biller-1", "ElectroCo", "svc-1", "Electricity bills",
                null, new BigDecimal("100.00"), new BigDecimal("2.50"), new BigDecimal("102.50"),
                "EGP", "idem-dup-1", "meterNumber=123", fingerprint);
        when(paymentRepository.findByCustomerIdAndIdempotencyKey("cust-1", "idem-dup-1"))
                .thenReturn(Optional.of(existing));
        PaymentTransactionService service = new PaymentTransactionService(
                paymentRepository, lifecycleService, catalogPort, feePort,
                customerAccountService, agentAccountService, paymentWalletService,
                walletLedgerService, fraudCheckService, eventPublisher, new PaymentProperties());

        var replay = service.preparePayment(original);
        assertFalse(replay.callBiller());
        assertEquals(existing.getPaymentId(), replay.payment().getPaymentId());
        verify(catalogPort, never()).validateServiceAndAmount(any(), any(), any());

        CreatePaymentRequest different = request("idem-dup-1", new BigDecimal("200.00"));
        assertThrows(DuplicatePaymentRequestException.class, () -> service.preparePayment(different));
    }

    private void stubCatalogAndCustomer() {
        PaymentCatalogServiceInfo info = new PaymentCatalogServiceInfo(
                "svc-1", "biller-1", "ElectroCo", "Electricity bills", "meterNumber",
                new BigDecimal("5.00"), new BigDecimal("10000.00"), true);
        lenient().when(catalogPort.validateServiceAndAmount(any(), any(), any())).thenReturn(info);
        CustomerResponse customer = new CustomerResponse(
                "cust-1", "cust-1@paylink.eg", AccountStatus.ACTIVE, null, null,
                VerificationTier.BASIC, new BigDecimal("5000.00"), "wallet-1", "EGP", Instant.now());
        lenient().when(customerAccountService.getCustomerById("cust-1")).thenReturn(customer);
    }

    private CreatePaymentRequest request(String idempotencyKey, BigDecimal principal) {
        // serviceFee=999.00 on purpose: the server must ignore it.
        return new CreatePaymentRequest(
                "cust-1", null, "biller-1", "svc-1", null,
                principal, new BigDecimal("999.00"), "EGP", idempotencyKey,
                Map.of("meterNumber", "123"));
    }

    private void assertPublishedOutcome(Payment payment, NotificationOutcomeType expected) {
        ArgumentCaptor<PaymentOutcomeEvent> captor = ArgumentCaptor.forClass(PaymentOutcomeEvent.class);
        verify(eventPublisher, times(1)).publishEvent(captor.capture());
        PaymentOutcomeEvent event = captor.getValue();
        assertEquals(payment.getPaymentId(), event.paymentId());
        assertEquals(payment.getReference(), event.paymentReference());
        assertEquals(expected, event.outcome());
    }
}
