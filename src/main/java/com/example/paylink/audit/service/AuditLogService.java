package com.example.paylink.audit.service;

import com.example.paylink.audit.dto.AuditRecordResponse;
import com.example.paylink.audit.model.AuditRecord;
import com.example.paylink.audit.repository.AuditRecordRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditLogService {

    private final AuditRecordRepository repository;

    public AuditLogService(AuditRecordRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public AuditRecordResponse record(
            String actorId,
            String actorRole,
            String actionType,
            String entityType,
            String entityId,
            BigDecimal amount,
            String previousValue,
            String newValue,
            String reason) {
        AuditRecord saved = repository.save(AuditRecord.create(
                actorId,
                actorRole,
                actionType,
                entityType,
                entityId,
                amount,
                previousValue,
                newValue,
                reason,
                Instant.now()));
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<AuditRecordResponse> search(
            String entityType, String entityId, String actorId, String actionType) {
        List<AuditRecord> records;
        if (entityType != null && !entityType.isBlank() && entityId != null && !entityId.isBlank()) {
            records = repository.findByEntityTypeAndEntityIdOrderByOccurredAtUtcDesc(
                    entityType.trim(), entityId.trim());
        } else if (actorId != null && !actorId.isBlank()) {
            records = repository.findByActorIdOrderByOccurredAtUtcDesc(actorId.trim());
        } else if (actionType != null && !actionType.isBlank()) {
            records = repository.findByActionTypeOrderByOccurredAtUtcDesc(actionType.trim());
        } else {
            records = repository.findAllByOrderByOccurredAtUtcDesc();
        }
        return records.stream().map(this::toResponse).toList();
    }

    private AuditRecordResponse toResponse(AuditRecord record) {
        return new AuditRecordResponse(
                record.getAuditId(),
                record.getActorId(),
                record.getActorRole(),
                record.getActionType(),
                record.getEntityType(),
                record.getEntityId(),
                record.getAmount(),
                record.getPreviousValue(),
                record.getNewValue(),
                record.getReason(),
                record.getOccurredAtUtc());
    }
}
