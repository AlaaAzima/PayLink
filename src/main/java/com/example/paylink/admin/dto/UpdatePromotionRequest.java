package com.example.paylink.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

public record UpdatePromotionRequest(
        @NotBlank(message = "billerId is required")
        String billerId,
        @NotNull(message = "startDate is required")
        LocalDate startDate,
        @NotNull(message = "endDate is required")
        LocalDate endDate,
        boolean active,
        String adminId,
        @NotBlank(message = "reason is required for auditability")
        String reason
) {
}
