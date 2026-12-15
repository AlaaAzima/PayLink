package com.example.paylink.AccountsAndWallet.config;

import com.example.paylink.AccountsAndWallet.model.VerificationLevel;
import com.example.paylink.AccountsAndWallet.model.VerificationTier;
import com.example.paylink.AccountsAndWallet.repository.VerificationLevelRepository;
import java.math.BigDecimal;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds the default BASIC and VERIFIED verification tiers from externalized configuration
 * when the database does not already contain them.
 */
@Component
public class VerificationLevelInitializer implements ApplicationRunner {

    private final VerificationLevelRepository verificationLevelRepository;
    private final AccountLimitsProperties properties;

    public VerificationLevelInitializer(
            VerificationLevelRepository verificationLevelRepository,
            AccountLimitsProperties properties) {
        this.verificationLevelRepository = verificationLevelRepository;
        this.properties = properties;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        ensureLevelExists(
                VerificationTier.BASIC, properties.getLimits().getBasicDailyLimit());
        ensureLevelExists(
                VerificationTier.VERIFIED, properties.getLimits().getVerifiedDailyLimit());
    }

    private void ensureLevelExists(VerificationTier tier, BigDecimal dailyLimit) {
        if (verificationLevelRepository.findByTier(tier).isEmpty()) {
            verificationLevelRepository.save(new VerificationLevel(tier, dailyLimit));
        }
    }
}
