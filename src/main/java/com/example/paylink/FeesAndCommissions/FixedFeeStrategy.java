package com.example.paylink.FeesAndCommissions;

import java.math.BigDecimal;
import java.math.RoundingMode;

public class FixedFeeStrategy implements FeeStrategy {

    private final BigDecimal fixedAmount;

    public FixedFeeStrategy(BigDecimal fixedAmount) {
        this.fixedAmount = fixedAmount;
    }

    @Override
    public BigDecimal calculate(BigDecimal amount) {
        if (amount == null || amount.signum() < 0) {
            throw new IllegalArgumentException("amount must not be null or negative");
        }
        return fixedAmount.setScale(2, RoundingMode.HALF_UP);
    }
}