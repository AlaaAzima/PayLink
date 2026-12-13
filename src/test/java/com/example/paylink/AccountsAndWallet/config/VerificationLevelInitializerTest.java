package com.example.paylink.AccountsAndWallet.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.paylink.AccountsAndWallet.model.VerificationLevel;
import com.example.paylink.AccountsAndWallet.model.VerificationTier;
import com.example.paylink.AccountsAndWallet.repository.VerificationLevelRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class VerificationLevelInitializerTest {

    @Mock
    private VerificationLevelRepository verificationLevelRepository;

    @Test
    void runShouldSeedMissingBasicAndVerifiedLevelsFromConfiguration() {
        AccountLimitsProperties properties = new AccountLimitsProperties();
        VerificationLevelInitializer initializer =
                new VerificationLevelInitializer(verificationLevelRepository, properties);

        when(verificationLevelRepository.findByTier(VerificationTier.BASIC))
                .thenReturn(Optional.empty());
        when(verificationLevelRepository.findByTier(VerificationTier.VERIFIED))
                .thenReturn(Optional.empty());

        initializer.run(null);

        ArgumentCaptor<VerificationLevel> captor =
                ArgumentCaptor.forClass(VerificationLevel.class);
        verify(verificationLevelRepository, times(2)).save(captor.capture());

        List<VerificationLevel> saved = captor.getAllValues();
        assertEquals(VerificationTier.BASIC, saved.get(0).getTier());
        assertEquals(new BigDecimal("5000.00"), saved.get(0).getDailyLimit());
        assertEquals(VerificationTier.VERIFIED, saved.get(1).getTier());
        assertEquals(new BigDecimal("30000.00"), saved.get(1).getDailyLimit());
    }

    @Test
    void runShouldNotOverwriteExistingVerificationLevels() {
        AccountLimitsProperties properties = new AccountLimitsProperties();
        VerificationLevelInitializer initializer =
                new VerificationLevelInitializer(verificationLevelRepository, properties);

        when(verificationLevelRepository.findByTier(VerificationTier.BASIC))
                .thenReturn(Optional.of(
                        new VerificationLevel(VerificationTier.BASIC, new BigDecimal("6000.00"))));
        when(verificationLevelRepository.findByTier(VerificationTier.VERIFIED))
                .thenReturn(Optional.of(
                        new VerificationLevel(
                                VerificationTier.VERIFIED, new BigDecimal("35000.00"))));

        initializer.run(null);

        verify(verificationLevelRepository, never()).save(any());
    }
}
