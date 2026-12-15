package com.example.paylink.FeesAndCommissions;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FixedFeeStrategyTest {

    private FeeStrategy strategy;

    @BeforeEach
    void setUp() {
        // Electricity / water rule: fixed 2.50 EGP (value comes from FeeRule.fixedAmount)
        strategy = new FixedFeeStrategy(new BigDecimal("2.50"));
    }

    @ParameterizedTest(name = "amount {0} -> fee {1}")
    @CsvSource({
            "5.00,     2.50",   // minimum single payment
            "50.00,    2.50",   // boundary value from the task
            "200.00,   2.50",   // boundary value from the task
            "200.01,   2.50",   // boundary value from the task
            "1001.00,  2.50",   // value that forces rounding in the percentage strategy
            "10000.00, 2.50"    // maximum single payment
    })
    void calculate_returnsFixedFee_regardlessOfAmount(String amount, String expectedFee) {
        BigDecimal fee = strategy.calculate(new BigDecimal(amount));

        assertThat(fee).isEqualByComparingTo(new BigDecimal(expectedFee));
    }

    @Test
    void calculate_usesConfiguredValue_notAHardCodedOne() {
        FeeStrategy otherStrategy = new FixedFeeStrategy(new BigDecimal("3.00"));

        BigDecimal fee = otherStrategy.calculate(new BigDecimal("50.00"));

        assertThat(fee).isEqualByComparingTo(new BigDecimal("3.00"));
    }

    @Test
    void calculate_returnsScaleOfTwoDecimals() {
        BigDecimal fee = strategy.calculate(new BigDecimal("50.00"));

        assertThat(fee.scale()).isEqualTo(2);
    }

    @Test
    void calculate_nullAmount_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> strategy.calculate(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void calculate_negativeAmount_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> strategy.calculate(new BigDecimal("-0.01")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}