package com.example.paylink.AccountsAndWallet.controller;

import com.example.paylink.AccountsAndWallet.dto.AgentResponse;
import com.example.paylink.AccountsAndWallet.dto.RegisterAgentRequest;
import com.example.paylink.AccountsAndWallet.dto.WalletSummaryResponse;
import com.example.paylink.AccountsAndWallet.service.AgentAccountService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for Agent account registration and lookup.
 */
@RestController
@RequestMapping("/api/agents")
public class AgentAccountController {

    private final AgentAccountService agentAccountService;

    public AgentAccountController(AgentAccountService agentAccountService) {
        this.agentAccountService = agentAccountService;
    }

    @PostMapping
    public ResponseEntity<AgentResponse> registerAgent(
            @Valid @RequestBody RegisterAgentRequest request) {
        AgentResponse response = agentAccountService.registerAgent(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{agentId}")
    public ResponseEntity<AgentResponse> getAgentById(@PathVariable String agentId) {
        return ResponseEntity.ok(agentAccountService.getAgentById(agentId));
    }

    @GetMapping("/by-terminal/{terminalId}")
    public ResponseEntity<AgentResponse> getAgentByTerminalId(@PathVariable String terminalId) {
        return ResponseEntity.ok(agentAccountService.getAgentByTerminalId(terminalId));
    }

    @GetMapping("/{agentId}/wallet")
    public ResponseEntity<WalletSummaryResponse> getAgentWallet(@PathVariable String agentId) {
        return ResponseEntity.ok(agentAccountService.getAgentWallet(agentId));
    }
}
