package com.example.paylink.AccountsAndWallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.paylink.AccountsAndWallet.dto.AgentResponse;
import com.example.paylink.AccountsAndWallet.dto.CustomerResponse;
import com.example.paylink.AccountsAndWallet.dto.LedgerEntryResponse;
import com.example.paylink.AccountsAndWallet.dto.RegisterAgentRequest;
import com.example.paylink.AccountsAndWallet.dto.RegisterCustomerRequest;
import com.example.paylink.AccountsAndWallet.dto.WalletBalanceResponse;
import com.example.paylink.AccountsAndWallet.exception.InsufficientBalanceException;
import com.example.paylink.AccountsAndWallet.model.LedgerEntry;
import com.example.paylink.AccountsAndWallet.model.LedgerEntryType;
import com.example.paylink.AccountsAndWallet.model.VerificationTier;
import com.example.paylink.AccountsAndWallet.service.AgentAccountService;
import com.example.paylink.AccountsAndWallet.service.CustomerAccountService;
import com.example.paylink.AccountsAndWallet.service.WalletLedgerService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

@SpringBootTest
@ActiveProfiles("test")
class WalletLedgerIntegrationTest {

    @Autowired
    private CustomerAccountService customerAccountService;

    @Autowired
    private AgentAccountService agentAccountService;

    @Autowired
    private WalletLedgerService walletLedgerService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void fullPaymentCompletionAndFr27RefundLifecycleShouldDeriveExactBalances() {
        CustomerResponse customer = customerAccountService.registerCustomer(
                new RegisterCustomerRequest("sara-" + UUID.randomUUID() + "@paylink.eg"));
        AgentResponse agent = agentAccountService.registerAgent(
                new RegisterAgentRequest("TERM-" + UUID.randomUUID(), "STANDARD"));

        String customerWalletId = customer.walletId();
        String agentWalletId = agent.walletId();

        WalletBalanceResponse initialBalance =
                walletLedgerService.getCustomerWalletBalance(customer.customerId());
        assertEquals(new BigDecimal("0.00"), initialBalance.availableBalance());
        assertEquals(new BigDecimal("0.00"), initialBalance.heldBalance());
        assertEquals("EGP", initialBalance.currency());

        String suffix = UUID.randomUUID().toString();
        walletLedgerService.creditTopUp(
                customerWalletId,
                new BigDecimal("500.00"),
                "EGP",
                "TOPUP-" + suffix,
                "Simulated card top-up");

        walletLedgerService.placeHold(
                customerWalletId,
                new BigDecimal("352.50"),
                "EGP",
                "pay-" + suffix,
                "PAY-" + suffix,
                "HOLD-" + suffix,
                "Hold for ElectroCo bill");

        WalletBalanceResponse afterHold = walletLedgerService.getWalletBalance(customerWalletId);
        assertEquals(new BigDecimal("147.50"), afterHold.availableBalance());
        assertEquals(new BigDecimal("352.50"), afterHold.heldBalance());
        assertEquals(new BigDecimal("500.00"), afterHold.totalBalance());

        walletLedgerService.finalizeHold(
                customerWalletId,
                new BigDecimal("352.50"),
                "EGP",
                "pay-" + suffix,
                "PAY-" + suffix,
                "FINAL-" + suffix,
                "Final charge for ElectroCo");
        walletLedgerService.creditPlatformFee(
                new BigDecimal("1.50"),
                "EGP",
                "pay-" + suffix,
                "PAY-" + suffix,
                "FEE-" + suffix,
                "PayLink net service fee");
        walletLedgerService.creditCommission(
                agentWalletId,
                new BigDecimal("1.00"),
                "EGP",
                "pay-" + suffix,
                "PAY-" + suffix,
                "COMM-" + suffix,
                "40% agent commission");

        WalletBalanceResponse afterComplete = walletLedgerService.getWalletBalance(customerWalletId);
        assertEquals(new BigDecimal("147.50"), afterComplete.availableBalance());
        assertEquals(new BigDecimal("0.00"), afterComplete.heldBalance());
        assertEquals(new BigDecimal("147.50"), afterComplete.totalBalance());

        assertEquals(
                new BigDecimal("1.00"),
                walletLedgerService.getAgentWalletBalance(agent.agentId()).availableBalance());

        // FR-27 completed payment refund + commission clawback + fee reversal
        walletLedgerService.refundCompletedPayment(
                customerWalletId,
                new BigDecimal("352.50"),
                "EGP",
                "pay-" + suffix,
                "PAY-" + suffix,
                "REFUND-" + suffix,
                "Approved FR-27 refund");
        walletLedgerService.clawbackCommission(
                agentWalletId,
                new BigDecimal("1.00"),
                "EGP",
                "pay-" + suffix,
                "PAY-" + suffix,
                "CLAWBACK-" + suffix,
                "FR-27 commission clawback");
        walletLedgerService.reversePlatformFee(
                new BigDecimal("1.50"),
                "EGP",
                "pay-" + suffix,
                "PAY-" + suffix,
                "FEEREV-" + suffix,
                "FR-27 fee reversal");

        WalletBalanceResponse afterRefund = walletLedgerService.getWalletBalance(customerWalletId);
        assertEquals(new BigDecimal("500.00"), afterRefund.availableBalance());
        assertEquals(new BigDecimal("0.00"), afterRefund.heldBalance());

        List<LedgerEntryResponse> history =
                walletLedgerService.getCustomerTransactionHistory(customer.customerId());
        assertEquals(4, history.size());
        assertEquals(LedgerEntryType.TOP_UP, history.get(0).entryType());
        assertEquals(LedgerEntryType.HOLD, history.get(1).entryType());
        assertEquals(LedgerEntryType.FINAL_CHARGE, history.get(2).entryType());
        assertEquals(LedgerEntryType.REFUND, history.get(3).entryType());
    }

    @Test
    void failedPaymentHoldReleaseAndVerificationUpgradeShouldPersistCorrectly() {
        CustomerResponse customer = customerAccountService.registerCustomer(
                new RegisterCustomerRequest("ali-" + UUID.randomUUID() + "@paylink.eg"));
        assertEquals(VerificationTier.BASIC, customer.verificationTier());
        assertEquals(new BigDecimal("5000.00"), customer.dailyPaymentLimit());

        CustomerResponse upgraded =
                customerAccountService.upgradeVerificationLevel(customer.customerId());
        assertEquals(VerificationTier.VERIFIED, upgraded.verificationTier());
        assertEquals(new BigDecimal("30000.00"), upgraded.dailyPaymentLimit());

        String suffix = UUID.randomUUID().toString();
        walletLedgerService.creditTopUp(
                customer.walletId(),
                new BigDecimal("400.00"),
                "EGP",
                "TOPUP-" + suffix,
                "Cash deposit");
        walletLedgerService.placeHold(
                customer.walletId(),
                new BigDecimal("250.00"),
                "EGP",
                "pay-" + suffix,
                "PAY-" + suffix,
                "HOLD-" + suffix,
                "AquaCo hold");
        walletLedgerService.releaseHold(
                customer.walletId(),
                new BigDecimal("250.00"),
                "EGP",
                "pay-" + suffix,
                "PAY-" + suffix,
                "REL-" + suffix,
                "AquaCo failed release");

        WalletBalanceResponse balance = walletLedgerService.getWalletBalance(customer.walletId());
        assertEquals(new BigDecimal("400.00"), balance.availableBalance());
        assertEquals(new BigDecimal("0.00"), balance.heldBalance());
    }

    @Test
    void concurrentHoldsShouldPreventOverdraftAndAllowOnlyOneSuccess() throws Exception {
        CustomerResponse customer = customerAccountService.registerCustomer(
                new RegisterCustomerRequest("conc-" + UUID.randomUUID() + "@paylink.eg"));
        String walletId = customer.walletId();

        walletLedgerService.creditTopUp(
                walletId,
                new BigDecimal("400.00"),
                "EGP",
                "TOPUP-" + UUID.randomUUID(),
                "Initial balance");

        CountDownLatch startGate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Throwable> failures = Collections.synchronizedList(new ArrayList<>());

        Callable<Boolean> holdTask = () -> {
            startGate.await();
            try {
                String ref = UUID.randomUUID().toString();
                walletLedgerService.placeHold(
                        walletId,
                        new BigDecimal("350.00"),
                        "EGP",
                        "pay-" + ref,
                        "PAY-" + ref,
                        "HOLD-" + ref,
                        "Concurrent hold");
                return true;
            } catch (InsufficientBalanceException ex) {
                failures.add(ex);
                return false;
            }
        };

        Future<Boolean> f1 = pool.submit(holdTask);
        Future<Boolean> f2 = pool.submit(holdTask);
        startGate.countDown();

        boolean r1 = f1.get();
        boolean r2 = f2.get();
        pool.shutdown();

        assertTrue(r1 ^ r2, "Exactly one concurrent hold must succeed");
        assertEquals(1, failures.size());

        WalletBalanceResponse finalBalance = walletLedgerService.getWalletBalance(walletId);
        assertEquals(new BigDecimal("50.00"), finalBalance.availableBalance());
        assertEquals(new BigDecimal("350.00"), finalBalance.heldBalance());
        assertTrue(finalBalance.availableBalance().compareTo(BigDecimal.ZERO) >= 0);
    }

    @Test
    void persistedLedgerEntryCannotBeDeletedViaEntityManager() {
        CustomerResponse customer = customerAccountService.registerCustomer(
                new RegisterCustomerRequest("imm-" + UUID.randomUUID() + "@paylink.eg"));
        LedgerEntryResponse entry = walletLedgerService.creditTopUp(
                customer.walletId(),
                new BigDecimal("100.00"),
                "EGP",
                "TOPUP-" + UUID.randomUUID(),
                "Immutable check");

        assertThrows(Exception.class, () -> transactionTemplate.executeWithoutResult(status -> {
            LedgerEntry managed = entityManager.find(LedgerEntry.class, entry.entryId());
            entityManager.remove(managed);
            entityManager.flush();
        }));
    }

    @Test
    void multiplePaymentHoldsShouldBeIsolatedAndPreventCrossPaymentReleaseOrOverSettlement() {
        CustomerResponse customer = customerAccountService.registerCustomer(
                new RegisterCustomerRequest("multi-" + UUID.randomUUID() + "@paylink.eg"));
        String walletId = customer.walletId();

        walletLedgerService.creditTopUp(
                walletId,
                new BigDecimal("500.00"),
                "EGP",
                "TOPUP-" + UUID.randomUUID(),
                "Top-up for multi-hold test");

        String pay1Ref = "PAY-1-" + UUID.randomUUID();
        String pay2Ref = "PAY-2-" + UUID.randomUUID();
        String pay3Ref = "PAY-3-" + UUID.randomUUID();

        // Two separate holds on the same wallet: PAY-1 (100.00) and PAY-2 (200.00)
        walletLedgerService.placeHold(
                walletId,
                new BigDecimal("100.00"),
                "EGP",
                "id-1-" + UUID.randomUUID(),
                pay1Ref,
                "HOLD-" + pay1Ref,
                "Hold PAY-1");
        walletLedgerService.placeHold(
                walletId,
                new BigDecimal("200.00"),
                "EGP",
                "id-2-" + UUID.randomUUID(),
                pay2Ref,
                "HOLD-" + pay2Ref,
                "Hold PAY-2");

        WalletBalanceResponse afterHolds = walletLedgerService.getWalletBalance(walletId);
        assertEquals(new BigDecimal("200.00"), afterHolds.availableBalance());
        assertEquals(new BigDecimal("300.00"), afterHolds.heldBalance());

        // A third payment reference cannot release PAY-1 or PAY-2 held funds
        assertThrows(
                InsufficientBalanceException.class,
                () -> walletLedgerService.releaseHold(
                        walletId,
                        new BigDecimal("50.00"),
                        "EGP",
                        "id-3-" + UUID.randomUUID(),
                        pay3Ref,
                        "REL-" + pay3Ref,
                        "Attempt cross-payment release"));

        // PAY-1 cannot finalize more than its own 100.00 hold even though total held is 300.00
        assertThrows(
                InsufficientBalanceException.class,
                () -> walletLedgerService.finalizeHold(
                        walletId,
                        new BigDecimal("150.00"),
                        "EGP",
                        "id-1b-" + UUID.randomUUID(),
                        pay1Ref,
                        "FINAL-OVER-" + pay1Ref,
                        "Attempt over-finalize PAY-1"));

        // Partial settlement of PAY-1: finalize 60.00, leaving 40.00 held for PAY-1
        walletLedgerService.finalizeHold(
                walletId,
                new BigDecimal("60.00"),
                "EGP",
                "id-1-" + UUID.randomUUID(),
                pay1Ref,
                "FINAL-PART1-" + pay1Ref,
                "Partial finalize PAY-1");

        // Remaining PAY-1 hold is 40.00; attempting to release 40.01 must fail
        assertThrows(
                InsufficientBalanceException.class,
                () -> walletLedgerService.releaseHold(
                        walletId,
                        new BigDecimal("40.01"),
                        "EGP",
                        "id-1-" + UUID.randomUUID(),
                        pay1Ref,
                        "REL-OVER-" + pay1Ref,
                        "Over-release remaining PAY-1 hold"));

        // Finalize remaining 40.00 of PAY-1 -> PAY-1 hold is now 0.00
        walletLedgerService.finalizeHold(
                walletId,
                new BigDecimal("40.00"),
                "EGP",
                "id-1-" + UUID.randomUUID(),
                pay1Ref,
                "FINAL-PART2-" + pay1Ref,
                "Finalize remaining PAY-1");

        // Releasing PAY-1 after full finalization must fail even though PAY-2 still holds 200.00
        assertThrows(
                InsufficientBalanceException.class,
                () -> walletLedgerService.releaseHold(
                        walletId,
                        new BigDecimal("10.00"),
                        "EGP",
                        "id-1-" + UUID.randomUUID(),
                        pay1Ref,
                        "REL-AFTER-FINAL-" + pay1Ref,
                        "Release PAY-1 after finalization"));

        // PAY-2 hold (200.00) remains intact and can be released cleanly
        walletLedgerService.releaseHold(
                walletId,
                new BigDecimal("200.00"),
                "EGP",
                "id-2-" + UUID.randomUUID(),
                pay2Ref,
                "REL-" + pay2Ref,
                "Release PAY-2");

        WalletBalanceResponse finalBalance = walletLedgerService.getWalletBalance(walletId);
        assertEquals(new BigDecimal("400.00"), finalBalance.availableBalance());
        assertEquals(new BigDecimal("0.00"), finalBalance.heldBalance());
        assertEquals(new BigDecimal("400.00"), finalBalance.totalBalance());
    }
}
