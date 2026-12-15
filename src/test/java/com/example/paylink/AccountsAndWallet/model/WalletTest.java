package com.example.paylink.AccountsAndWallet.model;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class WalletTest {

    private final VerificationLevel basicLevel =
            new VerificationLevel(VerificationTier.BASIC, new BigDecimal("5000.00"));

    @Test
    void validateSingleOwnerShouldRejectUnassignedWallet() {
        Wallet wallet = Wallet.create("egp", Instant.now());
        assertEquals("EGP", wallet.getCurrency());

        assertThrows(IllegalStateException.class, wallet::validateSingleOwner);
    }

    @Test
    void assignWalletShouldRejectAssigningBothCustomerAndAgent() {
        Instant now = Instant.now();
        Customer customer = Customer.register("01012345678", basicLevel, now);
        Agent agent = Agent.register("TERM-001", "STANDARD", now);
        Wallet wallet = Wallet.create("EGP", now);

        customer.assignWallet(wallet);

        assertThrows(IllegalStateException.class, () -> agent.assignWallet(wallet));
    }

    @Test
    void assignWalletShouldRejectReassigningToDifferentCustomerOrAgent() {
        Instant now = Instant.now();
        Customer firstCustomer = Customer.register("01011111111", basicLevel, now);
        Customer secondCustomer = Customer.register("01022222222", basicLevel, now);
        Wallet customerWallet = Wallet.create("EGP", now);
        firstCustomer.assignWallet(customerWallet);

        assertThrows(
                IllegalStateException.class,
                () -> secondCustomer.assignWallet(customerWallet));

        Agent firstAgent = Agent.register("TERM-001", "STANDARD", now);
        Agent secondAgent = Agent.register("TERM-002", "STANDARD", now);
        Wallet agentWallet = Wallet.create("EGP", now);
        firstAgent.assignWallet(agentWallet);

        assertThrows(
                IllegalStateException.class,
                () -> secondAgent.assignWallet(agentWallet));
    }

    @Test
    void platformWalletShouldRejectCustomerAndAgentAttachment() {
        Instant now = Instant.now();
        Customer customer = Customer.register("01012345678", basicLevel, now);
        Agent agent = Agent.register("TERM-001", "STANDARD", now);
        Wallet platformWallet = Wallet.createPlatformWallet("PAYLINK_REVENUE", "EGP", now);

        assertDoesNotThrow(platformWallet::validateSingleOwner);
        assertThrows(IllegalStateException.class, () -> customer.assignWallet(platformWallet));
        assertThrows(IllegalStateException.class, () -> agent.assignWallet(platformWallet));
    }

    @Test
    void validateSingleOwnerShouldAcceptValidCustomerAndAgentWallets() {
        Instant now = Instant.now();
        Customer customer = Customer.register("01012345678", basicLevel, now);
        Wallet customerWallet = Wallet.create("EGP", now);
        customer.assignWallet(customerWallet);
        assertDoesNotThrow(customerWallet::validateSingleOwner);

        Agent agent = Agent.register("TERM-001", "STANDARD", now);
        Wallet agentWallet = Wallet.create("EGP", now);
        agent.assignWallet(agentWallet);
        assertDoesNotThrow(agentWallet::validateSingleOwner);
    }
}
