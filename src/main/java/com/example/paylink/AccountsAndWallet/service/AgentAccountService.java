package com.example.paylink.AccountsAndWallet.service;

import com.example.paylink.AccountsAndWallet.dto.AgentResponse;
import com.example.paylink.AccountsAndWallet.dto.RegisterAgentRequest;
import com.example.paylink.AccountsAndWallet.dto.WalletSummaryResponse;
import java.time.Instant;

/**
 * Public service contract for Agent account registration and lookups.
 */
public interface AgentAccountService {

    AgentResponse registerAgent(RegisterAgentRequest request);

    AgentResponse getAgentById(String agentId);

    AgentResponse getAgentByTerminalId(String terminalId);

    AgentResponse blockAgent(String agentId, String reason, Instant blockedUntil, String actorId);

    AgentResponse unblockAgent(String agentId, String reason, String actorId);

    WalletSummaryResponse getAgentWallet(String agentId);

    boolean isAgentBlocked(String agentId);
}
