package com.example.paylink.fraud.service;

import com.example.paylink.fraud.chain.AmountLimitHandler;
import com.example.paylink.fraud.chain.BlockedAccountHandler;
import com.example.paylink.fraud.chain.DailyLimitHandler;
import com.example.paylink.fraud.chain.FraudCheckHandler;
import com.example.paylink.fraud.chain.VelocityLimitHandler;
import com.example.paylink.fraud.dto.FraudCheckRequest;
import com.example.paylink.fraud.dto.FraudCheckResult;
import com.example.paylink.fraud.validation.FraudValidation;
import java.util.Objects;

/**
 * Orchestrates Fraud Checks evaluation using the configured Chain of Responsibility handlers.
 *
 * <p>Execution order:
 * <ol>
 *   <li>{@link BlockedAccountHandler}: fail-fast on permanent or manual account blocks.</li>
 *   <li>{@link VelocityLimitHandler}: fail-fast on active temporary blocks and enforce velocity
 *       thresholds before amount/daily rejections can bypass Q9 attempt tracking.</li>
 *   <li>{@link AmountLimitHandler}: validate single-payment EGP bounds without provider I/O.</li>
 *   <li>{@link DailyLimitHandler}: validate cumulative daily limits via external providers.</li>
 * </ol>
 */
public class FraudCheckService {

    private final FraudCheckHandler firstHandler;

    public FraudCheckService(
            BlockedAccountHandler blockedAccountHandler,
            AmountLimitHandler amountLimitHandler,
            DailyLimitHandler dailyLimitHandler,
            VelocityLimitHandler velocityLimitHandler) {
        Objects.requireNonNull(
                blockedAccountHandler, "BlockedAccountHandler must not be null");
        Objects.requireNonNull(
                amountLimitHandler, "AmountLimitHandler must not be null");
        Objects.requireNonNull(
                dailyLimitHandler, "DailyLimitHandler must not be null");
        Objects.requireNonNull(
                velocityLimitHandler, "VelocityLimitHandler must not be null");

        blockedAccountHandler.setNext(velocityLimitHandler);
        velocityLimitHandler.setNext(amountLimitHandler);
        amountLimitHandler.setNext(dailyLimitHandler);
        dailyLimitHandler.setNext(null);

        this.firstHandler = blockedAccountHandler;
    }

    /**
     * Validates the fraud check request and evaluates all rules in the configured chain.
     */
    public FraudCheckResult checkFraud(FraudCheckRequest request) {
        FraudValidation.validateRequest(request);
        return firstHandler.check(request);
    }
}
