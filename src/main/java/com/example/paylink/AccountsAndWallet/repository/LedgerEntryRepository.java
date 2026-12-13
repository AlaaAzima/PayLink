package com.example.paylink.AccountsAndWallet.repository;

import com.example.paylink.AccountsAndWallet.model.LedgerEntry;
import com.example.paylink.AccountsAndWallet.model.LedgerEntryType;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Append-only repository for {@link LedgerEntry}. Intentionally omits update and delete
 * operations so historical financial entries cannot be removed through repository methods.
 */
@org.springframework.stereotype.Repository
public interface LedgerEntryRepository extends Repository<LedgerEntry, String> {

    LedgerEntry save(LedgerEntry entry);

    LedgerEntry saveAndFlush(LedgerEntry entry);

    Optional<LedgerEntry> findById(String entryId);

    Optional<LedgerEntry> findByEventReference(String eventReference);

    boolean existsByEventReference(String eventReference);

    List<LedgerEntry> findByWallet_WalletIdOrderByOccurredAtAscEntryIdAsc(String walletId);

    List<LedgerEntry> findByPaymentReferenceOrderByOccurredAtAscEntryIdAsc(
            String paymentReference);

    @Query("""
            SELECT e.entryType AS entryType, SUM(e.amount) AS totalAmount
            FROM LedgerEntry e
            WHERE e.wallet.walletId = :walletId
            GROUP BY e.entryType
            """)
    List<EntryTypeTotal> sumAmountsByEntryType(@Param("walletId") String walletId);

    @Query("""
            SELECT e.entryType AS entryType, SUM(e.amount) AS totalAmount
            FROM LedgerEntry e
            WHERE e.wallet.walletId = :walletId
              AND e.paymentReference = :paymentReference
            GROUP BY e.entryType
            """)
    List<EntryTypeTotal> sumAmountsByEntryTypeForPayment(
            @Param("walletId") String walletId,
            @Param("paymentReference") String paymentReference);

    /**
     * Projection representing the aggregated sum of ledger entry amounts for a single entry type.
     */
    interface EntryTypeTotal {

        LedgerEntryType getEntryType();

        BigDecimal getTotalAmount();
    }
}
