package com.example.paylink.FeesAndCommissions;

import java.math.BigDecimal;
import java.time.Instant;

public class FeeCalculator {

    private final PromotionPolicy policy;

    public FeeCalculator(PromotionPolicy policy) {
        this.policy = policy;
    }

    public FeeResult calculate(FeeStrategy strategy, Promotion promotion, String billerId,
                               BigDecimal amount, Instant initiatedAt) {
        if (promotion != null
                && promotion.billerId().equals(billerId)
                && policy.isActive(promotion, initiatedAt)) {
            return new FeeResult(BigDecimal.ZERO.setScale(2), true);
        }
        return new FeeResult(strategy.calculate(amount), false);
    }
}