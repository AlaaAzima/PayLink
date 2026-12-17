package com.example.paylink.audit.service;

import com.example.paylink.audit.model.AuditRecord;
import com.example.paylink.audit.repository.AuditRecordRepository;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Central append-only audit writer. */
@Service
public class AuditLoggingService {

    private final AuditRecordRepository repository;

    public AuditLoggingService(AuditRecordRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public AuditRecord record(String actorId, String actorRole, String actionType,
                              String targetEntityId, String reason) {
        return repository.save(AuditRecord.create(
                actorId, actorRole, actionType, targetEntityId, Instant.now(), reason));
    }

    @Transactional
    public AuditRecord recordFinancialMovement(String walletId, String eventReference,
                                               String entryType, String description) {
        return record(
                "PAYLINK_SYSTEM",
                "SYSTEM",
                "LEDGER_" + entryType,
                walletId,
                eventReference + ": " + (description == null ? "financial movement" : description));
    }
}
