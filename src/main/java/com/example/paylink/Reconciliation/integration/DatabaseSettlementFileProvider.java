package com.example.paylink.Reconciliation.integration;

import com.example.paylink.Reconciliation.SettlementFileProvider;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Database-backed {@link SettlementFileProvider} reading uploaded CSV settlement files by
 * biller ID and settlement day.
 */
@Component
public class DatabaseSettlementFileProvider implements SettlementFileProvider {

    private final SettlementFileRepository repository;

    public DatabaseSettlementFileProvider(SettlementFileRepository repository) {
        this.repository = repository;
    }

    @Override
    public Optional<InputStream> findFile(String billerId, LocalDate day) {
        String normalized = PaymentReconciliationAdapter.normalizeBillerId(billerId);
        return repository.findByBillerIdIgnoreCaseAndSettlementDay(normalized, day)
                .or(() -> repository.findByBillerIdIgnoreCaseAndSettlementDay(billerId, day))
                .map(entity -> new ByteArrayInputStream(
                        entity.getCsvContent().getBytes(StandardCharsets.UTF_8)));
    }
}
