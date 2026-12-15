package com.example.paylink.AccountsAndWallet.service;

import com.example.paylink.AccountsAndWallet.dto.AgentResponse;
import com.example.paylink.AccountsAndWallet.dto.RegisterAgentRequest;
import com.example.paylink.AccountsAndWallet.dto.WalletSummaryResponse;

/**
 * Public service contract for Agent account registration and lookups.
 */
public interface AgentAccountService {

    AgentResponse registerAgent(RegisterAgentRequest request);

    AgentResponse getAgentById(String agentId);

    AgentResponse getAgentByTerminalId(String terminalId);

    WalletSummaryResponse getAgentWallet(String agentId);

    boolean isAgentBlocked(String agentId);
}
