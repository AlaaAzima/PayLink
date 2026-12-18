package com.example.paylink.admin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.paylink.AccountsAndWallet.dto.CustomerResponse;
import com.example.paylink.AccountsAndWallet.dto.RegisterCustomerRequest;
import com.example.paylink.AccountsAndWallet.service.CustomerAccountService;
import com.example.paylink.admin.dto.DailyTotalsResponse;
import com.example.paylink.admin.dto.UpdateFeeRuleRequest;
import com.example.paylink.admin.dto.UpdateLimitsConfigRequest;
import com.example.paylink.admin.dto.UpdatePromotionRequest;
import com.example.paylink.admin.service.AdminConfigService;
import com.example.paylink.admin.service.AdminReportService;
import com.example.paylink.audit.service.AuditLogService;
import com.example.paylink.fraud.dto.FraudCheckRequest;
import com.example.paylink.fraud.service.FraudCheckService;
import com.example.paylink.payment.integration.catalog.PaymentCatalogServiceInfo;
import com.example.paylink.payment.integration.fees.PaymentFeeCalculator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class AdminConfigAndReportIntegrationTest {

    @Autowired
    private AdminConfigService adminConfigService;

    @Autowired
    private AdminReportService adminReportService;

    @Autowired
    private PaymentFeeCalculator feeCalculator;

    @Autowired
    private FraudCheckService fraudCheckService;

    @Autowired
    private CustomerAccountService customerAccountService;

    @Autowired
    private AuditLogService auditLogService;

    @Test
    void adminCanUpdateFeePromotionAndLimitsWithoutRedeployingAndAuditEachChange() {
        PaymentCatalogServiceInfo elecService = new PaymentCatalogServiceInfo(
                "ELECTRICITY_BILL", "ELECTROCO", "ElectroCo", "Electricity bills",
                "meterNumber", new BigDecimal("5.00"), new BigDecimal("10000.00"), true);

        // 1. Update ELECTRICITY fixed fee from 2.50 to 3.75 and verify immediate effect
        adminConfigService.updateFeeRule("ELECTRICITY", new UpdateFeeRuleRequest(
                "FIXED", new BigDecimal("3.75"), null, null, null, null,
                "admin-test", "Temporary tariff adjustment"));
        assertEquals(new BigDecimal("3.75"),
                feeCalculator.quote("ELECTROCO", elecService, new BigDecimal("100.00")).serviceFee());

        // 2. Activate promotion on ELECTROCO and verify fee drops to 0.00
        LocalDate today = LocalDate.now();
        adminConfigService.updatePromotion(new UpdatePromotionRequest(
                "ELECTROCO", today, today.plusDays(1), true, "admin-test", "Zero fee promo"));
        assertEquals(new BigDecimal("0.00"),
                feeCalculator.quote("ELECTROCO", elecService, new BigDecimal("100.00")).serviceFee());

        // Deactivate promotion & restore default 2.50 fee so other tests see clean state
        adminConfigService.updatePromotion(new UpdatePromotionRequest(
                "ELECTROCO", today, today.plusDays(1), false, "admin-test", "End promo"));
        adminConfigService.updateFeeRule("ELECTRICITY", new UpdateFeeRuleRequest(
                "FIXED", new BigDecimal("2.50"), null, null, null, null,
                "admin-test", "Restore default"));

        // 3. Update single limit min to 10.00 -> fraud check rejects 8.00 immediately, then restore 5.00
        CustomerResponse customer = customerAccountService.registerCustomer(
                new RegisterCustomerRequest("admin-cfg-" + UUID.randomUUID() + "@paylink.eg"));
        adminConfigService.updateLimits(new UpdateLimitsConfigRequest(
                new BigDecimal("10.00"), null, null, null, null, null, null, null,
                "admin-test", "Raise min single limit"));
        assertEquals(false, fraudCheckService.checkFraud(
                new FraudCheckRequest(customer.customerId(), new BigDecimal("8.00"))).allowed());
        adminConfigService.updateLimits(new UpdateLimitsConfigRequest(
                new BigDecimal("5.00"), null, null, null, null, null, null, null,
                "admin-test", "Restore min single limit"));
        assertEquals(true, fraudCheckService.checkFraud(
                new FraudCheckRequest(customer.customerId(), new BigDecimal("8.00"))).allowed());

        // Verify audit trail captured admin changes
        assertTrue(auditLogService.search(null, null, "admin-test", null).size() >= 4);
    }

    @Test
    void dailyTotalsReportReturnsValidAggregateStructure() {
        DailyTotalsResponse report = adminReportService.getDailyTotals(LocalDate.now());
        assertEquals(LocalDate.now(), report.date());
        assertTrue(report.totalPaymentsCount() >= 0);
        assertTrue(report.totalServiceFeesEarned().compareTo(BigDecimal.ZERO) >= 0);
    }
}
