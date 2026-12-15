package com.example.paylink.fraud.validation;

import com.example.paylink.fraud.dto.FraudCheckRequest;
import com.example.paylink.fraud.exception.InvalidFraudCheckRequestException;
import com.example.paylink.fraud.exception.InvalidFraudProviderDataException;
import java.math.BigDecimal;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Shared validation utilities for Fraud Checks requests, monetary EGP precision, and provider
 * responses.
 */
public final class FraudValidation {

    private static final Logger log = LoggerFactory.getLogger(FraudValidation.class);
    private static final int MAX_EGP_SCALE = 2;

    private FraudValidation() {
    }

    /**
     * Validates that a {@link FraudCheckRequest} and its {@code accountId} and {@code amount} are
     * present, positive, and conform to two-decimal EGP precision.
     */
    public static void validateRequest(FraudCheckRequest request) {
        if (request == null) {
            throw new InvalidFraudCheckRequestException("Fraud check request must not be null");
        }
        if (request.accountId() == null || request.accountId().isBlank()) {
            throw new InvalidFraudCheckRequestException("Account ID must not be null or blank");
        }
        validatePositiveRequestAmount(request.amount(), "Payment amount");
    }

    /**
     * Validates a positive configuration or request monetary amount with at most two decimal
     * places.
     */
    public static void validatePositiveRequestAmount(BigDecimal amount, String fieldName) {
        if (amount == null) {
            throw new InvalidFraudCheckRequestException(fieldName + " must not be null");
        }
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new InvalidFraudCheckRequestException(
                    fieldName + " must be greater than zero");
        }
        if (hasInvalidMonetaryScale(amount)) {
            throw new InvalidFraudCheckRequestException(
                    fieldName + " must have at most 2 decimal places");
        }
    }

    /**
     * Validates that a provider-supplied monetary total is non-null, non-negative, and respects
     * two-decimal EGP precision.
     */
    public static BigDecimal requireNonNegativeProviderAmount(
            BigDecimal amount, String metricName) {
        if (amount == null) {
            log.error("Fraud provider returned null for {}", metricName);
            throw new InvalidFraudProviderDataException(
                    "Unable to evaluate fraud checks due to missing provider data");
        }
        if (amount.compareTo(BigDecimal.ZERO) < 0) {
            log.error("Fraud provider returned negative value for {}", metricName);
            throw new InvalidFraudProviderDataException(
                    "Unable to evaluate fraud checks due to invalid provider data");
        }
        if (hasInvalidMonetaryScale(amount)) {
            log.error("Fraud provider returned invalid monetary precision for {}", metricName);
            throw new InvalidFraudProviderDataException(
                    "Unable to evaluate fraud checks due to invalid provider data");
        }
        return amount;
    }

    /**
     * Validates that a provider-supplied daily limit is non-null, strictly positive, and respects
     * two-decimal EGP precision.
     */
    public static BigDecimal requirePositiveProviderAmount(
            BigDecimal amount, String metricName) {
        if (amount == null) {
            log.error("Fraud provider returned null for {}", metricName);
            throw new InvalidFraudProviderDataException(
                    "Unable to evaluate fraud checks due to missing provider data");
        }
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            log.error("Fraud provider returned non-positive value for {}", metricName);
            throw new InvalidFraudProviderDataException(
                    "Unable to evaluate fraud checks due to invalid provider data");
        }
        if (hasInvalidMonetaryScale(amount)) {
            log.error("Fraud provider returned invalid monetary precision for {}", metricName);
            throw new InvalidFraudProviderDataException(
                    "Unable to evaluate fraud checks due to invalid provider data");
        }
        return amount;
    }

    /**
     * Validates that a provider-supplied payment count is not negative.
     */
    public static int requireNonNegativeCount(int count, String metricName) {
        if (count < 0) {
            log.error("Fraud provider returned negative count for {}", metricName);
            throw new InvalidFraudProviderDataException(
                    "Unable to evaluate fraud checks due to invalid provider data");
        }
        return count;
    }

    /**
     * Executes a provider lookup safely, wrapping unexpected runtime failures without exposing raw
     * internal details.
     */
    public static <T> T callProvider(Supplier<T> supplier, String operationDescription) {
        try {
            return supplier.get();
        } catch (InvalidFraudProviderDataException | InvalidFraudCheckRequestException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.error("Fraud provider failure during {}", operationDescription, ex);
            throw new InvalidFraudProviderDataException(
                    "Unable to evaluate fraud checks due to a provider error", ex);
        }
    }

    /**
     * Executes a void provider mutation safely, wrapping unexpected runtime failures without
     * exposing raw internal details.
     */
    public static void runProvider(Runnable action, String operationDescription) {
        try {
            action.run();
        } catch (InvalidFraudProviderDataException | InvalidFraudCheckRequestException ex) {
            throw ex;
        } catch (RuntimeException ex) {
            log.error("Fraud provider failure during {}", operationDescription, ex);
            throw new InvalidFraudProviderDataException(
                    "Unable to evaluate fraud checks due to a provider error", ex);
        }
    }

    /**
     * Checks whether a {@link BigDecimal} carries fractional precision beyond two decimal places.
     */
    public static boolean hasInvalidMonetaryScale(BigDecimal amount) {
        return amount.stripTrailingZeros().scale() > MAX_EGP_SCALE;
    }
}
