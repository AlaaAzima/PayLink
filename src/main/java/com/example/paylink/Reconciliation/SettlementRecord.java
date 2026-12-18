package com.example.paylink.Reconciliation;

import java.math.BigDecimal;
import java.time.LocalDate;

public record SettlementRecord(String billerReference, BigDecimal amount,
                               SettlementStatus status, LocalDate settlementDate) {
}