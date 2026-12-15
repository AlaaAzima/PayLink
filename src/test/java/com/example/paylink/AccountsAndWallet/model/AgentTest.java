package com.example.paylink.AccountsAndWallet.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class AgentTest {

    @Test
    void shouldBlockAndUnblockAgentWithTemporaryAndPermanentBlocks() {
        Agent agent = Agent.register("TERM-500", "STANDARD", Instant.parse("2026-12-15T10:00:00Z"));
        Wallet wallet = Wallet.create("EGP", Instant.parse("2026-12-15T10:00:00Z"));
        agent.assignWallet(wallet);

        assertTrue(agent.isActive(Instant.parse("2026-12-15T10:00:00Z")));
        assertFalse(agent.isBlocked(Instant.parse("2026-12-15T10:00:00Z")));

        agent.block(Instant.parse("2026-12-15T10:05:00Z"));
        assertTrue(agent.isBlocked(Instant.parse("2026-12-15T10:05:00Z")));
        assertFalse(agent.isBlocked(Instant.parse("2026-12-15T10:05:01Z")));
        assertTrue(agent.unblockIfExpired(Instant.parse("2026-12-15T10:05:01Z")));
        assertEquals(AccountStatus.ACTIVE, agent.getAccountStatus());

        agent.block(null);
        assertTrue(agent.isBlocked(Instant.parse("2026-12-16T10:00:00Z")));
        assertFalse(agent.unblockIfExpired(Instant.parse("2026-12-16T10:00:00Z")));
        agent.unblock();
        assertEquals(AccountStatus.ACTIVE, agent.getEffectiveAccountStatus(Instant.parse("2026-12-16T10:00:00Z")));
        assertEquals(wallet.getWalletId(), agent.getWallet().getWalletId());
    }
}
