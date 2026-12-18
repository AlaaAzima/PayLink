package com.example.paylink.Reconciliation;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class CsvSettlementParser implements SettlementParser {

    private static final String HEADER = "billerReference,amount,status,date";

    @Override
    public List<SettlementRecord> parse(InputStream file) {
        if (file == null) {
            throw new IllegalArgumentException("file must not be null");
        }
        List<SettlementRecord> records = new ArrayList<>();
        Set<String> seenReferences = new HashSet<>();

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file, StandardCharsets.UTF_8))) {
            String line = reader.readLine();
            if (line == null) {
                return records;
            }
            if (!HEADER.equals(stripBom(line).trim())) {
                throw new InvalidSettlementFileException(
                        "line 1: expected header \"" + HEADER + "\"");
            }
            int lineNumber = 1;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.isBlank()) {
                    continue;
                }
                SettlementRecord record = parseLine(line, lineNumber);
                if (!seenReferences.add(record.billerReference())) {
                    throw new InvalidSettlementFileException(
                            "line " + lineNumber + ": duplicate billerReference " + record.billerReference());
                }
                records.add(record);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return records;
    }

    private static SettlementRecord parseLine(String line, int lineNumber) {
        String[] columns = line.split(",", -1);
        if (columns.length != 4) {
            throw new InvalidSettlementFileException(
                    "line " + lineNumber + ": expected 4 columns but found " + columns.length);
        }
        String reference = columns[0].trim();
        if (reference.isEmpty()) {
            throw new InvalidSettlementFileException(
                    "line " + lineNumber + ": billerReference is empty");
        }
        return new SettlementRecord(reference,
                parseAmount(columns[1], lineNumber),
                parseStatus(columns[2], lineNumber),
                parseDate(columns[3], lineNumber));
    }

    private static BigDecimal parseAmount(String text, int lineNumber) {
        BigDecimal amount;
        try {
            amount = new BigDecimal(text.trim());
        } catch (NumberFormatException e) {
            throw new InvalidSettlementFileException(
                    "line " + lineNumber + ": invalid amount \"" + text + "\"");
        }
        if (amount.signum() < 0) {
            throw new InvalidSettlementFileException(
                    "line " + lineNumber + ": amount must not be negative \"" + text + "\"");
        }
        return amount;
    }

    private static SettlementStatus parseStatus(String text, int lineNumber) {
        if ("PAID".equalsIgnoreCase(text)) {
            return SettlementStatus.PAID;
        }
        if ("FAILED".equalsIgnoreCase(text)) {
            return SettlementStatus.FAILED;
        }
        throw new InvalidSettlementFileException(
                "line " + lineNumber + ": unknown status \"" + text + "\"");
    }

    private static LocalDate parseDate(String text, int lineNumber) {
        try {
            return LocalDate.parse(text.trim());
        } catch (DateTimeParseException e) {
            throw new InvalidSettlementFileException(
                    "line " + lineNumber + ": invalid date \"" + text + "\"");
        }
    }

    private static String stripBom(String line) {
        return line.startsWith("\uFEFF") ? line.substring(1) : line;
    }
}