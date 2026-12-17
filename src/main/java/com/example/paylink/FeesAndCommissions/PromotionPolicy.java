package com.example.paylink.FeesAndCommissions;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

public class PromotionPolicy {

    private static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");

    public boolean isActive(Promotion promotion, Instant at) {
        if (!promotion.active()) {
            return false;
        }
        LocalDate day = at.atZone(CAIRO).toLocalDate();
        LocalDate startDay = promotion.startAt().atZone(CAIRO).toLocalDate();
        LocalDate endDay = promotion.endAt().atZone(CAIRO).toLocalDate();
        return !day.isBefore(startDay) && !day.isAfter(endDay);
    }
}