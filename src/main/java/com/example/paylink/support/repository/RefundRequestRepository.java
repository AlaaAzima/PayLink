package com.example.paylink.support.repository;

import com.example.paylink.support.model.RefundRequestEntity;
import com.example.paylink.support.model.RefundRequestStatus;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface RefundRequestRepository extends JpaRepository<RefundRequestEntity, String> {
    List<RefundRequestEntity> findAllByOrderByRequestedAtDesc();
    List<RefundRequestEntity> findByStatusOrderByRequestedAtDesc(RefundRequestStatus status);
    boolean existsByPaymentIdAndStatusIn(String paymentId, List<RefundRequestStatus> statuses);
}
