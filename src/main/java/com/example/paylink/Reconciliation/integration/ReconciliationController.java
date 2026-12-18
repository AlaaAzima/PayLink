package com.example.paylink.Reconciliation.integration;

import com.example.paylink.Reconciliation.InvalidSettlementFileException;
import com.example.paylink.Reconciliation.integration.ReconciliationOperationsService.PersistedDiscrepancyResponse;
import com.example.paylink.Reconciliation.integration.ReconciliationOperationsService.PersistedReconciliationResponse;
import com.example.paylink.Reconciliation.integration.ReconciliationOperationsService.SettlementUploadResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST API for uploading daily settlement CSV files, executing reconciliation, inspecting
 * reports, and reviewing flagged discrepancies (FR-26, Hard Case #7).
 */
@RestController
@RequestMapping("/api/reconciliation")
public class ReconciliationController {

    private final ReconciliationOperationsService operationsService;

    public ReconciliationController(ReconciliationOperationsService operationsService) {
        this.operationsService = operationsService;
    }

    public record UploadSettlementRequest(
            @NotBlank String billerId,
            @NotNull LocalDate settlementDay,
            String fileName,
            @NotBlank String csvContent
    ) {
    }

    public record ReviewDiscrepancyRequest(
            String supportId,
            @NotBlank String notes
    ) {
    }

    @PostMapping("/settlement-files")
    @ResponseStatus(HttpStatus.CREATED)
    public SettlementUploadResponse uploadSettlementFile(
            @Valid @RequestBody UploadSettlementRequest request) {
        return operationsService.uploadSettlementFile(
                request.billerId(),
                request.settlementDay(),
                request.fileName(),
                request.csvContent());
    }

    @PostMapping("/run")
    public PersistedReconciliationResponse runReconciliation(
            @RequestParam String billerId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate day) {
        LocalDate target = day == null ? LocalDate.now() : day;
        return operationsService.runAndPersist(billerId, target);
    }

    @GetMapping("/reports")
    public List<PersistedReconciliationResponse> listReports() {
        return operationsService.listReports();
    }

    @GetMapping("/reports/{reportId}")
    public PersistedReconciliationResponse getReport(@PathVariable String reportId) {
        return operationsService.getReport(reportId);
    }

    @GetMapping("/discrepancies")
    public List<PersistedDiscrepancyResponse> listDiscrepancies(
            @RequestParam(required = false) String status) {
        return operationsService.listDiscrepancies(status);
    }

    @PostMapping("/discrepancies/{discrepancyId}/review")
    public PersistedDiscrepancyResponse reviewDiscrepancy(
            @PathVariable String discrepancyId,
            @Valid @RequestBody ReviewDiscrepancyRequest request) {
        return operationsService.reviewDiscrepancy(
                discrepancyId, request.supportId(), request.notes());
    }

    @ExceptionHandler({IllegalArgumentException.class, InvalidSettlementFileException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, Object> handleBadRequest(RuntimeException ex) {
        return Map.of(
                "timestamp", Instant.now().toString(),
                "status", 400,
                "error", "BAD_REQUEST",
                "message", ex.getMessage() == null ? "Invalid reconciliation request" : ex.getMessage());
    }
}
