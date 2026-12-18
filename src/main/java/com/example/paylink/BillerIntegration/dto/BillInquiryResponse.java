package com.example.paylink.BillerIntegration.dto;

import java.math.BigDecimal;

public record BillInquiryResponse(
        String billerId,
        String serviceId,
        String billerReference,
        BigDecimal principalAmount,
        String currency,
        String message) {
}
