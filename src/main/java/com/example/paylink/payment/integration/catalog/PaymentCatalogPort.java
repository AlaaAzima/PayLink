package com.example.paylink.payment.integration.catalog;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public interface PaymentCatalogPort {
    /** Resolves an active biller service without an amount (used by bill inquiry). */
    PaymentCatalogServiceInfo getService(String billerId, String serviceId);
    PaymentCatalogServiceInfo validateServiceAndAmount(String billerId, String serviceId, BigDecimal amount);
    void validateCustomerInputs(String billerId, String serviceId, Map<String, String> inputs);
    boolean isInquirySupported(String billerId, String serviceId);
    List<String> getRequiredInputFields(String billerId, String serviceId);
}
