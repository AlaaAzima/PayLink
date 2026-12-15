package com.example.paylink.AccountsAndWallet.repository;

import com.example.paylink.AccountsAndWallet.model.Customer;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Repository for Customer accounts.
 */
@Repository
public interface CustomerRepository extends JpaRepository<Customer, String> {

    Optional<Customer> findByIdentifier(String identifier);

    boolean existsByIdentifier(String identifier);
}
