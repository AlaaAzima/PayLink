package com.example.paylink;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.paylink.AccountsAndWallet.dto.RegisterAgentRequest;
import com.example.paylink.AccountsAndWallet.model.Agent;
import com.example.paylink.AccountsAndWallet.repository.AgentRepository;
import com.example.paylink.AccountsAndWallet.service.AgentAccountService;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * Verifies Flyway V3 aligns all Instant timestamp columns to timezone-aware DATETIMEOFFSET(7)
 * while leaving LocalDateTime columns as DATETIME2(6) and preserving entity persistence under
 * Hibernate schema validation.
 */
@SpringBootTest
@ActiveProfiles("test")
class FlywayInstantColumnSchemaTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private AgentAccountService agentAccountService;

    @Autowired
    private AgentRepository agentRepository;

    @Test
    void allInstantColumnsAreMigratedToTimezoneAwareTimestampsAndLocalDateTimeStaysDatetime2() {
        List<String> instantColumns = List.of(
                "AGENTS.BLOCKED_UNTIL",
                "AGENTS.CREATED_AT",
                "CUSTOMERS.BLOCKED_UNTIL",
                "CUSTOMERS.CREATED_AT",
                "WALLETS.CREATED_AT",
                "LEDGER_ENTRIES.OCCURRED_AT",
                "BILLER_PENDING_RETRY.NEXT_RETRY_AT",
                "BILLER_CALLBACK_RECEIPT.RECEIVED_AT",
                "NOTIFICATIONS.CREATED_AT",
                "NOTIFICATIONS.UPDATED_AT",
                "NOTIFICATIONS.LAST_ATTEMPT_AT",
                "NOTIFICATIONS.NEXT_RETRY_AT",
                "NOTIFICATIONS.SENT_AT",
                "AUDIT_RECORDS.OCCURRED_AT_UTC",
                "FEE_RULES.UPDATED_AT",
                "PROMOTIONS.START_AT",
                "PROMOTIONS.END_AT",
                "PROMOTIONS.UPDATED_AT",
                "SYSTEM_CONFIGS.UPDATED_AT",
                "REFUND_REQUESTS.REQUESTED_AT",
                "REFUND_REQUESTS.DECIDED_AT",
                "SETTLEMENT_FILES.UPLOADED_AT",
                "RECONCILIATION_REPORTS.GENERATED_AT",
                "RECONCILIATION_DISCREPANCIES.DETECTED_AT",
                "RECONCILIATION_DISCREPANCIES.REVIEWED_AT");

        for (String tableColumn : instantColumns) {
            String[] parts = tableColumn.split("\\.");
            String dataType = jdbcTemplate.queryForObject(
                    "SELECT DATA_TYPE FROM INFORMATION_SCHEMA.COLUMNS "
                            + "WHERE TABLE_NAME = ? AND COLUMN_NAME = ?",
                    String.class,
                    parts[0],
                    parts[1]);
            Integer precision = jdbcTemplate.queryForObject(
                    "SELECT DATETIME_PRECISION FROM INFORMATION_SCHEMA.COLUMNS "
                            + "WHERE TABLE_NAME = ? AND COLUMN_NAME = ?",
                    Integer.class,
                    parts[0],
                    parts[1]);
            assertEquals("TIMESTAMP WITH TIME ZONE", dataType, "Expected TZ type for " + tableColumn);
            assertEquals(7, precision, "Expected precision 7 for " + tableColumn);
        }

        String paymentCreatedAtType = jdbcTemplate.queryForObject(
                "SELECT DATA_TYPE FROM INFORMATION_SCHEMA.COLUMNS "
                        + "WHERE TABLE_NAME = 'PAYMENTS' AND COLUMN_NAME = 'CREATED_AT'",
                String.class);
        assertEquals("TIMESTAMP", paymentCreatedAtType);
    }

    @Test
    void agentBlockedUntilRoundTripsCleanlyAfterV3Migration() {
        var created = agentAccountService.registerAgent(
                new RegisterAgentRequest("TERM-V3-" + UUID.randomUUID(), "STANDARD"));
        Agent agent = agentRepository.findById(created.agentId()).orElseThrow();
        Instant expiry = Instant.parse("2026-12-18T18:30:00Z");
        agent.block("Temporary fraud throttle", expiry);
        agentRepository.saveAndFlush(agent);

        Agent reloaded = agentRepository.findById(created.agentId()).orElseThrow();
        assertNotNull(reloaded.getBlockedUntil());
        assertEquals(expiry, reloaded.getBlockedUntil());
        assertTrue(reloaded.isBlocked(expiry));
    }
}
