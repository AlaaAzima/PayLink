package com.example.paylink.admin.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record FeeRuleResponse(
        String feeRuleId,
        String serviceCategory,
        String calculationType,
        BigDecimal fixedAmount,
        BigDecimal percentageRate,
        BigDecimal minimumFee,
        BigDecimal tierThreshold,
        BigDecimal tierAmount,
        String updatedByAdminId,
        Instant updatedAt
) {
}
