package com.example.paylink.FeesAndCommissions;

import java.util.Optional;

public interface PromotionProvider {

    Optional<Promotion> findByBillerId(String billerId);
}