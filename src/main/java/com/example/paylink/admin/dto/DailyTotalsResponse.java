package com.example.paylink.admin.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record DailyTotalsResponse(
        LocalDate date,
        long totalPaymentsCount,
        long completedPaymentsCount,
        long failedPaymentsCount,
        long unknownPaymentsCount,
        long rejectedPaymentsCount,
        long refundedPaymentsCount,
        BigDecimal totalPrincipalVolume,
        BigDecimal totalServiceFeesEarned,
        BigDecimal totalAgentCommissionsPaid,
        List<BillerDailySummary> perBillerBreakdown
) {
    public record BillerDailySummary(
            String billerId,
            String billerName,
            long totalPaymentsCount,
            long completedPaymentsCount,
            long failedPaymentsCount,
            long unknownPaymentsCount,
            long rejectedPaymentsCount,
            long refundedPaymentsCount,
            BigDecimal principalVolume,
            BigDecimal serviceFeesEarned,
            BigDecimal agentCommissionsPaid
    ) {
    }
}
