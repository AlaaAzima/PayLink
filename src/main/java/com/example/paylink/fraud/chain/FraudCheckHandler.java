package com.example.paylink.fraud.chain;

import com.example.paylink.fraud.dto.FraudCheckRequest;
import com.example.paylink.fraud.dto.FraudCheckResult;

public interface FraudCheckHandler {

    void setNext(FraudCheckHandler next);

    FraudCheckResult check(FraudCheckRequest request);
}
