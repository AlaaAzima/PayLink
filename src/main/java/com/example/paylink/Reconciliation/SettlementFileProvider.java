package com.example.paylink.Reconciliation;

import java.io.InputStream;
import java.time.LocalDate;
import java.util.Optional;

public interface SettlementFileProvider {

    Optional<InputStream> findFile(String billerId, LocalDate day);
}