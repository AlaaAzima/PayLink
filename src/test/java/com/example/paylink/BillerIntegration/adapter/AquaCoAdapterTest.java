package com.example.paylink.BillerIntegration.adapter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import com.example.paylink.BillerIntegration.config.BillerIntegrationProperties;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AquaCoAdapterTest {
    private HttpServer server;
    private AquaCoAdapter adapter;
    @BeforeEach void setUp() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/soap", e -> {
            String request = new String(e.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String response = request.contains("BillInquiry")
                    ? "<Envelope><resultCode>00</resultCode><billReference>AQUA-1</billReference><dueAmount>350.00</dueAmount></Envelope>"
                    : "<Envelope><resultCode>00</resultCode><billerReference>AQUA-PAY-1</billerReference></Envelope>";
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8); e.sendResponseHeaders(200, bytes.length);
            e.getResponseBody().write(bytes); e.close();
        });
        server.start();
        BillerIntegrationProperties props = new BillerIntegrationProperties();
        props.getAquaco().setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort());
        adapter = new AquaCoAdapter(props, JsonMapper.builder().build());
    }
    @AfterEach void tearDown() { server.stop(0); }
    @Test void inquiryUsesXmlAndParsesDueAmount() {
        var result = adapter.inquire(Map.of("accountNumber", "W-22"));
        assertEquals(new BigDecimal("350.00"), result.amount());
        assertEquals("AQUA-1", result.billerReference());
    }
}
