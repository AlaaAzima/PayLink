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

    private final BigDecimal minAmount;
    private final BigDecimal maxAmount;
    private FraudCheckHandler next;

    public AmountLimitHandler(FraudProperties fraudProperties) {
        Objects.requireNonNull(fraudProperties, "FraudProperties must not be null");
        FraudProperties.SingleLimit singleLimit = Objects.requireNonNull(
                fraudProperties.getSingleLimit(), "SingleLimit configuration must not be null");
        this.minAmount = singleLimit.getMinAmount();
        this.maxAmount = singleLimit.getMaxAmount();
        FraudValidation.validatePositiveRequestAmount(this.minAmount, "Minimum single limit");
        FraudValidation.validatePositiveRequestAmount(this.maxAmount, "Maximum single limit");
        if (this.maxAmount.compareTo(this.minAmount) < 0) {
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
