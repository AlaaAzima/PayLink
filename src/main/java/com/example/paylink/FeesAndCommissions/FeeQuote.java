package com.example.paylink.FeesAndCommissions;

import java.math.BigDecimal;
import java.util.Optional;

public record FeeQuote(BigDecimal fee, boolean promotionApplied, BigDecimal totalAmount,
                       Optional<BigDecimal> agentCommission) {
}