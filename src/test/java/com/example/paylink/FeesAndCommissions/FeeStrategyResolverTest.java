package com.example.paylink.FeesAndCommissions;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FeeStrategyResolverTest {

    private FeeStrategyResolver resolver;

    @BeforeEach
    void setUp() {
        resolver = new FeeStrategyResolver();
    }

    // ---- helpers: fields that a type does not use are null ----

    private static FeeRule fixedRule(String fixedAmount) {
        return new FeeRule("RULE-FIXED", "FIXED",
                new BigDecimal(fixedAmount), null, null, null, null);
    }

    private static FeeRule percentageRule(String rate, String minimumFee) {
        return new FeeRule("RULE-PERCENTAGE", "PERCENTAGE",
                null, new BigDecimal(rate), new BigDecimal(minimumFee), null, null);
    }

    private static FeeRule tieredRule(String threshold, String fixedAmount, String tierAmount) {
        return new FeeRule("RULE-TIERED", "TIERED",
                new BigDecimal(fixedAmount), null, null,
                new BigDecimal(threshold), new BigDecimal(tierAmount));
    }

    // ---- FIXED ----

    @Test
    void resolve_fixedRule_returnsStrategyThatChargesTheFixedAmount() {
        FeeStrategy strategy = resolver.resolve(fixedRule("2.50"));

        assertThat(strategy.calculate(new BigDecimal("350.00")))
                .isEqualByComparingTo(new BigDecimal("2.50"));
    }

    // ---- PERCENTAGE ----

    @ParameterizedTest(name = "percentage 0.015 / 1.00, amount {0} -> fee {1}")
    @CsvSource({
            "50.00,  1.00",   // raw 0.75 -> minimum applies
            "200.00, 3.00"    // raw 3.00 -> percentage applies
    })
    void resolve_percentageRule_returnsStrategyThatChargesPercentageWithMinimum(String amount, String expectedFee) {
        FeeStrategy strategy = resolver.resolve(percentageRule("0.015", "1.00"));

        assertThat(strategy.calculate(new BigDecimal(amount)))
                .isEqualByComparingTo(new BigDecimal(expectedFee));
    }

    // ---- TIERED ----

    @ParameterizedTest(name = "tiered 200.00 / 2.00 / 4.00, amount {0} -> fee {1}")
    @CsvSource({
            "200.00, 2.00",   // threshold belongs to the lower tier
            "200.01, 4.00"    // one cent above: upper tier
    })
    void resolve_tieredRule_returnsStrategyThatChargesByTier(String amount, String expectedFee) {
        FeeStrategy strategy = resolver.resolve(tieredRule("200.00", "2.00", "4.00"));

        assertThat(strategy.calculate(new BigDecimal(amount)))
                .isEqualByComparingTo(new BigDecimal(expectedFee));
    }

    // ---- the numbers come from the rule, not from the code ----

    @Test
    void resolve_fixedRuleWithOtherNumber_usesTheNumberOfTheRule() {
        FeeStrategy strategy = resolver.resolve(fixedRule("3.00"));

        assertThat(strategy.calculate(new BigDecimal("350.00")))
                .isEqualByComparingTo(new BigDecimal("3.00"));
    }

    @ParameterizedTest(name = "tiered 100.00 / 1.00 / 3.00, amount {0} -> fee {1}")
    @CsvSource({
            "100.00, 1.00",
            "100.01, 3.00"
    })
    void resolve_tieredRuleWithOtherNumbers_usesTheNumbersOfTheRule(String amount, String expectedFee) {
        FeeStrategy strategy = resolver.resolve(tieredRule("100.00", "1.00", "3.00"));

        assertThat(strategy.calculate(new BigDecimal(amount)))
                .isEqualByComparingTo(new BigDecimal(expectedFee));
    }

    // ---- invalid rule ----

    @Test
    void resolve_unknownCalculationType_throwsIllegalArgumentException() {
        FeeRule rule = new FeeRule("RULE-FLAT", "FLAT",
                new BigDecimal("2.50"), null, null, null, null);

        assertThatThrownBy(() -> resolver.resolve(rule))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void resolve_nullRule_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> resolver.resolve(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void resolve_nullCalculationType_throwsIllegalArgumentException() {
        FeeRule rule = new FeeRule("RULE-NULL", null,
                new BigDecimal("2.50"), null, null, null, null);

        assertThatThrownBy(() -> resolver.resolve(rule))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ---- missing numbers (assumption 2) ----

    @Test
    void resolve_fixedRuleWithoutFixedAmount_throwsIllegalArgumentException() {
        FeeRule rule = new FeeRule("RULE-FIXED", "FIXED", null, null, null, null, null);

        assertThatThrownBy(() -> resolver.resolve(rule))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void resolve_percentageRuleWithoutPercentageRate_throwsIllegalArgumentException() {
        FeeRule rule = new FeeRule("RULE-PERCENTAGE", "PERCENTAGE",
                null, null, new BigDecimal("1.00"), null, null);

        assertThatThrownBy(() -> resolver.resolve(rule))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void resolve_percentageRuleWithoutMinimumFee_throwsIllegalArgumentException() {
        FeeRule rule = new FeeRule("RULE-PERCENTAGE", "PERCENTAGE",
                null, new BigDecimal("0.015"), null, null, null);

        assertThatThrownBy(() -> resolver.resolve(rule))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @ParameterizedTest(name = "tiered rule with missing {0}")
    @CsvSource({
            "tierThreshold",
            "fixedAmount",
            "tierAmount"
    })
    void resolve_tieredRuleWithMissingNumber_throwsIllegalArgumentException(String missing) {
        BigDecimal threshold = missing.equals("tierThreshold") ? null : new BigDecimal("200.00");
        BigDecimal fixedAmount = missing.equals("fixedAmount") ? null : new BigDecimal("2.00");
        BigDecimal tierAmount = missing.equals("tierAmount") ? null : new BigDecimal("4.00");
        FeeRule rule = new FeeRule("RULE-TIERED", "TIERED",
                fixedAmount, null, null, threshold, tierAmount);

        assertThatThrownBy(() -> resolver.resolve(rule))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ---- case-sensitive type (assumption 3) ----

    @Test
    void resolve_lowerCaseCalculationType_throwsIllegalArgumentException() {
        FeeRule rule = new FeeRule("RULE-FIXED", "fixed",
                new BigDecimal("2.50"), null, null, null, null);

        assertThatThrownBy(() -> resolver.resolve(rule))
                .isInstanceOf(IllegalArgumentException.class);
    }
}