package com.example.paylink.Reconciliation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.example.paylink.AccountsAndWallet.dto.CardTopUpRequest;
import com.example.paylink.AccountsAndWallet.dto.CustomerResponse;
import com.example.paylink.AccountsAndWallet.dto.RegisterCustomerRequest;
import com.example.paylink.AccountsAndWallet.service.CustomerAccountService;
import com.example.paylink.AccountsAndWallet.service.WalletLedgerService;
import com.example.paylink.AccountsAndWallet.service.WalletTopUpService;
import com.example.paylink.Reconciliation.integration.ReconciliationOperationsService;
import com.example.paylink.Reconciliation.integration.ReconciliationOperationsService.PersistedDiscrepancyResponse;
import com.example.paylink.Reconciliation.integration.ReconciliationOperationsService.PersistedReconciliationResponse;
import com.example.paylink.payment.dto.request.CreatePaymentRequest;
import com.example.paylink.payment.dto.response.PaymentResponse;
import com.example.paylink.payment.enums.PaymentStatus;
import com.example.paylink.payment.integration.biller.BillerPaymentPort;
import com.example.paylink.payment.integration.biller.BillerPaymentResult;
import com.example.paylink.payment.service.PaymentService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * End-to-end integration tests for Reconciliation (FR-26) including Hard Case #7 and Unknown
 * payment resolution via settlement CSV files.
 */
@SpringBootTest
@ActiveProfiles("test")
class ReconciliationEndToEndIntegrationTest {

    @Autowired
    private CustomerAccountService customerAccountService;

    @Autowired
    private WalletTopUpService walletTopUpService;

    @Autowired
    private WalletLedgerService walletLedgerService;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private ReconciliationOperationsService reconciliationOperations;

    @MockitoBean
    private BillerPaymentPort billerPaymentPort;

    @Test
    void hardCase7_failedPaymentListedAsPaidInSettlementIsFlaggedForSupportReview() {
        CustomerResponse c = registerAndTopUp("500.00");

        when(billerPaymentPort.pay(any()))
                .thenReturn(BillerPaymentResult.failed("ECO-FAIL-HC7", "ERR", "Rejected at biller"));

        PaymentResponse failed = paymentService.createPayment(new CreatePaymentRequest(
                c.customerId(), null, "ELECTROCO", "ELECTRICITY_BILL", null,
                new BigDecimal("100.00"), null, "EGP", "idem-hc7-" + UUID.randomUUID(),
                Map.of("meterNumber", "111")));
        assertEquals(PaymentStatus.REFUNDED, failed.status());

        LocalDate today = LocalDate.now();
        String csv = "billerReference,amount,status,date\n"
                + "ECO-FAIL-HC7,100.00,PAID," + today + "\n";

        reconciliationOperations.uploadSettlementFile("ELECTROCO", today, "electro-hc7.csv", csv);
        PersistedReconciliationResponse report = reconciliationOperations.runAndPersist("ELECTROCO", today);

        assertTrue(report.discrepancies().stream().anyMatch(d ->
                "STATUS_MISMATCH".equals(d.discrepancyType())
                        && failed.reference().equals(d.paymentReference())
                        && "OPEN".equals(d.status())));

        // Payment remains REFUNDED; discrepancy is flagged for Support to review
        assertEquals(PaymentStatus.REFUNDED, paymentService.getPaymentById(failed.paymentId()).status());

        PersistedDiscrepancyResponse disc = report.discrepancies().stream()
                .filter(d -> failed.reference().equals(d.paymentReference()))
                .findFirst()
                .orElseThrow();

        PersistedDiscrepancyResponse reviewed = reconciliationOperations.reviewDiscrepancy(
                disc.discrepancyId(), "support-1", "Verified with ElectroCo; adjusting manually");
        assertEquals("REVIEWED", reviewed.status());
        assertNotNull(reviewed.reviewedAt());
    }

    @Test
    void unknownPaymentsAreResolvedToCompletedOrRefundedBySettlementFile() {
        CustomerResponse c = registerAndTopUp("500.00");

        when(billerPaymentPort.pay(any()))
                .thenReturn(BillerPaymentResult.timeout(null, "TIMEOUT", "No answer"));

        PaymentResponse unknownPaid = paymentService.createPayment(new CreatePaymentRequest(
                c.customerId(), null, "AQUACO", "WATER_BILL", null,
                new BigDecimal("100.00"), null, "EGP", "idem-unk1-" + UUID.randomUUID(),
                Map.of("accountNumber", "W-1")));
        PaymentResponse unknownMissing = paymentService.createPayment(new CreatePaymentRequest(
                c.customerId(), null, "AQUACO", "WATER_BILL", null,
                new BigDecimal("50.00"), null, "EGP", "idem-unk2-" + UUID.randomUUID(),
                Map.of("accountNumber", "W-2")));

        assertEquals(PaymentStatus.UNKNOWN, unknownPaid.status());
        assertEquals(PaymentStatus.UNKNOWN, unknownMissing.status());

        LocalDate today = LocalDate.now();
        // unknownPaid is in the settlement file as PAID; unknownMissing is absent
        String csv = "billerReference,amount,status,date\n"
                + unknownPaid.reference() + ",100.00,PAID," + today + "\n";

        reconciliationOperations.uploadSettlementFile("AQUACO", today, "aqua.csv", csv);
        PersistedReconciliationResponse report = reconciliationOperations.runAndPersist("AQUACO", today);

        assertFalse(report.resolutions().isEmpty());
        assertEquals(PaymentStatus.COMPLETED, paymentService.getPaymentById(unknownPaid.paymentId()).status());
        assertEquals(PaymentStatus.REFUNDED, paymentService.getPaymentById(unknownMissing.paymentId()).status());

        // 500.00 - (100.00 + 2.50 fee) = 397.50 available, 0.00 held
        var balance = walletLedgerService.getCustomerWalletBalance(c.customerId());
        assertEquals(new BigDecimal("397.50"), balance.availableBalance());
        assertEquals(new BigDecimal("0.00"), balance.heldBalance());
    }

    private CustomerResponse registerAndTopUp(String amount) {
        CustomerResponse c = customerAccountService.registerCustomer(
                new RegisterCustomerRequest("recon-" + UUID.randomUUID() + "@paylink.eg"));
        walletTopUpService.topUpBySimulatedCard(c.customerId(), new CardTopUpRequest(
                new BigDecimal(amount), "EGP", "topup-" + UUID.randomUUID(), "tok_ok", "4242", false));
        return c;
    }
}
