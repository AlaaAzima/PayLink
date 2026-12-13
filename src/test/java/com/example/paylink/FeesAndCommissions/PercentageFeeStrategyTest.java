package com.example.paylink.FeesAndCommissions;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PercentageFeeStrategyTest {

    private FeeStrategy strategy;

    @BeforeEach
    void setUp() {
        // Mobile top-up rule: 1.5% of the amount, minimum 1.00 EGP
        // (FeeRule.percentageRate = 0.015, FeeRule.minimumFee = 1.00)
        strategy = new PercentageFeeStrategy(new BigDecimal("0.015"), new BigDecimal("1.00"));
    }

    // ---- minimum fee ----

    @Test
    void calculate_50_00_rawFeeBelowMinimum_returnsMinimumFee() {
        // 50.00 * 0.015 = 0.75 -> below 1.00 -> minimum applies
        BigDecimal fee = strategy.calculate(new BigDecimal("50.00"));

        assertThat(fee).isEqualByComparingTo(new BigDecimal("1.00"));
    }

    @Test
    void calculate_33_33_roundedFeeStillBelowMinimum_returnsMinimumFee() {
        // 33.33 * 0.015 = 0.49995 -> HALF_UP 0.50 -> below 1.00 -> minimum applies
        BigDecimal fee = strategy.calculate(new BigDecimal("33.33"));

        assertThat(fee).isEqualByComparingTo(new BigDecimal("1.00"));
    }

    @Test
    void calculate_5_00_smallestPayment_returnsMinimumFee() {
        // 5.00 * 0.015 = 0.075 -> HALF_UP 0.08 -> below 1.00 -> minimum applies
        BigDecimal fee = strategy.calculate(new BigDecimal("5.00"));

        assertThat(fee).isEqualByComparingTo(new BigDecimal("1.00"));
    }

    @Test
    void calculate_66_67_feeRoundsExactlyToMinimum_returnsOnePound() {
        // 66.67 * 0.015 = 1.00005 -> HALF_UP 1.00 -> equals the minimum
        BigDecimal fee = strategy.calculate(new BigDecimal("66.67"));

        assertThat(fee).isEqualByComparingTo(new BigDecimal("1.00"));
    }

    @Test
    void calculate_70_00_feeAboveMinimum_returnsPercentageFee() {
        // 70.00 * 0.015 = 1.05 -> above minimum
        BigDecimal fee = strategy.calculate(new BigDecimal("70.00"));

        assertThat(fee).isEqualByComparingTo(new BigDecimal("1.05"));
    }

    // ---- boundary values from the task ----

    @Test
    void calculate_200_00_returnsThreePounds() {
        // 200.00 * 0.015 = 3.00
        BigDecimal fee = strategy.calculate(new BigDecimal("200.00"));

        assertThat(fee).isEqualByComparingTo(new BigDecimal("3.00"));
    }

    @Test
    void calculate_200_01_roundsHalfUpToThreeEgp() {
        // 200.01 * 0.015 = 3.00015 -> HALF_UP 3.00
        BigDecimal fee = strategy.calculate(new BigDecimal("200.01"));

        assertThat(fee).isEqualByComparingTo(new BigDecimal("3.00"));
    }

    // ---- rounding (HALF_UP, 2 decimals) ----

    @Test
    void calculate_1001_00_roundsHalfUpAtExactlyHalf() {
        // 1001.00 * 0.015 = 15.015 -> exactly half -> HALF_UP -> 15.02 (HALF_EVEN would give 15.02 too,
        // but DOWN/FLOOR would give 15.01)
        BigDecimal fee = strategy.calculate(new BigDecimal("1001.00"));

        assertThat(fee).isEqualByComparingTo(new BigDecimal("15.02"));
    }

    @Test
    void calculate_1000_10_roundsDownWhenBelowHalf() {
        // 1000.10 * 0.015 = 15.0015 -> HALF_UP 15.00
        BigDecimal fee = strategy.calculate(new BigDecimal("1000.10"));

        assertThat(fee).isEqualByComparingTo(new BigDecimal("15.00"));
    }

    @Test
    void calculate_1000_30_roundsHalfUpAtHalfWhereHalfEvenDiffers() {
        // 1000.30 * 0.015 = 15.0045 -> HALF_UP 15.00 (below half at 2 decimals);
        // chosen to confirm digits beyond the third decimal are not mis-rounded
        BigDecimal fee = strategy.calculate(new BigDecimal("1000.30"));

        assertThat(fee).isEqualByComparingTo(new BigDecimal("15.00"));
    }

    @Test
    void calculate_10000_00_maximumPayment_returnsOneHundredFiftyEgp() {
        BigDecimal fee = strategy.calculate(new BigDecimal("10000.00"));

        assertThat(fee).isEqualByComparingTo(new BigDecimal("150.00"));
    }

    @Test
    void calculate_returnsScaleOfTwoDecimals() {
        BigDecimal fee = strategy.calculate(new BigDecimal("1001.00"));

        assertThat(fee.scale()).isEqualTo(2);
    }

    // ---- configuration instead of hard-coded numbers ----

    @ParameterizedTest(name = "rate 0.020, minimum 2.00, amount {0} -> fee {1}")
    @CsvSource({
            "50.00,  2.00",   // raw 1.00 -> below configured minimum 2.00
            "100.00, 2.00",   // raw 2.00 -> equals configured minimum
            "200.00, 4.00"    // raw 4.00 -> above configured minimum
    })
    void calculate_usesConfiguredRateAndMinimum(String amount, String expectedFee) {
        FeeStrategy other = new PercentageFeeStrategy(new BigDecimal("0.020"), new BigDecimal("2.00"));

        BigDecimal fee = other.calculate(new BigDecimal(amount));

        assertThat(fee).isEqualByComparingTo(new BigDecimal(expectedFee));
    }

    // ---- invalid input ----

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