package com.example.paylink.Reconciliation.integration;

import com.example.paylink.Reconciliation.Discrepancy;
import com.example.paylink.Reconciliation.ReconciliationReport;
import com.example.paylink.Reconciliation.ReconciliationService;
import com.example.paylink.Reconciliation.UnknownResolution;
import com.example.paylink.audit.service.AuditLogService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Coordinates settlement file ingestion, running {@link ReconciliationService}, persisting
 * reports and discrepancies for Support review (FR-26, Hard Case #7), and recording audit logs.
 */
@Service
public class ReconciliationOperationsService {

    private final SettlementFileRepository fileRepository;
    private final ReconciliationReportRepository reportRepository;
    private final ReconciliationDiscrepancyRepository discrepancyRepository;
    private final ReconciliationService reconciliationService;
    private final AuditLogService auditLogService;

    public ReconciliationOperationsService(
            SettlementFileRepository fileRepository,
            ReconciliationReportRepository reportRepository,
            ReconciliationDiscrepancyRepository discrepancyRepository,
            ReconciliationService reconciliationService,
            AuditLogService auditLogService) {
        this.fileRepository = fileRepository;
        this.reportRepository = reportRepository;
        this.discrepancyRepository = discrepancyRepository;
        this.reconciliationService = reconciliationService;
        this.auditLogService = auditLogService;
    }

    public record SettlementUploadResponse(
            String settlementFileId,
            String billerId,
            LocalDate settlementDay,
            String fileName,
            Instant uploadedAt
    ) {
    }

    public record PersistedDiscrepancyResponse(
            String discrepancyId,
            String reportId,
            String discrepancyType,
            String paymentReference,
            String billerReference,
            String detail,
            String status,
            String reviewedBySupportId,
            String reviewNotes,
            Instant detectedAt,
            Instant reviewedAt
    ) {
    }

    public record PersistedReconciliationResponse(
            String reportId,
            String billerId,
            LocalDate reportDate,
            int matchedCount,
            int discrepancyCount,
            int resolutionCount,
            BigDecimal totalSettledAmount,
            Instant generatedAt,
            List<PersistedDiscrepancyResponse> discrepancies,
            List<UnknownResolution> resolutions
    ) {
    }

    @Transactional
    public SettlementUploadResponse uploadSettlementFile(
            String billerId, LocalDate day, String fileName, String csvContent) {
        String normalized = PaymentReconciliationAdapter.normalizeBillerId(billerId);
        if (normalized == null || normalized.isBlank()) {
            throw new IllegalArgumentException("billerId is required");
        }
        if (day == null) {
            throw new IllegalArgumentException("settlementDay is required");
        }
        if (csvContent == null || csvContent.isBlank()) {
            throw new IllegalArgumentException("csvContent must not be blank");
        }
        String safeFileName = (fileName == null || fileName.isBlank())
                ? normalized.toLowerCase() + "-" + day + ".csv"
                : fileName.trim();

        SettlementFileEntity entity = fileRepository
                .findByBillerIdIgnoreCaseAndSettlementDay(normalized, day)
                .map(existing -> {
                    existing.replaceContent(safeFileName, csvContent);
                    return existing;
                })
                .orElseGet(() -> new SettlementFileEntity(normalized, day, safeFileName, csvContent));

        SettlementFileEntity saved = fileRepository.save(entity);
        auditLogService.record(
                "ADMIN", "ADMIN", "SETTLEMENT_FILE_UPLOADED", "SETTLEMENT_FILE",
                saved.getSettlementFileId(), null, null,
                normalized + "@" + day + " (" + safeFileName + ")",
                "Uploaded settlement file for " + normalized + " on " + day);

        return new SettlementUploadResponse(
                saved.getSettlementFileId(),
                saved.getBillerId(),
                saved.getSettlementDay(),
                saved.getFileName(),
                saved.getUploadedAt());
    }

    @Transactional
    public PersistedReconciliationResponse runAndPersist(String billerId, LocalDate day) {
        String normalized = PaymentReconciliationAdapter.normalizeBillerId(billerId);
        ReconciliationReport report = reconciliationService.reconcile(normalized, day);

        ReconciliationReportEntity savedReport = reportRepository.save(new ReconciliationReportEntity(
                normalized,
                report.day(),
                report.matchedCount(),
                report.discrepancies().size(),
                report.resolutions().size(),
                report.totalSettledAmount()));

        List<ReconciliationDiscrepancyEntity> discrepancyEntities = report.discrepancies().stream()
                .map(d -> saveDiscrepancy(savedReport.getReportId(), d))
                .toList();

        auditLogService.record(
                "SYSTEM", "SYSTEM", "RECONCILIATION_EXECUTED", "RECONCILIATION_REPORT",
                savedReport.getReportId(), report.totalSettledAmount(),
                null,
                "matched=" + report.matchedCount()
                        + ", discrepancies=" + report.discrepancies().size()
                        + ", resolutions=" + report.resolutions().size(),
                "Reconciled " + normalized + " for " + day);

        return new PersistedReconciliationResponse(
                savedReport.getReportId(),
                savedReport.getBillerId(),
                savedReport.getReportDate(),
                savedReport.getMatchedCount(),
                savedReport.getDiscrepancyCount(),
                savedReport.getResolutionCount(),
                savedReport.getTotalSettledAmount(),
                savedReport.getGeneratedAt(),
                discrepancyEntities.stream().map(this::toDiscrepancyResponse).toList(),
                report.resolutions());
    }

    @Transactional(readOnly = true)
    public List<PersistedReconciliationResponse> listReports() {
        return reportRepository.findAllByOrderByGeneratedAtDesc().stream()
                .map(r -> new PersistedReconciliationResponse(
                        r.getReportId(),
                        r.getBillerId(),
                        r.getReportDate(),
                        r.getMatchedCount(),
                        r.getDiscrepancyCount(),
                        r.getResolutionCount(),
                        r.getTotalSettledAmount(),
                        r.getGeneratedAt(),
                        discrepancyRepository.findByReportIdOrderByDetectedAtAsc(r.getReportId())
                                .stream().map(this::toDiscrepancyResponse).toList(),
                        List.of()))
                .toList();
    }

    @Transactional(readOnly = true)
    public PersistedReconciliationResponse getReport(String reportId) {
        ReconciliationReportEntity r = reportRepository.findById(reportId)
                .orElseThrow(() -> new IllegalArgumentException("Reconciliation report not found: " + reportId));
        List<PersistedDiscrepancyResponse> discrepancies = discrepancyRepository
                .findByReportIdOrderByDetectedAtAsc(r.getReportId())
                .stream().map(this::toDiscrepancyResponse).toList();
        return new PersistedReconciliationResponse(
                r.getReportId(),
                r.getBillerId(),
                r.getReportDate(),
                r.getMatchedCount(),
                r.getDiscrepancyCount(),
                r.getResolutionCount(),
                r.getTotalSettledAmount(),
                r.getGeneratedAt(),
                discrepancies,
                List.of());
    }

    @Transactional(readOnly = true)
    public List<PersistedDiscrepancyResponse> listDiscrepancies(String status) {
        List<ReconciliationDiscrepancyEntity> items = (status == null || status.isBlank())
                ? discrepancyRepository.findAllByOrderByDetectedAtDesc()
                : discrepancyRepository.findByStatusOrderByDetectedAtDesc(status.trim().toUpperCase());
        return items.stream().map(this::toDiscrepancyResponse).toList();
    }

    @Transactional
    public PersistedDiscrepancyResponse reviewDiscrepancy(
            String discrepancyId, String supportId, String notes) {
        if (notes == null || notes.isBlank()) {
            throw new IllegalArgumentException("Review notes are required");
        }
        ReconciliationDiscrepancyEntity entity = discrepancyRepository.findById(discrepancyId)
                .orElseThrow(() -> new IllegalArgumentException("Discrepancy not found: " + discrepancyId));
        String actor = (supportId == null || supportId.isBlank()) ? "SUPPORT" : supportId.trim();
        String prevStatus = entity.getStatus();
        entity.markReviewed(actor, notes.trim());
        ReconciliationDiscrepancyEntity saved = discrepancyRepository.save(entity);

        auditLogService.record(
                actor, "SUPPORT", "DISCREPANCY_REVIEWED", "RECONCILIATION_DISCREPANCY",
                saved.getDiscrepancyId(), null, prevStatus, "REVIEWED", notes.trim());

        return toDiscrepancyResponse(saved);
    }

    private ReconciliationDiscrepancyEntity saveDiscrepancy(String reportId, Discrepancy d) {
        return discrepancyRepository.save(new ReconciliationDiscrepancyEntity(
                reportId,
                d.type().name(),
                d.paymentReference(),
                d.billerReference(),
                d.detail()));
    }

    private PersistedDiscrepancyResponse toDiscrepancyResponse(ReconciliationDiscrepancyEntity e) {
        return new PersistedDiscrepancyResponse(
                e.getDiscrepancyId(),
                e.getReportId(),
                e.getDiscrepancyType(),
                e.getPaymentReference(),
                e.getBillerReference(),
                e.getDetail(),
                e.getStatus(),
                e.getReviewedBySupportId(),
                e.getReviewNotes(),
                e.getDetectedAt(),
                e.getReviewedAt());
    }
}
