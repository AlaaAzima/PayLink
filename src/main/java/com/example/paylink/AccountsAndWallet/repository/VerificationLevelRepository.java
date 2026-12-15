package com.example.paylink.AccountsAndWallet.repository;

import com.example.paylink.AccountsAndWallet.model.VerificationLevel;
import com.example.paylink.AccountsAndWallet.model.VerificationTier;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Repository for VerificationLevel entities.
 */
@Repository
public interface VerificationLevelRepository extends JpaRepository<VerificationLevel, String> {

    Optional<VerificationLevel> findByTier(VerificationTier tier);
}
