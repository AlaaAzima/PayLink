package com.example.paylink.AccountsAndWallet.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.example.paylink.AccountsAndWallet.exception.ImmutableLedgerException;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class LedgerEntryTest {

    @Test
    void createShouldNormalizeAmountAndCurrency() {
        Instant now = Instant.now();
        Customer customer = Customer.register(
                "01012345678",
                new VerificationLevel(VerificationTier.BASIC, new BigDecimal("5000.00")),
                now);
        Wallet wallet = Wallet.create("EGP", now);
        customer.assignWallet(wallet);

        LedgerEntry entry = LedgerEntry.create(
                wallet,
                LedgerEntryType.TOP_UP,
                new BigDecimal("500.125"),
                "egp",
                null,
                null,
                "TOPUP-1",
                "Card top up",
                now);

        assertNotNull(entry.getEntryId());
        assertEquals(new BigDecimal("500.12"), entry.getAmount());
        assertEquals("EGP", entry.getCurrency());
    }

    @Test
    void createShouldRejectZeroNegativeAmountOrCurrencyMismatch() {
        Instant now = Instant.now();
        Wallet platformWallet = Wallet.createPlatformWallet("PAYLINK_REVENUE", "EGP", now);

        assertThrows(IllegalArgumentException.class, () -> LedgerEntry.create(
                platformWallet,
                LedgerEntryType.FEE_CREDIT,
                BigDecimal.ZERO,
                "EGP",
                "pay-1",
                "REF-1",
                "FEE-1",
                null,
                now));

        assertThrows(IllegalArgumentException.class, () -> LedgerEntry.create(
                platformWallet,
                LedgerEntryType.FEE_CREDIT,
                new BigDecimal("-10.00"),
                "EGP",
                "pay-1",
                "REF-1",
                "FEE-2",
                null,
                now));

        assertThrows(IllegalArgumentException.class, () -> LedgerEntry.create(
                platformWallet,
                LedgerEntryType.FEE_CREDIT,
                new BigDecimal("2.50"),
                "USD",
                "pay-1",
                "REF-1",
                "FEE-3",
                null,
                now));
    }

    @Test
    void lifecycleCallbacksShouldPreventUpdateAndDelete() {
        Wallet platformWallet =
                Wallet.createPlatformWallet("PAYLINK_REVENUE", "EGP", Instant.now());
        LedgerEntry entry = LedgerEntry.create(
                platformWallet,
                LedgerEntryType.FEE_CREDIT,
                new BigDecimal("2.50"),
                "EGP",
                "pay-1",
                "REF-1",
                "FEE-1",
                null,
                Instant.now());

        assertThrows(ImmutableLedgerException.class, entry::preventUpdate);
        assertThrows(ImmutableLedgerException.class, entry::preventDelete);
    }
}
