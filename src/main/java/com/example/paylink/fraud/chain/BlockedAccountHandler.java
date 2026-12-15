package com.example.paylink.fraud.chain;

import com.example.paylink.fraud.dto.FraudCheckRequest;
import com.example.paylink.fraud.dto.FraudCheckResult;
import com.example.paylink.fraud.provider.AccountStatusProvider;
import org.springframework.stereotype.Component;

@Component
public class BlockedAccountHandler implements FraudCheckHandler {

    private final AccountStatusProvider accountStatusProvider;
    private FraudCheckHandler next;

    public BlockedAccountHandler(AccountStatusProvider accountStatusProvider) {
        this.accountStatusProvider = accountStatusProvider;
    }

    @Override
    public void setNext(FraudCheckHandler next) {
        this.next = next;
    }

    @Override
    public FraudCheckResult check(FraudCheckRequest request) {

        if (accountStatusProvider.isBlocked(request.accountId())) {
            return new FraudCheckResult(false, "Account is blocked");
        }

        if (next != null) {
            return next.check(request);
        }

        return new FraudCheckResult(true, "Account is not blocked");
    }
}
