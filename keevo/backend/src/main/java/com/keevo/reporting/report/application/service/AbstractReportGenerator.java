package com.keevo.reporting.report.application.service;

import com.keevo.shared.capability.notification.WhatsAppSender;
import com.keevo.identity.api.ReportChannel;
import com.keevo.reporting.report.domain.model.EndOfDayReport;
import com.keevo.reporting.report.domain.model.EndOfDayReportData;
import com.keevo.reporting.report.domain.model.ReportType;
import com.keevo.reporting.report.domain.port.in.GenerateEndOfDayReportUseCase;
import com.keevo.reporting.report.domain.port.out.EndOfDayReportRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * AbstractReportGenerator — GoF Template Method pattern.
 * Story 7.2 — defines the report generation algorithm skeleton.
 *
 * <p>Skeleton: collectData → formatContent → persistReport → deliverReport → checkMultiStore.
 * Concrete subclasses (DailyReportGenerator, WeeklyReportGenerator) override collectData + formatContent.
 */
public abstract class AbstractReportGenerator {

    private static final Logger log = LoggerFactory.getLogger(AbstractReportGenerator.class);

    protected final EndOfDayReportRepository reportRepository;
    protected final WhatsAppSender whatsAppSender;
    protected final MultiStoreSummaryService multiStoreSummaryService;

    protected AbstractReportGenerator(EndOfDayReportRepository reportRepository,
                                      WhatsAppSender whatsAppSender,
                                      MultiStoreSummaryService multiStoreSummaryService) {
        this.reportRepository = reportRepository;
        this.whatsAppSender = whatsAppSender;
        this.multiStoreSummaryService = multiStoreSummaryService;
    }

    /**
     * Template Method — defines the algorithm skeleton.
     * Final: subclasses cannot change the order of steps.
     * @Transactional(REQUIRES_NEW) ensures a fresh, independent transaction is always created.
     * This is the recommended pattern for @TransactionalEventListener(AFTER_COMMIT) handlers:
     * REQUIRES_NEW guarantees a new transaction even after the original one commits.
     *
     * <p>Note: NOT final — CGLIB proxying requires the method to be overridable so that the
     * @Transactional advice can intercept the call and delegate to the fully-initialized target
     * bean instance (avoiding NPE on injected fields in the CGLIB proxy subclass instance).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public EndOfDayReport generateReport(GenerateEndOfDayReportUseCase.GenerateReportCommand command) {
        // Step 1: Collect data (subclass-specific)
        EndOfDayReportData data = collectData(command);

        // Idempotency guard: if a report already exists for this (store, date, type, actor), skip creation
        var existing = reportRepository.findByKey(
                command.storeId(), data.reportDate(), getReportType(), command.actorId());
        if (existing.isPresent()) {
            log.warn("Duplicate report skipped — storeId={}, date={}, type={}, actorId={}",
                    command.storeId(), data.reportDate(), getReportType(), command.actorId());
            return existing.get();
        }

        // Step 2: Format content (subclass-specific)
        String content = formatContent(data);

        // Step 3: Persist with PENDING status (shared)
        EndOfDayReport report = persistReport(command, data, content);

        // Step 4: Deliver via WhatsApp (shared)
        deliverReport(report, command);

        // Step 5: Check multi-store condition (shared)
        checkMultiStoreCondition(command);

        return report;
    }

    // ── Abstract steps (subclass-specific) ────────────────────────────────────

    protected abstract EndOfDayReportData collectData(GenerateEndOfDayReportUseCase.GenerateReportCommand command);

    protected abstract String formatContent(EndOfDayReportData data);

    protected abstract ReportType getReportType();

    // ── Concrete steps (shared by all report types) ────────────────────────────

    protected EndOfDayReport persistReport(GenerateEndOfDayReportUseCase.GenerateReportCommand command,
                                           EndOfDayReportData data, String content) {
        EndOfDayReport report = EndOfDayReport.createNew(
                command.tenantId(), command.storeId(), data.storeName(),
                command.actorId(), data.employeeName(),
                getReportType(), data.reportDate(), content,
                data.totalRevenue(), data.totalSales(), command.isAutomatic()
        );
        reportRepository.save(report);
        log.info("Report persisted: id={}, store={}, type={}", report.getId(), command.storeId(), getReportType());
        return report;
    }

    protected void deliverReport(EndOfDayReport report,
                                 GenerateEndOfDayReportUseCase.GenerateReportCommand command) {
        // Story 7.5 — honour per-tenant delivery channel
        ReportChannel channel = command.deliveryChannel();
        if (channel == ReportChannel.IN_APP_ONLY) {
            report.markInAppOnly();
            reportRepository.save(report);
            log.info("Report marked IN_APP_ONLY per tenant preference: reportId={}", report.getId());
            return;
        }
        // P05 (K18) — no real WhatsApp provider (noop stub, missing keys): nothing can leave, the report stays in the
        // app instead of being marked « Envoyé » with 0 attempts
        if (!ReportWhatsAppMessages.canSend(whatsAppSender)) {
            report.markInAppOnly();
            reportRepository.save(report);
            log.info("WhatsApp not configured — report {} marked IN_APP_ONLY", report.getId());
            return;
        }

        String ownerPhone = resolveOwnerPhone(command);
        if (ownerPhone == null || ownerPhone.isBlank()) {
            log.warn("Owner phone not resolved for tenantId={} — report {} marked IN_APP_ONLY",
                    command.tenantId(), report.getId());
            report.markInAppOnly();
            reportRepository.save(report);
            return;
        }
        try {
            whatsAppSender.sendNotification(ownerPhone, ReportWhatsAppMessages.of(report));
            report.incrementAttempt(); // P05 (K18): a successful send is an attempt too (« Envoyé » never with 0)
            report.markSent();
            reportRepository.save(report);
            log.info("Report delivered via WhatsApp: reportId={}", report.getId());
        } catch (Exception e) {
            log.warn("WhatsApp delivery failed for reportId={}: {}", report.getId(), e.getMessage());
            report.incrementAttempt();
            report.markFailed();
            reportRepository.save(report);
        }
    }

    protected void checkMultiStoreCondition(GenerateEndOfDayReportUseCase.GenerateReportCommand command) {
        try {
            multiStoreSummaryService.checkAndGenerateCombinedSummary(command);
        } catch (Exception e) {
            log.warn("Multi-store summary check failed: {}", e.getMessage());
        }
    }

    /**
     * Resolve the owner's phone number for WhatsApp delivery.
     * Subclasses may override for different resolution strategies.
     * Default: delegated to abstract method to be provided by concrete class.
     */
    protected abstract String resolveOwnerPhone(GenerateEndOfDayReportUseCase.GenerateReportCommand command);
}
