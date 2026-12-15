package com.example.paylink.AccountsAndWallet.dto;

import java.time.Instant;
import java.util.Map;

/**
 * Standard error response payload returned by the AccountsAndWallet REST API.
 */
public record ApiErrorResponse(
        Instant timestamp,
        int status,
        String error,
        String message,
        String path,
        Map<String, String> validationErrors
) {
}
