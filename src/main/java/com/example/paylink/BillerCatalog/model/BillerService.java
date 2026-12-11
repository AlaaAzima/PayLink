package com.example.paylink.BillerCatalog.model;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.util.UUID;
import java.math.BigDecimal;

@Entity
@Table(name = "BILLER_SERVICES")
public class BillerService {

    @Id
    @Column(nullable = false)
    private String serviceId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
     private String requiredInputFields;

     private BigDecimal minPayment = BigDecimal.valueOf(5) ;
     private BigDecimal maxPayment = BigDecimal.valueOf(10000) ;

     @Column(nullable = false)
    private boolean inquirySupported;

     private boolean enabled = true;

     @ManyToOne(optional = false)
     @JoinColumn(name = "biller_id", nullable = false)
     private Biller biller;

     public BillerService(){
         this.serviceId = UUID.randomUUID().toString();
     }
     public BillerService(String name,
                          Biller biller,
                          BigDecimal minPayment,
                          BigDecimal maxPayment,
                          String requiredInputFields,
                          boolean inquirySupported,
                          boolean enabled ) {
        this.serviceId = UUID.randomUUID().toString();
        this.name = name;
        this.biller = biller;
        this.minPayment = minPayment;
        this.maxPayment = maxPayment;
        this.requiredInputFields = requiredInputFields;
        this.inquirySupported = inquirySupported;
        this.enabled = enabled;
     }

     // getters and setters
     public String getServiceId() {
        return serviceId;
    }
    public void setServiceId(String serviceId) {
        this.serviceId = serviceId;
    }
    public String getName() {
        return name;
    }
    public void setName(String name) {
        this.name = name;
    }
    public String getRequiredInputFields() {
        return requiredInputFields;
    }
    public void setRequiredInputFields(String requiredInputFields) {
         this.requiredInputFields = requiredInputFields;
    }

    public BigDecimal getMinPayment() {
        return minPayment;
    }
    public void setMinPayment(BigDecimal minPayment) {
        this.minPayment = minPayment;
    }
    public BigDecimal getMaxPayment() {
        return maxPayment;
    }
    public void setMaxPayment(BigDecimal maxPayment) {
         this.maxPayment = maxPayment;
    }
    public boolean isInquirySupported() {
        return inquirySupported;
    }
    public void setInquirySupported(boolean inquirySupported) {
        this.inquirySupported = inquirySupported;
    }
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }
    public Biller getBiller() {
        return biller;
    }
    public void setBiller(Biller biller) {
        this.biller = biller;
    }

    public boolean isEnabled() {
         return enabled;
    }
}
