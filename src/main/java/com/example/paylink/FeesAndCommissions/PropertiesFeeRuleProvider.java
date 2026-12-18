package com.example.paylink.FeesAndCommissions;

import java.util.Optional;

public class PropertiesFeeRuleProvider implements FeeRuleProvider {

    private final FeeProperties properties;

    public PropertiesFeeRuleProvider(FeeProperties properties) {
        this.properties = properties;
    }

    @Override
    public Optional<FeeRule> findByServiceId(String serviceId) {
        FeeProperties.Rule rule = properties.getRules().get(serviceId);
        if (rule == null) {
            return Optional.empty();
        }
        return Optional.of(new FeeRule(serviceId, rule.getCalculationType(), rule.getFixedAmount(),
                rule.getPercentageRate(), rule.getMinimumFee(),
                rule.getTierThreshold(), rule.getTierAmount()));
    }
}