package com.example.paylink.AccountsAndWallet.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.paylink.AccountsAndWallet.exception.AccountBlockedException;
import com.example.paylink.AccountsAndWallet.exception.InvalidVerificationUpgradeException;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class CustomerTest {

    private final VerificationLevel basicLevel =
            new VerificationLevel(VerificationTier.BASIC, new BigDecimal("5000.00"));
    private final VerificationLevel verifiedLevel =
            new VerificationLevel(VerificationTier.VERIFIED, new BigDecimal("30000.00"));

    @Test
    void registerShouldCreateActiveBasicCustomerWithWallet() {
        Instant now = Instant.now();
        Customer customer = Customer.register("01012345678", basicLevel, now);
        Wallet wallet = Wallet.create("EGP", now);
        customer.assignWallet(wallet);

        assertNotNull(customer.getCustomerId());
        assertEquals("01012345678", customer.getIdentifier());
        assertTrue(customer.isActive());
        assertFalse(customer.isBlocked());
        assertEquals(VerificationTier.BASIC, customer.getVerificationTier());
        assertEquals(new BigDecimal("5000.00"), customer.getDailyPaymentLimit());
        assertEquals(customer, wallet.getCustomer());
        assertEquals("EGP", wallet.getCurrency());
    }

    @Test
    void upgradeToShouldTransitionBasicActiveCustomerToVerified() {
        Customer customer = Customer.register("sara@paylink.eg", basicLevel, Instant.now());

        customer.upgradeTo(verifiedLevel);

        assertEquals(VerificationTier.VERIFIED, customer.getVerificationTier());
        assertEquals(new BigDecimal("30000.00"), customer.getDailyPaymentLimit());
    }

    @Test
    void upgradeToShouldRejectAlreadyVerifiedCustomer() {
        Customer customer = Customer.register("sara@paylink.eg", verifiedLevel, Instant.now());

        assertThrows(
                InvalidVerificationUpgradeException.class,
                () -> customer.upgradeTo(verifiedLevel));
        assertEquals(VerificationTier.VERIFIED, customer.getVerificationTier());
    }

    @Test
    void upgradeToShouldRejectBlockedCustomerAndPreserveTier() {
        Customer customer = Customer.register("sara@paylink.eg", basicLevel, Instant.now());
        customer.block("Manual fraud hold", null);

        assertThrows(
                AccountBlockedException.class,
                () -> customer.upgradeTo(verifiedLevel));
        assertEquals(AccountStatus.BLOCKED, customer.getAccountStatus());
        assertEquals(VerificationTier.BASIC, customer.getVerificationTier());
        assertEquals(new BigDecimal("5000.00"), customer.getDailyPaymentLimit());
    }

    @Test
    void upgradeToShouldRejectDowngradeOrSameBasicLevel() {
        Customer customer = Customer.register("sara@paylink.eg", basicLevel, Instant.now());

        assertThrows(
                InvalidVerificationUpgradeException.class,
                () -> customer.upgradeTo(basicLevel));
    }
}
