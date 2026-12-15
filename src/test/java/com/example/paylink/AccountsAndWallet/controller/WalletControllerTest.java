package com.example.paylink.AccountsAndWallet.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.paylink.AccountsAndWallet.dto.LedgerEntryResponse;
import com.example.paylink.AccountsAndWallet.dto.TopUpResponse;
import com.example.paylink.AccountsAndWallet.dto.WalletBalanceResponse;
import com.example.paylink.AccountsAndWallet.exception.AccountBlockedException;
import com.example.paylink.AccountsAndWallet.exception.AccountNotFoundException;
import com.example.paylink.AccountsAndWallet.exception.CardPaymentDeclinedException;
import com.example.paylink.AccountsAndWallet.exception.UnauthorizedWalletAccessException;
import com.example.paylink.AccountsAndWallet.model.LedgerEntryType;
import com.example.paylink.AccountsAndWallet.model.WalletOwnerType;
import com.example.paylink.AccountsAndWallet.service.WalletLedgerService;
import com.example.paylink.AccountsAndWallet.service.WalletTopUpService;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@WebMvcTest(WalletController.class)
class WalletControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private WalletLedgerService walletLedgerService;

    @MockitoBean
    private WalletTopUpService walletTopUpService;

    @Test
    void getWalletBalanceShouldReturn200WhenAuthorizedOwnerMatches() throws Exception {
        when(walletLedgerService.getAuthorizedWalletBalance(
                "wallet-1", WalletOwnerType.CUSTOMER, "cust-1"))
                .thenReturn(new WalletBalanceResponse(
                        "wallet-1",
                        WalletOwnerType.CUSTOMER,
                        "cust-1",
                        "EGP",
                        new BigDecimal("147.50"),
                        new BigDecimal("352.50"),
                        new BigDecimal("500.00"),
                        Instant.now()));

        mockMvc.perform(get("/api/wallets/wallet-1/balance")
                        .header("X-Customer-Id", "cust-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.walletId").value("wallet-1"))
                .andExpect(jsonPath("$.currency").value("EGP"))
                .andExpect(jsonPath("$.availableBalance").value(147.50))
                .andExpect(jsonPath("$.heldBalance").value(352.50))
                .andExpect(jsonPath("$.totalBalance").value(500.00));
    }

    @Test
    void walletIdEndpointsShouldReturnIdentical404ForUnauthorizedAndNonexistentWallets()
            throws Exception {
        when(walletLedgerService.getAuthorizedWalletBalance(
                "wallet-1", WalletOwnerType.CUSTOMER, "other-cust"))
                .thenThrow(new AccountNotFoundException("Wallet not found with id: wallet-1"));
        when(walletLedgerService.getAuthorizedWalletBalance(
                "wallet-missing", WalletOwnerType.CUSTOMER, "other-cust"))
                .thenThrow(new AccountNotFoundException(
                        "Wallet not found with id: wallet-missing"));
        when(walletLedgerService.getAuthorizedWalletTransactionHistory(
                "wallet-1", WalletOwnerType.CUSTOMER, "other-cust"))
                .thenThrow(new AccountNotFoundException("Wallet not found with id: wallet-1"));

        MvcResult missingHeaderResult = mockMvc.perform(get("/api/wallets/wallet-1/balance"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Wallet not found with id: wallet-1"))
                .andReturn();

        MvcResult nonOwnerResult = mockMvc.perform(get("/api/wallets/wallet-1/balance")
                        .header("X-Customer-Id", "other-cust"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Wallet not found with id: wallet-1"))
                .andReturn();

        assertEquals(
                missingHeaderResult.getResponse().getStatus(),
                nonOwnerResult.getResponse().getStatus());

        mockMvc.perform(get("/api/wallets/wallet-missing/balance")
                        .header("X-Customer-Id", "other-cust"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("Not Found"))
                .andExpect(jsonPath("$.message").value("Wallet not found with id: wallet-missing"));

        mockMvc.perform(get("/api/wallets/wallet-1/ledger")
                        .header("X-Customer-Id", "other-cust"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));

        mockMvc.perform(get("/api/wallets/customer/cust-1/ledger")
                        .header("X-Customer-Id", "other-cust"))
                .andExpect(status().isForbidden());
    }

    @Test
    void getWalletTransactionHistoryShouldReturnChronologicalEntries() throws Exception {
        when(walletLedgerService.getAuthorizedWalletTransactionHistory(
                "wallet-1", WalletOwnerType.CUSTOMER, "cust-1"))
                .thenReturn(List.of(
                        new LedgerEntryResponse(
                                "entry-1",
                                "wallet-1",
                                LedgerEntryType.TOP_UP,
                                new BigDecimal("500.00"),
                                "EGP",
                                null,
                                null,
                                "TOPUP-1",
                                "Card top up",
                                Instant.parse("2026-12-13T10:00:00Z")),
                        new LedgerEntryResponse(
                                "entry-2",
                                "wallet-1",
                                LedgerEntryType.HOLD,
                                new BigDecimal("352.50"),
                                "EGP",
                                "pay-1",
                                "PAY-REF-1",
                                "HOLD:PAY-REF-1",
                                "Hold for bill",
                                Instant.parse("2026-12-13T10:05:00Z"))));

        mockMvc.perform(get("/api/wallets/wallet-1/ledger")
                        .header("X-Customer-Id", "cust-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].entryType").value("TOP_UP"))
                .andExpect(jsonPath("$[1].entryType").value("HOLD"));
    }

    @Test
    void getCustomerAndAgentBalancesShouldReturn200And404WhenMissing() throws Exception {
        when(walletLedgerService.getCustomerWalletBalance("cust-1"))
                .thenReturn(new WalletBalanceResponse(
                        "wallet-1",
                        WalletOwnerType.CUSTOMER,
                        "cust-1",
                        "EGP",
                        new BigDecimal("0.00"),
                        new BigDecimal("0.00"),
                        new BigDecimal("0.00"),
                        Instant.now()));
        when(walletLedgerService.getAgentWalletBalance("missing"))
                .thenThrow(new AccountNotFoundException("Wallet not found for agent: missing"));

        mockMvc.perform(get("/api/wallets/customer/cust-1/balance")
                        .header("X-Customer-Id", "cust-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerType").value("CUSTOMER"));

        mockMvc.perform(get("/api/wallets/agent/missing/balance")
                        .header("X-Agent-Id", "missing"))
                .andExpect(status().isNotFound());
    }

    @Test
    void topUpBySimulatedCardShouldReturn201AndHandleDeclineOrValidation() throws Exception {
        when(walletTopUpService.topUpBySimulatedCard(eq("cust-1"), any()))
                .thenReturn(new TopUpResponse(
                        "entry-1",
                        "wallet-1",
                        "cust-1",
                        "SIMULATED_CARD",
                        null,
                        new BigDecimal("500.00"),
                        "EGP",
                        new BigDecimal("500.00"),
                        new BigDecimal("0.00"),
                        new BigDecimal("500.00"),
                        "CARD_TOP_UP:idem-1",
                        Instant.now()));

        mockMvc.perform(post("/api/wallets/customer/cust-1/top-up/card")
                        .header("X-Customer-Id", "cust-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 500.00,
                                  "currency": "EGP",
                                  "idempotencyKey": "idem-1",
                                  "cardToken": "tok_ok",
                                  "cardLastFour": "4242",
                                  "simulateDecline": false
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.channel").value("SIMULATED_CARD"))
                .andExpect(jsonPath("$.availableBalance").value(500.00));

        when(walletTopUpService.topUpBySimulatedCard(eq("cust-2"), any()))
                .thenThrow(new CardPaymentDeclinedException("Card declined"));

        mockMvc.perform(post("/api/wallets/customer/cust-2/top-up/card")
                        .header("X-Customer-Id", "cust-2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 500.00,
                                  "currency": "EGP",
                                  "idempotencyKey": "idem-2",
                                  "cardToken": "DECLINE",
                                  "cardLastFour": "0000",
                                  "simulateDecline": true
                                }
                                """))
                .andExpect(status().isPaymentRequired());

        mockMvc.perform(post("/api/wallets/customer/cust-1/top-up/card")
                        .header("X-Customer-Id", "cust-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 0.00,
                                  "currency": "EGP",
                                  "idempotencyKey": "idem-zero",
                                  "cardToken": "tok_ok"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.amount").exists());
    }

    @Test
    void topUpByAgentCashShouldReturn201AndHandleAuthAndBlockedCustomer() throws Exception {
        when(walletTopUpService.topUpByAgentCash(eq("cust-1"), eq("agent-1"), any()))
                .thenReturn(new TopUpResponse(
                        "entry-2",
                        "wallet-1",
                        "cust-1",
                        "AGENT_CASH",
                        "agent-1",
                        new BigDecimal("250.00"),
                        "EGP",
                        new BigDecimal("250.00"),
                        new BigDecimal("0.00"),
                        new BigDecimal("250.00"),
                        "AGENT_TOP_UP:cash-1",
                        Instant.now()));

        mockMvc.perform(post("/api/wallets/customer/cust-1/top-up/agent-cash")
                        .header("X-Agent-Id", "agent-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 250.00,
                                  "currency": "EGP",
                                  "idempotencyKey": "cash-1",
                                  "notes": "Cash deposit"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.channel").value("AGENT_CASH"))
                .andExpect(jsonPath("$.agentId").value("agent-1"));

        when(walletTopUpService.topUpByAgentCash(eq("cust-1"), eq("bad-agent"), any()))
                .thenThrow(new UnauthorizedWalletAccessException("Unauthorized agent"));

        mockMvc.perform(post("/api/wallets/customer/cust-1/top-up/agent-cash")
                        .header("X-Agent-Id", "bad-agent")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 250.00,
                                  "currency": "EGP",
                                  "idempotencyKey": "cash-2"
                                }
                                """))
                .andExpect(status().isForbidden());

        when(walletTopUpService.topUpByAgentCash(eq("cust-blocked"), eq("agent-1"), any()))
                .thenThrow(new AccountBlockedException("Customer is blocked"));

        mockMvc.perform(post("/api/wallets/customer/cust-blocked/top-up/agent-cash")
                        .header("X-Agent-Id", "agent-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 250.00,
                                  "currency": "EGP",
                                  "idempotencyKey": "cash-3"
                                }
                                """))
                .andExpect(status().isConflict());
    }

    @Test
    void exceptionHandlerShouldSanitizeMalformedJsonAndUnexpectedInternalErrors()
            throws Exception {
        mockMvc.perform(post("/api/wallets/customer/cust-1/top-up/card")
                        .header("X-Customer-Id", "cust-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Malformed or unreadable JSON request body"))
                .andExpect(content().string(not(containsString("Jackson"))))
                .andExpect(content().string(not(containsString("JsonParseException"))));

        when(walletLedgerService.getCustomerWalletBalance("cust-boom"))
                .thenThrow(new IllegalStateException(
                        "SELECT * FROM ledger_entries failed at SQL Server constraint xyz"));

        mockMvc.perform(get("/api/wallets/customer/cust-boom/balance")
                        .header("X-Customer-Id", "cust-boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.message")
                        .value("An unexpected internal error occurred"))
                .andExpect(content().string(not(containsString("SELECT"))))
                .andExpect(content().string(not(containsString("SQL Server"))));
    }

    @Test
    void exceptionHandlerShouldPreserveSpringMvcMethodNotAllowedAndUnsupportedMediaType()
            throws Exception {
        mockMvc.perform(delete("/api/wallets/wallet-1/balance")
                        .header("X-Customer-Id", "cust-1"))
                .andExpect(status().isMethodNotAllowed());

        mockMvc.perform(post("/api/wallets/customer/cust-1/top-up/card")
                        .header("X-Customer-Id", "cust-1")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("plain text payload"))
                .andExpect(status().isUnsupportedMediaType());
    }
}
