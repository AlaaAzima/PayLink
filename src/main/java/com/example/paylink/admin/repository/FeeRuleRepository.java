package com.example.paylink.admin.repository;

import com.example.paylink.admin.model.FeeRuleEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface FeeRuleRepository extends JpaRepository<FeeRuleEntity, String> {
    Optional<FeeRuleEntity> findByServiceCategoryIgnoreCase(String serviceCategory);
}
