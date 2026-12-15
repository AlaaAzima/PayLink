package com.example.paylink.fraud.chain;

import com.example.paylink.fraud.dto.FraudCheckRequest;
import com.example.paylink.fraud.dto.FraudCheckResult;
import com.example.paylink.fraud.provider.VelocityPaymentProvider;
import org.springframework.stereotype.Component;

@Component
public class VelocityLimitHandler implements FraudCheckHandler {

    private final VelocityPaymentProvider velocityPaymentProvider;

    private FraudCheckHandler next;

    public VelocityLimitHandler(
            VelocityPaymentProvider velocityPaymentProvider) {
        this.velocityPaymentProvider = velocityPaymentProvider;
    }

    @Override
    public void setNext(FraudCheckHandler next) {
        this.next = next;
    }

    @Override
    public FraudCheckResult check(FraudCheckRequest request) {

        String accountId = request.accountId();

        if (velocityPaymentProvider.isTemporarilyBlocked(accountId)) {
            return new FraudCheckResult(
                    false,
                    "Account is temporarily blocked"
            );
        }

        int paymentCount =
                velocityPaymentProvider.getPaymentCountInLastMinute(accountId);

        int totalPayments = paymentCount + 1;

        if (totalPayments > 5) {
            velocityPaymentProvider.blockAccountForTenMinutes(accountId);

            return new FraudCheckResult(
                    false,
                    "Too many payments in 60 seconds. Account blocked for 10 minutes"
            );
        }

        if (next != null) {
            return next.check(request);
        }

        return new FraudCheckResult(
                true,
                "Velocity check passed"
        );
    }
}
