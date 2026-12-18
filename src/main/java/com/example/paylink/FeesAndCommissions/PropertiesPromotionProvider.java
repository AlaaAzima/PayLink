package com.example.paylink.FeesAndCommissions;

import java.util.Optional;

public class PropertiesPromotionProvider implements PromotionProvider {

    private final FeeProperties properties;

    public PropertiesPromotionProvider(FeeProperties properties) {
        this.properties = properties;
    }

    @Override
    public Optional<Promotion> findByBillerId(String billerId) {
        FeeProperties.PromotionSettings settings = properties.getPromotion();
        if (settings == null || settings.getBillerId() == null
                || !settings.getBillerId().equals(billerId)) {
            return Optional.empty();
        }
        return Optional.of(new Promotion("PROMO-" + settings.getBillerId(), settings.getBillerId(),
                settings.getStartAt(), settings.getEndAt(), settings.isActive()));
    }
}