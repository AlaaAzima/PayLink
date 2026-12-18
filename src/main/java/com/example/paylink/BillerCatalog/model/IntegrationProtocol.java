package com.example.paylink.BillerCatalog.model;

import java.util.Locale;

/** Supported wire protocols for biller adapters. */
public enum IntegrationProtocol {
    REST_JSON, SOAP_XML, ASYNC_REST_JSON, BATCH_CSV;

    public static IntegrationProtocol from(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Integration protocol is required");
        }
        String normalized = value.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace('/', '_');
        if (normalized.equals("REST")) normalized = "REST_JSON";
        if (normalized.equals("SOAP")) normalized = "SOAP_XML";
        if (normalized.equals("ASYNC_REST") || normalized.equals("REST_JSON_ASYNC")) normalized = "ASYNC_REST_JSON";
        try { return IntegrationProtocol.valueOf(normalized); }
        catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Unsupported integration protocol: " + value
                    + ". Supported values: REST_JSON, SOAP_XML, ASYNC_REST_JSON, BATCH_CSV");
        }
    }
}
