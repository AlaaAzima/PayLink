package com.example.paylink.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.paylink.payment.enums.PaymentStatus;
import com.example.paylink.payment.exception.InvalidPaymentTransitionException;
import com.example.paylink.payment.model.Payment;
import com.example.paylink.payment.model.PaymentStateTransition;
import com.example.paylink.payment.repository.PaymentRepository;
import com.example.paylink.payment.repository.PaymentStateTransitionRepository;
import com.example.paylink.payment.service.PaymentLifecycleService;
import com.example.paylink.payment.state.PaymentStateFactory;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

/**
 * Brief 2.5 lifecycle: only the documented transitions are legal; Completed, Rejected and
 * Refunded are terminal. Every accepted transition is recorded with reason, actor and time.
 */
class PaymentStateMachineTest {

    private static final Set<String> LEGAL = Set.of(
            "INITIATED->FUNDS_HELD", "INITIATED->REJECTED",
            "FUNDS_HELD->SENT_TO_BILLER",
            "SENT_TO_BILLER->COMPLETED", "SENT_TO_BILLER->FAILED", "SENT_TO_BILLER->UNKNOWN",
            "UNKNOWN->COMPLETED", "UNKNOWN->FAILED",
            "FAILED->REFUNDED");

    private final PaymentStateFactory factory = new PaymentStateFactory();

    @Mock
    private PaymentRepository paymentRepository;
    @Mock
    private PaymentStateTransitionRepository transitionRepository;

    private PaymentLifecycleService lifecycleService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        lifecycleService = new PaymentLifecycleService(
                paymentRepository, transitionRepository, factory);
    }

    @Test
    void onlyBriefTransitionsAreLegal() {
        for (PaymentStatus from : PaymentStatus.values()) {
            for (PaymentStatus to : PaymentStatus.values()) {
                boolean expected = LEGAL.contains(from.name() + "->" + to.name());
                assertEquals(expected, factory.getState(from).canTransitionTo(to),
                        () -> "Transition " + from + " -> " + to);
            }
        }
    }

    @Test
    void illegalTransitionIsRejectedAndNotRecorded() {
        Payment payment = newPayment();
        when(paymentRepository.findById(payment.getPaymentId())).thenReturn(Optional.of(payment));

        assertThrows(InvalidPaymentTransitionException.class, () ->
                lifecycleService.transitionPayment(
                        payment.getPaymentId(), PaymentStatus.COMPLETED, "skip everything", "tester"));

        assertEquals(PaymentStatus.INITIATED, payment.getState());
        verify(transitionRepository, never()).save(any());
    }

    @Test
    void terminalStatesRejectEveryTransition() {
        for (PaymentStatus terminal : new PaymentStatus[] {
                PaymentStatus.COMPLETED, PaymentStatus.REJECTED, PaymentStatus.REFUNDED}) {
            for (PaymentStatus target : PaymentStatus.values()) {
                assertFalse(factory.getState(terminal).canTransitionTo(target));
            }
        }
    }

    @Test
    void legalTransitionIsRecordedWithReasonActorAndTime() {
        Payment payment = newPayment();
        when(paymentRepository.findById(payment.getPaymentId())).thenReturn(Optional.of(payment));
        when(paymentRepository.saveAndFlush(any(Payment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        Payment result = lifecycleService.transitionPayment(
                payment.getPaymentId(), PaymentStatus.FUNDS_HELD, "wallet hold placed", "PAYMENT_SYSTEM");

        assertEquals(PaymentStatus.FUNDS_HELD, result.getState());
        ArgumentCaptor<PaymentStateTransition> captor = ArgumentCaptor.forClass(PaymentStateTransition.class);
        verify(transitionRepository).save(captor.capture());
        PaymentStateTransition recorded = captor.getValue();
        assertEquals(PaymentStatus.INITIATED, recorded.getFromState());
        assertEquals(PaymentStatus.FUNDS_HELD, recorded.getToState());
        assertEquals("wallet hold placed", recorded.getReason());
        assertEquals("PAYMENT_SYSTEM", recorded.getActorId());
        assertTrue(recorded.getOccurredAt() != null);
    }

    @Test
    void rejectionStoresTheFailureReasonOnThePayment() {
        Payment payment = newPayment();
        when(paymentRepository.findById(payment.getPaymentId())).thenReturn(Optional.of(payment));
        when(paymentRepository.saveAndFlush(any(Payment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        lifecycleService.transitionPayment(payment.getPaymentId(), PaymentStatus.REJECTED,
                "Daily payment limit exceeded", "FRAUD_CHECKS");

        assertEquals(PaymentStatus.REJECTED, payment.getState());
        assertEquals("Daily payment limit exceeded", payment.getFailureReason());
    }

    private Payment newPayment() {
        return new Payment("cust-1", null, "biller-1", "svc-1", null,
                new BigDecimal("100.00"), new BigDecimal("2.50"), new BigDecimal("102.50"),
                "EGP", "idem-state-1");
    }
}
