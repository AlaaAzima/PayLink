package com.example.paylink.AccountsAndWallet.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.paylink.AccountsAndWallet.config.PlatformWalletInitializer;
import com.example.paylink.AccountsAndWallet.dto.LedgerEntryResponse;
import com.example.paylink.AccountsAndWallet.dto.WalletBalanceResponse;
import com.example.paylink.AccountsAndWallet.exception.DuplicateLedgerEntryException;
import com.example.paylink.AccountsAndWallet.exception.InsufficientBalanceException;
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
class WalletLedgerServiceImplTest {

    @Mock
    private WalletRepository walletRepository;

    @Mock
    private LedgerEntryRepository ledgerEntryRepository;

    private WalletLedgerServiceImpl service;
    private Wallet customerWallet;
    private Wallet agentWallet;
    private Wallet platformWallet;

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

        platformWallet = Wallet.createPlatformWallet("PAYLINK_REVENUE", "EGP", now);
    }

    @Test
    void placeHoldShouldRejectWhenAvailableBalanceIsInsufficient() {
        when(walletRepository.findByIdForUpdate(customerWallet.getWalletId()))
                .thenReturn(Optional.of(customerWallet));
        when(ledgerEntryRepository.findByEventReference("HOLD:PAY-1"))
                .thenReturn(Optional.empty());
        when(ledgerEntryRepository.sumAmountsByEntryType(customerWallet.getWalletId()))
                .thenReturn(List.of(total(LedgerEntryType.TOP_UP, "100.00")));

        assertThrows(
                InsufficientBalanceException.class,
                () -> service.placeHold(
                        customerWallet.getWalletId(),
                        new BigDecimal("150.00"),
                        "EGP",
                        "pay-1",
                        "PAY-1",
                        "HOLD:PAY-1",
                        "Bill hold"));

        verify(ledgerEntryRepository, never()).saveAndFlush(any());
    }

    @Test
    void finalizeHoldShouldRejectWhenHeldBalanceIsInsufficient() {
        when(walletRepository.findByIdForUpdate(customerWallet.getWalletId()))
                .thenReturn(Optional.of(customerWallet));
        when(ledgerEntryRepository.findByEventReference("FINAL:PAY-1"))
                .thenReturn(Optional.empty());
        when(ledgerEntryRepository.sumAmountsByEntryType(customerWallet.getWalletId()))
                .thenReturn(List.of(total(LedgerEntryType.HOLD, "50.00")));

        assertThrows(
                InsufficientBalanceException.class,
                () -> service.finalizeHold(
                        customerWallet.getWalletId(),
                        new BigDecimal("100.00"),
                        "EGP",
                        "pay-1",
                        "PAY-1",
                        "FINAL:PAY-1",
                        "Finalize hold"));

        verify(ledgerEntryRepository, never()).saveAndFlush(any());
    }

    @Test
    void recordEntryShouldReplayIdempotentlyWhenEventReferenceMatches() {
        LedgerEntry existing = LedgerEntry.create(
                customerWallet,
                LedgerEntryType.TOP_UP,
                new BigDecimal("500.00"),
                "EGP",
                null,
                null,
                "TOPUP-1",
                "Card top up",
                Instant.now());

        when(walletRepository.findByIdForUpdate(customerWallet.getWalletId()))
                .thenReturn(Optional.of(customerWallet));
        when(ledgerEntryRepository.findByEventReference("TOPUP-1"))
                .thenReturn(Optional.of(existing));

        LedgerEntryResponse replay = service.creditTopUp(
                customerWallet.getWalletId(),
                new BigDecimal("500.00"),
                "EGP",
                "TOPUP-1",
                "Card top up");

        assertEquals(existing.getEntryId(), replay.entryId());
        verify(ledgerEntryRepository, never()).saveAndFlush(any());
    }

    @Test
    void recordEntryShouldRejectDuplicateEventReferenceWithDifferentAmount() {
        LedgerEntry existing = LedgerEntry.create(
                customerWallet,
                LedgerEntryType.TOP_UP,
                new BigDecimal("500.00"),
                "EGP",
                null,
                null,
                "TOPUP-1",
                "Card top up",
                Instant.now());

        when(walletRepository.findByIdForUpdate(customerWallet.getWalletId()))
                .thenReturn(Optional.of(customerWallet));
        when(ledgerEntryRepository.findByEventReference("TOPUP-1"))
                .thenReturn(Optional.of(existing));

        assertThrows(
                DuplicateLedgerEntryException.class,
                () -> service.creditTopUp(
                        customerWallet.getWalletId(),
                        new BigDecimal("250.00"),
                        "EGP",
                        "TOPUP-1",
                        "Conflicting amount"));
    }

    @Test
    void recordEntryShouldEnforceWalletOwnerTypeCompatibility() {
        when(walletRepository.findByIdForUpdate(customerWallet.getWalletId()))
                .thenReturn(Optional.of(customerWallet));
        when(ledgerEntryRepository.findByEventReference("COMM-1"))
                .thenReturn(Optional.empty());

        assertThrows(
                InvalidLedgerOperationException.class,
                () -> service.creditCommission(
                        customerWallet.getWalletId(),
                        new BigDecimal("1.00"),
                        "EGP",
                        "pay-1",
                        "PAY-1",
                        "COMM-1",
                        "Invalid customer commission"));
    }

    @Test
    void creditPlatformFeeAndBalanceShouldUsePlatformWallet() {
        when(walletRepository.findByOwnerForUpdate(
                WalletOwnerType.PLATFORM,
                PlatformWalletInitializer.PAYLINK_REVENUE_SYSTEM_CODE))
                .thenReturn(Optional.of(platformWallet));
        when(ledgerEntryRepository.findByEventReference("FEE:PAY-1"))
                .thenReturn(Optional.empty());
        when(ledgerEntryRepository.saveAndFlush(any(LedgerEntry.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        when(walletRepository.findByOwnerTypeAndOwnerId(
                WalletOwnerType.PLATFORM,
                PlatformWalletInitializer.PAYLINK_REVENUE_SYSTEM_CODE))
                .thenReturn(Optional.of(platformWallet));
        when(ledgerEntryRepository.sumAmountsByEntryType(platformWallet.getWalletId()))
                .thenReturn(List.of(total(LedgerEntryType.FEE_CREDIT, "1.50")));

        LedgerEntryResponse feeEntry = service.creditPlatformFee(
                new BigDecimal("1.50"),
                "EGP",
                "pay-1",
                "PAY-1",
                "FEE:PAY-1",
                "Platform fee");

        WalletBalanceResponse platformBalance = service.getPlatformWalletBalance();

        assertEquals(LedgerEntryType.FEE_CREDIT, feeEntry.entryType());
        assertEquals(new BigDecimal("1.50"), platformBalance.availableBalance());
        assertEquals(new BigDecimal("0.00"), platformBalance.heldBalance());
    }

    @Test
    void clawbackCommissionShouldAllowNegativeAgentBalance() {
        when(walletRepository.findByIdForUpdate(agentWallet.getWalletId()))
                .thenReturn(Optional.of(agentWallet));
        when(ledgerEntryRepository.findByEventReference("CLAWBACK:PAY-1"))
                .thenReturn(Optional.empty());
        when(ledgerEntryRepository.saveAndFlush(any(LedgerEntry.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        LedgerEntryResponse clawback = service.clawbackCommission(
                agentWallet.getWalletId(),
                new BigDecimal("1.00"),
                "EGP",
                "pay-1",
                "PAY-1",
                "CLAWBACK:PAY-1",
                "FR-27 clawback");

        assertEquals(LedgerEntryType.COMMISSION_CLAWBACK, clawback.entryType());
        assertEquals(new BigDecimal("1.00"), clawback.amount());
    }

    @Test
    void placeHoldShouldRejectMissingPaymentReference() {
        when(walletRepository.findByIdForUpdate(customerWallet.getWalletId()))
                .thenReturn(Optional.of(customerWallet));

        assertThrows(
                InvalidLedgerOperationException.class,
                () -> service.placeHold(
                        customerWallet.getWalletId(),
                        new BigDecimal("100.00"),
                        "EGP",
                        null,
                        "   ",
                        "HOLD:NO-REF",
                        "Missing payment reference"));

        verify(ledgerEntryRepository, never()).saveAndFlush(any());
    }

    @Test
    void releaseHoldShouldRejectConsumingAnotherPaymentsHold() {
        when(walletRepository.findByIdForUpdate(customerWallet.getWalletId()))
                .thenReturn(Optional.of(customerWallet));
        when(ledgerEntryRepository.findByEventReference("REL:PAY-2"))
                .thenReturn(Optional.empty());
        when(ledgerEntryRepository.sumAmountsByEntryType(customerWallet.getWalletId()))
                .thenReturn(List.of(total(LedgerEntryType.HOLD, "200.00")));
        when(ledgerEntryRepository.sumAmountsByEntryTypeForPayment(
                customerWallet.getWalletId(), "PAY-2"))
                .thenReturn(List.of());

        assertThrows(
                InsufficientBalanceException.class,
                () -> service.releaseHold(
                        customerWallet.getWalletId(),
                        new BigDecimal("100.00"),
                        "EGP",
                        "pay-2",
                        "PAY-2",
                        "REL:PAY-2",
                        "Release non-existent hold for PAY-2"));

        verify(ledgerEntryRepository, never()).saveAndFlush(any());
    }

    @Test
    void finalizeHoldShouldRejectAmountExceedingPaymentRemainingHold() {
        when(walletRepository.findByIdForUpdate(customerWallet.getWalletId()))
                .thenReturn(Optional.of(customerWallet));
        when(ledgerEntryRepository.findByEventReference("FINAL:PAY-1:2"))
                .thenReturn(Optional.empty());
        when(ledgerEntryRepository.sumAmountsByEntryType(customerWallet.getWalletId()))
                .thenReturn(List.of(
                        total(LedgerEntryType.HOLD, "300.00"),
                        total(LedgerEntryType.FINAL_CHARGE, "60.00")));
        when(ledgerEntryRepository.sumAmountsByEntryTypeForPayment(
                customerWallet.getWalletId(), "PAY-1"))
                .thenReturn(List.of(
                        total(LedgerEntryType.HOLD, "100.00"),
                        total(LedgerEntryType.FINAL_CHARGE, "60.00")));

        assertThrows(
                InsufficientBalanceException.class,
                () -> service.finalizeHold(
                        customerWallet.getWalletId(),
                        new BigDecimal("40.01"),
                        "EGP",
                        "pay-1",
                        "PAY-1",
                        "FINAL:PAY-1:2",
                        "Over-finalize PAY-1"));

        verify(ledgerEntryRepository, never()).saveAndFlush(any());
    }

    @Test
    void refundCompletedPaymentShouldRejectMissingPaymentReferenceOrNoFinalCharge() {
        when(walletRepository.findByIdForUpdate(customerWallet.getWalletId()))
                .thenReturn(Optional.of(customerWallet));

        assertThrows(
                InvalidLedgerOperationException.class,
                () -> service.refundCompletedPayment(
                        customerWallet.getWalletId(),
                        new BigDecimal("50.00"),
                        "EGP",
                        "pay-1",
                        " ",
                        "REF:NO-REF",
                        "Missing payment reference"));

        when(ledgerEntryRepository.findByEventReference("REF:NO-CHARGE"))
                .thenReturn(Optional.empty());
        when(ledgerEntryRepository.sumAmountsByEntryTypeForPayment(
                customerWallet.getWalletId(), "PAY-NO-CHARGE"))
                .thenReturn(List.of(total(LedgerEntryType.HOLD, "100.00")));

        assertThrows(
                InvalidLedgerOperationException.class,
                () -> service.refundCompletedPayment(
                        customerWallet.getWalletId(),
                        new BigDecimal("50.00"),
                        "EGP",
                        "pay-1",
                        "PAY-NO-CHARGE",
                        "REF:NO-CHARGE",
                        "Refund without final charge"));

        verify(ledgerEntryRepository, never()).saveAndFlush(any());
    }

    @Test
    void refundCompletedPaymentShouldRejectAmountExceedingRemainingRefundable() {
        when(walletRepository.findByIdForUpdate(customerWallet.getWalletId()))
                .thenReturn(Optional.of(customerWallet));
        when(ledgerEntryRepository.findByEventReference("REF:OVER"))
                .thenReturn(Optional.empty());
        when(ledgerEntryRepository.sumAmountsByEntryTypeForPayment(
                customerWallet.getWalletId(), "PAY-1"))
                .thenReturn(List.of(
                        total(LedgerEntryType.FINAL_CHARGE, "352.50"),
                        total(LedgerEntryType.REFUND, "200.00")));

        assertThrows(
                InvalidLedgerOperationException.class,
                () -> service.refundCompletedPayment(
                        customerWallet.getWalletId(),
                        new BigDecimal("152.51"),
                        "EGP",
                        "pay-1",
                        "PAY-1",
                        "REF:OVER",
                        "Over-refund PAY-1"));

        verify(ledgerEntryRepository, never()).saveAndFlush(any());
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
