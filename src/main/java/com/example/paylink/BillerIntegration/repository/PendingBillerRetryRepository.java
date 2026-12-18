package com.example.paylink.BillerIntegration.repository;

import com.example.paylink.BillerIntegration.model.PendingBillerRetry;
import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PendingBillerRetryRepository extends JpaRepository<PendingBillerRetry, String> {
    List<PendingBillerRetry> findByActiveTrueAndNextRetryAtLessThanEqual(Instant now);
    List<PendingBillerRetry> findByAwaitingReconciliationTrue();
}
