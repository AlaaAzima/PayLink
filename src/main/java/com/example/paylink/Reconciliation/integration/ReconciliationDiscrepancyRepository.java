package com.example.paylink.Reconciliation.integration;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ReconciliationDiscrepancyRepository extends JpaRepository<ReconciliationDiscrepancyEntity, String> {
    List<ReconciliationDiscrepancyEntity> findByReportIdOrderByDetectedAtAsc(String reportId);
    List<ReconciliationDiscrepancyEntity> findByStatusOrderByDetectedAtDesc(String status);
    List<ReconciliationDiscrepancyEntity> findAllByOrderByDetectedAtDesc();
}
