package com.example.paylink.payment.repository;

import com.example.paylink.payment.enums.PaymentStatus;
import com.example.paylink.payment.model.Payment;
import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, String> {
    Optional<Payment> findByReference(String reference);

    Optional<Payment> findByCustomerIdAndIdempotencyKey(String customerId, String idempotencyKey);

    /**
     * Loads a payment under a pessimistic write lock so concurrent callbacks, retries and
     * duplicate requests cannot double-apply a financial transition.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.paymentId = :paymentId")
    Optional<Payment> findByIdForUpdate(@Param("paymentId") String paymentId);

    List<Payment> findByStateAndNextRetryAtLessThanEqual(PaymentStatus state, LocalDateTime now);

    long countByCustomerIdAndCreatedAtGreaterThanEqual(String customerId, LocalDateTime since);

    @Query("select coalesce(sum(p.principalAmount), 0) from Payment p "
            + "where p.customerId = :customerId and p.state in :states "
            + "and p.createdAt >= :start and p.createdAt < :end")
    BigDecimal sumPrincipalForCustomerBetween(
            @Param("customerId") String customerId,
            @Param("states") List<PaymentStatus> states,
            @Param("start") LocalDateTime start,
            @Param("end") LocalDateTime end);

    Optional<Payment> findByReferenceAndBillerId(String reference, String billerId);

    List<Payment> findByBillerIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
            String billerId, LocalDateTime start, LocalDateTime end);

    List<Payment> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(
            LocalDateTime start, LocalDateTime end);
}
