package com.example.paylink.FeesAndCommissions;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TieredFeeStrategyTest {

    private FeeStrategy strategy;

    @BeforeEach
    void setUp() {
        // Internet rule, mapped from FeeRule:
        //   tierThreshold = 200.00, fixedAmount = 2.00 (up to and including threshold),
        //   tierAmount = 4.00 (above threshold)
        strategy = new TieredFeeStrategy(
                new BigDecimal("200.00"),   // tierThreshold
                new BigDecimal("2.00"),     // fixedAmount (lower tier)
                new BigDecimal("4.00"));    // tierAmount  (upper tier)
    }

    @ParameterizedTest(name = "amount {0} -> fee {1}")
    @CsvSource({
            "5.00,     2.00",   // smallest payment, lower tier
            "50.00,    2.00",   // boundary value from the task
            "199.99,   2.00",   // just below the threshold
            "200.00,   2.00",   // exactly the threshold: still lower tier ("up to and including")
            "200.01,   4.00",   // one cent above the threshold: upper tier
            "1001.00,  4.00",   // value that forces rounding in the percentage strategy
            "10000.00, 4.00"    // maximum single payment
    })
    void calculate_returnsFeeOfTheMatchingTier(String amount, String expectedFee) {
        BigDecimal fee = strategy.calculate(new BigDecimal(amount));

        assertThat(fee).isEqualByComparingTo(new BigDecimal(expectedFee));
    }

    @Test
    void calculate_200_00_isInLowerTier_notUpperTier() {
        BigDecimal fee = strategy.calculate(new BigDecimal("200.00"));

        assertThat(fee).isEqualByComparingTo(new BigDecimal("2.00"));
        assertThat(fee).isNotEqualByComparingTo(new BigDecimal("4.00"));
    }

    @Test
    void calculate_amountWithExtraDecimals_200_001_isAboveThreshold() {
        // Defensive boundary: any value strictly above 200.00 pays the upper tier
        BigDecimal fee = strategy.calculate(new BigDecimal("200.001"));

        assertThat(fee).isEqualByComparingTo(new BigDecimal("4.00"));
    }

    @ParameterizedTest(name = "threshold 100.00, fees 1.00/3.00, amount {0} -> fee {1}")
    @CsvSource({
            "50.00,  1.00",
            "100.00, 1.00",
            "100.01, 3.00"
    })
    void calculate_usesConfiguredThresholdAndFees(String amount, String expectedFee) {
        FeeStrategy other = new TieredFeeStrategy(
                new BigDecimal("100.00"),
                new BigDecimal("1.00"),
                new BigDecimal("3.00"));

        BigDecimal fee = other.calculate(new BigDecimal(amount));

        assertThat(fee).isEqualByComparingTo(new BigDecimal(expectedFee));
    }

    @Test
    void calculate_returnsScaleOfTwoDecimals() {
        BigDecimal fee = strategy.calculate(new BigDecimal("200.01"));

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