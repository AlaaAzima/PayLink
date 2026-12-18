package com.example.paylink.BillerIntegration.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.paylink.BillerIntegration.config.BillerIntegrationProperties;
import com.example.paylink.BillerIntegration.dto.BillerPaymentRequest;
import com.sun.net.httpserver.HttpServer;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ElectroCoAdapterTest {
    private static final String SECRET = "electroco-v2-shared-secret";
    private HttpServer server;
    private ElectroCoAdapter adapter;
    private final AtomicReference<String> lastInquiryBody = new AtomicReference<>();
    private final AtomicReference<String> lastPaymentBody = new AtomicReference<>();

    @BeforeEach
    void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v2/inquiry", e -> {
            String req = new String(e.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            lastInquiryBody.set(req);
            if (!verifySignature(e.getRequestHeaders().getFirst("X-ElectroCo-Timestamp"),
                    e.getRequestHeaders().getFirst("X-ElectroCo-Signature"), "POST", "/api/v2/inquiry", req)) {
                e.sendResponseHeaders(401, 0);
                e.close();
                return;
            }
            byte[] body = "{\"billExists\":true,\"billRef\":\"ECO-V2-1\",\"dueAmountPiasters\":35000,\"statusMessage\":\"Bill found\"}"
                    .getBytes(StandardCharsets.UTF_8);
            e.getResponseHeaders().set("Content-Type", "application/json");
            e.sendResponseHeaders(200, body.length);
            e.getResponseBody().write(body);
            e.close();
        });
        server.createContext("/api/v2/payments", e -> {
            String req = new String(e.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            lastPaymentBody.set(req);
            String path = e.getRequestURI().getPath();
            if (!verifySignature(e.getRequestHeaders().getFirst("X-ElectroCo-Timestamp"),
                    e.getRequestHeaders().getFirst("X-ElectroCo-Signature"), e.getRequestMethod(), path, req)) {
                e.sendResponseHeaders(401, 0);
                e.close();
                return;
            }
            byte[] body = "{\"paymentState\":\"PAID\",\"billerTxId\":\"ECO-V2-PAY-1\",\"statusMessage\":\"Confirmed\"}"
                    .getBytes(StandardCharsets.UTF_8);
            e.getResponseHeaders().set("Content-Type", "application/json");
            e.sendResponseHeaders(200, body.length);
            e.getResponseBody().write(body);
            e.close();
        });
        server.start();
        BillerIntegrationProperties props = new BillerIntegrationProperties();
        props.getElectroco().setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
        props.getElectroco().setSigningSecret(SECRET);
        adapter = new ElectroCoAdapter(props, JsonMapper.builder().build());
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    void inquiryUsesV2SignedRequestAndConvertsPiastersToPounds() {
        var result = adapter.inquire(Map.of("meterNumber", "12345"));
        assertEquals(new BigDecimal("350.00"), result.amount());
        assertEquals("ECO-V2-1", result.billerReference());
        assertNotNull(lastInquiryBody.get());
        assertTrue(lastInquiryBody.get().contains("\"meterNo\":\"12345\""));
    }

    @Test
    void paymentSendsSignedV2PayloadWithPiastersAndMapsPaidResponse() {
        var result = adapter.pay(new BillerPaymentRequest("ELECTROCO", "ELECTRICITY_BILL", "PAY-1",
                new BigDecimal("352.50"), Map.of("meterNumber", "12345")), null);
        assertEquals("SUCCESS", result.outcome().name());
        assertEquals("ECO-V2-PAY-1", result.billerReference());
        assertNotNull(lastPaymentBody.get());
        assertTrue(lastPaymentBody.get().contains("\"txReference\":\"PAY-1\""));
        assertTrue(lastPaymentBody.get().contains("\"amountPiasters\":35250"));
    }

    private static boolean verifySignature(String ts, String sig, String method, String path, String body) {
        if (ts == null || sig == null) return false;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String canonical = ts + "." + method + "." + path + "." + (body == null ? "" : body);
            String expected = HexFormat.of().formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
            return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), sig.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            return false;
        }
    }
}
