package com.example.paylink.admin.dto;

import java.time.Instant;

public record PromotionResponse(
        String promotionId,
        String billerId,
        Instant startAt,
        Instant endAt,
        boolean active,
        String updatedByAdminId,
        Instant updatedAt
) {
}
