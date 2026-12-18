package com.example.paylink.audit.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PreRemove;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/**
 * Append-only immutable audit log entry capturing who performed an action, when (UTC), and why
 * (FR-25, NFR-5). Updates and deletions are rejected.
 */
@Entity
@Immutable
@Table(
        name = "audit_records",
        indexes = {
            @Index(name = "idx_audit_entity", columnList = "entity_type, entity_id"),
            @Index(name = "idx_audit_actor", columnList = "actor_id"),
            @Index(name = "idx_audit_occurred", columnList = "occurred_at_utc")
        }
)
public class AuditRecord {

    @Id
    @Column(name = "audit_id", nullable = false, updatable = false, length = 36)
    private String auditId;

    @Column(name = "actor_id", nullable = false, updatable = false, length = 100)
    private String actorId;

    @Column(name = "actor_role", nullable = false, updatable = false, length = 40)
    private String actorRole;

    @Column(name = "action_type", nullable = false, updatable = false, length = 60)
    private String actionType;

    @Column(name = "entity_type", nullable = false, updatable = false, length = 50)
    private String entityType;

    @Column(name = "entity_id", nullable = false, updatable = false, length = 100)
    private String entityId;

    @Column(name = "amount", updatable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "previous_value", updatable = false, length = 1000)
    private String previousValue;

    @Column(name = "new_value", updatable = false, length = 1000)
    private String newValue;

    @Column(name = "reason", nullable = false, updatable = false, length = 500)
    private String reason;

    @Column(name = "occurred_at_utc", nullable = false, updatable = false)
    private Instant occurredAtUtc;

    protected AuditRecord() {
    }

    private AuditRecord(
            String actorId,
            String actorRole,
            String actionType,
            String entityType,
            String entityId,
            BigDecimal amount,
            String previousValue,
            String newValue,
            String reason,
            Instant occurredAtUtc) {
        this.auditId = UUID.randomUUID().toString();
        this.actorId = requireNonBlank(actorId, "actorId");
        this.actorRole = requireNonBlank(actorRole, "actorRole");
        this.actionType = requireNonBlank(actionType, "actionType");
        this.entityType = requireNonBlank(entityType, "entityType");
        this.entityId = requireNonBlank(entityId, "entityId");
        this.amount = amount;
        this.previousValue = truncate(previousValue, 1000);
        this.newValue = truncate(newValue, 1000);
        this.reason = truncate(requireNonBlank(reason, "reason"), 500);
        this.occurredAtUtc = Objects.requireNonNull(occurredAtUtc, "occurredAtUtc must not be null");
    }

    public static AuditRecord create(
            String actorId,
            String actorRole,
            String actionType,
            String entityType,
            String entityId,
            BigDecimal amount,
            String previousValue,
            String newValue,
            String reason,
            Instant occurredAtUtc) {
        return new AuditRecord(
                actorId, actorRole, actionType, entityType, entityId,
                amount, previousValue, newValue, reason, occurredAtUtc);
    }

    @PreUpdate
    void preventUpdate() {
        throw new IllegalStateException("Audit records are immutable and cannot be updated");
    }

    @PreRemove
    void preventDelete() {
        throw new IllegalStateException("Audit records are immutable and cannot be deleted");
    }

    private static String requireNonBlank(String value, String field) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value.trim();
    }

    private static String truncate(String value, int maxLen) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= maxLen ? trimmed : trimmed.substring(0, maxLen);
    }

    public String getAuditId() { return auditId; }
    public String getActorId() { return actorId; }
    public String getActorRole() { return actorRole; }
    public String getActionType() { return actionType; }
    public String getEntityType() { return entityType; }
    public String getEntityId() { return entityId; }
    public BigDecimal getAmount() { return amount; }
    public String getPreviousValue() { return previousValue; }
    public String getNewValue() { return newValue; }
    public String getReason() { return reason; }
    public Instant getOccurredAtUtc() { return occurredAtUtc; }
}
