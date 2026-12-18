package com.example.paylink.audit.repository;

import com.example.paylink.audit.model.AuditRecord;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/**
 * Append-only repository for {@link AuditRecord}. Intentionally omits delete and update methods.
 */
@org.springframework.stereotype.Repository
public interface AuditRecordRepository extends Repository<AuditRecord, String> {

    AuditRecord save(AuditRecord record);

    AuditRecord saveAndFlush(AuditRecord record);

    Optional<AuditRecord> findById(String auditId);

    List<AuditRecord> findAllByOrderByOccurredAtUtcDesc();

    List<AuditRecord> findByEntityTypeAndEntityIdOrderByOccurredAtUtcDesc(
            String entityType, String entityId);

    List<AuditRecord> findByActorIdOrderByOccurredAtUtcDesc(String actorId);

    List<AuditRecord> findByActionTypeOrderByOccurredAtUtcDesc(String actionType);
}
