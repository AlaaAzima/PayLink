package com.example.paylink.AccountsAndWallet.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.paylink.AccountsAndWallet.dto.LedgerEntryResponse;
import com.example.paylink.AccountsAndWallet.dto.RecordLedgerEntryRequest;
import com.example.paylink.AccountsAndWallet.dto.WalletBalanceResponse;
import com.example.paylink.AccountsAndWallet.exception.AccountNotFoundException;
import com.example.paylink.AccountsAndWallet.exception.InvalidLedgerOperationException;
import com.example.paylink.AccountsAndWallet.model.Agent;
import com.example.paylink.AccountsAndWallet.model.Customer;
import com.example.paylink.AccountsAndWallet.model.LedgerEntry;
import com.example.paylink.AccountsAndWallet.model.LedgerEntryType;
import com.example.paylink.AccountsAndWallet.model.VerificationLevel;
import com.example.paylink.AccountsAndWallet.model.VerificationTier;
import com.example.paylink.AccountsAndWallet.model.Wallet;
import com.example.paylink.AccountsAndWallet.model.WalletOwnerType;
import com.example.paylink.AccountsAndWallet.repository.LedgerEntryRepository;
import com.example.paylink.AccountsAndWallet.repository.LedgerEntryRepository.EntryTypeTotal;
import com.example.paylink.AccountsAndWallet.repository.WalletRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class WalletLedgerServiceImplCoverageTest {

    @Mock
    private WalletRepository walletRepository;

    @Mock
    private LedgerEntryRepository ledgerEntryRepository;

    private WalletLedgerServiceImpl service;
    private Wallet customerWallet;
    private Wallet agentWallet;

    @BeforeEach
    void setUp() {
        service = new WalletLedgerServiceImpl(
                walletRepository, ledgerEntryRepository, new LedgerBalanceCalculator());

        Instant now = Instant.now();
        Customer customer = Customer.register(
                "01012345678",
                new VerificationLevel(VerificationTier.BASIC, new BigDecimal("5000.00")),
                now);
        customerWallet = Wallet.create("EGP", now);
        customer.assignWallet(customerWallet);

        Agent agent = Agent.register("TERM-001", "STANDARD", now);
        agentWallet = Wallet.create("EGP", now);
        agent.assignWallet(agentWallet);
    }

    @Test
    void shouldReturnHistoriesForCustomerAgentAndAuthorizedWallet() {
        when(walletRepository.findByWalletIdAndOwnerTypeAndOwnerId(
                "wallet-1", WalletOwnerType.CUSTOMER, "cust-1"))
                .thenReturn(Optional.of(customerWallet));
        when(walletRepository.findByCustomer_CustomerId("cust-1"))
                .thenReturn(Optional.of(customerWallet));
        when(walletRepository.findByAgent_AgentId("agent-1"))
                .thenReturn(Optional.of(agentWallet));
        when(ledgerEntryRepository.findByWallet_WalletIdOrderByOccurredAtAscEntryIdAsc(
                customerWallet.getWalletId()))
                .thenReturn(List.of(LedgerEntry.create(
                        customerWallet,
                        LedgerEntryType.TOP_UP,
                        new BigDecimal("100.00"),
                        "EGP",
                        null,
                        null,
                        "E-1",
                        "Top up",
                        Instant.parse("2026-12-15T10:00:00Z"))));
        when(ledgerEntryRepository.sumAmountsByEntryType(any()))
                .thenReturn(List.of(total(LedgerEntryType.TOP_UP, "100.00")));

        List<LedgerEntryResponse> byWallet =
                service.getAuthorizedWalletTransactionHistory("wallet-1", WalletOwnerType.CUSTOMER, "cust-1");
        List<LedgerEntryResponse> byCustomer = service.getCustomerTransactionHistory("cust-1");
        WalletBalanceResponse agentBalance = service.getAgentWalletBalance("agent-1");

        assertEquals(1, byWallet.size());
        assertEquals("E-1", byWallet.get(0).eventReference());
        assertEquals(1, byCustomer.size());
        assertEquals(WalletOwnerType.AGENT, agentBalance.ownerType());
        assertEquals(new BigDecimal("100.00"), agentBalance.availableBalance());
    }

    @Test
    void shouldThrowWhenHistoryWalletIsMissing() {
        when(walletRepository.findById("missing")).thenReturn(Optional.empty());
        when(walletRepository.findByCustomer_CustomerId("missing")).thenReturn(Optional.empty());
        when(walletRepository.findByAgent_AgentId("missing")).thenReturn(Optional.empty());

        assertThrows(AccountNotFoundException.class, () -> service.getWalletTransactionHistory("missing"));
        assertThrows(AccountNotFoundException.class, () -> service.getCustomerTransactionHistory("missing"));
        assertThrows(AccountNotFoundException.class, () -> service.getAgentWalletBalance("missing"));
        assertThrows(AccountNotFoundException.class,
                () -> service.getAuthorizedWalletBalance("w", WalletOwnerType.PLATFORM, "x"));
    }

    @Test
    void recordEntryShouldValidateRequestAndAmountCurrencyAndType() {
        assertThrows(NullPointerException.class, () -> service.recordEntry(null));

        when(walletRepository.findByIdForUpdate(customerWallet.getWalletId()))
                .thenReturn(Optional.of(customerWallet));

        assertThrows(InvalidLedgerOperationException.class,
                () -> service.recordEntry(new RecordLedgerEntryRequest(
                        customerWallet.getWalletId(), null, new BigDecimal("10.00"),
                        "EGP", null, null, "E-2", "bad type")));

        assertThrows(InvalidLedgerOperationException.class,
                () -> service.recordEntry(new RecordLedgerEntryRequest(
                        customerWallet.getWalletId(), LedgerEntryType.TOP_UP, new BigDecimal("0.00"),
                        "EGP", null, null, "E-3", "bad amount")));

        assertThrows(InvalidLedgerOperationException.class,
                () -> service.recordEntry(new RecordLedgerEntryRequest(
                        customerWallet.getWalletId(), LedgerEntryType.TOP_UP, new BigDecimal("10.00"),
                        " ", null, null, "E-4", "bad currency")));

        assertThrows(InvalidLedgerOperationException.class,
                () -> service.recordEntry(new RecordLedgerEntryRequest(
                        customerWallet.getWalletId(), LedgerEntryType.TOP_UP, new BigDecimal("10.00"),
                        "USD", null, null, "E-5", "mismatch currency")));

        assertThrows(InvalidLedgerOperationException.class,
                () -> service.recordEntry(new RecordLedgerEntryRequest(
                        customerWallet.getWalletId(), LedgerEntryType.TOP_UP, new BigDecimal("10.00"),
                        "EGP", null, null, " ", "missing ref")));

        verify(ledgerEntryRepository, never()).saveAndFlush(any());
    }

    @Test
    void shouldRejectUnsupportedOwnerTypeCombinations() {
        when(walletRepository.findByIdForUpdate(customerWallet.getWalletId()))
                .thenReturn(Optional.of(customerWallet));
        when(ledgerEntryRepository.findByEventReference(any())).thenReturn(Optional.empty());

        assertThrows(InvalidLedgerOperationException.class,
                () -> service.creditCommission(
                        customerWallet.getWalletId(), new BigDecimal("1.00"), "EGP",
                        "p1", "REF1", "COMM-BAD", "bad owner"));

        Wallet platformWallet = Wallet.createPlatformWallet("PAYLINK_REVENUE", "EGP", Instant.now());
        when(walletRepository.findByIdForUpdate(platformWallet.getWalletId()))
                .thenReturn(Optional.of(platformWallet));
        when(ledgerEntryRepository.findByEventReference("TOPUP-PLAT")).thenReturn(Optional.empty());
        assertThrows(InvalidLedgerOperationException.class,
                () -> service.creditTopUp(platformWallet.getWalletId(), new BigDecimal("1.00"), "EGP",
                        "TOPUP-PLAT", "bad owner"));
    }

    private EntryTypeTotal total(LedgerEntryType type, String amount) {
        return new EntryTypeTotal() {
            @Override
            public LedgerEntryType getEntryType() {
                return type;
            }

            @Override
            public BigDecimal getTotalAmount() {
                return new BigDecimal(amount);
            }
        };
    }
}
