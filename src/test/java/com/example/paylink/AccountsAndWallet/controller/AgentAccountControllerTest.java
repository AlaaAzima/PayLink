package com.example.paylink.AccountsAndWallet.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.paylink.AccountsAndWallet.dto.AgentResponse;
import com.example.paylink.AccountsAndWallet.dto.WalletSummaryResponse;
import com.example.paylink.AccountsAndWallet.exception.AccountNotFoundException;
import com.example.paylink.AccountsAndWallet.exception.DuplicateAccountException;
import com.example.paylink.AccountsAndWallet.model.AccountStatus;
import com.example.paylink.AccountsAndWallet.service.AgentAccountService;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AgentAccountController.class)
class AgentAccountControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AgentAccountService agentAccountService;

    @Test
    void registerAgentShouldReturn201Created() throws Exception {
        AgentResponse response = new AgentResponse(
                "agent-1",
                "TERM-001",
                AccountStatus.ACTIVE,
                null,
                "STANDARD",
                "wallet-a1",
                "EGP",
                Instant.now());

        when(agentAccountService.registerAgent(any())).thenReturn(response);

        mockMvc.perform(post("/api/agents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"terminalId\":\"TERM-001\",\"merchantTier\":\"STANDARD\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.agentId").value("agent-1"))
                .andExpect(jsonPath("$.terminalId").value("TERM-001"))
                .andExpect(jsonPath("$.accountStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.walletCurrency").value("EGP"));
    }

    @Test
    void registerAgentShouldReturn400WhenInvalid() throws Exception {
        mockMvc.perform(post("/api/agents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"terminalId\":\"\",\"merchantTier\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.terminalId").exists())
                .andExpect(jsonPath("$.validationErrors.merchantTier").exists());
    }

    @Test
    void registerAgentShouldReturn409WhenDuplicateTerminal() throws Exception {
        when(agentAccountService.registerAgent(any()))
                .thenThrow(new DuplicateAccountException("Duplicate terminal ID"));

        mockMvc.perform(post("/api/agents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"terminalId\":\"TERM-001\",\"merchantTier\":\"STANDARD\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void getAgentWalletShouldReturn200Ok() throws Exception {
        when(agentAccountService.getAgentWallet("agent-1"))
                .thenReturn(new WalletSummaryResponse(
                        "wallet-a1", "AGENT", "agent-1", "EGP", Instant.now()));

        mockMvc.perform(get("/api/agents/agent-1/wallet"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.walletId").value("wallet-a1"))
                .andExpect(jsonPath("$.ownerType").value("AGENT"))
                .andExpect(jsonPath("$.currency").value("EGP"));
    }

    @Test
    void getAgentEndpointsShouldReturn200And404() throws Exception {
        AgentResponse response = new AgentResponse(
                "agent-1", "TERM-001", AccountStatus.ACTIVE, null, "STANDARD",
                "wallet-a1", "EGP", Instant.now());
        when(agentAccountService.getAgentById("agent-1")).thenReturn(response);
        when(agentAccountService.getAgentByTerminalId("TERM-001")).thenReturn(response);
        when(agentAccountService.getAgentById("missing"))
                .thenThrow(new AccountNotFoundException("Agent not found"));

        mockMvc.perform(get("/api/agents/agent-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.agentId").value("agent-1"));
        mockMvc.perform(get("/api/agents/by-terminal/TERM-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.terminalId").value("TERM-001"));
        mockMvc.perform(get("/api/agents/missing"))
                .andExpect(status().isNotFound());
    }
}
