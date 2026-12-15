package com.example.paylink.FeesAndCommissions;

import java.math.BigDecimal;
import java.math.RoundingMode;

public class TieredFeeStrategy implements FeeStrategy {

    private final BigDecimal tierThreshold;
    private final BigDecimal fixedAmount;
    private final BigDecimal tierAmount;

    public TieredFeeStrategy(BigDecimal tierThreshold, BigDecimal fixedAmount, BigDecimal tierAmount) {
        this.tierThreshold = tierThreshold;
        this.fixedAmount = fixedAmount;
        this.tierAmount = tierAmount;
    }

    @Override
    public BigDecimal calculate(BigDecimal amount) {
        if (amount == null || amount.signum() < 0) {
            throw new IllegalArgumentException("amount must not be null or negative");
        }
        BigDecimal fee = amount.compareTo(tierThreshold) <= 0 ? fixedAmount : tierAmount;
        return fee.setScale(2, RoundingMode.HALF_UP);
    }
}