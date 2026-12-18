package com.example.paylink.fraud.chain;

import com.example.paylink.fraud.config.FraudProperties;
import com.example.paylink.fraud.dto.FraudCheckRequest;
import com.example.paylink.fraud.dto.FraudCheckResult;
import com.example.paylink.fraud.provider.VelocityPaymentProvider;
import com.example.paylink.fraud.validation.FraudValidation;
import java.time.Duration;
import java.util.Objects;

/**
 * Fraud handler enforcing configurable payment velocity thresholds and temporary account blocks.
 *
 * <p>Expects {@link VelocityPaymentProvider#getPaymentCountInLastMinute(String)} to report only
 * prior initiated attempts (excluding the current request); this handler adds {@code 1} for the
 * current request so attempts up to {@code maxAttempts} pass and the next attempt triggers the
 * configured temporary block without double counting.
 */
public class VelocityLimitHandler implements FraudCheckHandler {

    private final VelocityPaymentProvider velocityPaymentProvider;
    private final FraudProperties fraudProperties;
    private FraudCheckHandler next;

    public VelocityLimitHandler(
            VelocityPaymentProvider velocityPaymentProvider,
            FraudProperties fraudProperties) {
        this.velocityPaymentProvider = Objects.requireNonNull(
                velocityPaymentProvider, "VelocityPaymentProvider must not be null");
        this.fraudProperties = Objects.requireNonNull(fraudProperties, "FraudProperties must not be null");
        FraudProperties.Velocity velocity = Objects.requireNonNull(
                fraudProperties.getVelocity(), "Velocity configuration must not be null");
        if (velocity.getMaxAttempts() < 1) {
            throw new IllegalArgumentException("Velocity maxAttempts must be at least 1");
        }
        Duration timeWindow = Objects.requireNonNull(
                velocity.getTimeWindow(), "Velocity timeWindow must not be null");
        Duration blockDuration = Objects.requireNonNull(
                velocity.getBlockDuration(), "Velocity blockDuration must not be null");
        if (timeWindow.isNegative()
                || timeWindow.isZero()
                || blockDuration.isNegative()
                || blockDuration.isZero()) {
            throw new IllegalArgumentException(
                    "Velocity timeWindow and blockDuration must be positive");
        }
    }

    @Override
    public void setNext(FraudCheckHandler next) {
        this.next = next;
    }

    @Override
    public FraudCheckResult check(FraudCheckRequest request) {
        FraudValidation.validateRequest(request);
        String accountId = request.accountId().trim();
        FraudProperties.Velocity velocity = fraudProperties.getVelocity();
        int maxAttempts = velocity.getMaxAttempts();
        Duration timeWindow = velocity.getTimeWindow();
        Duration blockDuration = velocity.getBlockDuration();

        boolean temporarilyBlocked = FraudValidation.callProvider(
                () -> velocityPaymentProvider.isTemporarilyBlocked(accountId),
                "temporary block check");

        if (temporarilyBlocked) {
            return new FraudCheckResult(false, "Account is temporarily blocked");
        }

        int rawCount = FraudValidation.callProvider(
                () -> velocityPaymentProvider.getPaymentCountInLastMinute(accountId),
                "velocity payment count lookup");
        int paymentCount = FraudValidation.requireNonNegativeCount(rawCount, "velocityCount");

        int totalPayments = paymentCount + 1;

        if (totalPayments > maxAttempts) {
            FraudValidation.runProvider(
                    () -> velocityPaymentProvider.blockAccountForTenMinutes(accountId),
                    "temporary account velocity block");

            String reason = "Too many payments in "
                    + timeWindow.toSeconds()
                    + " seconds. Account blocked for "
                    + blockDuration.toMinutes()
                    + " minutes";
            return new FraudCheckResult(false, reason);
        }

        if (next != null) {
            return next.check(request);
        }

        return new FraudCheckResult(true, "Velocity check passed");
    }
}
