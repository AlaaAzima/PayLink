package com.example.paylink.admin.dto;

import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;

public record UpdateFeeRuleRequest(
        @NotBlank(message = "calculationType is required (FIXED, PERCENTAGE, TIERED)")
        String calculationType,
        BigDecimal fixedAmount,
        BigDecimal percentageRate,
        BigDecimal minimumFee,
        BigDecimal tierThreshold,
        BigDecimal tierAmount,
        String adminId,
        @NotBlank(message = "reason is required for auditability")
        String reason
) {
}
