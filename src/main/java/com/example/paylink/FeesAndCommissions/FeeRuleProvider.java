package com.example.paylink.FeesAndCommissions;

import java.util.Optional;

public interface FeeRuleProvider {

    Optional<FeeRule> findByServiceId(String serviceId);
}