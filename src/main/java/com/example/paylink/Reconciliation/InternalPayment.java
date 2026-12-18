package com.example.paylink.Reconciliation;

import java.math.BigDecimal;

public record InternalPayment(String paymentReference, String billerReference,
                              BigDecimal amount, String state) {
}
