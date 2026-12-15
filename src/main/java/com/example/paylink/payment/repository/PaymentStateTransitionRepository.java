package com.example.paylink.payment.repository;

import com.example.paylink.payment.model.PaymentStateTransition;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PaymentStateTransitionRepository
        extends JpaRepository<PaymentStateTransition, String> {

    List<PaymentStateTransition>
    findByPayment_PaymentIdOrderByOccurredAtAsc(String paymentId);
}