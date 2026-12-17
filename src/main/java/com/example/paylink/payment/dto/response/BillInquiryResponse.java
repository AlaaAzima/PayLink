package com.example.paylink.payment.dto.response;

import java.math.BigDecimal;

/** Quoted bill amount with the server-calculated service fee and total (FR-8). */
public record BillInquiryResponse(
        String billerId,
        String billerServiceId,
        BigDecimal principalAmount,
        BigDecimal serviceFee,
        BigDecimal totalAmount,
        String currency,
        String billerReference,
        String message
) {
}
