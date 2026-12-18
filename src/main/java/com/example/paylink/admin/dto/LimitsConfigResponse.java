package com.example.paylink.admin.dto;

import java.math.BigDecimal;

public record LimitsConfigResponse(
        BigDecimal minSingleAmount,
        BigDecimal maxSingleAmount,
        BigDecimal basicDailyLimit,
        BigDecimal verifiedDailyLimit,
        int velocityMaxAttempts,
        long velocityWindowSeconds,
        long velocityBlockMinutes,
        BigDecimal agentCommissionRate
) {
}
