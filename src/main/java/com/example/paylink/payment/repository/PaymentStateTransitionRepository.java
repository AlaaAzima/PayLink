package com.example.paylink.payment.repository;

import com.example.paylink.payment.model.PaymentStateTransition;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentStateTransitionRepository extends JpaRepository<PaymentStateTransition, String> {
    List<PaymentStateTransition> findByPayment_PaymentIdOrderByOccurredAtAsc(String paymentId);
}
