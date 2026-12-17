package com.example.paylink.audit.repository;

import com.example.paylink.audit.model.AuditRecord;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditRecordRepository extends JpaRepository<AuditRecord, String> {
}
