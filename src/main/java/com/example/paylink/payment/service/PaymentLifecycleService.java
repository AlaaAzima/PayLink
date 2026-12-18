package com.example.paylink.payment.service;

import com.example.paylink.payment.enums.PaymentStatus;
import com.example.paylink.payment.exception.InvalidPaymentTransitionException;
import com.example.paylink.payment.exception.PaymentNotFoundException;
import com.example.paylink.payment.model.Payment;
import com.example.paylink.payment.model.PaymentStateTransition;
import com.example.paylink.payment.repository.PaymentRepository;
import com.example.paylink.payment.repository.PaymentStateTransitionRepository;
import com.example.paylink.payment.state.PaymentStateFactory;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

@Service
public class PaymentLifecycleService {
    private final PaymentRepository paymentRepository;
    private final PaymentStateTransitionRepository transitionRepository;
    private final PaymentStateFactory stateFactory;

    public PaymentLifecycleService(PaymentRepository paymentRepository,
            PaymentStateTransitionRepository transitionRepository, PaymentStateFactory stateFactory) {
        this.paymentRepository = paymentRepository;
        this.transitionRepository = transitionRepository;
        this.stateFactory = stateFactory;
    }

    @Transactional
    public Payment transitionPayment(String paymentId, PaymentStatus targetState,
                                     String reason, String actorId) {
        if (targetState == null) throw new IllegalArgumentException("targetState is required");
        Payment payment = paymentRepository.findById(paymentId)
            .orElseThrow(() -> new PaymentNotFoundException("Payment not found: " + paymentId));
        PaymentStatus current = payment.getState();
        if (!stateFactory.getState(current).canTransitionTo(targetState)) {
            throw new InvalidPaymentTransitionException("Transition not allowed: " + current + " -> " + targetState);
        }
        payment.transitionTo(targetState);
        if (targetState == PaymentStatus.FAILED || targetState == PaymentStatus.REJECTED) {
            payment.markFailure(reason);
        }
        paymentRepository.saveAndFlush(payment);
        transitionRepository.save(new PaymentStateTransition(payment, current, targetState, reason, actorId));
        return payment;
    }

    @Transactional
    public void recordInitialState(Payment payment, String actorId) {
        transitionRepository.save(new PaymentStateTransition(payment, null,
            PaymentStatus.INITIATED, "Payment created", actorId));
    }

    /**
     * Records a post-completion Support-approved refund (FR-27), preserving Brief 2.5's rule that
     * automated payment transitions treat {@code COMPLETED} as terminal.
     */
    @Transactional
    public Payment applySupportRefundTransition(Payment payment, String reason, String actorId) {
        if (payment.getState() != PaymentStatus.COMPLETED) {
            throw new InvalidPaymentTransitionException(
                    "Only COMPLETED payments can be refunded by support (current: " + payment.getState() + ")");
        }
        payment.transitionTo(PaymentStatus.REFUNDED);
        paymentRepository.saveAndFlush(payment);
        transitionRepository.save(new PaymentStateTransition(
                payment, PaymentStatus.COMPLETED, PaymentStatus.REFUNDED, reason, actorId));
        return payment;
    }
}
