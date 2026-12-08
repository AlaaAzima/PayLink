package com.example.paylink.fraud.dto;
import java.math.BigDecimal;

public record FraudCheckRequest(
        String accountId,
        BigDecimal amount
) {
}

