package com.example.paylink.payment.repository;
import com.example.paylink.payment.model.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, String> {
    Payment findByPaymentId(String paymentId);
    Payment findByReference(String reference);
}
