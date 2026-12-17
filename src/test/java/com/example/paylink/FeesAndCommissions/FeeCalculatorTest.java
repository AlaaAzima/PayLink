package com.example.paylink.FeesAndCommissions;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class FeeCalculatorTest {

    private static final Instant START_AT = Instant.parse("2026-12-01T08:00:00Z");
    private static final Instant END_AT = Instant.parse("2026-12-31T08:00:00Z");
    private static final Instant INSIDE_PERIOD = Instant.parse("2026-12-15T12:00:00Z");

    private FeeCalculator calculator;
    private Promotion electroPromotion;

    @BeforeEach
    void setUp() {
        calculator = new FeeCalculator(new PromotionPolicy());
        electroPromotion = new Promotion("PROMO-1", "ELECTRO", START_AT, END_AT, true);
    }

    static Stream<Arguments> strategies() {
        return Stream.of(
                Arguments.of("Fixed 2.50",
                        new FixedFeeStrategy(new BigDecimal("2.50"))),
                Arguments.of("Percentage 0.015 / min 1.00",
                        new PercentageFeeStrategy(new BigDecimal("0.015"), new BigDecimal("1.00"))),
                Arguments.of("Tiered 200.00 / 2.00 / 4.00",
                        new TieredFeeStrategy(new BigDecimal("200.00"), new BigDecimal("2.00"), new BigDecimal("4.00"))));
    }

    // ---- promotion applied: 0.00 and flag true, for every strategy ----

    @ParameterizedTest(name = "{0}: promotion applied -> 0.00, flag true")
    @MethodSource("strategies")
    void calculate_promotionApplied_returnsZeroFeeAndFlagTrue(String name, FeeStrategy strategy) {
        FeeResult result = calculator.calculate(
                strategy, electroPromotion, "ELECTRO", new BigDecimal("1001.00"), INSIDE_PERIOD);

        assertThat(result.amount()).isEqualByComparingTo(new BigDecimal("0.00"));
        assertThat(result.amount().scale()).isEqualTo(2);
        assertThat(result.promotionApplied()).isTrue();
    }

    // ---- no promotion: normal fee, flag false ----

    @Test
    void calculate_nullPromotion_fixedStrategy_returnsNormalFeeAndFlagFalse() {
        FeeStrategy fixed = new FixedFeeStrategy(new BigDecimal("2.50"));

        FeeResult result = calculator.calculate(
                fixed, null, "ELECTRO", new BigDecimal("100.00"), INSIDE_PERIOD);

        assertThat(result.amount()).isEqualByComparingTo(new BigDecimal("2.50"));
        assertThat(result.promotionApplied()).isFalse();
    }

    @Test
    void calculate_nullPromotion_percentageStrategy_returnsStrategyResultUnchanged() {
        FeeStrategy percentage = new PercentageFeeStrategy(new BigDecimal("0.015"), new BigDecimal("1.00"));

        FeeResult result = calculator.calculate(
                percentage, null, "TOPUPNET", new BigDecimal("1001.00"), INSIDE_PERIOD);

        assertThat(result.amount()).isEqualByComparingTo(new BigDecimal("15.02"));
        assertThat(result.promotionApplied()).isFalse();
    }

    @Test
    void calculate_nullPromotion_tieredStrategy_returnsStrategyResultUnchanged() {
        FeeStrategy tiered = new TieredFeeStrategy(
                new BigDecimal("200.00"), new BigDecimal("2.00"), new BigDecimal("4.00"));

        FeeResult result = calculator.calculate(
                tiered, null, "NETCO", new BigDecimal("200.01"), INSIDE_PERIOD);

        assertThat(result.amount()).isEqualByComparingTo(new BigDecimal("4.00"));
        assertThat(result.promotionApplied()).isFalse();
    }

    // ---- promotion belongs to another biller ----

    @Test
    void calculate_promotionOfOtherBiller_returnsNormalFeeAndFlagFalse() {
        FeeStrategy fixed = new FixedFeeStrategy(new BigDecimal("2.50"));

        // The promotion belongs to ELECTRO; the payment is for AQUA, inside the date range
        FeeResult result = calculator.calculate(
                fixed, electroPromotion, "AQUA", new BigDecimal("100.00"), INSIDE_PERIOD);

        assertThat(result.amount()).isEqualByComparingTo(new BigDecimal("2.50"));
        assertThat(result.promotionApplied()).isFalse();
    }

    // ---- inactive flag ----

    @Test
    void calculate_inactivePromotion_returnsNormalFeeAndFlagFalse() {
        Promotion disabled = new Promotion("PROMO-1", "ELECTRO", START_AT, END_AT, false);
        FeeStrategy fixed = new FixedFeeStrategy(new BigDecimal("2.50"));

        FeeResult result = calculator.calculate(
                fixed, disabled, "ELECTRO", new BigDecimal("100.00"), INSIDE_PERIOD);

        assertThat(result.amount()).isEqualByComparingTo(new BigDecimal("2.50"));
        assertThat(result.promotionApplied()).isFalse();
    }

    // ---- date boundaries through the calculator (Cairo calendar date, both ends inclusive) ----

    @ParameterizedTest(name = "initiation {0} -> promotion applied = {1}")
    @CsvSource({
            "2026-11-30T21:59:59Z, false",  // 2026-11-30 23:59:59 Cairo
            "2026-11-30T22:00:00Z, true",   // 2026-12-01 00:00:00 Cairo: start date inclusive
            "2026-12-31T21:59:59Z, true",   // 2026-12-31 23:59:59 Cairo: end date inclusive
            "2026-12-31T22:00:00Z, false",  // 2027-01-01 00:00:00 Cairo
            "2026-12-31T22:30:00Z, false"   // Dec 31 in UTC but Jan 1 in Cairo
    })
    void calculate_dateBoundaries_decideWhetherPromotionApplies(String initiatedAt, boolean expectedApplied) {
        FeeStrategy fixed = new FixedFeeStrategy(new BigDecimal("2.50"));
        BigDecimal expectedFee = expectedApplied ? new BigDecimal("0.00") : new BigDecimal("2.50");

        FeeResult result = calculator.calculate(
                fixed, electroPromotion, "ELECTRO", new BigDecimal("100.00"), Instant.parse(initiatedAt));

        assertThat(result.promotionApplied()).isEqualTo(expectedApplied);
        assertThat(result.amount()).isEqualByComparingTo(expectedFee);
    }
}