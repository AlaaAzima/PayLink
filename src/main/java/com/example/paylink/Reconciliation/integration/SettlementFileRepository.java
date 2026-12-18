package com.example.paylink.Reconciliation.integration;

import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface SettlementFileRepository extends JpaRepository<SettlementFileEntity, String> {
    Optional<SettlementFileEntity> findByBillerIdIgnoreCaseAndSettlementDay(String billerId, LocalDate day);
}
