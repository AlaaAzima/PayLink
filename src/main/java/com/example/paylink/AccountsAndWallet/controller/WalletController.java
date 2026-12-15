package com.example.paylink.AccountsAndWallet.controller;

import com.example.paylink.AccountsAndWallet.dto.AgentCashTopUpRequest;
import com.example.paylink.AccountsAndWallet.dto.CardTopUpRequest;
import com.example.paylink.AccountsAndWallet.dto.LedgerEntryResponse;
import com.example.paylink.AccountsAndWallet.dto.TopUpResponse;
import com.example.paylink.AccountsAndWallet.dto.WalletBalanceResponse;
import com.example.paylink.AccountsAndWallet.exception.AccountNotFoundException;
import com.example.paylink.AccountsAndWallet.exception.UnauthorizedWalletAccessException;
import com.example.paylink.AccountsAndWallet.model.WalletOwnerType;
import com.example.paylink.AccountsAndWallet.service.WalletLedgerService;
import com.example.paylink.AccountsAndWallet.service.WalletTopUpService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing wallet top-ups (US-4), derived balances, and chronological ledger
 * transaction history (US-3) with caller ownership authorization.
 */
@RestController
@RequestMapping("/api/wallets")
public class WalletController {

    private static final String HEADER_CUSTOMER_ID = "X-Customer-Id";
    private static final String HEADER_AGENT_ID = "X-Agent-Id";

    private final WalletLedgerService walletLedgerService;
    private final WalletTopUpService walletTopUpService;

    public WalletController(
            WalletLedgerService walletLedgerService,
            WalletTopUpService walletTopUpService) {
        this.walletLedgerService = walletLedgerService;
        this.walletTopUpService = walletTopUpService;
    }

    @GetMapping("/{walletId}/balance")
    public ResponseEntity<WalletBalanceResponse> getWalletBalance(
            @PathVariable String walletId,
            @RequestHeader(value = HEADER_CUSTOMER_ID, required = false) String callerCustomerId,
            @RequestHeader(value = HEADER_AGENT_ID, required = false) String callerAgentId) {
        CallerIdentity caller = resolveWalletCallerOrThrowNotFound(
                walletId, callerCustomerId, callerAgentId);
        return ResponseEntity.ok(
                walletLedgerService.getAuthorizedWalletBalance(
                        walletId, caller.ownerType(), caller.ownerId()));
    }

    @GetMapping("/{walletId}/ledger")
    public ResponseEntity<List<LedgerEntryResponse>> getWalletTransactionHistory(
            @PathVariable String walletId,
            @RequestHeader(value = HEADER_CUSTOMER_ID, required = false) String callerCustomerId,
            @RequestHeader(value = HEADER_AGENT_ID, required = false) String callerAgentId) {
        CallerIdentity caller = resolveWalletCallerOrThrowNotFound(
                walletId, callerCustomerId, callerAgentId);
        return ResponseEntity.ok(
                walletLedgerService.getAuthorizedWalletTransactionHistory(
                        walletId, caller.ownerType(), caller.ownerId()));
    }

    @GetMapping("/customer/{customerId}/balance")
    public ResponseEntity<WalletBalanceResponse> getCustomerWalletBalance(
            @PathVariable String customerId,
            @RequestHeader(value = HEADER_CUSTOMER_ID, required = false) String callerCustomerId) {
        authorizeCustomerCaller(customerId, callerCustomerId);
        return ResponseEntity.ok(walletLedgerService.getCustomerWalletBalance(customerId));
    }

    @GetMapping("/customer/{customerId}/ledger")
    public ResponseEntity<List<LedgerEntryResponse>> getCustomerTransactionHistory(
            @PathVariable String customerId,
            @RequestHeader(value = HEADER_CUSTOMER_ID, required = false) String callerCustomerId) {
        authorizeCustomerCaller(customerId, callerCustomerId);
        return ResponseEntity.ok(walletLedgerService.getCustomerTransactionHistory(customerId));
    }

    @GetMapping("/agent/{agentId}/balance")
    public ResponseEntity<WalletBalanceResponse> getAgentWalletBalance(
            @PathVariable String agentId,
            @RequestHeader(value = HEADER_AGENT_ID, required = false) String callerAgentId) {
        authorizeAgentCaller(agentId, callerAgentId);
        return ResponseEntity.ok(walletLedgerService.getAgentWalletBalance(agentId));
    }

    @PostMapping("/customer/{customerId}/top-up/card")
    public ResponseEntity<TopUpResponse> topUpBySimulatedCard(
            @PathVariable String customerId,
            @RequestHeader(value = HEADER_CUSTOMER_ID, required = false) String callerCustomerId,
            @Valid @RequestBody CardTopUpRequest request) {
        authorizeCustomerCaller(customerId, callerCustomerId);
        TopUpResponse response = walletTopUpService.topUpBySimulatedCard(customerId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/customer/{customerId}/top-up/agent-cash")
    public ResponseEntity<TopUpResponse> topUpByAgentCash(
            @PathVariable String customerId,
            @RequestHeader(value = HEADER_AGENT_ID, required = false) String callerAgentId,
            @Valid @RequestBody AgentCashTopUpRequest request) {
        TopUpResponse response =
                walletTopUpService.topUpByAgentCash(customerId, callerAgentId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    private CallerIdentity resolveWalletCallerOrThrowNotFound(
            String walletId, String callerCustomerId, String callerAgentId) {
        boolean hasCustomer = callerCustomerId != null && !callerCustomerId.isBlank();
        boolean hasAgent = callerAgentId != null && !callerAgentId.isBlank();
        if (hasCustomer == hasAgent) {
            throw new AccountNotFoundException("Wallet not found with id: " + walletId);
        }
        if (hasCustomer) {
            return new CallerIdentity(WalletOwnerType.CUSTOMER, callerCustomerId.trim());
        }
        return new CallerIdentity(WalletOwnerType.AGENT, callerAgentId.trim());
    }

    private void authorizeCustomerCaller(String targetCustomerId, String callerCustomerId) {
        if (callerCustomerId == null
                || callerCustomerId.isBlank()
                || !callerCustomerId.trim().equals(targetCustomerId)) {
            throw new UnauthorizedWalletAccessException(
                    "Customer is only authorized to access their own wallet");
        }
    }

    private void authorizeAgentCaller(String targetAgentId, String callerAgentId) {
        if (callerAgentId == null
                || callerAgentId.isBlank()
                || !callerAgentId.trim().equals(targetAgentId)) {
            throw new UnauthorizedWalletAccessException(
                    "Agent is only authorized to access their own wallet");
        }
    }

    private record CallerIdentity(WalletOwnerType ownerType, String ownerId) {
    }
}
