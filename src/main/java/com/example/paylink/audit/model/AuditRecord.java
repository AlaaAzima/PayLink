package com.example.paylink.audit.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PreRemove;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** Append-only audit record for financial and administrative state changes. */
@Entity
@Immutable
@Table(name = "audit_records")
public class AuditRecord {

    @Id
    @Column(name = "audit_id", nullable = false, updatable = false, length = 36)
    private String auditId;

    @Column(name = "actor_id", nullable = false, updatable = false, length = 100)
    private String actorId;

    @Column(name = "actor_role", nullable = false, updatable = false, length = 50)
    private String actorRole;

    @Column(name = "action_type", nullable = false, updatable = false, length = 100)
    private String actionType;

    @Column(name = "target_entity_id", nullable = false, updatable = false, length = 100)
    private String targetEntityId;

    @Column(name = "occurred_at", nullable = false, updatable = false,
            columnDefinition = "datetime2")
    private Instant occurredAt;

    @Column(name = "reason", nullable = false, updatable = false, length = 1000)
    private String reason;

    protected AuditRecord() {
        // JPA
    }

    private AuditRecord(String actorId, String actorRole, String actionType,
                        String targetEntityId, Instant occurredAt, String reason) {
        this.auditId = UUID.randomUUID().toString();
        this.actorId = required(actorId, "actorId");
        this.actorRole = required(actorRole, "actorRole");
        this.actionType = required(actionType, "actionType");
        this.targetEntityId = required(targetEntityId, "targetEntityId");
        this.occurredAt = occurredAt == null ? Instant.now() : occurredAt;
        this.reason = required(reason, "reason");
    }

    public static AuditRecord create(String actorId, String actorRole, String actionType,
                                     String targetEntityId, Instant occurredAt, String reason) {
        return new AuditRecord(actorId, actorRole, actionType, targetEntityId, occurredAt, reason);
    }

    @PreUpdate
    void preventUpdate() {
        throw new IllegalStateException("Audit records are immutable");
    }

    @PreRemove
    void preventDelete() {
        throw new IllegalStateException("Audit records are immutable");
    }

    private static String required(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(name + " is required");
        }
        return value.trim();
    }

    public String getAuditId() { return auditId; }
    public String getActorId() { return actorId; }
    public String getActorRole() { return actorRole; }
    public String getActionType() { return actionType; }
    public String getTargetEntityId() { return targetEntityId; }
    public Instant getOccurredAt() { return occurredAt; }
    public String getReason() { return reason; }
}
