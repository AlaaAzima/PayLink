package com.example.paylink.fraud.chain;

import java.math.BigDecimal;
import com.example.paylink.fraud.dto.FraudCheckRequest;
import com.example.paylink.fraud.dto.FraudCheckResult;
import org.springframework.stereotype.Component;

@Component
public class AmountLimitHandler implements FraudCheckHandler {

    private static final BigDecimal MIN_AMOUNT = new BigDecimal("5.00");
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("10000.00");

    private FraudCheckHandler next;

    @Override
    public void setNext(FraudCheckHandler next) {
        this.next = next;
    }

    @Override
    public FraudCheckResult check(FraudCheckRequest request) {

        BigDecimal amount = request.amount();

        if (amount.compareTo(MIN_AMOUNT) < 0) {
            return new FraudCheckResult(false, "Payment amount is below the minimum limit");
        }

        if (amount.compareTo(MAX_AMOUNT) > 0) {
            return new FraudCheckResult(false, "Payment amount exceeds the maximum limit");
        }

        if (next != null) {
            return next.check(request);
        }

        return new FraudCheckResult(true, "Amount is within the allowed limits");
    }
}
