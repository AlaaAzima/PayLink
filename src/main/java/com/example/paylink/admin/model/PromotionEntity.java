package com.example.paylink.admin.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "promotions")
public class PromotionEntity {

    @Id
    @Column(name = "promotion_id", nullable = false, length = 50)
    private String promotionId;

    @Column(name = "biller_id", nullable = false, length = 100)
    private String billerId;

    @Column(name = "start_at", nullable = false)
    private Instant startAt;

    @Column(name = "end_at", nullable = false)
    private Instant endAt;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "updated_by_admin_id", length = 100)
    private String updatedByAdminId;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PromotionEntity() {
    }

    public PromotionEntity(
            String promotionId,
            String billerId,
            Instant startAt,
            Instant endAt,
            boolean active,
            String updatedByAdminId,
            Instant updatedAt) {
        this.promotionId = promotionId;
        this.billerId = billerId;
        this.startAt = startAt;
        this.endAt = endAt;
        this.active = active;
        this.updatedByAdminId = updatedByAdminId;
        this.updatedAt = updatedAt;
    }

    public void update(String billerId, Instant startAt, Instant endAt, boolean active, String adminId) {
        this.billerId = billerId;
        this.startAt = startAt;
        this.endAt = endAt;
        this.active = active;
        this.updatedByAdminId = adminId;
        this.updatedAt = Instant.now();
    }

    public String getPromotionId() { return promotionId; }
    public String getBillerId() { return billerId; }
    public Instant getStartAt() { return startAt; }
    public Instant getEndAt() { return endAt; }
    public boolean isActive() { return active; }
    public String getUpdatedByAdminId() { return updatedByAdminId; }
    public Instant getUpdatedAt() { return updatedAt; }
}
