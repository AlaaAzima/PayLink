package com.example.paylink.AccountsAndWallet.repository;

import com.example.paylink.AccountsAndWallet.model.Agent;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/**
 * Repository for Agent accounts.
 */
@Repository
public interface AgentRepository extends JpaRepository<Agent, String> {

    Optional<Agent> findByTerminalId(String terminalId);

    boolean existsByTerminalId(String terminalId);
}
