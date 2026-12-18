package com.example.paylink.fraud.chain;

import com.example.paylink.fraud.dto.FraudCheckRequest;
import com.example.paylink.fraud.dto.FraudCheckResult;
import com.example.paylink.fraud.provider.AccountStatusProvider;
import com.example.paylink.fraud.validation.FraudValidation;
import java.util.Objects;

/**
 * Fraud handler verifying that the requesting account is not blocked.
 */
public class BlockedAccountHandler implements FraudCheckHandler {

    private final AccountStatusProvider accountStatusProvider;
    private FraudCheckHandler next;

    public BlockedAccountHandler(AccountStatusProvider accountStatusProvider) {
        this.accountStatusProvider = Objects.requireNonNull(
                accountStatusProvider, "AccountStatusProvider must not be null");
    }

    @Override
    public void setNext(FraudCheckHandler next) {
        this.next = next;
    }

    @Override
    public FraudCheckResult check(FraudCheckRequest request) {
        FraudValidation.validateRequest(request);
        String accountId = request.accountId().trim();

        boolean blocked = FraudValidation.callProvider(
                () -> accountStatusProvider.isBlocked(accountId),
                "account block status lookup");

        if (blocked) {
            return new FraudCheckResult(false, "Account is blocked");
        }

        if (next != null) {
            return next.check(request);
        }

        return new FraudCheckResult(true, "Account is not blocked");
    }
}
