package com.example.paylink.payment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.paylink.AccountsAndWallet.dto.CardTopUpRequest;
import com.example.paylink.AccountsAndWallet.dto.CustomerResponse;
import com.example.paylink.AccountsAndWallet.dto.RegisterCustomerRequest;
import com.example.paylink.AccountsAndWallet.dto.WalletBalanceResponse;
import com.example.paylink.AccountsAndWallet.service.CustomerAccountService;
import com.example.paylink.AccountsAndWallet.service.WalletLedgerService;
import com.example.paylink.AccountsAndWallet.service.WalletTopUpService;
import com.example.paylink.BillerIntegration.config.BillerIntegrationProperties;
import com.example.paylink.BillerIntegration.controller.TopUpNetCallbackController;
import com.example.paylink.BillerIntegration.dto.CallbackResponse;
import com.example.paylink.BillerIntegration.dto.TopUpNetCallbackRequest;
import com.example.paylink.notification.dto.NotificationResponse;
import com.example.paylink.notification.model.NotificationChannel;
import com.example.paylink.notification.model.NotificationStatus;
import com.example.paylink.notification.service.NotificationService;
import com.example.paylink.payment.dto.request.CreatePaymentRequest;
import com.example.paylink.payment.dto.response.PaymentResponse;
import com.example.paylink.payment.enums.PaymentStatus;
import com.example.paylink.payment.service.PaymentService;
import com.sun.net.httpserver.HttpServer;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * End-to-end verification of Brief §2.7 Hard Cases (#1, #2, #3, #6), ElectroCo v2 integration,
 * OpenAPI specification exposure, and the simple Web UI. (Hard Case #7 reconciliation is
 * intentionally excluded.)
 */
@SpringBootTest(properties = {
        "paylink.payment.biller-timeout=800ms",
        "paylink.biller-integration.request-timeout=800ms",
        "paylink.notifications.retry.scheduler-enabled=false"
})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class HardCasesAndWebUiIntegrationTest {

    private static HttpServer electroServer;
    private static HttpServer aquaServer;
    private static HttpServer topUpServer;
    private static final AtomicInteger electroCalls = new AtomicInteger();

    @Autowired
    private BillerIntegrationProperties billerProperties;

    @Autowired
    private CustomerAccountService customerAccountService;

    @Autowired
    private WalletTopUpService walletTopUpService;

    @Autowired
    private WalletLedgerService walletLedgerService;

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private TopUpNetCallbackController topUpNetCallbackController;

    @Autowired
    private NotificationService notificationService;

    @Autowired
    private MockMvc mockMvc;

    static synchronized void ensureServersStarted() {
        if (electroServer != null) {
            return;
        }
        try {
            electroServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            electroServer.createContext("/api/v2/payments", e -> {
                String body = new String(e.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                electroCalls.incrementAndGet();
                if (body.contains("SLOW-METER")) {
                    try { Thread.sleep(1500); } catch (InterruptedException ignored) {}
                }
                byte[] resp = "{\"paymentState\":\"PAID\",\"billerTxId\":\"ECO-V2-TX\",\"statusMessage\":\"Paid\"}"
                        .getBytes(StandardCharsets.UTF_8);
                e.getResponseHeaders().set("Content-Type", "application/json");
                e.sendResponseHeaders(200, resp.length);
                e.getResponseBody().write(resp);
                e.close();
            });
            electroServer.start();

            aquaServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            aquaServer.createContext("/soap", e -> {
                byte[] resp = ("<Envelope><Body><BillPaymentResponse><resultCode>AMOUNT_EXCEEDS_BILL</resultCode>"
                        + "<billerReference>AQUA-FAIL</billerReference><errorMessage>Payment exceeds bill amount</errorMessage>"
                        + "</BillPaymentResponse></Body></Envelope>").getBytes(StandardCharsets.UTF_8);
                e.getResponseHeaders().set("Content-Type", "text/xml; charset=utf-8");
                e.sendResponseHeaders(200, resp.length);
                e.getResponseBody().write(resp);
                e.close();
            });
            aquaServer.start();

            topUpServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            topUpServer.createContext("/api/payments", e -> {
                byte[] resp = "{\"status\":\"ACCEPTED\",\"billerReference\":\"TOPUP-1\",\"message\":\"Accepted\"}"
                        .getBytes(StandardCharsets.UTF_8);
                e.getResponseHeaders().set("Content-Type", "application/json");
                e.sendResponseHeaders(202, resp.length);
                e.getResponseBody().write(resp);
                e.close();
            });
            topUpServer.start();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to start mock biller servers", ex);
        }
    }

    @AfterAll
    static void stopMockBillers() {
        if (electroServer != null) electroServer.stop(0);
        if (aquaServer != null) aquaServer.stop(0);
        if (topUpServer != null) topUpServer.stop(0);
    }

    @DynamicPropertySource
    static void configureMockBillerUrls(DynamicPropertyRegistry registry) {
        ensureServersStarted();
        registry.add("paylink.biller-integration.electroco.base-url",
                () -> "http://127.0.0.1:" + electroServer.getAddress().getPort());
        registry.add("paylink.biller-integration.aquaco.base-url",
                () -> "http://127.0.0.1:" + aquaServer.getAddress().getPort());
        registry.add("paylink.biller-integration.topupnet.base-url",
                () -> "http://127.0.0.1:" + topUpServer.getAddress().getPort());
    }

    private void pointAdaptersToLocalServers() {
        // Configured via @DynamicPropertySource before Spring context startup.
    }

    @Test
    void hardCase1_duplicateIdempotencyKeyChargesOnce() {
        pointAdaptersToLocalServers();
        electroCalls.set(0);
        CustomerResponse c = registerAndTopUp("500.00");
        String idem = "idem-hc1-" + UUID.randomUUID();
        CreatePaymentRequest req = new CreatePaymentRequest(
                c.customerId(), null, "ELECTROCO", "ELECTRICITY_BILL", null,
                new BigDecimal("100.00"), null, "EGP", idem, Map.of("meterNumber", "FAST-1"));

        PaymentResponse first = paymentService.createPayment(req);
        PaymentResponse second = paymentService.createPayment(req);

        assertEquals(PaymentStatus.COMPLETED, first.status());
        assertEquals(first.paymentId(), second.paymentId());
        assertEquals(1, electroCalls.get());
        assertEquals(new BigDecimal("397.50"),
                walletLedgerService.getCustomerWalletBalance(c.customerId()).availableBalance());
    }

    @Test
    void hardCase2_slowElectroCoBecomesUnknownAndKeepsMoneyHeld() {
        pointAdaptersToLocalServers();
        CustomerResponse c = registerAndTopUp("500.00");
        PaymentResponse resp = paymentService.createPayment(new CreatePaymentRequest(
                c.customerId(), null, "ELECTROCO", "ELECTRICITY_BILL", null,
                new BigDecimal("100.00"), null, "EGP", "idem-hc2-" + UUID.randomUUID(),
                Map.of("meterNumber", "SLOW-METER")));

        assertEquals(PaymentStatus.UNKNOWN, resp.status());
        WalletBalanceResponse bal = walletLedgerService.getCustomerWalletBalance(c.customerId());
        assertEquals(new BigDecimal("397.50"), bal.availableBalance());
        assertEquals(new BigDecimal("102.50"), bal.heldBalance());
    }

    @Test
    void hardCase3_aquaCoRefusalReleasesHoldAndSendsFailureSmsWithClearReason() throws Exception {
        pointAdaptersToLocalServers();
        CustomerResponse c = registerAndTopUp("500.00");
        PaymentResponse resp = paymentService.createPayment(new CreatePaymentRequest(
                c.customerId(), null, "AQUACO", "WATER_BILL", null,
                new BigDecimal("400.00"), null, "EGP", "idem-hc3-" + UUID.randomUUID(),
                Map.of("accountNumber", "AQUA-9")));

        assertEquals(PaymentStatus.REFUNDED, resp.status());
        assertTrue(resp.failureReason() != null && resp.failureReason().contains("exceeds"));
        WalletBalanceResponse bal = walletLedgerService.getCustomerWalletBalance(c.customerId());
        assertEquals(new BigDecimal("500.00"), bal.availableBalance());
        assertEquals(new BigDecimal("0.00"), bal.heldBalance());

        // Async AFTER_COMMIT notification check
        List<NotificationResponse> notifications = List.of();
        for (int i = 0; i < 30; i++) {
            notifications = notificationService.getNotificationsByPaymentId(resp.paymentId());
            if (notifications.size() >= 2) break;
            Thread.sleep(50);
        }
        assertTrue(notifications.stream().anyMatch(n ->
                n.channel() == NotificationChannel.SMS && n.status() == NotificationStatus.SENT));
    }

    @Test
    void hardCase6_topUpNetDuplicateCallbackCompletesOnceAndIgnoresSecond() {
        pointAdaptersToLocalServers();
        CustomerResponse c = registerAndTopUp("500.00");
        PaymentResponse accepted = paymentService.createPayment(new CreatePaymentRequest(
                c.customerId(), null, "TOPUPNET", "MOBILE_TOPUP", null,
                new BigDecimal("50.00"), null, "EGP", "idem-hc6-" + UUID.randomUUID(),
                Map.of("phoneNumber", "01012345678")));

        assertEquals(PaymentStatus.SENT_TO_BILLER, accepted.status());

        CallbackResponse cb1 = topUpNetCallbackController.receive(
                new TopUpNetCallbackRequest("evt-1-" + UUID.randomUUID(), accepted.reference(), "SUCCESS", "OK"))
                .getBody();
        CallbackResponse cb2 = topUpNetCallbackController.receive(
                new TopUpNetCallbackRequest("evt-2-" + UUID.randomUUID(), accepted.reference(), "SUCCESS", "OK"))
                .getBody();

        assertNotNull(cb1);
        assertEquals(false, cb1.duplicate());
        assertNotNull(cb2);
        assertEquals(true, cb2.duplicate());
        assertEquals(PaymentStatus.COMPLETED, paymentService.getPaymentByReference(accepted.reference()).status());
        assertEquals(new BigDecimal("449.00"),
                walletLedgerService.getCustomerWalletBalance(c.customerId()).availableBalance());
    }

    @Test
    void webUiAndOpenApiDocsAreServed() throws Exception {
        mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/payments']").exists())
                .andExpect(jsonPath("$.paths['/api/support/payments/reference/{reference}']").exists())
                .andExpect(jsonPath("$.paths['/api/admin/reports/daily-totals']").exists())
                .andExpect(jsonPath("$.paths['/api/audit-logs']").exists());

        mockMvc.perform(get("/api/billers"))
                .andExpect(status().isOk());
    }

    private CustomerResponse registerAndTopUp(String amount) {
        CustomerResponse c = customerAccountService.registerCustomer(
                new RegisterCustomerRequest("hc-" + UUID.randomUUID() + "@paylink.eg"));
        walletTopUpService.topUpBySimulatedCard(c.customerId(), new CardTopUpRequest(
                new BigDecimal(amount), "EGP", "topup-" + UUID.randomUUID(), "tok_ok", "4242", false));
        return c;
    }
}
