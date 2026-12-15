package com.example.paylink.AccountsAndWallet.service;

import com.example.paylink.AccountsAndWallet.dto.AgentCashTopUpRequest;
import com.example.paylink.AccountsAndWallet.dto.CardTopUpRequest;
import com.example.paylink.AccountsAndWallet.dto.LedgerEntryResponse;
import com.example.paylink.AccountsAndWallet.dto.TopUpResponse;
import com.example.paylink.AccountsAndWallet.dto.WalletBalanceResponse;
import com.example.paylink.AccountsAndWallet.exception.AccountBlockedException;
import com.example.paylink.AccountsAndWallet.exception.AccountNotFoundException;
import com.example.paylink.AccountsAndWallet.exception.CardPaymentDeclinedException;
import com.example.paylink.AccountsAndWallet.exception.UnauthorizedWalletAccessException;
import com.example.paylink.AccountsAndWallet.model.Agent;
import com.example.paylink.AccountsAndWallet.model.Customer;
import com.example.paylink.AccountsAndWallet.model.Wallet;
import com.example.paylink.AccountsAndWallet.repository.AgentRepository;
import com.example.paylink.AccountsAndWallet.repository.CustomerRepository;
import com.example.paylink.AccountsAndWallet.repository.LedgerEntryRepository;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transactional top-up service supporting simulated payment cards and authorized agent cash
 * deposits while enforcing idempotency and account status checks.
 */
@Service
public class WalletTopUpServiceImpl implements WalletTopUpService {

    private static final String CHANNEL_SIMULATED_CARD = "SIMULATED_CARD";
    private static final String CHANNEL_AGENT_CASH = "AGENT_CASH";

    private final CustomerRepository customerRepository;
    private final AgentRepository agentRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final WalletLedgerService walletLedgerService;

    public WalletTopUpServiceImpl(
            CustomerRepository customerRepository,
            AgentRepository agentRepository,
            LedgerEntryRepository ledgerEntryRepository,
            WalletLedgerService walletLedgerService) {
        this.customerRepository = customerRepository;
        this.agentRepository = agentRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.walletLedgerService = walletLedgerService;
    }

    @Override
    @Transactional
    public TopUpResponse topUpBySimulatedCard(String customerId, CardTopUpRequest request) {
        Objects.requireNonNull(request, "Card top-up request must not be null");
        Customer customer = findActiveCustomerOrThrow(customerId);
        Wallet wallet = requireWallet(customer);

        String eventReference = "CARD_TOP_UP:" + request.idempotencyKey().trim();
        boolean alreadyCommitted = ledgerEntryRepository.findByEventReference(eventReference)
                .isPresent();
        if (!alreadyCommitted && isCardDeclined(request)) {
            throw new CardPaymentDeclinedException(
                    "Simulated card payment was declined; wallet balance unchanged");
        }

        String description = buildCardDescription(request);
        LedgerEntryResponse entry = walletLedgerService.creditTopUp(
                wallet.getWalletId(),
                request.amount(),
                request.currency(),
                eventReference,
                description);

        WalletBalanceResponse balance = walletLedgerService.getWalletBalance(wallet.getWalletId());
        return mapToTopUpResponse(
                entry, balance, customer.getCustomerId(), CHANNEL_SIMULATED_CARD, null);
    }

    @Override
    @Transactional
    public TopUpResponse topUpByAgentCash(
            String customerId, String agentId, AgentCashTopUpRequest request) {
        Objects.requireNonNull(request, "Agent cash top-up request must not be null");
        Agent agent = findAuthorizedActiveAgentOrThrow(agentId);
        Customer customer = findActiveCustomerOrThrow(customerId);
        Wallet wallet = requireWallet(customer);

        String eventReference = "AGENT_TOP_UP:" + request.idempotencyKey().trim();
        String description = buildAgentDescription(agent, request);
        LedgerEntryResponse entry = walletLedgerService.creditTopUp(
                wallet.getWalletId(),
                request.amount(),
                request.currency(),
                eventReference,
                description);

        WalletBalanceResponse balance = walletLedgerService.getWalletBalance(wallet.getWalletId());
        return mapToTopUpResponse(
                entry,
                balance,
                customer.getCustomerId(),
                CHANNEL_AGENT_CASH,
                agent.getAgentId());
    }

    private Customer findActiveCustomerOrThrow(String customerId) {
        Customer customer = customerRepository.findById(customerId)
                .orElseThrow(() -> new AccountNotFoundException(
                        "Customer not found with id: " + customerId));
        if (customer.isBlocked()) {
            throw new AccountBlockedException(
                    "Cannot top up wallet while customer account is blocked");
        }
        return customer;
    }

    private Agent findAuthorizedActiveAgentOrThrow(String agentId) {
        if (agentId == null || agentId.isBlank()) {
            throw new UnauthorizedWalletAccessException("Agent authorization header is required");
        }
        Agent agent = agentRepository.findById(agentId.trim())
                .orElseThrow(() -> new UnauthorizedWalletAccessException(
                        "Unauthorized agent id: " + agentId));
        if (!agent.isActive()) {
            throw new UnauthorizedWalletAccessException(
                    "Agent account is blocked and cannot process cash deposits");
        }
        return agent;
    }

    private Wallet requireWallet(Customer customer) {
        Wallet wallet = customer.getWallet();
        if (wallet == null) {
            throw new AccountNotFoundException(
                    "Wallet not found for customer: " + customer.getCustomerId());
        }
        return wallet;
    }

    private boolean isCardDeclined(CardTopUpRequest request) {
        return Boolean.TRUE.equals(request.simulateDecline())
                || "DECLINE".equalsIgnoreCase(request.cardToken().trim());
    }

    private String buildCardDescription(CardTopUpRequest request) {
        if (request.cardLastFour() != null && !request.cardLastFour().isBlank()) {
            return "Simulated card top-up (**** " + request.cardLastFour().trim() + ")";
        }
        return "Simulated card top-up";
    }

    private String buildAgentDescription(Agent agent, AgentCashTopUpRequest request) {
        String base = "Agent cash deposit via terminal " + agent.getTerminalId();
        if (request.notes() != null && !request.notes().isBlank()) {
            return base + " - " + request.notes().trim();
        }
        return base;
    }

    private TopUpResponse mapToTopUpResponse(
            LedgerEntryResponse entry,
            WalletBalanceResponse balance,
            String customerId,
            String channel,
            String agentId) {
        return new TopUpResponse(
                entry.entryId(),
                entry.walletId(),
                customerId,
                channel,
                agentId,
                entry.amount(),
                entry.currency(),
                balance.availableBalance(),
                balance.heldBalance(),
                balance.totalBalance(),
                entry.eventReference(),
                entry.occurredAt());
    }
}
