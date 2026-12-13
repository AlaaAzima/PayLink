package com.example.paylink.AccountsAndWallet.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;
import java.util.UUID;

/**
 * Persistence entity representing a customer verification tier and its daily payment limit.
 */
@Entity
@Table(name = "verification_levels")
public class VerificationLevel {

    @Id
    @Column(name = "verification_level_id", nullable = false, length = 36)
    private String verificationLevelId;

    @Enumerated(EnumType.STRING)
    @Column(name = "name", nullable = false, unique = true, length = 30)
    private VerificationTier tier;

    @Column(name = "daily_limit", nullable = false, precision = 19, scale = 2)
    private BigDecimal dailyLimit;

    protected VerificationLevel() {
        // Required by JPA
    }

    public VerificationLevel(VerificationTier tier, BigDecimal dailyLimit) {
        this.verificationLevelId = UUID.randomUUID().toString();
        this.tier = Objects.requireNonNull(tier, "Verification tier must not be null");
        setDailyLimit(dailyLimit);
    }

    public String getVerificationLevelId() {
        return verificationLevelId;
    }

    public VerificationTier getTier() {
        return tier;
    }

    public BigDecimal getDailyLimit() {
        return dailyLimit;
    }

    /**
     * Updates the daily payment limit for this verification tier using exact decimal scaling.
     *
     * @param dailyLimit positive daily limit in EGP
     */
    public void setDailyLimit(BigDecimal dailyLimit) {
        if (dailyLimit == null || dailyLimit.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Daily limit must be greater than zero");
        }
        this.dailyLimit = dailyLimit.setScale(2, RoundingMode.HALF_EVEN);
    }
}
