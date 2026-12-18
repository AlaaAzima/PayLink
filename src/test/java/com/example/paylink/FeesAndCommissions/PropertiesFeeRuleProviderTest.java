package com.example.paylink.FeesAndCommissions;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class PropertiesFeeRuleProviderTest {

    private FeeProperties properties;
    private PropertiesFeeRuleProvider provider;

    @BeforeEach
    void setUp() {
        properties = defaultProperties();
        provider = new PropertiesFeeRuleProvider(properties);
    }

    // ---- helpers: FeeProperties built by hand, no Spring context ----

    private static FeeProperties defaultProperties() {
        Map<String, FeeProperties.Rule> rules = new HashMap<>();
        rules.put("ELECTRICITY", fixedRule("2.50"));
        rules.put("WATER", fixedRule("2.50"));

        FeeProperties.Rule mobile = new FeeProperties.Rule();
        mobile.setCalculationType("PERCENTAGE");
        mobile.setPercentageRate(new BigDecimal("0.015"));
        mobile.setMinimumFee(new BigDecimal("1.00"));
        rules.put("MOBILE_TOPUP", mobile);

        FeeProperties.Rule internet = new FeeProperties.Rule();
        internet.setCalculationType("TIERED");
        internet.setTierThreshold(new BigDecimal("200.00"));
        internet.setFixedAmount(new BigDecimal("2.00"));
        internet.setTierAmount(new BigDecimal("4.00"));
        rules.put("INTERNET", internet);

        FeeProperties props = new FeeProperties();
        props.setRules(rules);
        props.setCommissionRate(new BigDecimal("0.40"));
        return props;
    }

    private static FeeProperties.Rule fixedRule(String amount) {
        FeeProperties.Rule rule = new FeeProperties.Rule();
        rule.setCalculationType("FIXED");
        rule.setFixedAmount(new BigDecimal(amount));
        return rule;
    }

    // ---- 1: FIXED ----

    @ParameterizedTest(name = "{0} -> FIXED 2.50")
    @CsvSource({"ELECTRICITY", "WATER"})
    void findByServiceId_electricityAndWater_mapToFixedRule(String serviceId) {
        Optional<FeeRule> rule = provider.findByServiceId(serviceId);

        assertThat(rule).isPresent();
        assertThat(rule.get().calculationType()).isEqualTo("FIXED");
        assertThat(rule.get().fixedAmount()).isEqualByComparingTo(new BigDecimal("2.50"));
    }

    // ---- 2: PERCENTAGE and TIERED ----

    @Test
    void findByServiceId_mobileTopUp_mapsToPercentageRule() {
        Optional<FeeRule> rule = provider.findByServiceId("MOBILE_TOPUP");

        assertThat(rule).isPresent();
        assertThat(rule.get().calculationType()).isEqualTo("PERCENTAGE");
        assertThat(rule.get().percentageRate()).isEqualByComparingTo(new BigDecimal("0.015"));
        assertThat(rule.get().minimumFee()).isEqualByComparingTo(new BigDecimal("1.00"));
    }

    @Test
    void findByServiceId_internet_mapsToTieredRule() {
        Optional<FeeRule> rule = provider.findByServiceId("INTERNET");

        assertThat(rule).isPresent();
        assertThat(rule.get().calculationType()).isEqualTo("TIERED");
        assertThat(rule.get().tierThreshold()).isEqualByComparingTo(new BigDecimal("200.00"));
        assertThat(rule.get().fixedAmount()).isEqualByComparingTo(new BigDecimal("2.00"));
        assertThat(rule.get().tierAmount()).isEqualByComparingTo(new BigDecimal("4.00"));
    }

    // ---- 3: unknown service ----

    @Test
    void findByServiceId_unknownServiceId_returnsEmpty() {
        assertThat(provider.findByServiceId("GAS")).isEmpty();
    }

    // ---- 5: nothing is hard-coded ----

    @Test
    void findByServiceId_changedFixedAmount_returnsTheChangedValue() {
        properties.getRules().get("ELECTRICITY").setFixedAmount(new BigDecimal("3.00"));

        Optional<FeeRule> rule = new PropertiesFeeRuleProvider(properties).findByServiceId("ELECTRICITY");

        assertThat(rule).isPresent();
        assertThat(rule.get().fixedAmount()).isEqualByComparingTo(new BigDecimal("3.00"));
    }

    @Test
    void findByServiceId_changedTierNumbers_returnTheChangedValues() {
        FeeProperties.Rule internet = properties.getRules().get("INTERNET");
        internet.setTierThreshold(new BigDecimal("100.00"));
        internet.setFixedAmount(new BigDecimal("1.00"));
        internet.setTierAmount(new BigDecimal("3.00"));

        Optional<FeeRule> rule = new PropertiesFeeRuleProvider(properties).findByServiceId("INTERNET");

        assertThat(rule).isPresent();
        assertThat(rule.get().tierThreshold()).isEqualByComparingTo(new BigDecimal("100.00"));
        assertThat(rule.get().fixedAmount()).isEqualByComparingTo(new BigDecimal("1.00"));
        assertThat(rule.get().tierAmount()).isEqualByComparingTo(new BigDecimal("3.00"));
    }

    @Test
    void findByServiceId_addedServiceInProperties_isFound() {
        properties.getRules().put("GAS", fixedRule("5.00"));

        Optional<FeeRule> rule = new PropertiesFeeRuleProvider(properties).findByServiceId("GAS");

        assertThat(rule).isPresent();
        assertThat(rule.get().fixedAmount()).isEqualByComparingTo(new BigDecimal("5.00"));
    }
}