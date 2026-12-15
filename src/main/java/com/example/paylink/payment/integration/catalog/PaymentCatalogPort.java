package com.example.paylink.payment.integration.catalog;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public interface PaymentCatalogPort {
    PaymentCatalogServiceInfo validateServiceAndAmount(String billerId, String serviceId, BigDecimal amount);
    void validateCustomerInputs(String billerId, String serviceId, Map<String, String> inputs);
    boolean isInquirySupported(String billerId, String serviceId);
    List<String> getRequiredInputFields(String billerId, String serviceId);
}
