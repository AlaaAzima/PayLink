package com.example.paylink.FeesAndCommissions;

import java.math.BigDecimal;

public record FeeRule(String feeRuleId, String calculationType, BigDecimal fixedAmount,
                      BigDecimal percentageRate, BigDecimal minimumFee,
                      BigDecimal tierThreshold, BigDecimal tierAmount) {
}