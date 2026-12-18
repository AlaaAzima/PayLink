package com.example.paylink.FeesAndCommissions;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@ConfigurationProperties(prefix = "paylink.fees")
public class FeeProperties {

    private Map<String, Rule> rules = new HashMap<>();
    private BigDecimal commissionRate;
    private PromotionSettings promotion;

    public Map<String, Rule> getRules() { return rules; }
    public void setRules(Map<String, Rule> rules) { this.rules = rules; }

    public BigDecimal getCommissionRate() { return commissionRate; }
    public void setCommissionRate(BigDecimal commissionRate) { this.commissionRate = commissionRate; }

    public PromotionSettings getPromotion() { return promotion; }
    public void setPromotion(PromotionSettings promotion) { this.promotion = promotion; }

    public static class Rule {

        private String calculationType;
        private BigDecimal fixedAmount;
        private BigDecimal percentageRate;
        private BigDecimal minimumFee;
        private BigDecimal tierThreshold;
        private BigDecimal tierAmount;

        public String getCalculationType() { return calculationType; }
        public void setCalculationType(String calculationType) { this.calculationType = calculationType; }

        public BigDecimal getFixedAmount() { return fixedAmount; }
        public void setFixedAmount(BigDecimal fixedAmount) { this.fixedAmount = fixedAmount; }

        public BigDecimal getPercentageRate() { return percentageRate; }
        public void setPercentageRate(BigDecimal percentageRate) { this.percentageRate = percentageRate; }

        public BigDecimal getMinimumFee() { return minimumFee; }
        public void setMinimumFee(BigDecimal minimumFee) { this.minimumFee = minimumFee; }

        public BigDecimal getTierThreshold() { return tierThreshold; }
        public void setTierThreshold(BigDecimal tierThreshold) { this.tierThreshold = tierThreshold; }

        public BigDecimal getTierAmount() { return tierAmount; }
        public void setTierAmount(BigDecimal tierAmount) { this.tierAmount = tierAmount; }
    }

    public static class PromotionSettings {

        private String billerId;
        private Instant startAt;
        private Instant endAt;
        private boolean active;

        public String getBillerId() { return billerId; }
        public void setBillerId(String billerId) { this.billerId = billerId; }

        public Instant getStartAt() { return startAt; }
        public void setStartAt(Instant startAt) { this.startAt = startAt; }

        public Instant getEndAt() { return endAt; }
        public void setEndAt(Instant endAt) { this.endAt = endAt; }

        public boolean isActive() { return active; }
        public void setActive(boolean active) { this.active = active; }
    }
}