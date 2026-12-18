package com.example.paylink.admin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "system_configs")
public class SystemConfigEntity {

    @Id
    @Column(name = "config_key", nullable = false, length = 100)
    private String configKey;

    @Column(name = "config_value", nullable = false, length = 500)
    private String configValue;

    @Column(name = "updated_by_admin_id", length = 100)
    private String updatedByAdminId;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SystemConfigEntity() {
    }

    public SystemConfigEntity(
            String configKey, String configValue, String updatedByAdminId, Instant updatedAt) {
        this.configKey = configKey;
        this.configValue = configValue;
        this.updatedByAdminId = updatedByAdminId;
        this.updatedAt = updatedAt;
    }

    public void updateValue(String configValue, String adminId) {
        this.configValue = configValue;
        this.updatedByAdminId = adminId;
        this.updatedAt = Instant.now();
    }

    public String getConfigKey() { return configKey; }
    public String getConfigValue() { return configValue; }
    public String getUpdatedByAdminId() { return updatedByAdminId; }
    public Instant getUpdatedAt() { return updatedAt; }
}
