package com.example.paylink.payment.integration.catalog;

import java.math.BigDecimal;

public record PaymentCatalogServiceInfo(
        String serviceId, String billerId, String billerName, String serviceName,
        String requiredInputFields, BigDecimal minPayment, BigDecimal maxPayment,
        boolean inquirySupported) {
}
