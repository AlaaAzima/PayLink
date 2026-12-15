package com.example.paylink.AccountsAndWallet.service;

import com.example.paylink.AccountsAndWallet.dto.AgentCashTopUpRequest;
import com.example.paylink.AccountsAndWallet.dto.CardTopUpRequest;
import com.example.paylink.AccountsAndWallet.dto.TopUpResponse;

/**
 * Public service contract for funding Customer wallets via simulated payment card or
 * authorized Agent cash deposit (US-4).
 */
public interface WalletTopUpService {

    TopUpResponse topUpBySimulatedCard(String customerId, CardTopUpRequest request);

    TopUpResponse topUpByAgentCash(String customerId, String agentId, AgentCashTopUpRequest request);
}
