package com.example.paylink.fraud.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Externalized configuration properties for Fraud Checks thresholds and velocity rules.
 */
@Validated
@ConfigurationProperties(prefix = "paylink.fraud")
public class FraudProperties {

    @Valid
    @NotNull
    private SingleLimit singleLimit = new SingleLimit();

    @Valid
    @NotNull
    private Velocity velocity = new Velocity();

    public SingleLimit getSingleLimit() {
        return singleLimit;
    }

    public void setSingleLimit(SingleLimit singleLimit) {
        this.singleLimit = singleLimit;
    }

    public Velocity getVelocity() {
        return velocity;
    }

    public void setVelocity(Velocity velocity) {
        this.velocity = velocity;
    }

    @AssertTrue(message = "Maximum single payment amount must be >= minimum single payment amount")
    public boolean isSingleLimitRangeValid() {
        if (singleLimit == null
                || singleLimit.getMinAmount() == null
                || singleLimit.getMaxAmount() == null) {
            return true;
        }
        return singleLimit.getMaxAmount().compareTo(singleLimit.getMinAmount()) >= 0;
    }

    @AssertTrue(message = "Velocity time window and block duration must be positive")
    public boolean isVelocityDurationsPositive() {
        if (velocity == null
                || velocity.getTimeWindow() == null
                || velocity.getBlockDuration() == null) {
            return true;
        }
        return !velocity.getTimeWindow().isNegative()
                && !velocity.getTimeWindow().isZero()
                && !velocity.getBlockDuration().isNegative()
                && !velocity.getBlockDuration().isZero();
    }

    /**
     * Single-payment amount thresholds in EGP.
     */
    public static class SingleLimit {

        @NotNull
        @DecimalMin(value = "0.01")
        @Digits(integer = 15, fraction = 2)
        private BigDecimal minAmount = new BigDecimal("5.00");

        @NotNull
        @DecimalMin(value = "0.01")
        @Digits(integer = 15, fraction = 2)
        private BigDecimal maxAmount = new BigDecimal("10000.00");

        public BigDecimal getMinAmount() {
            return minAmount;
        }

        public void setMinAmount(BigDecimal minAmount) {
            this.minAmount = minAmount;
        }

        public BigDecimal getMaxAmount() {
            return maxAmount;
        }

        public void setMaxAmount(BigDecimal maxAmount) {
            this.maxAmount = maxAmount;
        }
    }

    /**
     * Velocity limit thresholds and temporary block duration.
     */
    public static class Velocity {

        @Min(1)
        private int maxAttempts = 5;

        @NotNull
        private Duration timeWindow = Duration.ofSeconds(60);

        @NotNull
        private Duration blockDuration = Duration.ofMinutes(10);

        public int getMaxAttempts() {
            return maxAttempts;
        }

        public void setMaxAttempts(int maxAttempts) {
            this.maxAttempts = maxAttempts;
        }

        public Duration getTimeWindow() {
            return timeWindow;
        }

        public void setTimeWindow(Duration timeWindow) {
            this.timeWindow = timeWindow;
        }

        public Duration getBlockDuration() {
            return blockDuration;
        }

        public void setBlockDuration(Duration blockDuration) {
            this.blockDuration = blockDuration;
        }
    }
}
