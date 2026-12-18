package com.example.paylink.Reconciliation.integration;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ReconciliationReportRepository extends JpaRepository<ReconciliationReportEntity, String> {
    List<ReconciliationReportEntity> findAllByOrderByGeneratedAtDesc();
}
