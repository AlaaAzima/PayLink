package com.example.paylink.Reconciliation.integration;

import com.example.paylink.Reconciliation.CsvSettlementParser;
import com.example.paylink.Reconciliation.InternalPaymentProvider;
import com.example.paylink.Reconciliation.ReconciliationEngine;
import com.example.paylink.Reconciliation.ReconciliationEventPublisher;
import com.example.paylink.Reconciliation.ReconciliationService;
import com.example.paylink.Reconciliation.SettlementFileProvider;
import com.example.paylink.Reconciliation.SettlementParser;
import com.example.paylink.Reconciliation.UnknownPaymentResolver;
import java.util.Map;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ReconciliationConfiguration {

    @Bean
    public ReconciliationEngine reconciliationEngine() {
        return new ReconciliationEngine();
    }

    @Bean
    public ReconciliationService reconciliationService(
            SettlementFileProvider files,
            InternalPaymentProvider payments,
            UnknownPaymentResolver resolver,
            ReconciliationEventPublisher publisher,
            ReconciliationEngine engine) {
        CsvSettlementParser csvParser = new CsvSettlementParser();
        Map<String, SettlementParser> parsers = Map.of(
                "ELECTROCO", csvParser,
                "AQUACO", csvParser,
                "TOPUPNET", csvParser,
                "ELECTRO", csvParser,
                "AQUA", csvParser);
        return new ReconciliationService(parsers, files, payments, resolver, publisher, engine);
    }
}
