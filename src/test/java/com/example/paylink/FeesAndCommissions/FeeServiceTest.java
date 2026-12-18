package com.example.paylink.FeesAndCommissions;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FeeServiceTest {

    private static final Instant START_AT = Instant.parse("2026-12-01T08:00:00Z");
    private static final Instant END_AT = Instant.parse("2026-12-31T08:00:00Z");
    private static final Instant INSIDE_PERIOD = Instant.parse("2026-12-15T12:00:00Z");

    private static final Map<String, FeeRule> RULES = Map.of(
            "ELECTRICITY", new FeeRule("RULE-ELEC", "FIXED",
                    new BigDecimal("2.50"), null, null, null, null),
            "MOBILE", new FeeRule("RULE-MOBILE", "PERCENTAGE",
                    null, new BigDecimal("0.015"), new BigDecimal("1.00"), null, null),
            "INTERNET", new FeeRule("RULE-NET", "TIERED",
                    new BigDecimal("2.00"), null, null,
                    new BigDecimal("200.00"), new BigDecimal("4.00")));

    private FeeService noPromotionService;

    @BeforeEach
    void setUp() {
        noPromotionService = serviceWith(null);
    }

    // ---- helper: hand-written fake providers (lambdas), real collaborators ----

    private static FeeService serviceWith(Promotion promotion) {
        FeeRuleProvider ruleProvider = serviceId -> Optional.ofNullable(RULES.get(serviceId));
        // The fake returns the promotion for ANY biller id, so the biller check
        // is done by FeeCalculator and not hidden by the fake.
        PromotionProvider promotionProvider = billerId -> Optional.ofNullable(promotion);
        return new FeeService(
                ruleProvider,
                promotionProvider,
                new FeeStrategyResolver(),
                new FeeCalculator(new PromotionPolicy()),
                new CommissionCalculator(new BigDecimal("0.40")));
    }

    private static Promotion electroPromotion(boolean active) {
        return new Promotion("PROMO-1", "ELECTRO", START_AT, END_AT, active);
    }

    // ---- 1-3: normal fees per service ----

    @Test
    void quote_electricity_fixedFee() {
        FeeQuote quote = noPromotionService.quote(
                "ELECTRICITY", "ELECTRO", new BigDecimal("350.00"), INSIDE_PERIOD);

        assertThat(quote.fee()).isEqualByComparingTo(new BigDecimal("2.50"));
        assertThat(quote.promotionApplied()).isFalse();
        assertThat(quote.totalAmount()).isEqualByComparingTo(new BigDecimal("352.50"));
        assertThat(quote.agentCommission()).isPresent();
        assertThat(quote.agentCommission().get()).isEqualByComparingTo(new BigDecimal("1.00"));
    }

    @Test
    void quote_mobileTopUp_percentageFeeWithMinimum() {
        FeeQuote quote = noPromotionService.quote(
                "MOBILE", "TOPUPNET", new BigDecimal("50.00"), INSIDE_PERIOD);

        assertThat(quote.fee()).isEqualByComparingTo(new BigDecimal("1.00"));
        assertThat(quote.promotionApplied()).isFalse();
        assertThat(quote.totalAmount()).isEqualByComparingTo(new BigDecimal("51.00"));
        assertThat(quote.agentCommission()).isPresent();
        assertThat(quote.agentCommission().get()).isEqualByComparingTo(new BigDecimal("0.40"));
    }

    @ParameterizedTest(name = "internet amount {0} -> fee {1}, total {2}")
    @CsvSource({
            "200.00, 2.00, 202.00",   // threshold belongs to the lower tier
            "200.01, 4.00, 204.01"    // one cent above: upper tier
    })
    void quote_internet_tieredFee(String amount, String expectedFee, String expectedTotal) {
        FeeQuote quote = noPromotionService.quote(
                "INTERNET", "NETCO", new BigDecimal(amount), INSIDE_PERIOD);

        assertThat(quote.fee()).isEqualByComparingTo(new BigDecimal(expectedFee));
        assertThat(quote.totalAmount()).isEqualByComparingTo(new BigDecimal(expectedTotal));
        assertThat(quote.promotionApplied()).isFalse();
    }

    // ---- 4: promotion applied ----

    @Test
    void quote_activePromotionOfSameBillerInsidePeriod_feeIsZero() {
        FeeService service = serviceWith(electroPromotion(true));

        FeeQuote quote = service.quote(
                "ELECTRICITY", "ELECTRO", new BigDecimal("350.00"), INSIDE_PERIOD);

        assertThat(quote.fee()).isEqualByComparingTo(new BigDecimal("0.00"));
        assertThat(quote.promotionApplied()).isTrue();
        assertThat(quote.totalAmount()).isEqualByComparingTo(new BigDecimal("350.00"));
        assertThat(quote.agentCommission()).isEmpty();
    }

    // ---- 5: promotion that does not apply ----

    @Test
    void quote_promotionOfAnotherBiller_normalFee() {
        FeeService service = serviceWith(electroPromotion(true));

        FeeQuote quote = service.quote(
                "ELECTRICITY", "AQUA", new BigDecimal("350.00"), INSIDE_PERIOD);

        assertThat(quote.fee()).isEqualByComparingTo(new BigDecimal("2.50"));
        assertThat(quote.promotionApplied()).isFalse();
        assertThat(quote.totalAmount()).isEqualByComparingTo(new BigDecimal("352.50"));
    }

    @ParameterizedTest(name = "initiation {0} is outside the promotion dates")
    @CsvSource({
            "2026-11-30T21:59:59Z",   // 2026-11-30 23:59:59 Cairo: day before start
            "2026-12-31T22:00:00Z"    // 2027-01-01 00:00:00 Cairo: day after end
    })
    void quote_outsideThePromotionDates_normalFee(String initiatedAt) {
        FeeService service = serviceWith(electroPromotion(true));

        FeeQuote quote = service.quote(
                "ELECTRICITY", "ELECTRO", new BigDecimal("350.00"), Instant.parse(initiatedAt));

        assertThat(quote.fee()).isEqualByComparingTo(new BigDecimal("2.50"));
        assertThat(quote.promotionApplied()).isFalse();
        assertThat(quote.totalAmount()).isEqualByComparingTo(new BigDecimal("352.50"));
    }

    @Test
    void quote_inactivePromotion_normalFee() {
        FeeService service = serviceWith(electroPromotion(false));

        FeeQuote quote = service.quote(
                "ELECTRICITY", "ELECTRO", new BigDecimal("350.00"), INSIDE_PERIOD);

        assertThat(quote.fee()).isEqualByComparingTo(new BigDecimal("2.50"));
        assertThat(quote.promotionApplied()).isFalse();
        assertThat(quote.totalAmount()).isEqualByComparingTo(new BigDecimal("352.50"));
    }

    // ---- 6: unknown service ----

    @Test
    void quote_unknownServiceId_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> noPromotionService.quote(
                "GAS", "ELECTRO", new BigDecimal("100.00"), INSIDE_PERIOD))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ---- 7: invalid amount ----

    @Test
    void quote_nullAmount_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> noPromotionService.quote(
                "ELECTRICITY", "ELECTRO", null, INSIDE_PERIOD))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void quote_negativeAmount_throwsIllegalArgumentException() {
        assertThatThrownBy(() -> noPromotionService.quote(
                "ELECTRICITY", "ELECTRO", new BigDecimal("-0.01"), INSIDE_PERIOD))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ---- 8: scale ----

    @Test
    void quote_feeAndTotalHaveScaleOfTwoDecimals() {
        FeeQuote quote = noPromotionService.quote(
                "ELECTRICITY", "ELECTRO", new BigDecimal("350.00"), INSIDE_PERIOD);

        assertThat(quote.fee().scale()).isEqualTo(2);
        assertThat(quote.totalAmount().scale()).isEqualTo(2);
    }

    @Test
    void quote_promotionApplied_feeAndTotalHaveScaleOfTwoDecimals() {
        FeeService service = serviceWith(electroPromotion(true));

        FeeQuote quote = service.quote(
                "ELECTRICITY", "ELECTRO", new BigDecimal("350.00"), INSIDE_PERIOD);

        assertThat(quote.fee().scale()).isEqualTo(2);
        assertThat(quote.totalAmount().scale()).isEqualTo(2);
    }
}
