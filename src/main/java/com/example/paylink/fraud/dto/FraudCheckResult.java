package com.example.paylink.fraud.dto;

public record FraudCheckResult(
        boolean allowed,
        String reason
) {
}
