package com.example.paylink.FeesAndCommissions;

public class FeeStrategyResolver {

    public FeeStrategy resolve(FeeRule rule) {
        if (rule == null) {
            throw new IllegalArgumentException("fee rule must not be null");
        }
        if (rule.calculationType() == null) {
            throw new IllegalArgumentException("calculationType must not be null");
        }
        switch (rule.calculationType()) {
            case "FIXED":
                if (rule.fixedAmount() == null) {
                    throw new IllegalArgumentException("FIXED rule requires fixedAmount");
                }
                return new FixedFeeStrategy(rule.fixedAmount());
            case "PERCENTAGE":
                if (rule.percentageRate() == null || rule.minimumFee() == null) {
                    throw new IllegalArgumentException("PERCENTAGE rule requires percentageRate and minimumFee");
                }
                return new PercentageFeeStrategy(rule.percentageRate(), rule.minimumFee());
            case "TIERED":
                if (rule.tierThreshold() == null || rule.fixedAmount() == null || rule.tierAmount() == null) {
                    throw new IllegalArgumentException("TIERED rule requires tierThreshold, fixedAmount and tierAmount");
                }
                return new TieredFeeStrategy(rule.tierThreshold(), rule.fixedAmount(), rule.tierAmount());
            default:
                throw new IllegalArgumentException("unknown calculationType: " + rule.calculationType());
        }
    }
}