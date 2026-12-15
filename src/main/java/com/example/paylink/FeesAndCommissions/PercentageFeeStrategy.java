package com.example.paylink.FeesAndCommissions;

import java.math.BigDecimal;
import java.math.RoundingMode;

public class PercentageFeeStrategy implements FeeStrategy {

    private final BigDecimal percentageRate;
    private final BigDecimal minimumFee;

    public PercentageFeeStrategy(BigDecimal percentageRate, BigDecimal minimumFee) {
        this.percentageRate = percentageRate;
        this.minimumFee = minimumFee;
    }

    @Override
    public BigDecimal calculate(BigDecimal amount) {
        if (amount == null || amount.signum() < 0) {
            throw new IllegalArgumentException("amount must not be null or negative");
        }
        BigDecimal rounded = amount.multiply(percentageRate).setScale(2, RoundingMode.HALF_UP);
        if (rounded.compareTo(minimumFee) < 0) {
            return minimumFee.setScale(2, RoundingMode.HALF_UP);
        }
        return rounded;
    }
}