package com.example.paylink.admin.config;

import com.example.paylink.AccountsAndWallet.config.AccountLimitsProperties;
import com.example.paylink.AccountsAndWallet.model.VerificationTier;
import com.example.paylink.AccountsAndWallet.repository.VerificationLevelRepository;
import com.example.paylink.admin.model.FeeRuleEntity;
import com.example.paylink.admin.repository.FeeRuleRepository;
import com.example.paylink.admin.repository.SystemConfigRepository;
import com.example.paylink.fraud.config.FraudProperties;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds default fee rules from Brief 2.6 and restores any persisted runtime limit overrides.
 */
@Component
@Order(20)
public class AdminConfigInitializer implements ApplicationRunner {

    private final FeeRuleRepository feeRuleRepository;
    private final SystemConfigRepository systemConfigRepository;
    private final VerificationLevelRepository verificationLevelRepository;
    private final FraudProperties fraudProperties;
    private final AccountLimitsProperties accountLimitsProperties;

    private final BigDecimal utilityFee;
    private final BigDecimal mobileRate;
    private final BigDecimal mobileMinimum;
    private final BigDecimal internetThreshold;
    private final BigDecimal internetLow;
    private final BigDecimal internetHigh;

    public AdminConfigInitializer(
            FeeRuleRepository feeRuleRepository,
            SystemConfigRepository systemConfigRepository,
            VerificationLevelRepository verificationLevelRepository,
            FraudProperties fraudProperties,
            AccountLimitsProperties accountLimitsProperties,
            @Value("${paylink.fees.utility-fixed:2.50}") BigDecimal utilityFee,
            @Value("${paylink.fees.mobile-rate:0.015}") BigDecimal mobileRate,
            @Value("${paylink.fees.mobile-minimum:1.00}") BigDecimal mobileMinimum,
            @Value("${paylink.fees.internet-threshold:200.00}") BigDecimal internetThreshold,
            @Value("${paylink.fees.internet-low:2.00}") BigDecimal internetLow,
            @Value("${paylink.fees.internet-high:4.00}") BigDecimal internetHigh) {
        this.feeRuleRepository = feeRuleRepository;
        this.systemConfigRepository = systemConfigRepository;
        this.verificationLevelRepository = verificationLevelRepository;
        this.fraudProperties = fraudProperties;
        this.accountLimitsProperties = accountLimitsProperties;
        this.utilityFee = utilityFee;
        this.mobileRate = mobileRate;
        this.mobileMinimum = mobileMinimum;
        this.internetThreshold = internetThreshold;
        this.internetLow = internetLow;
        this.internetHigh = internetHigh;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Instant now = Instant.now();
        seedFeeIfMissing("FEE_ELECTRICITY", "ELECTRICITY", "FIXED",
                utilityFee, null, null, null, null, now);
        seedFeeIfMissing("FEE_WATER", "WATER", "FIXED",
                utilityFee, null, null, null, null, now);
        seedFeeIfMissing("FEE_MOBILE_TOPUP", "MOBILE_TOPUP", "PERCENTAGE",
                null, mobileRate, mobileMinimum, null, null, now);
        seedFeeIfMissing("FEE_INTERNET", "INTERNET", "TIERED",
                internetLow, null, null, internetThreshold, internetHigh, now);

        // Apply any persisted runtime limit overrides onto in-memory properties.
        systemConfigRepository.findById("paylink.fraud.single-limit.min-amount")
                .ifPresent(c -> fraudProperties.getSingleLimit().setMinAmount(new BigDecimal(c.getConfigValue())));
        systemConfigRepository.findById("paylink.fraud.single-limit.max-amount")
                .ifPresent(c -> fraudProperties.getSingleLimit().setMaxAmount(new BigDecimal(c.getConfigValue())));
        systemConfigRepository.findById("paylink.fraud.velocity.max-attempts")
                .ifPresent(c -> fraudProperties.getVelocity().setMaxAttempts(Integer.parseInt(c.getConfigValue())));
        systemConfigRepository.findById("paylink.fraud.velocity.time-window-seconds")
                .ifPresent(c -> fraudProperties.getVelocity().setTimeWindow(Duration.ofSeconds(Long.parseLong(c.getConfigValue()))));
        systemConfigRepository.findById("paylink.fraud.velocity.block-duration-minutes")
                .ifPresent(c -> fraudProperties.getVelocity().setBlockDuration(Duration.ofMinutes(Long.parseLong(c.getConfigValue()))));

        verificationLevelRepository.findByTier(VerificationTier.BASIC)
                .ifPresent(v -> accountLimitsProperties.getLimits().setBasicDailyLimit(v.getDailyLimit()));
        verificationLevelRepository.findByTier(VerificationTier.VERIFIED)
                .ifPresent(v -> accountLimitsProperties.getLimits().setVerifiedDailyLimit(v.getDailyLimit()));
    }

    private void seedFeeIfMissing(
            String id,
            String category,
            String type,
            BigDecimal fixedAmount,
            BigDecimal percentageRate,
            BigDecimal minimumFee,
            BigDecimal tierThreshold,
            BigDecimal tierAmount,
            Instant now) {
        if (feeRuleRepository.findByServiceCategoryIgnoreCase(category).isEmpty()) {
            feeRuleRepository.save(new FeeRuleEntity(
                    id, category, type, fixedAmount, percentageRate, minimumFee,
                    tierThreshold, tierAmount, "SYSTEM", now));
        }
    }
}
