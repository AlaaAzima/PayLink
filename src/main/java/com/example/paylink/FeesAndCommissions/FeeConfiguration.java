package com.example.paylink.FeesAndCommissions;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(FeeProperties.class)
public class FeeConfiguration {

    @Bean
    public FeeStrategyResolver feeStrategyResolver() {
        return new FeeStrategyResolver();
    }

    @Bean
    public PromotionPolicy promotionPolicy() {
        return new PromotionPolicy();
    }

    @Bean
    public FeeCalculator feeCalculator(PromotionPolicy promotionPolicy) {
        return new FeeCalculator(promotionPolicy);
    }

    @Bean
    public CommissionCalculator commissionCalculator(FeeProperties properties) {
        return new CommissionCalculator(properties.getCommissionRate());
    }

    @Bean
    public FeeRuleProvider feeRuleProvider(FeeProperties properties) {
        return new PropertiesFeeRuleProvider(properties);
    }

    @Bean
    public PromotionProvider promotionProvider(FeeProperties properties) {
        return new PropertiesPromotionProvider(properties);
    }

    @Bean
    public FeeService feeService(FeeRuleProvider feeRuleProvider, PromotionProvider promotionProvider,
                                 FeeStrategyResolver resolver, FeeCalculator calculator,
                                 CommissionCalculator commissionCalculator) {
        return new FeeService(feeRuleProvider, promotionProvider, resolver, calculator, commissionCalculator);
    }
}