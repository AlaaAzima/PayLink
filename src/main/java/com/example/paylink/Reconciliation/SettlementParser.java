package com.example.paylink.Reconciliation;

import java.io.InputStream;
import java.util.List;

public interface SettlementParser {

    List<SettlementRecord> parse(InputStream file);
}