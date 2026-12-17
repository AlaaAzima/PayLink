package com.example.paylink.FeesAndCommissions;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

public class CommissionCalculator {

    private final BigDecimal rate;

    public CommissionCalculator(BigDecimal rate) {
        this.rate = rate;
    }

    public Optional<BigDecimal> calculate(BigDecimal storedFee) {
        if (storedFee == null || storedFee.signum() < 0) {
            throw new IllegalArgumentException("fee must not be null or negative");
        }
        BigDecimal commission = storedFee.multiply(rate).setScale(2, RoundingMode.HALF_UP);
        if (commission.signum() == 0) {
            return Optional.empty();
        }
        return Optional.of(commission);
    }
}