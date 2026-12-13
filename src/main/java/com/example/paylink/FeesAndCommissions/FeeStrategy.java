package com.example.paylink.FeesAndCommissions;

import java.math.BigDecimal;

public interface FeeStrategy {

    BigDecimal calculate(BigDecimal amount);
}