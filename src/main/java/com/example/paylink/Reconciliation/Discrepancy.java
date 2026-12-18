package com.example.paylink.Reconciliation;

public record Discrepancy(DiscrepancyType type, String paymentReference,
                          String billerReference, String detail) {
}