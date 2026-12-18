package com.example.paylink.BillerIntegration.dto;

public record CallbackResponse(String eventId, boolean accepted, boolean duplicate, String message) {
}
