package com.example.paylink.payment.enums;

public enum PaymentStatus {
    INITIATED,
    FUNDS_HELD,
    SENT_TO_BILLER,
    COMPLETED,
    REJECTED,
    FAILED,
    UNKNOWN,
    REFUNDED
}