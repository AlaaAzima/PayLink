package com.example.paylink.FeesAndCommissions;

import java.time.Instant;

public record Promotion(String promotionId, String billerId, Instant startAt, Instant endAt, boolean active) {
}