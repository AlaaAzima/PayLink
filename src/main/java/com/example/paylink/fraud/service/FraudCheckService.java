package com.example.paylink.fraud.service;

import com.example.paylink.fraud.chain.FraudCheckHandler;
import com.example.paylink.fraud.chain.BlockedAccountHandler;
import com.example.paylink.fraud.chain.AmountLimitHandler;
import com.example.paylink.fraud.chain.DailyLimitHandler;
import com.example.paylink.fraud.chain.VelocityLimitHandler;
import com.example.paylink.fraud.dto.FraudCheckRequest;
import com.example.paylink.fraud.dto.FraudCheckResult;
import org.springframework.stereotype.Service;

@Service
public class FraudCheckService {

    private final FraudCheckHandler firstHandler;

    public FraudCheckService(
            BlockedAccountHandler blockedAccountHandler,
            AmountLimitHandler amountLimitHandler,
            DailyLimitHandler dailyLimitHandler,
            VelocityLimitHandler velocityLimitHandler) {

        blockedAccountHandler.setNext(amountLimitHandler);
        amountLimitHandler.setNext(dailyLimitHandler);
        dailyLimitHandler.setNext(velocityLimitHandler);

        this.firstHandler = blockedAccountHandler;
    }

    public FraudCheckResult checkFraud(FraudCheckRequest request) {
        return firstHandler.check(request);
    }
}
