package com.example.paylink.AccountsAndWallet.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.paylink.AccountsAndWallet.config.AccountLimitsProperties;
import com.example.paylink.AccountsAndWallet.dto.AgentResponse;
import com.example.paylink.AccountsAndWallet.dto.RegisterAgentRequest;
import com.example.paylink.AccountsAndWallet.dto.WalletSummaryResponse;
import com.example.paylink.AccountsAndWallet.exception.AccountNotFoundException;
import com.example.paylink.AccountsAndWallet.exception.DuplicateAccountException;
import com.example.paylink.AccountsAndWallet.model.AccountStatus;
import com.example.paylink.AccountsAndWallet.model.Agent;
import com.example.paylink.AccountsAndWallet.model.Wallet;
import com.example.paylink.AccountsAndWallet.repository.AgentRepository;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AgentAccountServiceImplTest {

    @Mock
    private AgentRepository agentRepository;

    private AgentAccountServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AgentAccountServiceImpl(agentRepository, new AccountLimitsProperties());
    }

    @Test
    void registerAgentShouldCreateActiveAgentWithEgpWallet() {
        when(agentRepository.existsByTerminalId("TERM-100")).thenReturn(false);
        when(agentRepository.saveAndFlush(any(Agent.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        AgentResponse response =
                service.registerAgent(new RegisterAgentRequest(" TERM-100 ", " RETAIL_GOLD "));

        assertNotNull(response.agentId());
        assertEquals("TERM-100", response.terminalId());
        assertEquals(AccountStatus.ACTIVE, response.accountStatus());
        assertEquals("RETAIL_GOLD", response.merchantTier());
        assertNotNull(response.walletId());
        assertEquals("EGP", response.walletCurrency());
    }

    @Test
    void registerAgentShouldRejectDuplicateTerminalId() {
        when(agentRepository.existsByTerminalId("TERM-100")).thenReturn(true);

        assertThrows(
                DuplicateAccountException.class,
                () -> service.registerAgent(new RegisterAgentRequest("TERM-100", "STANDARD")));
        verify(agentRepository, never()).saveAndFlush(any());
    }

    @Test
    void getAgentWalletAndStatusShouldReturnExpectedData() {
        Agent agent = Agent.register("TERM-200", "STANDARD", Instant.now());
        Wallet wallet = Wallet.create("EGP", Instant.now());
        agent.assignWallet(wallet);

        when(agentRepository.findById(agent.getAgentId())).thenReturn(Optional.of(agent));

        WalletSummaryResponse walletSummary = service.getAgentWallet(agent.getAgentId());
        assertEquals(wallet.getWalletId(), walletSummary.walletId());
        assertEquals("AGENT", walletSummary.ownerType());
        assertEquals("EGP", walletSummary.currency());
        assertFalse(service.isAgentBlocked(agent.getAgentId()));
    }

    @Test
    void getAgentByTerminalIdShouldThrowWhenMissing() {
        when(agentRepository.findByTerminalId("UNKNOWN")).thenReturn(Optional.empty());

        assertThrows(
                AccountNotFoundException.class,
                () -> service.getAgentByTerminalId("UNKNOWN"));
    }
}
