package com.example.paylink.mockbiller;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small independent mock HTTP server. Configure BILLER_TYPE as ELECTROCO, AQUACO or TOPUPNET. */
public final class MockBillerServer {
    private static final Map<String, String> PAYMENT_STATES = new ConcurrentHashMap<>();
    private static final ScheduledExecutorService CALLBACKS = Executors.newScheduledThreadPool(1);
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final String TYPE = System.getenv().getOrDefault("BILLER_TYPE", "ELECTROCO").toUpperCase();
    private static final long CALLBACK_DELAY_MS = Long.parseLong(System.getenv().getOrDefault("CALLBACK_DELAY_MS", "120000"));
    private static final long DELAY_MS = Long.parseLong(System.getenv().getOrDefault("DELAY_MS", TYPE.equals("AQUACO") ? "3000" : "0"));
    private static final String CALLBACK_STATUS = System.getenv().getOrDefault("CALLBACK_STATUS", "SUCCESS").toUpperCase();
    private static final boolean DUPLICATE_CALLBACK = Boolean.parseBoolean(System.getenv().getOrDefault("DUPLICATE_CALLBACK", "false"));
    private static final String ELECTROCO_SECRET = System.getenv().getOrDefault("ELECTROCO_SIGNING_SECRET", "electroco-v2-shared-secret");

    private MockBillerServer() { }
    public static void main(String[] args) throws Exception {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8091"));
        HttpServer server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 512);
        server.createContext("/", MockBillerServer::handle);
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        System.out.println(TYPE + " mock biller listening on " + port);
    }
    private static void handle(HttpExchange exchange) throws IOException {
        if (DELAY_MS > 0) {
            try { Thread.sleep(DELAY_MS); }
            catch (InterruptedException ex) { Thread.currentThread().interrupt(); respond(exchange, 503, "text/plain", "interrupted"); return; }
        }
        String path = exchange.getRequestURI().getPath();
        String method = exchange.getRequestMethod();
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        try {
            if (TYPE.equals("AQUACO")) handleAqua(exchange, path, method, body);
            else if (TYPE.equals("TOPUPNET")) handleTopUp(exchange, path, method, body);
            else handleElectro(exchange, path, method, body);
        } catch (Exception ex) {
            respond(exchange, 500, "application/json", "{\"error\":\"MOCK_SERVER_ERROR\",\"message\":\"" + safe(ex.getMessage()) + "\"}");
        }
    }
    private static void handleElectro(HttpExchange ex, String path, String method, String body) throws IOException {
        if (path.equals("/health")) { respond(ex, 200, "text/plain", "OK"); return; }
        if (path.startsWith("/api/v2/")) {
            if (!verifyElectroV2Signature(ex, path, method, body)) {
                respond(ex, 401, "application/json", "{\"error\":\"INVALID_SIGNATURE\",\"statusMessage\":\"Invalid ElectroCo v2 HMAC signature\"}");
                return;
            }
            if (path.equals("/api/v2/inquiry") && method.equals("POST")) {
                if (Boolean.parseBoolean(System.getenv().getOrDefault("FAIL_INQUIRY", "false"))) {
                    respond(ex, 503, "application/json", "{\"billExists\":false,\"statusMessage\":\"ElectroCo inquiry unavailable\"}"); return;
                }
                String meter = capture(body, "meterNo");
                if (meter == null || meter.isBlank()) { respond(ex, 400, "application/json", "{\"billExists\":false}"); return; }
                respond(ex, 200, "application/json", "{\"billExists\":true,\"billRef\":\"ECO-V2-" + safe(meter) + "\",\"dueAmountPiasters\":35000,\"statusMessage\":\"Bill found\"}"); return;
            }
            if (path.equals("/api/v2/payments") && method.equals("POST")) {
                String ref = capture(body, "txReference");
                boolean failed = Boolean.parseBoolean(System.getenv().getOrDefault("FAIL_PAYMENT", "false"));
                PAYMENT_STATES.put(ref, failed ? "REJECTED" : "PAID");
                respond(ex, 200, "application/json", "{\"paymentState\":\"" + (failed ? "REJECTED" : "PAID")
                        + "\",\"billerTxId\":\"ECO-V2-PAY-" + safe(ref) + "\",\"statusMessage\":\""
                        + (failed ? "ElectroCo rejected payment" : "Payment confirmed") + "\"}"); return;
            }
            if (path.startsWith("/api/v2/payments/") && method.equals("GET")) {
                String ref = path.substring(path.lastIndexOf('/') + 1);
                String state = PAYMENT_STATES.getOrDefault(ref, "UNKNOWN");
                respond(ex, 200, "application/json", "{\"paymentState\":\"" + state + "\",\"billerTxId\":\"ECO-V2-PAY-" + safe(ref) + "\",\"statusMessage\":\"" + state + "\"}"); return;
            }
        }
        if (path.equals("/api/inquiry") && method.equals("POST")) {
            if (Boolean.parseBoolean(System.getenv().getOrDefault("FAIL_INQUIRY", "false"))) {
                respond(ex, 503, "application/json", "{\"found\":false,\"message\":\"ElectroCo inquiry unavailable\"}"); return;
            }
            String meter = capture(body, "meterNumber");
            if (meter == null || meter.isBlank()) { respond(ex, 400, "application/json", "{\"found\":false}"); return; }
            respond(ex, 200, "application/json", "{\"found\":true,\"billerReference\":\"ECO-" + safe(meter) + "\",\"amount\":\"350.00\",\"message\":\"Bill found\"}"); return;
        }
        if (path.equals("/api/payments") && method.equals("POST")) {
            String ref = capture(body, "paymentReference");
            boolean failed = Boolean.parseBoolean(System.getenv().getOrDefault("FAIL_PAYMENT", "false"));
            PAYMENT_STATES.put(ref, failed ? "FAILED" : "SUCCESS");
            respond(ex, 200, "application/json", "{\"status\":\"" + (failed ? "FAILED" : "SUCCESS")
                    + "\",\"billerReference\":\"ECO-PAY-" + safe(ref) + "\",\"message\":\""
                    + (failed ? "ElectroCo rejected payment" : "Payment confirmed") + "\"}"); return;
        }
        if (path.startsWith("/api/payments/") && method.equals("GET")) { statusJson(ex, path.substring(path.lastIndexOf('/') + 1)); return; }
        respond(ex, 404, "application/json", "{\"error\":\"NOT_FOUND\"}");
    }
    private static boolean verifyElectroV2Signature(HttpExchange ex, String path, String method, String body) {
        String ts = ex.getRequestHeaders().getFirst("X-ElectroCo-Timestamp");
        String sig = ex.getRequestHeaders().getFirst("X-ElectroCo-Signature");
        if (ts == null || ts.isBlank() || sig == null || sig.isBlank()) return false;
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(ELECTROCO_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String canonical = ts + "." + method + "." + path + "." + (body == null ? "" : body);
            String expected = java.util.HexFormat.of().formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
            return java.security.MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), sig.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) { return false; }
    }
    private static void handleAqua(HttpExchange ex, String path, String method, String body) throws IOException {
        if (path.equals("/health")) { respond(ex, 200, "text/plain", "OK"); return; }
        if (path.equals("/soap") && method.equals("POST")) {
            String ref = capture(body, "paymentRef");
            if (ref == null) {
                if (Boolean.parseBoolean(System.getenv().getOrDefault("FAIL_INQUIRY", "false"))) {
                    respond(ex, 200, "text/xml; charset=utf-8", "<Envelope><resultCode>12</resultCode><errorMessage>Account not found</errorMessage></Envelope>"); return;
                }
                String account = capture(body, "accountNo");
                String xml = "<Envelope><Body><BillInquiryResponse><resultCode>00</resultCode><billReference>AQUA-" + safe(account)
                        + "</billReference><dueAmount>350.00</dueAmount></BillInquiryResponse></Body></Envelope>";
                respond(ex, 200, "text/xml; charset=utf-8", xml); return;
            }
            String amount = capture(body, "paymentAmount");
            boolean accepted = amount != null && new java.math.BigDecimal(amount).compareTo(new java.math.BigDecimal("350.00")) <= 0
                    && !Boolean.parseBoolean(System.getenv().getOrDefault("FAIL_PAYMENT", "false"));
            PAYMENT_STATES.put(ref, accepted ? "SUCCESS" : "FAILED");
            String code = accepted ? "00" : "AMOUNT_EXCEEDS_BILL";
            String xml = "<Envelope><Body><BillPaymentResponse><resultCode>" + code + "</resultCode><billerReference>AQUA-PAY-" + safe(ref)
                    + "</billerReference><errorMessage>" + (accepted ? "Payment confirmed" : "Payment exceeds bill amount")
                    + "</errorMessage></BillPaymentResponse></Body></Envelope>";
            respond(ex, 200, "text/xml; charset=utf-8", xml); return;
        }
        if (path.startsWith("/soap/status/") && method.equals("GET")) {
            String ref = path.substring(path.lastIndexOf('/') + 1); String state = PAYMENT_STATES.getOrDefault(ref, "UNKNOWN");
            String code = "SUCCESS".equals(state) ? "00" : "FAILED".equals(state) ? "05" : "09";
            respond(ex, 200, "text/xml; charset=utf-8", "<Envelope><Body><StatusResponse><resultCode>" + code
                    + "</resultCode><billerReference>AQUA-PAY-" + safe(ref) + "</billerReference><errorMessage>" + state
                    + "</errorMessage></StatusResponse></Body></Envelope>"); return;
        }
        respond(ex, 404, "text/xml", "<error>NOT_FOUND</error>");
    }
    private static void handleTopUp(HttpExchange ex, String path, String method, String body) throws IOException {
        if (path.equals("/health")) { respond(ex, 200, "text/plain", "OK"); return; }
        if (path.equals("/api/payments") && method.equals("POST")) {
            String ref = capture(body, "paymentReference"); String callback = capture(body, "callbackUrl");
            PAYMENT_STATES.put(ref, "ACCEPTED");
            CALLBACKS.schedule(() -> sendCallback(callback, ref), CALLBACK_DELAY_MS, TimeUnit.MILLISECONDS);
            respond(ex, 202, "application/json", "{\"status\":\"ACCEPTED\",\"billerReference\":\"TOPUP-" + safe(ref) + "\",\"message\":\"Accepted; callback will follow\"}"); return;
        }
        if (path.startsWith("/api/payments/") && method.equals("GET")) { statusJson(ex, path.substring(path.lastIndexOf('/') + 1)); return; }
        respond(ex, 404, "application/json", "{\"error\":\"NOT_FOUND\"}");
    }
    private static void sendCallback(String callback, String ref) {
        if (callback == null || callback.isBlank()) return;
        try {
            String status = Boolean.parseBoolean(System.getenv().getOrDefault("FAIL_PAYMENT", "false")) ? "FAILED" : CALLBACK_STATUS;
            String payload = "{\"eventId\":\"TOPUP-EVENT-" + safe(ref) + "\",\"paymentReference\":\"" + safe(ref)
                    + "\",\"status\":\"" + status + "\",\"reason\":\"TopUpNet callback result\"}";
            HttpRequest request = HttpRequest.newBuilder(URI.create(callback)).header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(payload)).build();
            HTTP.send(request, HttpResponse.BodyHandlers.discarding());
            if (DUPLICATE_CALLBACK) HTTP.send(request, HttpResponse.BodyHandlers.discarding());
            PAYMENT_STATES.put(ref, status);
        } catch (Exception ex) { System.err.println("Callback delivery failed: " + ex.getMessage()); }
    }
    private static void statusJson(HttpExchange ex, String ref) throws IOException {
        String state = PAYMENT_STATES.getOrDefault(ref, "UNKNOWN");
        respond(ex, 200, "application/json", "{\"status\":\"" + state + "\",\"billerReference\":\"MOCK-" + safe(ref) + "\",\"message\":\"" + state + "\"}");
    }
    private static String capture(String body, String field) {
        Matcher json = Pattern.compile("\"" + Pattern.quote(field) + "\"\\s*:\\s*\"?([^\",}]+)", Pattern.CASE_INSENSITIVE).matcher(body);
        if (json.find()) return json.group(1).trim();
        Matcher xml = Pattern.compile("<" + Pattern.quote(field) + ">(.*?)</" + Pattern.quote(field) + ">", Pattern.CASE_INSENSITIVE | Pattern.DOTALL).matcher(body);
        return xml.find() ? xml.group(1).trim() : null;
    }
    private static String safe(String value) { return value == null ? "" : value.replace("\\", "").replace("\"", "").replace("<", "").replace(">", ""); }
    private static void respond(HttpExchange ex, int status, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8); ex.getResponseHeaders().set("Content-Type", type);
        ex.sendResponseHeaders(status, bytes.length); ex.getResponseBody().write(bytes); ex.close();
    }
}
