package com.example.paylink.fraud.chain;

import com.example.paylink.fraud.config.FraudProperties;
import com.example.paylink.fraud.dto.FraudCheckRequest;
import com.example.paylink.fraud.dto.FraudCheckResult;
import com.example.paylink.fraud.validation.FraudValidation;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * Fraud handler enforcing configurable single-transaction minimum and maximum EGP payment limits.
 */
public class AmountLimitHandler implements FraudCheckHandler {

    private final FraudProperties fraudProperties;
    private FraudCheckHandler next;

    public AmountLimitHandler(FraudProperties fraudProperties) {
        this.fraudProperties = Objects.requireNonNull(fraudProperties, "FraudProperties must not be null");
        FraudProperties.SingleLimit singleLimit = Objects.requireNonNull(
                fraudProperties.getSingleLimit(), "SingleLimit configuration must not be null");
        BigDecimal minAmount = singleLimit.getMinAmount();
        BigDecimal maxAmount = singleLimit.getMaxAmount();
        FraudValidation.validatePositiveRequestAmount(minAmount, "Minimum single limit");
        FraudValidation.validatePositiveRequestAmount(maxAmount, "Maximum single limit");
        if (maxAmount.compareTo(minAmount) < 0) {
            throw new IllegalArgumentException(
                    "Maximum single limit must not be less than minimum single limit");
        }
    }

    @Override
    public void setNext(FraudCheckHandler next) {
        this.next = next;
    }

    @Override
    public FraudCheckResult check(FraudCheckRequest request) {
        FraudValidation.validateRequest(request);
        BigDecimal amount = request.amount();
        FraudProperties.SingleLimit singleLimit = fraudProperties.getSingleLimit();
        BigDecimal minAmount = singleLimit.getMinAmount();
        BigDecimal maxAmount = singleLimit.getMaxAmount();

        if (amount.compareTo(minAmount) < 0) {
            return new FraudCheckResult(false, "Payment amount is below the minimum limit");
        }

        if (amount.compareTo(maxAmount) > 0) {
            return new FraudCheckResult(false, "Payment amount exceeds the maximum limit");
        }

        if (next != null) {
            return next.check(request);
        }

        return new FraudCheckResult(true, "Amount is within the allowed limits");
    }
}
