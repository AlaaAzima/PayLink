package com.example.paylink.AccountsAndWallet.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.paylink.AccountsAndWallet.config.AccountLimitsProperties;
import com.example.paylink.AccountsAndWallet.dto.AgentResponse;
import com.example.paylink.AccountsAndWallet.dto.RegisterAgentRequest;
import com.example.paylink.AccountsAndWallet.exception.AccountNotFoundException;
import com.example.paylink.AccountsAndWallet.exception.DuplicateAccountException;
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
import org.springframework.dao.DataIntegrityViolationException;

@ExtendWith(MockitoExtension.class)
class AgentAccountServiceImplCoverageTest {

    @Mock
    private AgentRepository agentRepository;

    private AgentAccountServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new AgentAccountServiceImpl(agentRepository, new AccountLimitsProperties());
    }

    @Test
    void getAgentByIdAndTerminalShouldReturnMappedResponses() {
        Agent agent = Agent.register("TERM-200", "STANDARD", Instant.now());
        agent.assignWallet(Wallet.create("EGP", Instant.now()));
        when(agentRepository.findById("agent-1")).thenReturn(Optional.of(agent));
        when(agentRepository.findByTerminalId("TERM-200")).thenReturn(Optional.of(agent));

        AgentResponse byId = service.getAgentById("agent-1");
        AgentResponse byTerminal = service.getAgentByTerminalId(" TERM-200 ");

        assertEquals("TERM-200", byId.terminalId());
        assertEquals(byId.terminalId(), byTerminal.terminalId());
        verify(agentRepository).findByTerminalId("TERM-200");
    }

    @Test
    void shouldThrowWhenAgentOrWalletMissingAndWhenBlockedChecked() {
        when(agentRepository.findById("missing")).thenReturn(Optional.empty());
        when(agentRepository.findByTerminalId("")).thenReturn(Optional.empty());

        assertThrows(AccountNotFoundException.class, () -> service.getAgentById("missing"));
        assertThrows(AccountNotFoundException.class, () -> service.getAgentByTerminalId(null));
        assertThrows(AccountNotFoundException.class, () -> service.getAgentWallet("missing"));
        assertThrows(AccountNotFoundException.class, () -> service.isAgentBlocked("missing"));

        Agent agent = Agent.register("TERM-300", "STANDARD", Instant.now());
        when(agentRepository.findById("agent-nowallet")).thenReturn(Optional.of(agent));
        assertThrows(AccountNotFoundException.class, () -> service.getAgentWallet("agent-nowallet"));
        assertFalse(agent.isBlocked());
    }

    @Test
    void registerAgentShouldTranslateUniqueConstraintRace() {
        when(agentRepository.existsByTerminalId("TERM-100")).thenReturn(false, true);
        when(agentRepository.saveAndFlush(any(Agent.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate"));

        assertThrows(DuplicateAccountException.class,
                () -> service.registerAgent(new RegisterAgentRequest("TERM-100", "STANDARD")));
    }

    @Test
    void registerAgentShouldRethrowUnexpectedIntegrityViolation() {
        when(agentRepository.existsByTerminalId("TERM-100")).thenReturn(false);
        when(agentRepository.saveAndFlush(any(Agent.class)))
                .thenThrow(new DataIntegrityViolationException("other constraint"));
        when(agentRepository.existsByTerminalId("TERM-100")).thenReturn(false);

        assertThrows(DataIntegrityViolationException.class,
                () -> service.registerAgent(new RegisterAgentRequest("TERM-100", "STANDARD")));
    }
}
