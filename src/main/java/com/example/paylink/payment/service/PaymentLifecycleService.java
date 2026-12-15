package com.example.paylink.payment.service;


import com.example.paylink.payment.model.Payment;
import com.example.paylink.payment.enums.PaymentStatus;
import com.example.paylink.payment.model.PaymentStateTransition;

import com.example.paylink.payment.repository.PaymentRepository;
import com.example.paylink.payment.repository.PaymentStateTransitionRepository;

import com.example.paylink.payment.state.PaymentState;
import com.example.paylink.payment.state.PaymentStateFactory;

import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentLifecycleService {

    private final PaymentRepository paymentRepository;
    private final PaymentStateTransitionRepository transitionRepository;
    private final PaymentStateFactory stateFactory;

    public PaymentLifecycleService(
            PaymentRepository paymentRepository,
            PaymentStateTransitionRepository transitionRepository,
            PaymentStateFactory stateFactory) {

        this.paymentRepository = paymentRepository;
        this.transitionRepository = transitionRepository;
        this.stateFactory = stateFactory;
    }
    @Transactional
    public void transitionPayment(
            String paymentId,
            PaymentStatus targetState,
            String reason,
            String actorId) {

        // Step 1: Retrieve the payment
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() ->
                        new EntityNotFoundException("Payment not found"));

        // Step 2: Get the current status
        PaymentStatus currentStatus = payment.getState();

        // Step 3: Get the current State object
        PaymentState currentState =
                stateFactory.getState(currentStatus);

        // Step 4: Validate the transition
        if (!currentState.canTransitionTo(targetState)) {
            throw new IllegalStateException(
                    "Invalid payment transition from "
                            + currentStatus + " to " + targetState
            );
        }

        // Step 5: Change the payment status
        payment.changeState(targetState);

        // Step 6: Create transition history
        PaymentStateTransition transition =
                new PaymentStateTransition(
                        payment,
                        currentStatus,
                        targetState,
                        reason,
                        actorId
                );

        // Step 7: Save payment and history
        paymentRepository.save(payment);
        transitionRepository.save(transition);
    }
}