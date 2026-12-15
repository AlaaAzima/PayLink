package com.example.paylink.fraud.chain;

import com.example.paylink.fraud.dto.FraudCheckRequest;
import com.example.paylink.fraud.dto.FraudCheckResult;
import com.example.paylink.fraud.provider.AccountLimitProvider;
import com.example.paylink.fraud.provider.DailyPaymentProvider;
import com.example.paylink.fraud.validation.FraudValidation;
import java.math.BigDecimal;
import java.util.Objects;

/**
 * Fraud handler verifying that cumulative daily payments remain within the account's tier limit.
 */
public class DailyLimitHandler implements FraudCheckHandler {

    private final DailyPaymentProvider dailyPaymentProvider;
    private final AccountLimitProvider accountLimitProvider;
    private FraudCheckHandler next;

    public DailyLimitHandler(
            DailyPaymentProvider dailyPaymentProvider,
            AccountLimitProvider accountLimitProvider) {
        this.dailyPaymentProvider = Objects.requireNonNull(
                dailyPaymentProvider, "DailyPaymentProvider must not be null");
        this.accountLimitProvider = Objects.requireNonNull(
                accountLimitProvider, "AccountLimitProvider must not be null");
    }

    @Override
    public void setNext(FraudCheckHandler next) {
        this.next = next;
    }

    @Override
    public FraudCheckResult check(FraudCheckRequest request) {
        FraudValidation.validateRequest(request);
        String accountId = request.accountId().trim();

        BigDecimal rawTodayTotal = FraudValidation.callProvider(
                () -> dailyPaymentProvider.getTodayPaymentsTotal(accountId),
                "today payments total lookup");
        BigDecimal todayTotal = FraudValidation.requireNonNegativeProviderAmount(
                rawTodayTotal, "todayPaymentsTotal");

        BigDecimal rawDailyLimit = FraudValidation.callProvider(
                () -> accountLimitProvider.getDailyLimit(accountId),
                "account daily limit lookup");
        BigDecimal dailyLimit = FraudValidation.requirePositiveProviderAmount(
                rawDailyLimit, "dailyLimit");

        BigDecimal newTotal = todayTotal.add(request.amount());

        if (newTotal.compareTo(dailyLimit) > 0) {
            return new FraudCheckResult(false, "Daily payment limit exceeded");
        }

        if (next != null) {
            return next.check(request);
        }

        return new FraudCheckResult(true, "Daily payment limit is not exceeded");
    }
}
