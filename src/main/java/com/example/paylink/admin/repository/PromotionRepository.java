package com.example.paylink.admin.repository;

import com.example.paylink.admin.model.PromotionEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PromotionRepository extends JpaRepository<PromotionEntity, String> {
    Optional<PromotionEntity> findFirstByActiveTrueOrderByUpdatedAtDesc();
    Optional<PromotionEntity> findByBillerIdIgnoreCaseAndActiveTrue(String billerId);
}
