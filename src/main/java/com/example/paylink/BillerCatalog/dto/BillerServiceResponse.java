package com.example.paylink.BillerCatalog.dto;

import java.math.BigDecimal;

public record BillerServiceResponse(
        String serviceId,
        String billerId,
        String billerName,
        String name,
        String requiredInputFields,
        BigDecimal minPayment,
        BigDecimal maxPayment,
        boolean inquirySupported,
        boolean enabled

) {
}
