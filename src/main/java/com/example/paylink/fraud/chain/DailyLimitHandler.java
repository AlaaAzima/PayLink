package com.example.paylink.fraud.chain;

import java.math.BigDecimal;
import com.example.paylink.fraud.dto.FraudCheckRequest;
import com.example.paylink.fraud.dto.FraudCheckResult;
import com.example.paylink.fraud.provider.DailyPaymentProvider;
import com.example.paylink.fraud.provider.AccountLimitProvider;
import org.springframework.stereotype.Component;

@Component
public class DailyLimitHandler implements FraudCheckHandler {

    private final DailyPaymentProvider dailyPaymentProvider;
    private final AccountLimitProvider accountLimitProvider;

    private FraudCheckHandler next;

    public DailyLimitHandler(
            DailyPaymentProvider dailyPaymentProvider,
            AccountLimitProvider accountLimitProvider) {

        this.dailyPaymentProvider = dailyPaymentProvider;
        this.accountLimitProvider = accountLimitProvider;
    }

    @Override
    public void setNext(FraudCheckHandler next) {
        this.next = next;
    }

    @Override
    public FraudCheckResult check(FraudCheckRequest request) {

        String accountId = request.accountId();

        BigDecimal todayTotal =
                dailyPaymentProvider.getTodayPaymentsTotal(accountId);

        BigDecimal dailyLimit =
                accountLimitProvider.getDailyLimit(accountId);

        BigDecimal newTotal =
                todayTotal.add(request.amount());

        if (newTotal.compareTo(dailyLimit) > 0) {
            return new FraudCheckResult(
                    false,
                    "Daily payment limit exceeded"
            );
        }

        if (next != null) {
            return next.check(request);
        }

        return new FraudCheckResult(
                true,
                "Daily payment limit is not exceeded"
        );
    }
}
