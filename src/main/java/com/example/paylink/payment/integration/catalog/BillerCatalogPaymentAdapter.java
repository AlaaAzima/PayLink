package com.example.paylink.payment.integration.catalog;

import com.example.paylink.BillerCatalog.service.BillerCatalogService;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Component
public class BillerCatalogPaymentAdapter implements PaymentCatalogPort {
    private final BillerCatalogService catalog;
    public BillerCatalogPaymentAdapter(BillerCatalogService catalog) { this.catalog = catalog; }
    @Override public PaymentCatalogServiceInfo getService(String billerId, String serviceId) {
        var service = catalog.getActiveServiceById(billerId, serviceId);
        return new PaymentCatalogServiceInfo(service.serviceId(), service.billerId(), service.billerName(),
                service.name(), service.requiredInputFields(), service.minPayment(), service.maxPayment(),
                service.inquirySupported());
    }
    @Override public PaymentCatalogServiceInfo validateServiceAndAmount(String billerId, String serviceId, BigDecimal amount) {
        var service = catalog.validatePaymentAmount(billerId, serviceId, amount);
        return new PaymentCatalogServiceInfo(service.serviceId(), service.billerId(), service.billerName(),
                service.name(), service.requiredInputFields(), service.minPayment(), service.maxPayment(),
                service.inquirySupported());
    }
    @Override public void validateCustomerInputs(String billerId, String serviceId, Map<String, String> inputs) {
        catalog.validateCustomerInputs(billerId, serviceId, inputs);
    }
    @Override public boolean isInquirySupported(String billerId, String serviceId) {
        return catalog.isInquirySupported(billerId, serviceId);
    }
    @Override public List<String> getRequiredInputFields(String billerId, String serviceId) {
        return catalog.getRequiredInputFields(billerId, serviceId);
    }
}
