package com.example.paylink.AccountsAndWallet.config;

import com.example.paylink.AccountsAndWallet.model.Wallet;
import com.example.paylink.AccountsAndWallet.model.WalletOwnerType;
import com.example.paylink.AccountsAndWallet.repository.WalletRepository;
import java.time.Instant;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds the internal PayLink platform revenue wallet in EGP if it does not already exist.
 */
@Component
public class PlatformWalletInitializer implements ApplicationRunner {

    public static final String PAYLINK_REVENUE_SYSTEM_CODE = "PAYLINK_REVENUE";

    private final WalletRepository walletRepository;
    private final AccountLimitsProperties properties;

    public PlatformWalletInitializer(
            WalletRepository walletRepository,
            AccountLimitsProperties properties) {
        this.walletRepository = walletRepository;
        this.properties = properties;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (walletRepository
                .findByOwnerTypeAndOwnerId(
                        WalletOwnerType.PLATFORM, PAYLINK_REVENUE_SYSTEM_CODE)
                .isEmpty()) {
            Wallet platformWallet = Wallet.createPlatformWallet(
                    PAYLINK_REVENUE_SYSTEM_CODE,
                    properties.getDefaultCurrency(),
                    Instant.now());
            walletRepository.save(platformWallet);
        }
    }
}
