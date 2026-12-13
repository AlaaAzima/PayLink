package com.example.paylink.AccountsAndWallet.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.paylink.AccountsAndWallet.dto.AgentCashTopUpRequest;
import com.example.paylink.AccountsAndWallet.dto.CardTopUpRequest;
import com.example.paylink.AccountsAndWallet.dto.LedgerEntryResponse;
import com.example.paylink.AccountsAndWallet.dto.TopUpResponse;
import com.example.paylink.AccountsAndWallet.dto.WalletBalanceResponse;
import com.example.paylink.AccountsAndWallet.exception.AccountBlockedException;
import com.example.paylink.AccountsAndWallet.exception.CardPaymentDeclinedException;
import com.example.paylink.AccountsAndWallet.exception.UnauthorizedWalletAccessException;
import com.example.paylink.AccountsAndWallet.model.Agent;
import com.example.paylink.AccountsAndWallet.model.Customer;
import com.example.paylink.AccountsAndWallet.model.LedgerEntryType;
import com.example.paylink.AccountsAndWallet.model.VerificationLevel;
import com.example.paylink.AccountsAndWallet.model.VerificationTier;
import com.example.paylink.AccountsAndWallet.model.Wallet;
import com.example.paylink.AccountsAndWallet.model.WalletOwnerType;
import com.example.paylink.AccountsAndWallet.repository.AgentRepository;
import com.example.paylink.AccountsAndWallet.repository.CustomerRepository;
import com.example.paylink.AccountsAndWallet.repository.LedgerEntryRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WalletTopUpServiceImplTest {

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private AgentRepository agentRepository;

    @Mock
    private LedgerEntryRepository ledgerEntryRepository;

    @Mock
    private WalletLedgerService walletLedgerService;

    private WalletTopUpServiceImpl service;
    private Customer activeCustomer;
    private Wallet customerWallet;
    private Agent activeAgent;

    @BeforeEach
    void setUp() {
        service = new WalletTopUpServiceImpl(
                customerRepository,
                agentRepository,
                ledgerEntryRepository,
                walletLedgerService);

        Instant now = Instant.now();
        activeCustomer = Customer.register(
                "01012345678",
                new VerificationLevel(VerificationTier.BASIC, new BigDecimal("5000.00")),
                now);
        customerWallet = Wallet.create("EGP", now);
        activeCustomer.assignWallet(customerWallet);

        activeAgent = Agent.register("TERM-100", "STANDARD", now);
        activeAgent.assignWallet(Wallet.create("EGP", now));
    }

    @Test
    void topUpBySimulatedCardShouldCreditWalletWhenApproved() {
        when(customerRepository.findById(activeCustomer.getCustomerId()))
                .thenReturn(Optional.of(activeCustomer));
        when(ledgerEntryRepository.findByEventReference("CARD_TOP_UP:idem-1"))
                .thenReturn(Optional.empty());
        when(walletLedgerService.creditTopUp(
                eq(customerWallet.getWalletId()),
                eq(new BigDecimal("500.00")),
                eq("EGP"),
                eq("CARD_TOP_UP:idem-1"),
                any()))
                .thenReturn(new LedgerEntryResponse(
                        "entry-1",
                        customerWallet.getWalletId(),
                        LedgerEntryType.TOP_UP,
                        new BigDecimal("500.00"),
                        "EGP",
                        null,
                        null,
                        "CARD_TOP_UP:idem-1",
                        "Simulated card top-up (**** 4242)",
                        Instant.now()));
        when(walletLedgerService.getWalletBalance(customerWallet.getWalletId()))
                .thenReturn(new WalletBalanceResponse(
                        customerWallet.getWalletId(),
                        WalletOwnerType.CUSTOMER,
                        activeCustomer.getCustomerId(),
                        "EGP",
                        new BigDecimal("500.00"),
                        new BigDecimal("0.00"),
                        new BigDecimal("500.00"),
                        Instant.now()));

        TopUpResponse response = service.topUpBySimulatedCard(
                activeCustomer.getCustomerId(),
                new CardTopUpRequest(
                        new BigDecimal("500.00"),
                        "EGP",
                        "idem-1",
                        "tok_visa_ok",
                        "4242",
                        false));

        assertEquals("SIMULATED_CARD", response.channel());
        assertEquals(new BigDecimal("500.00"), response.availableBalance());
    }

    @Test
    void topUpBySimulatedCardShouldRejectDeclinedCardWithoutCreditingLedger() {
        when(customerRepository.findById(activeCustomer.getCustomerId()))
                .thenReturn(Optional.of(activeCustomer));
        when(ledgerEntryRepository.findByEventReference("CARD_TOP_UP:idem-decline"))
                .thenReturn(Optional.empty());

        assertThrows(
                CardPaymentDeclinedException.class,
                () -> service.topUpBySimulatedCard(
                        activeCustomer.getCustomerId(),
                        new CardTopUpRequest(
                                new BigDecimal("500.00"),
                                "EGP",
                                "idem-decline",
                                "DECLINE",
                                "0000",
                                false)));

        verify(walletLedgerService, never()).creditTopUp(any(), any(), any(), any(), any());
    }

    @Test
    void topUpBySimulatedCardShouldRejectBlockedCustomer() {
        activeCustomer.block("Fraud lock", null);
        when(customerRepository.findById(activeCustomer.getCustomerId()))
                .thenReturn(Optional.of(activeCustomer));

        assertThrows(
                AccountBlockedException.class,
                () -> service.topUpBySimulatedCard(
                        activeCustomer.getCustomerId(),
                        new CardTopUpRequest(
                                new BigDecimal("100.00"),
                                "EGP",
                                "idem-blocked",
                                "tok_ok",
                                "1111",
                                false)));

        verify(walletLedgerService, never()).creditTopUp(any(), any(), any(), any(), any());
    }

    @Test
    void topUpByAgentCashShouldCreditCustomerWhenAgentAndCustomerActive() {
        when(agentRepository.findById(activeAgent.getAgentId()))
                .thenReturn(Optional.of(activeAgent));
        when(customerRepository.findById(activeCustomer.getCustomerId()))
                .thenReturn(Optional.of(activeCustomer));
        when(walletLedgerService.creditTopUp(
                eq(customerWallet.getWalletId()),
                eq(new BigDecimal("300.00")),
                eq("EGP"),
                eq("AGENT_TOP_UP:cash-1"),
                any()))
                .thenReturn(new LedgerEntryResponse(
                        "entry-2",
                        customerWallet.getWalletId(),
                        LedgerEntryType.TOP_UP,
                        new BigDecimal("300.00"),
                        "EGP",
                        null,
                        null,
                        "AGENT_TOP_UP:cash-1",
                        "Agent cash deposit",
                        Instant.now()));
        when(walletLedgerService.getWalletBalance(customerWallet.getWalletId()))
                .thenReturn(new WalletBalanceResponse(
                        customerWallet.getWalletId(),
                        WalletOwnerType.CUSTOMER,
                        activeCustomer.getCustomerId(),
                        "EGP",
                        new BigDecimal("300.00"),
                        new BigDecimal("0.00"),
                        new BigDecimal("300.00"),
                        Instant.now()));

        TopUpResponse response = service.topUpByAgentCash(
                activeCustomer.getCustomerId(),
                activeAgent.getAgentId(),
                new AgentCashTopUpRequest(
                        new BigDecimal("300.00"), "EGP", "cash-1", "Counter deposit"));

        assertEquals("AGENT_CASH", response.channel());
        assertEquals(activeAgent.getAgentId(), response.agentId());
        assertEquals(new BigDecimal("300.00"), response.availableBalance());
    }

    @Test
    void topUpByAgentCashShouldRejectBlockedOrMissingAgent() {
        activeAgent.block(null);
        when(agentRepository.findById(activeAgent.getAgentId()))
                .thenReturn(Optional.of(activeAgent));

        assertThrows(
                UnauthorizedWalletAccessException.class,
                () -> service.topUpByAgentCash(
                        activeCustomer.getCustomerId(),
                        activeAgent.getAgentId(),
                        new AgentCashTopUpRequest(
                                new BigDecimal("100.00"), "EGP", "cash-2", null)));

        verify(walletLedgerService, never()).creditTopUp(any(), any(), any(), any(), any());
    }
}
