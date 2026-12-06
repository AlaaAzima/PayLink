package com.example.paylink.BillerCatalog.model;
import jakarta.persistence.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
@Entity
@Table(name = "Biller")
public class Biller {
    @Id
    private String billerId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String integrationProtocol;

    @Column(nullable = false)
    private Boolean enabled = true;

    @OneToMany(mappedBy = "biller", cascade = CascadeType.ALL)
    private List<BillerService> services = new ArrayList<>();

    public Biller() {
        this.billerId = UUID.randomUUID().toString();
    }
    public Biller(String name, String integrationProtocol, Boolean enabled) {
        this.billerId = UUID.randomUUID().toString();
        this.name = name;
        this.integrationProtocol = integrationProtocol;
        this.enabled = enabled;
    }

    // getters and setters
    public String getBillerId() {
        return billerId;
    }
    public void setBillerId(String billerId) {
        this.billerId = billerId;
    }

    public String getName() {
        return name;
    }
    public void setName(String name) {
        this.name = name;
    }

    public String getIntegrationProtocol() {
        return integrationProtocol;
    }
    public void setIntegrationProtocol(String integrationProtocol) {
        this.integrationProtocol = integrationProtocol;
    }

    public boolean getEnabled() {
        return enabled;
    }
    public void setEnabled(Boolean enabled) {
        this.enabled = enabled;
    }
    public List<BillerService> getServices() {
        return services;
    }
    public void setServices(List<BillerService> services) {
        this.services = services;
    }
}
