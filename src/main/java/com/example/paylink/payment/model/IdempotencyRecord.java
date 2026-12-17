package com.example.paylink.payment.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Identity record of an idempotent payment request.
 *
 * <p>The database unique constraint on {@code (customer_id, idempotency_key)} guarantees that one
 * customer + key can only ever create one payment. This class adds the second half of the FR-10
 * contract: the same key may only be replayed with the <em>same</em> business data. It computes a
 * deterministic SHA-256 fingerprint of the request fields (customer, agent, biller, service,
 * inquiry, principal, currency and customer inputs) which is stored on the {@link Payment} row
 * and compared on every replay, plus the (de)serialization of the customer inputs that must be
 * kept for later biller status re-queries.
 */
public final class IdempotencyRecord {

    private IdempotencyRecord() {
    }

    public static String fingerprint(
            String customerId,
            String agentId,
            String billerId,
            String billerServiceId,
            String billInquiryId,
            BigDecimal principalAmount,
            String currency,
            Map<String, String> customerInputs) {
        StringBuilder canonical = new StringBuilder();
        canonical.append(field(normalize(customerId)));
        canonical.append(field(normalize(agentId)));
        canonical.append(field(normalize(billerId)));
        canonical.append(field(normalize(billerServiceId)));
        canonical.append(field(normalize(billInquiryId)));
        canonical.append(field(principalAmount == null
                ? null
                : principalAmount.setScale(2, RoundingMode.HALF_EVEN).toPlainString()));
        String normalizedCurrency = normalize(currency);
        canonical.append(field(normalizedCurrency == null
                ? null
                : normalizedCurrency.toUpperCase(Locale.ROOT)));
        if (customerInputs != null) {
            for (Map.Entry<String, String> entry : new TreeMap<>(customerInputs).entrySet()) {
                canonical.append(field(normalize(entry.getKey())));
                canonical.append(field(normalize(entry.getValue())));
            }
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(canonical.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }

    /** Serializes customer inputs as sorted {@code key=value} lines for durable storage. */
    public static String serializeInputs(Map<String, String> inputs) {
        if (inputs == null || inputs.isEmpty()) {
            return null;
        }
        StringBuilder serialized = new StringBuilder();
        for (Map.Entry<String, String> entry : new TreeMap<>(inputs).entrySet()) {
            String key = normalize(entry.getKey());
            if (key == null) {
                continue;
            }
            if (serialized.length() > 0) {
                serialized.append('\n');
            }
            serialized.append(key).append('=').append(entry.getValue() == null ? "" : entry.getValue().trim());
        }
        return serialized.length() == 0 ? null : serialized.toString();
    }

    /** Inverse of {@link #serializeInputs(Map)}; returns an empty map for null/blank content. */
    public static Map<String, String> parseInputs(String serialized) {
        Map<String, String> inputs = new LinkedHashMap<>();
        if (serialized == null || serialized.isBlank()) {
            return inputs;
        }
        for (String line : serialized.split("\n")) {
            int separator = line.indexOf('=');
            if (separator <= 0) {
                continue;
            }
            inputs.put(line.substring(0, separator).trim(), line.substring(separator + 1).trim());
        }
        return inputs;
    }

    private static String field(String normalized) {
        return normalized == null ? "N;" : "S" + normalized.length() + ":" + normalized + ";";
    }

    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
