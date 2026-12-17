package com.example.paylink.FeesAndCommissions;

import java.math.BigDecimal;
import java.time.Instant;

public class FeeService {

    private final FeeRuleProvider ruleProvider;
    private final PromotionProvider promotionProvider;
    private final FeeStrategyResolver resolver;
    private final FeeCalculator calculator;
    private final CommissionCalculator commissionCalculator;

    public FeeService(FeeRuleProvider ruleProvider, PromotionProvider promotionProvider,
                      FeeStrategyResolver resolver, FeeCalculator calculator,
                      CommissionCalculator commissionCalculator) {
        this.ruleProvider = ruleProvider;
        this.promotionProvider = promotionProvider;
        this.resolver = resolver;
        this.calculator = calculator;
        this.commissionCalculator = commissionCalculator;
    }

    public FeeQuote quote(String serviceId, String billerId, BigDecimal amount, Instant initiatedAt) {
        if (amount == null || amount.signum() < 0) {
            throw new IllegalArgumentException("amount must not be null or negative");
        }
        FeeRule rule = ruleProvider.findByServiceId(serviceId)
                .orElseThrow(() -> new IllegalArgumentException("no fee rule for service: " + serviceId));
        FeeStrategy strategy = resolver.resolve(rule);
        Promotion promotion = promotionProvider.findByBillerId(billerId).orElse(null);

        FeeResult result = calculator.calculate(strategy, promotion, billerId, amount, initiatedAt);

        BigDecimal total = amount.add(result.amount());
        return new FeeQuote(result.amount(), result.promotionApplied(), total,
                commissionCalculator.calculate(result.amount()));
    }
}