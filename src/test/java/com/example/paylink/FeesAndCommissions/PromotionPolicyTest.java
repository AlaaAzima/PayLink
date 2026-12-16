package com.example.paylink.FeesAndCommissions;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class PromotionPolicyTest {

    // Cairo dates: start 2026-12-01, end 2026-12-31 (Cairo is UTC+2 in winter)
    private static final Instant START_AT = Instant.parse("2026-12-01T08:00:00Z");
    private static final Instant END_AT = Instant.parse("2026-12-31T08:00:00Z");

    private PromotionPolicy policy;
    private Promotion promotion;

    @BeforeEach
    void setUp() {
        policy = new PromotionPolicy();
        promotion = new Promotion("PROMO-1", "ELECTRO", START_AT, END_AT, true);
    }

    // ---- the four boundaries and the UTC-vs-Cairo case ----

    @ParameterizedTest(name = "initiation {0} -> active = {1}")
    @CsvSource({
            "2026-11-30T21:59:59Z, false",  // 2026-11-30 23:59:59 Cairo: day before start
            "2026-11-30T22:00:00Z, true",   // 2026-12-01 00:00:00 Cairo: start date inclusive
            "2026-12-31T21:59:59Z, true",   // 2026-12-31 23:59:59 Cairo: end date inclusive
            "2026-12-31T22:00:00Z, false",  // 2027-01-01 00:00:00 Cairo: day after end
            "2026-12-31T22:30:00Z, false"   // still Dec 31 in UTC, but Jan 1 in Cairo: Cairo is used, not UTC
    })
    void isActive_boundaryInstants(String initiatedAt, boolean expected) {
        boolean active = policy.isActive(promotion, Instant.parse(initiatedAt));

        assertThat(active).isEqualTo(expected);
    }

    // ---- inside the range ----

    @Test
    void isActive_middleOfPeriod_returnsTrue() {
        boolean active = policy.isActive(promotion, Instant.parse("2026-12-15T12:00:00Z"));

        assertThat(active).isTrue();
    }

    // ---- only the Cairo date matters, not the time of day ----

    @Test
    void isActive_startDate_initiationEarlierThanStartTimeOfDay_returnsTrue() {
        // 2026-12-01T00:00:00Z = 02:00 Cairo on the start date, earlier than startAt's 08:00Z, same Cairo date
        boolean active = policy.isActive(promotion, Instant.parse("2026-12-01T00:00:00Z"));

        assertThat(active).isTrue();
    }

    @Test
    void isActive_endDate_initiationLaterThanEndTimeOfDay_returnsTrue() {
        // 2026-12-31T20:00:00Z = 22:00 Cairo on the end date, later than endAt's 08:00Z, same Cairo date
        boolean active = policy.isActive(promotion, Instant.parse("2026-12-31T20:00:00Z"));

        assertThat(active).isTrue();
    }

    // ---- active flag ----

    @Test
    void isActive_activeFlagFalse_returnsFalse_evenInsideDateRange() {
        Promotion disabled = new Promotion("PROMO-1", "ELECTRO", START_AT, END_AT, false);

        boolean active = policy.isActive(disabled, Instant.parse("2026-12-15T12:00:00Z"));

        assertThat(active).isFalse();
    }
}