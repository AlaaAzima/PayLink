package com.example.paylink.audit.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record AuditRecordResponse(
        String auditId,
        String actorId,
        String actorRole,
        String actionType,
        String entityType,
        String entityId,
        BigDecimal amount,
        String previousValue,
        String newValue,
        String reason,
        Instant occurredAtUtc
) {
}
