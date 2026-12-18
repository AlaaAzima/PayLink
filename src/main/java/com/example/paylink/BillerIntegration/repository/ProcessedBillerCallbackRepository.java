package com.example.paylink.BillerIntegration.repository;

import com.example.paylink.BillerIntegration.model.ProcessedBillerCallback;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedBillerCallbackRepository extends JpaRepository<ProcessedBillerCallback, String> {
    java.util.Optional<ProcessedBillerCallback> findFirstByPaymentReference(String paymentReference);
}
