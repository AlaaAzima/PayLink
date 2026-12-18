package com.example.paylink.FeesAndCommissions;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class PropertiesPromotionProviderTest {

    private static final Instant START_AT = Instant.parse("2026-12-01T08:00:00Z");
    private static final Instant END_AT = Instant.parse("2026-12-31T08:00:00Z");

    private static FeeProperties propertiesWithPromotion(String billerId, boolean active) {
        FeeProperties.PromotionSettings settings = new FeeProperties.PromotionSettings();
        settings.setBillerId(billerId);
        settings.setStartAt(START_AT);
        settings.setEndAt(END_AT);
        settings.setActive(active);

        FeeProperties props = new FeeProperties();
        props.setPromotion(settings);
        return props;
    }

    // ---- 4: configured biller ----

    @Test
    void findByBillerId_configuredBiller_returnsThePromotion() {
        PropertiesPromotionProvider provider =
                new PropertiesPromotionProvider(propertiesWithPromotion("ELECTRO", true));

        Optional<Promotion> promotion = provider.findByBillerId("ELECTRO");

        assertThat(promotion).isPresent();
        assertThat(promotion.get().billerId()).isEqualTo("ELECTRO");
        assertThat(promotion.get().startAt()).isEqualTo(START_AT);
        assertThat(promotion.get().endAt()).isEqualTo(END_AT);
        assertThat(promotion.get().active()).isTrue();
    }

    // ---- 4: other biller / nothing configured ----

    @Test
    void findByBillerId_otherBiller_returnsEmpty() {
        PropertiesPromotionProvider provider =
                new PropertiesPromotionProvider(propertiesWithPromotion("ELECTRO", true));

        assertThat(provider.findByBillerId("AQUA")).isEmpty();
    }

    @Test
    void findByBillerId_noPromotionConfigured_returnsEmpty() {
        PropertiesPromotionProvider provider = new PropertiesPromotionProvider(new FeeProperties());

        assertThat(provider.findByBillerId("ELECTRO")).isEmpty();
    }

    // ---- the active flag is passed on; FeeCalculator decides what it means ----

    @Test
    void findByBillerId_inactivePromotion_isReturnedWithActiveFalse() {
        PropertiesPromotionProvider provider =
                new PropertiesPromotionProvider(propertiesWithPromotion("ELECTRO", false));

        Optional<Promotion> promotion = provider.findByBillerId("ELECTRO");

        assertThat(promotion).isPresent();
        assertThat(promotion.get().active()).isFalse();
    }

    // ---- 5: nothing is hard-coded ----

    @Test
    void findByBillerId_changedBillerAndDates_returnsTheChangedValues() {
        FeeProperties props = propertiesWithPromotion("AQUA", true);
        props.getPromotion().setStartAt(Instant.parse("2027-02-01T08:00:00Z"));
        props.getPromotion().setEndAt(Instant.parse("2027-02-28T08:00:00Z"));
        PropertiesPromotionProvider provider = new PropertiesPromotionProvider(props);

        assertThat(provider.findByBillerId("ELECTRO")).isEmpty();
        Optional<Promotion> promotion = provider.findByBillerId("AQUA");
        assertThat(promotion).isPresent();
        assertThat(promotion.get().startAt()).isEqualTo(Instant.parse("2027-02-01T08:00:00Z"));
        assertThat(promotion.get().endAt()).isEqualTo(Instant.parse("2027-02-28T08:00:00Z"));
    }
}