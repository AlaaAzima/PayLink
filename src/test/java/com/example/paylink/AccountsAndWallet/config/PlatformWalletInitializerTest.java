package com.example.paylink.AccountsAndWallet.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.paylink.AccountsAndWallet.model.Wallet;
import com.example.paylink.AccountsAndWallet.model.WalletOwnerType;
import com.example.paylink.AccountsAndWallet.repository.WalletRepository;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PlatformWalletInitializerTest {

    @Mock
    private WalletRepository walletRepository;

    @Test
    void runShouldSeedPlatformWalletWhenMissing() {
        PlatformWalletInitializer initializer = new PlatformWalletInitializer(
                walletRepository, new AccountLimitsProperties());
        when(walletRepository.findByOwnerTypeAndOwnerId(
                WalletOwnerType.PLATFORM,
                PlatformWalletInitializer.PAYLINK_REVENUE_SYSTEM_CODE))
                .thenReturn(Optional.empty());

        initializer.run(null);

        ArgumentCaptor<Wallet> captor = ArgumentCaptor.forClass(Wallet.class);
        verify(walletRepository).save(captor.capture());
        assertEquals(WalletOwnerType.PLATFORM, captor.getValue().getOwnerType());
        assertEquals("PAYLINK_REVENUE", captor.getValue().getOwnerId());
        assertEquals("EGP", captor.getValue().getCurrency());
    }

    @Test
    void runShouldSkipCreationWhenPlatformWalletExists() {
        PlatformWalletInitializer initializer = new PlatformWalletInitializer(
                walletRepository, new AccountLimitsProperties());
        when(walletRepository.findByOwnerTypeAndOwnerId(
                WalletOwnerType.PLATFORM,
                PlatformWalletInitializer.PAYLINK_REVENUE_SYSTEM_CODE))
                .thenReturn(Optional.of(
                        Wallet.createPlatformWallet("PAYLINK_REVENUE", "EGP", Instant.now())));

        initializer.run(null);

        verify(walletRepository, never()).save(any());
    }
}
