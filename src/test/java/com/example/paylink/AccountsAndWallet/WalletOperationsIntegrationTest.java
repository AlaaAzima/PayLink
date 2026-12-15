package com.example.paylink.AccountsAndWallet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.paylink.AccountsAndWallet.dto.AgentCashTopUpRequest;
import com.example.paylink.AccountsAndWallet.dto.AgentResponse;
import com.example.paylink.AccountsAndWallet.dto.CardTopUpRequest;
import com.example.paylink.AccountsAndWallet.dto.CustomerResponse;
import com.example.paylink.AccountsAndWallet.dto.LedgerEntryResponse;
import com.example.paylink.AccountsAndWallet.dto.RegisterAgentRequest;
import com.example.paylink.AccountsAndWallet.dto.RegisterCustomerRequest;
import com.example.paylink.AccountsAndWallet.dto.TopUpResponse;
import com.example.paylink.AccountsAndWallet.dto.WalletBalanceResponse;
import com.example.paylink.AccountsAndWallet.exception.AccountNotFoundException;
import com.example.paylink.AccountsAndWallet.exception.CardPaymentDeclinedException;
import com.example.paylink.AccountsAndWallet.exception.InvalidLedgerOperationException;
import com.example.paylink.AccountsAndWallet.model.WalletOwnerType;
import com.example.paylink.AccountsAndWallet.service.AgentAccountService;
import com.example.paylink.AccountsAndWallet.service.CustomerAccountService;
import com.example.paylink.AccountsAndWallet.service.PaymentWalletService;
import com.example.paylink.AccountsAndWallet.service.WalletLedgerService;
import com.example.paylink.AccountsAndWallet.service.WalletTopUpService;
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

@SpringBootTest
@ActiveProfiles("test")
class WalletOperationsIntegrationTest {

    @Autowired
    private CustomerAccountService customerAccountService;

    @Autowired
    private AgentAccountService agentAccountService;

    @Autowired
    private WalletTopUpService walletTopUpService;

    @Autowired
    private PaymentWalletService paymentWalletService;

    @Autowired
    private WalletLedgerService walletLedgerService;

    @Test
    void simulatedCardAndAgentTopUpsShouldRespectApprovalDeclineAndIdempotency() {
        CustomerResponse customer = customerAccountService.registerCustomer(
                new RegisterCustomerRequest("topup-" + UUID.randomUUID() + "@paylink.eg"));
        AgentResponse agent = agentAccountService.registerAgent(
                new RegisterAgentRequest("TERM-" + UUID.randomUUID(), "STANDARD"));

        String cardIdem = "card-" + UUID.randomUUID();
        TopUpResponse cardTopUp = walletTopUpService.topUpBySimulatedCard(
                customer.customerId(),
                new CardTopUpRequest(
                        new BigDecimal("500.00"), "EGP", cardIdem, "tok_ok", "4242", false));
        assertEquals(new BigDecimal("500.00"), cardTopUp.availableBalance());

        // Idempotent retry does not double-credit
        TopUpResponse replay = walletTopUpService.topUpBySimulatedCard(
                customer.customerId(),
                new CardTopUpRequest(
                        new BigDecimal("500.00"), "EGP", cardIdem, "tok_ok", "4242", false));
        assertEquals(cardTopUp.entryId(), replay.entryId());
        assertEquals(new BigDecimal("500.00"), replay.availableBalance());

        // Declined card top-up leaves wallet unchanged
        assertThrows(
                CardPaymentDeclinedException.class,
                () -> walletTopUpService.topUpBySimulatedCard(
                        customer.customerId(),
                        new CardTopUpRequest(
                                new BigDecimal("200.00"),
                                "EGP",
                                "decl-" + UUID.randomUUID(),
                                "DECLINE",
                                "0000",
                                true)));

        // Agent cash deposit credits 200.00 EGP
        TopUpResponse agentTopUp = walletTopUpService.topUpByAgentCash(
                customer.customerId(),
                agent.agentId(),
                new AgentCashTopUpRequest(
                        new BigDecimal("200.00"),
                        "EGP",
                        "cash-" + UUID.randomUUID(),
                        "Cash deposit"));
        assertEquals(new BigDecimal("700.00"), agentTopUp.availableBalance());
        assertEquals("AGENT_CASH", agentTopUp.channel());
    }

    @Test
    void paymentWalletServiceShouldEnforceHoldUnknownGuardAndCompletionOrRelease() {
        CustomerResponse customer = customerAccountService.registerCustomer(
                new RegisterCustomerRequest("payops-" + UUID.randomUUID() + "@paylink.eg"));
        String walletId = customer.walletId();

        walletTopUpService.topUpBySimulatedCard(
                customer.customerId(),
                new CardTopUpRequest(
                        new BigDecimal("500.00"),
                        "EGP",
                        "topup-" + UUID.randomUUID(),
                        "tok_ok",
                        "1234",
                        false));

        assertTrue(paymentWalletService.hasAvailableFunds(walletId, new BigDecimal("352.50")));
        assertFalse(paymentWalletService.hasAvailableFunds(walletId, new BigDecimal("500.01")));

        String payRef = "PAY-" + UUID.randomUUID();
        paymentWalletService.holdFunds(
                walletId,
                new BigDecimal("352.50"),
                "EGP",
                "pid-" + UUID.randomUUID(),
                payRef,
                "HOLD-" + payRef,
                "Hold ElectroCo");

        // Must never release held funds while payment status is UNKNOWN
        assertThrows(
                InvalidLedgerOperationException.class,
                () -> paymentWalletService.releaseHold(
                        walletId,
                        new BigDecimal("352.50"),
                        "EGP",
                        "pid-1",
                        payRef,
                        "REL-UNK-" + payRef,
                        "UNKNOWN",
                        "Attempt premature release"));

        WalletBalanceResponse stillHeld = paymentWalletService.getWalletBalance(walletId);
        assertEquals(new BigDecimal("147.50"), stillHeld.availableBalance());
        assertEquals(new BigDecimal("352.50"), stillHeld.heldBalance());

        // Complete hold when biller confirms
        paymentWalletService.completeHold(
                walletId,
                new BigDecimal("352.50"),
                "EGP",
                "pid-1",
                payRef,
                "FINAL-" + payRef,
                "Confirmed");

        WalletBalanceResponse afterComplete = paymentWalletService.getWalletBalance(walletId);
        assertEquals(new BigDecimal("147.50"), afterComplete.availableBalance());
        assertEquals(new BigDecimal("0.00"), afterComplete.heldBalance());

        // FR-27 refund restores funds cleanly when status is COMPLETED
        paymentWalletService.refundCompletedPayment(
                walletId,
                new BigDecimal("352.50"),
                "EGP",
                "pid-1",
                payRef,
                "REFUND-" + payRef,
                "COMPLETED",
                "FR-27 refund");

        WalletBalanceResponse afterRefund = paymentWalletService.getWalletBalance(walletId);
        assertEquals(new BigDecimal("500.00"), afterRefund.availableBalance());
        assertEquals(new BigDecimal("0.00"), afterRefund.heldBalance());
    }

    @Test
    void refundSafetyShouldSupportPartialIdempotentRefundsAndBlockOverOrDuplicateRefunds() {
        CustomerResponse customer = customerAccountService.registerCustomer(
                new RegisterCustomerRequest("ref-" + UUID.randomUUID() + "@paylink.eg"));
        String walletId = customer.walletId();

        walletTopUpService.topUpBySimulatedCard(
                customer.customerId(),
                new CardTopUpRequest(
                        new BigDecimal("500.00"),
                        "EGP",
                        "topup-" + UUID.randomUUID(),
                        "tok_ok",
                        "4242",
                        false));

        String payRef = "PAY-REF-" + UUID.randomUUID();
        paymentWalletService.holdFunds(
                walletId,
                new BigDecimal("352.50"),
                "EGP",
                "pid-1",
                payRef,
                "HOLD-" + payRef,
                "Hold bill");

        // Refund cannot be issued before FINAL_CHARGE exists
        assertThrows(
                InvalidLedgerOperationException.class,
                () -> paymentWalletService.refundCompletedPayment(
                        walletId,
                        new BigDecimal("100.00"),
                        "EGP",
                        "pid-1",
                        payRef,
                        "REF-BEFORE-CHARGE-" + payRef,
                        "COMPLETED",
                        "Premature refund"));

        paymentWalletService.completeHold(
                walletId,
                new BigDecimal("352.50"),
                "EGP",
                "pid-1",
                payRef,
                "FINAL-" + payRef,
                "Settled");

        // 1. Valid first partial refund (150.00)
        String part1Event = "REF-PART1-" + payRef;
        LedgerEntryResponse part1 = paymentWalletService.refundCompletedPayment(
                walletId,
                new BigDecimal("150.00"),
                "EGP",
                "pid-1",
                payRef,
                part1Event,
                "COMPLETED",
                "Partial refund 1");
        assertEquals(new BigDecimal("297.50"),
                paymentWalletService.getWalletBalance(walletId).availableBalance());

        // 2. Identical idempotent retry returns original entry without double-crediting
        LedgerEntryResponse replay = paymentWalletService.refundCompletedPayment(
                walletId,
                new BigDecimal("150.00"),
                "EGP",
                "pid-1",
                payRef,
                part1Event,
                "COMPLETED",
                "Partial refund 1");
        assertEquals(part1.entryId(), replay.entryId());
        assertEquals(new BigDecimal("297.50"),
                paymentWalletService.getWalletBalance(walletId).availableBalance());

        // 3. Refund exceeding remaining 202.50 is rejected
        assertThrows(
                InvalidLedgerOperationException.class,
                () -> paymentWalletService.refundCompletedPayment(
                        walletId,
                        new BigDecimal("202.51"),
                        "EGP",
                        "pid-1",
                        payRef,
                        "REF-OVER-" + payRef,
                        "COMPLETED",
                        "Over refund"));

        // 4. Second partial refund (202.50) completes total 352.50
        paymentWalletService.refundCompletedPayment(
                walletId,
                new BigDecimal("202.50"),
                "EGP",
                "pid-1",
                payRef,
                "REF-PART2-" + payRef,
                "COMPLETED",
                "Partial refund 2");
        assertEquals(new BigDecimal("500.00"),
                paymentWalletService.getWalletBalance(walletId).availableBalance());

        // 5. Second full refund with a different eventReference must fail
        assertThrows(
                InvalidLedgerOperationException.class,
                () -> paymentWalletService.refundCompletedPayment(
                        walletId,
                        new BigDecimal("352.50"),
                        "EGP",
                        "pid-1",
                        payRef,
                        "REF-DUP-" + UUID.randomUUID(),
                        "COMPLETED",
                        "Duplicate refund"));
        assertEquals(new BigDecimal("500.00"),
                paymentWalletService.getWalletBalance(walletId).availableBalance());
    }

    @Test
    void concurrentRefundsTogetherExceedingOriginalChargeShouldAllowOnlyOne() throws Exception {
        CustomerResponse customer = customerAccountService.registerCustomer(
                new RegisterCustomerRequest("concref-" + UUID.randomUUID() + "@paylink.eg"));
        String walletId = customer.walletId();

        walletTopUpService.topUpBySimulatedCard(
                customer.customerId(),
                new CardTopUpRequest(
                        new BigDecimal("500.00"),
                        "EGP",
                        "topup-" + UUID.randomUUID(),
                        "tok_ok",
                        "4242",
                        false));

        String payRef = "PAY-CONC-" + UUID.randomUUID();
        paymentWalletService.holdFunds(
                walletId,
                new BigDecimal("300.00"),
                "EGP",
                "pid-conc",
                payRef,
                "HOLD-" + payRef,
                "Hold");
        paymentWalletService.completeHold(
                walletId,
                new BigDecimal("300.00"),
                "EGP",
                "pid-conc",
                payRef,
                "FINAL-" + payRef,
                "Complete");

        CountDownLatch gate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Throwable> rejected = Collections.synchronizedList(new ArrayList<>());

        Callable<Boolean> refundTask = () -> {
            gate.await();
            try {
                paymentWalletService.refundCompletedPayment(
                        walletId,
                        new BigDecimal("200.00"),
                        "EGP",
                        "pid-conc",
                        payRef,
                        "REF-CONC-" + UUID.randomUUID(),
                        "COMPLETED",
                        "Concurrent partial refund");
                return true;
            } catch (InvalidLedgerOperationException ex) {
                rejected.add(ex);
                return false;
            }
        };

        Future<Boolean> f1 = pool.submit(refundTask);
        Future<Boolean> f2 = pool.submit(refundTask);
        gate.countDown();

        boolean r1 = f1.get();
        boolean r2 = f2.get();
        pool.shutdown();

        assertTrue(r1 ^ r2, "Exactly one concurrent refund must succeed");
        assertEquals(1, rejected.size());
        assertEquals(new BigDecimal("400.00"),
                paymentWalletService.getWalletBalance(walletId).availableBalance());
    }

    @Test
    void authorizedWalletLookupShouldHideExistenceFromNonOwners() {
        CustomerResponse owner = customerAccountService.registerCustomer(
                new RegisterCustomerRequest("owner-" + UUID.randomUUID() + "@paylink.eg"));
        CustomerResponse other = customerAccountService.registerCustomer(
                new RegisterCustomerRequest("other-" + UUID.randomUUID() + "@paylink.eg"));

        WalletBalanceResponse ownerBalance = walletLedgerService.getAuthorizedWalletBalance(
                owner.walletId(), WalletOwnerType.CUSTOMER, owner.customerId());
        assertEquals(owner.walletId(), ownerBalance.walletId());

        AccountNotFoundException nonOwnerEx = assertThrows(
                AccountNotFoundException.class,
                () -> walletLedgerService.getAuthorizedWalletBalance(
                        owner.walletId(), WalletOwnerType.CUSTOMER, other.customerId()));

        String missingId = "nonexistent-" + UUID.randomUUID();
        AccountNotFoundException missingEx = assertThrows(
                AccountNotFoundException.class,
                () -> walletLedgerService.getAuthorizedWalletBalance(
                        missingId, WalletOwnerType.CUSTOMER, other.customerId()));

        assertTrue(nonOwnerEx.getMessage().startsWith("Wallet not found with id: "));
        assertTrue(missingEx.getMessage().startsWith("Wallet not found with id: "));
    }
}
