package com.example.paylink.BillerIntegration.adapter;

import com.example.paylink.BillerIntegration.config.BillerIntegrationProperties;
import com.example.paylink.BillerIntegration.exception.BillerIntegrationException;
import com.example.paylink.BillerIntegration.exception.BillerTimeoutException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.Executors;

abstract class AbstractHttpBillerAdapter implements BillerAdapter {
    protected final HttpClient client;
    protected final ObjectMapper mapper;
    protected final Duration requestTimeout;
    protected final String baseUrl;

    AbstractHttpBillerAdapter(BillerIntegrationProperties properties, ObjectMapper mapper, String baseUrl) {
        this.client = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(properties.getConnectTimeout())
                .executor(Executors.newVirtualThreadPerTaskExecutor())
                .build();
        this.mapper = mapper;
        this.requestTimeout = properties.getRequestTimeout();
        this.baseUrl = baseUrl.replaceAll("/$", "");
    }

    protected String send(String path, String method, String contentType, String body) {
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(baseUrl + path))
                    .timeout(requestTimeout).header("Accept", "application/json, text/xml");
            if (contentType != null) builder.header("Content-Type", contentType);
            if ("GET".equals(method)) builder.GET();
            else builder.method(method, HttpRequest.BodyPublishers.ofString(body == null ? "" : body));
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

    protected JsonNode json(String body) {
        try { return mapper.readTree(body); }
        catch (JacksonException ex) { throw new BillerIntegrationException("Invalid JSON response from biller", ex); }
    }

    protected com.example.paylink.BillerIntegration.dto.AdapterPaymentResult paymentResult(JsonNode node) {
        String status = node.path("status").asText("UNKNOWN").toUpperCase();
        com.example.paylink.BillerIntegration.dto.BillerOutcome outcome = switch (status) {
            case "SUCCESS", "PAID" -> com.example.paylink.BillerIntegration.dto.BillerOutcome.SUCCESS;
            case "FAILED", "REJECTED" -> com.example.paylink.BillerIntegration.dto.BillerOutcome.FAILED;
            case "ACCEPTED", "PENDING" -> com.example.paylink.BillerIntegration.dto.BillerOutcome.ACCEPTED;
            default -> com.example.paylink.BillerIntegration.dto.BillerOutcome.UNKNOWN;
        };
        return new com.example.paylink.BillerIntegration.dto.AdapterPaymentResult(
                node.path("billerReference").asText(null), outcome, node.path("message").asText(""));
    }
}
