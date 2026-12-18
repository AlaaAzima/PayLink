package com.example.paylink.payment.dto.response;

import com.example.paylink.payment.enums.PaymentStatus;
import com.example.paylink.payment.model.Payment;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PaymentResponse(
    String paymentId,
    String reference,
    String customerId,
    String billerId,
    String billerServiceId,
    PaymentStatus status,
    BigDecimal principalAmount,
    BigDecimal serviceFee,
    BigDecimal totalAmount,
    String currency,
    String failureReason,
    LocalDateTime createdAt,
    LocalDateTime updatedAt
) {
    public static PaymentResponse from(Payment p) {
        return new PaymentResponse(p.getPaymentId(), p.getReference(), p.getCustomerId(),
            p.getBillerId(), p.getBillerServiceId(), p.getState(), p.getPrincipalAmount(),
            p.getServiceFee(), p.getTotalAmount(), p.getCurrency(), p.getFailureReason(),
            p.getCreatedAt(), p.getUpdatedAt());
    }
}
