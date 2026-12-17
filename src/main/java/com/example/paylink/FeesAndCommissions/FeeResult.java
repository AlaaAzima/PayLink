package com.example.paylink.FeesAndCommissions;

import java.math.BigDecimal;

public record FeeResult(BigDecimal amount, boolean promotionApplied) {
}