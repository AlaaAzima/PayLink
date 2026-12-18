package com.example.paylink.FeesAndCommissions;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class FeeConfigurationTest {

    private static final Instant INITIATED_AT = Instant.parse("2026-12-15T12:00:00Z");

    private static FeeProperties properties(String commissionRate) {
        FeeProperties.Rule electricity = new FeeProperties.Rule();
        electricity.setCalculationType("FIXED");
        electricity.setFixedAmount(new BigDecimal("2.50"));

        Map<String, FeeProperties.Rule> rules = new HashMap<>();
        rules.put("ELECTRICITY", electricity);

        FeeProperties props = new FeeProperties();
        props.setRules(rules);
        props.setCommissionRate(new BigDecimal(commissionRate));
        return props;
    }

    private static FeeService feeServiceFor(FeeProperties props) {
        FeeConfiguration config = new FeeConfiguration();
        return config.feeService(
                config.feeRuleProvider(props),
                config.promotionProvider(props),
                config.feeStrategyResolver(),
                config.feeCalculator(config.promotionPolicy()),
                config.commissionCalculator(props));
    }

    @Test
    void feeService_wiredFromProperties_calculatesFeeTotalAndCommission() {
        FeeQuote quote = feeServiceFor(properties("0.40"))
                .quote("ELECTRICITY", "ELECTRO", new BigDecimal("350.00"), INITIATED_AT);

        assertThat(quote.fee()).isEqualByComparingTo(new BigDecimal("2.50"));
        assertThat(quote.totalAmount()).isEqualByComparingTo(new BigDecimal("352.50"));
        assertThat(quote.agentCommission()).isPresent();
        assertThat(quote.agentCommission().get()).isEqualByComparingTo(new BigDecimal("1.00"));
    }

    @Test
    void feeService_changedCommissionRate_changesTheCommission() {
        FeeQuote quote = feeServiceFor(properties("0.50"))
                .quote("ELECTRICITY", "ELECTRO", new BigDecimal("350.00"), INITIATED_AT);

        assertThat(quote.agentCommission()).isPresent();
        assertThat(quote.agentCommission().get()).isEqualByComparingTo(new BigDecimal("1.25"));
    }
}