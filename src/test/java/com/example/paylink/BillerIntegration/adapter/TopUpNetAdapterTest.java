package com.example.paylink.BillerIntegration.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import com.example.paylink.BillerIntegration.config.BillerIntegrationProperties;
import com.example.paylink.BillerIntegration.dto.BillerPaymentRequest;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.math.BigDecimal;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TopUpNetAdapterTest {
    private HttpServer server;
    private TopUpNetAdapter adapter;
    @BeforeEach void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/payments", e -> {
            byte[] body = "{\"status\":\"ACCEPTED\",\"billerReference\":\"TOPUP-1\"}".getBytes();
            e.sendResponseHeaders(202, body.length); e.getResponseBody().write(body); e.close();
        });
        server.start();
        BillerIntegrationProperties props = new BillerIntegrationProperties();
        props.getTopupnet().setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
        adapter = new TopUpNetAdapter(props, JsonMapper.builder().build());
    }
    @AfterEach void tearDown() { server.stop(0); }
    @Test void paymentReturnsAcceptedNotFinalSuccess() {
        var result = adapter.pay(new BillerPaymentRequest("TOPUPNET", "MOBILE_TOPUP", "PAY-T1",
                new BigDecimal("50.00"), Map.of("phoneNumber", "01000000000")), "http://localhost/callback");
        assertEquals("ACCEPTED", result.outcome().name());
    }
}
