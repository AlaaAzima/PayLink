package com.example.paylink.FeesAndCommissions;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CommissionCalculatorTest {

    private CommissionCalculator calculator;

    @BeforeEach
    void setUp() {
        // Agent commission rule: 40% of the stored service fee (rate comes from configuration later)
        calculator = new CommissionCalculator(new BigDecimal("0.40"));
    }

    // ---- business-rule fees with a 0.40 rate ----

    @ParameterizedTest(name = "fee {0} -> commission {1}")
    @CsvSource({
            "2.50, 1.00",   // electricity and water fixed fee
            "1.00, 0.40",   // mobile top-up minimum fee
            "4.00, 1.60",   // internet upper tier
            "2.00, 0.80",   // internet lower tier
            "1.50, 0.60",
            "1.01, 0.40",   // raw 0.404 -> rounds down to 0.40
            "1.03, 0.41"    // raw 0.412 -> rounds up to 0.41
    })
    void calculate_returnsFortyPercentOfStoredFee(String storedFee, String expectedCommission) {
        Optional<BigDecimal> commission = calculator.calculate(new BigDecimal(storedFee));

        assertThat(commission).isPresent();
        assertThat(commission.get()).isEqualByComparingTo(new BigDecimal(expectedCommission));
    }

    // ---- no commission ----

    @Test
    void calculate_zeroFee_returnsEmpty() {
        // Promotion period: fee is 0.00 EGP, so no commission and no commission entry
        Optional<BigDecimal> commission = calculator.calculate(new BigDecimal("0.00"));

        assertThat(commission).isEmpty();
    }

    @Test
    void calculate_feeSoSmallThatCommissionRoundsToZero_returnsEmpty() {
        // 0.01 * 0.40 = 0.004 -> HALF_UP 0.00 -> treated as "no commission" (see assumption 2)
        Optional<BigDecimal> commission = calculator.calculate(new BigDecimal("0.01"));

        assertThat(commission).isEmpty();
    }

    // ---- rounding mode ----

    @Test
    void calculate_exactHalf_roundsHalfUp_notHalfEven() {
        // A 0.40 rate cannot prove HALF_UP. A 2-decimal fee is n/100, so 40% of it is
        // 40n/10000 = 4n/1000. The third decimal is the last digit of 4n, which is always
        // even, so the third decimal is never exactly 5 and no tie ever occurs.
        // A tie therefore needs another configured rate: 0.50 * 0.05 = 0.025.
        // HALF_UP   -> 0.03 (expected)
        // HALF_EVEN -> 0.02 (would fail this test)
        CommissionCalculator halfRate = new CommissionCalculator(new BigDecimal("0.50"));

        Optional<BigDecimal> commission = halfRate.calculate(new BigDecimal("0.05"));

        assertThat(commission).isPresent();
        assertThat(commission.get()).isEqualByComparingTo(new BigDecimal("0.03"));
    }

    // ---- the rate comes from the constructor ----

    @Test
    void calculate_usesConfiguredRate_notAHardCodedOne() {
        CommissionCalculator halfRate = new CommissionCalculator(new BigDecimal("0.50"));

        Optional<BigDecimal> commission = halfRate.calculate(new BigDecimal("2.00"));

        assertThat(commission).isPresent();
        assertThat(commission.get()).isEqualByComparingTo(new BigDecimal("1.00"));
    }

    // ---- scale ----

    @Test
    void calculate_returnsScaleOfTwoDecimals() {
        // 2.50 * 0.40 = 1.0000 (scale 4) before rounding, so scale 2 must be enforced
        Optional<BigDecimal> commission = calculator.calculate(new BigDecimal("2.50"));

        assertThat(commission).isPresent();
        assertThat(commission.get().scale()).isEqualTo(2);
    }

    // ---- invalid input (same behavior as the fee strategies) ----

    @Test
    void calculate_nullFee_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> calculator.calculate(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void calculate_negativeFee_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> calculator.calculate(new BigDecimal("-0.01")))
                .isInstanceOf(IllegalArgumentException.class);
    }
}