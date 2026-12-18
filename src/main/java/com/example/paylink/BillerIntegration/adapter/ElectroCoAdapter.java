package com.example.paylink.BillerIntegration.adapter;

import com.example.paylink.BillerIntegration.config.BillerIntegrationProperties;
import com.example.paylink.BillerIntegration.dto.AdapterInquiryResult;
import com.example.paylink.BillerIntegration.dto.AdapterPaymentResult;
import com.example.paylink.BillerIntegration.dto.BillerOutcome;
import com.example.paylink.BillerIntegration.dto.BillerPaymentRequest;
import com.example.paylink.BillerIntegration.exception.BillerIntegrationException;
import com.example.paylink.BillerIntegration.exception.BillerTimeoutException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Map;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * ElectroCo API v2 adapter: uses renamed v2 endpoints/fields, integer piasters
 * ({@code amount * 100}), and HMAC-SHA256 request signing via {@code X-ElectroCo-Signature}.
 */
@Component
public class ElectroCoAdapter extends AbstractHttpBillerAdapter {

    private static final String SIGNATURE_HEADER = "X-ElectroCo-Signature";
    private static final String TIMESTAMP_HEADER = "X-ElectroCo-Timestamp";

    private final String signingSecret;

    public ElectroCoAdapter(BillerIntegrationProperties properties, ObjectMapper mapper) {
        super(properties, mapper, properties.getElectroco().getBaseUrl());
        this.signingSecret = properties.getElectroco().getSigningSecret();
    }

    @Override
    public boolean supports(String billerName) {
        return "ElectroCo".equalsIgnoreCase(billerName);
    }

    @Override
    public String protocol() {
        return "REST/JSON";
    }

    @Override
    public AdapterInquiryResult inquire(Map<String, String> inputFields) {
        String meter = inputFields == null ? null : inputFields.get("meterNumber");
        if (meter == null || meter.isBlank()) {
            throw new BillerIntegrationException("ElectroCo requires meterNumber");
        }
        try {
            String body = mapper.writeValueAsString(Map.of("meterNo", meter));
            JsonNode response = json(sendSigned("/api/v2/inquiry", "POST", "application/json", body));
            if (!response.path("billExists").asBoolean(false)) {
                throw new BillerIntegrationException("ElectroCo bill was not found");
            }
            long duePiasters = response.path("dueAmountPiasters").asLong(-1);
            if (duePiasters < 0) {
                throw new BillerIntegrationException("ElectroCo v2 inquiry response missing dueAmountPiasters");
            }
            BigDecimal pounds = BigDecimal.valueOf(duePiasters, 2);
            return new AdapterInquiryResult(
                    response.path("billRef").asText(null),
                    pounds,
                    response.path("statusMessage").asText("Bill found"));
        } catch (tools.jackson.core.JacksonException ex) {
            throw new BillerIntegrationException("Could not create ElectroCo v2 inquiry request", ex);
        }
    }

    @Override
    public AdapterPaymentResult pay(BillerPaymentRequest request, String callbackUrl) {
        try {
            long amountPiasters = toPiasters(request.amount());
            String meter = request.inputFields() == null
                    ? ""
                    : request.inputFields().getOrDefault("meterNumber", "");
            String body = mapper.writeValueAsString(Map.of(
                    "txReference", request.paymentReference(),
                    "amountPiasters", amountPiasters,
                    "meterNo", meter,
                    "attributes", request.inputFields() == null ? Map.of() : request.inputFields()));
            return mapV2PaymentResult(json(sendSigned("/api/v2/payments", "POST", "application/json", body)));
        } catch (tools.jackson.core.JacksonException ex) {
            throw new BillerIntegrationException("Could not create ElectroCo v2 payment request", ex);
        }
    }

    @Override
    public AdapterPaymentResult queryPayment(String reference) {
        return mapV2PaymentResult(json(sendSigned("/api/v2/payments/" + reference, "GET", null, null)));
    }

    private AdapterPaymentResult mapV2PaymentResult(JsonNode node) {
        String state = node.path("paymentState").asText("UNKNOWN").toUpperCase();
        BillerOutcome outcome = switch (state) {
            case "PAID", "SUCCESS" -> BillerOutcome.SUCCESS;
            case "REJECTED", "FAILED" -> BillerOutcome.FAILED;
            case "ACCEPTED", "PENDING" -> BillerOutcome.ACCEPTED;
            default -> BillerOutcome.UNKNOWN;
        };
        return new AdapterPaymentResult(
                node.path("billerTxId").asText(null),
                outcome,
                node.path("statusMessage").asText(""));
    }

    private String sendSigned(String path, String method, String contentType, String body) {
        String payload = body == null ? "" : body;
        String timestamp = String.valueOf(System.currentTimeMillis());
        String signature = sign(timestamp, method, path, payload);
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                    .timeout(requestTimeout)
                    .header("Accept", "application/json")
                    .header(TIMESTAMP_HEADER, timestamp)
                    .header(SIGNATURE_HEADER, signature);
            if (contentType != null) {
                builder.header("Content-Type", contentType);
            }
            if ("GET".equals(method)) {
                builder.GET();
            } else {
                builder.method(method, HttpRequest.BodyPublishers.ofString(payload));
            }
            HttpResponse<String> response = client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new BillerIntegrationException("Biller returned HTTP " + response.statusCode());
            }
            return response.body();
        } catch (java.net.http.HttpTimeoutException ex) {
            throw new BillerTimeoutException("Biller request exceeded " + requestTimeout, ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new BillerIntegrationException("Biller request was interrupted", ex);
        } catch (IOException | IllegalArgumentException ex) {
            throw new BillerIntegrationException("Could not communicate with biller: " + ex.getMessage(), ex);
        }
    }

    private String sign(String timestamp, String method, String path, String payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(signingSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String canonical = timestamp + "." + method + "." + path + "." + payload;
            return HexFormat.of().formatHex(mac.doFinal(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new BillerIntegrationException("Could not sign ElectroCo v2 request", ex);
        }
    }

    private static long toPiasters(BigDecimal pounds) {
        return pounds.setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact();
    }
}
