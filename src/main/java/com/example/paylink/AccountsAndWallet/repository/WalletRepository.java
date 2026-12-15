package com.example.paylink.AccountsAndWallet.repository;

import com.example.paylink.AccountsAndWallet.model.Wallet;
import com.example.paylink.AccountsAndWallet.model.WalletOwnerType;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/**
 * Repository for Wallet entities with pessimistic write locking for balance-mutating workflows.
 */
@Repository
public interface WalletRepository extends JpaRepository<Wallet, String> {

    Optional<Wallet> findByCustomer_CustomerId(String customerId);

    Optional<Wallet> findByAgent_AgentId(String agentId);

    Optional<Wallet> findByOwnerTypeAndOwnerId(WalletOwnerType ownerType, String ownerId);

    Optional<Wallet> findByWalletIdAndOwnerTypeAndOwnerId(
            String walletId, WalletOwnerType ownerType, String ownerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM Wallet w WHERE w.walletId = :walletId")
    Optional<Wallet> findByIdForUpdate(@Param("walletId") String walletId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT w FROM Wallet w WHERE w.ownerType = :ownerType AND w.ownerId = :ownerId")
    Optional<Wallet> findByOwnerForUpdate(
            @Param("ownerType") WalletOwnerType ownerType,
            @Param("ownerId") String ownerId);
}
