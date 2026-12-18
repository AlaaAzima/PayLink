package com.example.paylink.audit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.example.paylink.AccountsAndWallet.dto.CardTopUpRequest;
import com.example.paylink.AccountsAndWallet.dto.CustomerResponse;
import com.example.paylink.AccountsAndWallet.dto.RegisterCustomerRequest;
import com.example.paylink.AccountsAndWallet.service.CustomerAccountService;
import com.example.paylink.AccountsAndWallet.service.WalletTopUpService;
import com.example.paylink.audit.dto.AuditRecordResponse;
import com.example.paylink.audit.model.AuditRecord;
import com.example.paylink.audit.service.AuditLogService;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class AuditLogIntegrationTest {

    @Autowired
    private CustomerAccountService customerAccountService;

    @Autowired
    private WalletTopUpService walletTopUpService;

    @Autowired
    private AuditLogService auditLogService;

    @Test
    void everyWalletMoneyMovementWritesImmutableAuditRecord() {
        CustomerResponse customer = customerAccountService.registerCustomer(
                new RegisterCustomerRequest("audit-" + UUID.randomUUID() + "@paylink.eg"));

        walletTopUpService.topUpBySimulatedCard(
                customer.customerId(),
                new CardTopUpRequest(
                        new BigDecimal("250.00"),
                        "EGP",
                        "topup-" + UUID.randomUUID(),
                        "tok_ok",
                        "4242",
                        false));

        List<AuditRecordResponse> records = auditLogService.search(
                null, null, customer.customerId(), null);
        assertFalse(records.isEmpty());
        assertTrue(records.stream().anyMatch(r ->
                "LEDGER_TOP_UP".equals(r.actionType())
                        && r.amount() != null
                        && r.amount().compareTo(new BigDecimal("250.00")) == 0
                        && r.occurredAtUtc() != null
                        && r.reason() != null && !r.reason().isBlank()));
    }

    @Test
    void auditRecordRejectsUpdateAndDeleteLifecycleHooks() throws Exception {
        AuditRecord record = AuditRecord.create(
                "admin-1", "ADMIN", "TEST_ACTION", "BILLER", "ELECTROCO",
                null, "old", "new", "Testing immutability", Instant.now());

        Method preUpdate = AuditRecord.class.getDeclaredMethod("preventUpdate");
        preUpdate.setAccessible(true);
        var updateEx = assertThrows(Exception.class, () -> preUpdate.invoke(record));
        assertEquals(IllegalStateException.class, updateEx.getCause().getClass());

        Method preRemove = AuditRecord.class.getDeclaredMethod("preventDelete");
        preRemove.setAccessible(true);
        var removeEx = assertThrows(Exception.class, () -> preRemove.invoke(record));
        assertEquals(IllegalStateException.class, removeEx.getCause().getClass());
    }
}
