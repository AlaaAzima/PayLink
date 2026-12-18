package com.example.paylink.admin.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.math.BigDecimal;

public record UpdateLimitsConfigRequest(
        @DecimalMin("0.01") BigDecimal minSingleAmount,
        @DecimalMin("0.01") BigDecimal maxSingleAmount,
        @DecimalMin("0.01") BigDecimal basicDailyLimit,
        @DecimalMin("0.01") BigDecimal verifiedDailyLimit,
        @Min(1) Integer velocityMaxAttempts,
        @Min(1) Long velocityWindowSeconds,
        @Min(1) Long velocityBlockMinutes,
        @DecimalMin("0.00") BigDecimal agentCommissionRate,
        String adminId,
        @NotBlank(message = "reason is required for auditability")
        String reason
) {
}
