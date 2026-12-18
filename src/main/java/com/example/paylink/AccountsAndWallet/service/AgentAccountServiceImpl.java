package com.example.paylink.AccountsAndWallet.service;

import com.example.paylink.AccountsAndWallet.config.AccountLimitsProperties;
import com.example.paylink.AccountsAndWallet.dto.AgentResponse;
import com.example.paylink.AccountsAndWallet.dto.RegisterAgentRequest;
import com.example.paylink.AccountsAndWallet.dto.WalletSummaryResponse;
import com.example.paylink.AccountsAndWallet.exception.AccountNotFoundException;
import com.example.paylink.AccountsAndWallet.exception.DuplicateAccountException;
import com.example.paylink.AccountsAndWallet.model.Agent;
import com.example.paylink.AccountsAndWallet.model.Wallet;
import com.example.paylink.AccountsAndWallet.repository.AgentRepository;
import com.example.paylink.audit.service.AuditLogService;
import java.time.Instant;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Default implementation of {@link AgentAccountService}.
 */
@Service
public class AgentAccountServiceImpl implements AgentAccountService {

    private final AgentRepository agentRepository;
    private final AccountLimitsProperties properties;
    private final AuditLogService auditLogService;

    public AgentAccountServiceImpl(
            AgentRepository agentRepository,
            AccountLimitsProperties properties) {
        this(agentRepository, properties, null);
    }

    @Autowired
    public AgentAccountServiceImpl(
            AgentRepository agentRepository,
            AccountLimitsProperties properties,
            AuditLogService auditLogService) {
        this.agentRepository = agentRepository;
        this.properties = properties;
        this.auditLogService = auditLogService;
    }

    @Override
    @Transactional
    public AgentResponse registerAgent(RegisterAgentRequest request) {
        String normalizedTerminalId = request.terminalId().trim();
        if (agentRepository.existsByTerminalId(normalizedTerminalId)) {
            throw new DuplicateAccountException(
                    "An agent account already exists for terminal ID: " + normalizedTerminalId);
        }

        Instant now = Instant.now();
        Agent agent = Agent.register(normalizedTerminalId, request.merchantTier().trim(), now);
        Wallet wallet = Wallet.create(properties.getDefaultCurrency(), now);
        agent.assignWallet(wallet);

        try {
            Agent saved = agentRepository.saveAndFlush(agent);
            return mapToResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            if (agentRepository.existsByTerminalId(normalizedTerminalId)) {
                throw new DuplicateAccountException(
                        "An agent account already exists for terminal ID: "
                                + normalizedTerminalId);
            }
            throw ex;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public AgentResponse getAgentById(String agentId) {
        return mapToResponse(findAgentOrThrow(agentId));
    }

    @Override
    @Transactional(readOnly = true)
    public AgentResponse getAgentByTerminalId(String terminalId) {
        String normalizedTerminalId = terminalId == null ? "" : terminalId.trim();
        Agent agent = agentRepository.findByTerminalId(normalizedTerminalId)
                .orElseThrow(() -> new AccountNotFoundException(
                        "Agent not found with terminal ID: " + normalizedTerminalId));
        return mapToResponse(agent);
    }

    @Override
    @Transactional
    public AgentResponse blockAgent(
            String agentId, String reason, Instant blockedUntil, String actorId) {
        Agent agent = findAgentOrThrow(agentId);
        String prevStatus = agent.getAccountStatus().name();
        agent.block(reason, blockedUntil);
        Agent saved = agentRepository.save(agent);
        if (auditLogService != null) {
            String actor = (actorId == null || actorId.isBlank()) ? "SUPPORT" : actorId.trim();
            auditLogService.record(
                    actor, "SUPPORT", "ACCOUNT_BLOCKED",
                    "AGENT", agent.getAgentId(), null, prevStatus, "BLOCKED", reason);
        }
        return mapToResponse(saved);
    }

    @Override
    @Transactional
    public AgentResponse unblockAgent(String agentId, String reason, String actorId) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Unblock reason must not be blank");
        }
        Agent agent = findAgentOrThrow(agentId);
        String prevStatus = agent.getAccountStatus().name();
        agent.unblock();
        Agent saved = agentRepository.save(agent);
        if (auditLogService != null) {
            String actor = (actorId == null || actorId.isBlank()) ? "SUPPORT" : actorId.trim();
            auditLogService.record(
                    actor, "SUPPORT", "ACCOUNT_UNBLOCKED",
                    "AGENT", agent.getAgentId(), null, prevStatus, "ACTIVE", reason);
        }
        return mapToResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public WalletSummaryResponse getAgentWallet(String agentId) {
        Agent agent = findAgentOrThrow(agentId);
        Wallet wallet = agent.getWallet();
        if (wallet == null) {
            throw new AccountNotFoundException("Wallet not found for agent: " + agentId);
        }
        return new WalletSummaryResponse(
                wallet.getWalletId(),
                "AGENT",
                agent.getAgentId(),
                wallet.getCurrency(),
                wallet.getCreatedAt()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isAgentBlocked(String agentId) {
        return findAgentOrThrow(agentId).isBlocked();
    }

    private Agent findAgentOrThrow(String agentId) {
        return agentRepository.findById(agentId)
                .orElseThrow(() -> new AccountNotFoundException(
                        "Agent not found with id: " + agentId));
    }

    private AgentResponse mapToResponse(Agent agent) {
        Wallet wallet = agent.getWallet();
        return new AgentResponse(
                agent.getAgentId(),
                agent.getTerminalId(),
                agent.getAccountStatus(),
                agent.getBlockedUntil(),
                agent.getMerchantTier(),
                wallet != null ? wallet.getWalletId() : null,
                wallet != null ? wallet.getCurrency() : null,
                agent.getCreatedAt()
        );
    }
}
