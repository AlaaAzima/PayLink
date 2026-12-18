package com.example.paylink.admin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "fee_rules")
public class FeeRuleEntity {

    @Id
    @Column(name = "fee_rule_id", nullable = false, length = 50)
    private String feeRuleId;

    @Column(name = "service_category", nullable = false, unique = true, length = 60)
    private String serviceCategory;

    @Column(name = "calculation_type", nullable = false, length = 30)
    private String calculationType;

    @Column(name = "fixed_amount", precision = 19, scale = 2)
    private BigDecimal fixedAmount;

    @Column(name = "percentage_rate", precision = 19, scale = 4)
    private BigDecimal percentageRate;

    @Column(name = "minimum_fee", precision = 19, scale = 2)
    private BigDecimal minimumFee;

    @Column(name = "tier_threshold", precision = 19, scale = 2)
    private BigDecimal tierThreshold;

    @Column(name = "tier_amount", precision = 19, scale = 2)
    private BigDecimal tierAmount;

    @Column(name = "updated_by_admin_id", length = 100)
    private String updatedByAdminId;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected FeeRuleEntity() {
    }

    public FeeRuleEntity(
            String feeRuleId,
            String serviceCategory,
            String calculationType,
            BigDecimal fixedAmount,
            BigDecimal percentageRate,
            BigDecimal minimumFee,
            BigDecimal tierThreshold,
            BigDecimal tierAmount,
            String updatedByAdminId,
            Instant updatedAt) {
        this.feeRuleId = feeRuleId;
        this.serviceCategory = serviceCategory;
        this.calculationType = calculationType;
        this.fixedAmount = fixedAmount;
        this.percentageRate = percentageRate;
        this.minimumFee = minimumFee;
        this.tierThreshold = tierThreshold;
        this.tierAmount = tierAmount;
        this.updatedByAdminId = updatedByAdminId;
        this.updatedAt = updatedAt;
    }

    public void update(
            String calculationType,
            BigDecimal fixedAmount,
            BigDecimal percentageRate,
            BigDecimal minimumFee,
            BigDecimal tierThreshold,
            BigDecimal tierAmount,
            String adminId) {
        this.calculationType = calculationType;
        this.fixedAmount = fixedAmount;
        this.percentageRate = percentageRate;
        this.minimumFee = minimumFee;
        this.tierThreshold = tierThreshold;
        this.tierAmount = tierAmount;
        this.updatedByAdminId = adminId;
        this.updatedAt = Instant.now();
    }

    public String getFeeRuleId() { return feeRuleId; }
    public String getServiceCategory() { return serviceCategory; }
    public String getCalculationType() { return calculationType; }
    public BigDecimal getFixedAmount() { return fixedAmount; }
    public BigDecimal getPercentageRate() { return percentageRate; }
    public BigDecimal getMinimumFee() { return minimumFee; }
    public BigDecimal getTierThreshold() { return tierThreshold; }
    public BigDecimal getTierAmount() { return tierAmount; }
    public String getUpdatedByAdminId() { return updatedByAdminId; }
    public Instant getUpdatedAt() { return updatedAt; }
}
