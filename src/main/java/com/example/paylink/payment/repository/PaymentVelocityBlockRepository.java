package com.example.paylink.payment.repository;

import com.example.paylink.payment.model.PaymentVelocityBlock;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PaymentVelocityBlockRepository extends JpaRepository<PaymentVelocityBlock, String> {
    Optional<PaymentVelocityBlock> findByAccountId(String accountId);
}
