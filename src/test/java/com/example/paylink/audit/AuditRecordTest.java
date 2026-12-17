package com.example.paylink.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.example.paylink.audit.model.AuditRecord;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class AuditRecordTest {

    @Test
    void createsRequiredImmutableAuditMetadata() {
        Instant occurredAt = Instant.parse("2026-01-01T00:00:00Z");

        AuditRecord record = AuditRecord.create(
                "admin-1", "ADMIN", "BILLER_UPDATED", "biller-1", occurredAt, "approved");

        assertThat(record.getAuditId()).isNotBlank();
        assertThat(record.getActorId()).isEqualTo("admin-1");
        assertThat(record.getActorRole()).isEqualTo("ADMIN");
        assertThat(record.getOccurredAt()).isEqualTo(occurredAt);
    }

    @Test
    void rejectsMissingAuditMetadata() {
        assertThatIllegalArgumentException().isThrownBy(() ->
                AuditRecord.create("", "ADMIN", "ACTION", "target", Instant.now(), "reason"));
    }
}
