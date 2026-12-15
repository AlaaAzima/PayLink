package com.example.paylink.payment.repository;

import com.example.paylink.payment.model.Payment;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, String> {
    Optional<Payment> findByReference(String reference);
    Optional<Payment> findByCustomerIdAndIdempotencyKey(String customerId, String idempotencyKey);
}
