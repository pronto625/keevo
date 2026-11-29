package com.keevo.reporting.report.domain.port.in;

import com.keevo.identity.api.ReportChannel;
import com.keevo.reporting.report.domain.model.EndOfDayReport;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * GenerateEndOfDayReportUseCase — Port in for report generation.
 * Story 7.2 — Rapport End-of-Day
 * Story 7.5 — Added optional deliveryChannel field for per-tenant channel routing.
 */
public interface GenerateEndOfDayReportUseCase {

    record GenerateReportCommand(
            UUID storeId,
            UUID actorId,
            String tenantId,
            boolean isAutomatic,
            Instant closedAt,      // actual closure time — used for display (⏰ HH:mm)
            Instant windowStart,
            Instant windowEnd,     // calendar window end (23:59:59 WAT) — used for queries (Story 7.6)
            ReportChannel deliveryChannel,  // null → defaults to WHATSAPP (legacy callers)
            Instant lateFrom,      // day closure: late offline sales received after this are included
            Instant receivedUntil, // day closure: sales received after this belong to the next one
            boolean silent         // P07 decision 4: a past day caught up — kept in the app, no multi-store summary
    ) {
        /** Not silent. */
        public GenerateReportCommand(UUID storeId, UUID actorId, String tenantId, boolean isAutomatic,
                                     Instant closedAt, Instant windowStart, Instant windowEnd,
                                     ReportChannel deliveryChannel, Instant lateFrom, Instant receivedUntil) {
            this(storeId, actorId, tenantId, isAutomatic, closedAt, windowStart, windowEnd, deliveryChannel, lateFrom,
                    receivedUntil, false);
        }

        /** Plain time window (no late sales). */
        public GenerateReportCommand(UUID storeId, UUID actorId, String tenantId,
                                     boolean isAutomatic, Instant closedAt, Instant windowStart,
                                     Instant windowEnd, ReportChannel deliveryChannel) {
            this(storeId, actorId, tenantId, isAutomatic, closedAt, windowStart, windowEnd,
                    deliveryChannel, null, null);
        }
        /** Backward-compatible constructor for callers that pre-date Story 7.5 (no channel). */
        public GenerateReportCommand(UUID storeId, UUID actorId, String tenantId,
                                     boolean isAutomatic, Instant closedAt, Instant windowStart) {
            this(storeId, actorId, tenantId, isAutomatic, closedAt, windowStart, null, (ReportChannel) null);
        }
        /** Backward-compatible constructor for callers that pre-date Story 7.6 (no windowEnd). */
        public GenerateReportCommand(UUID storeId, UUID actorId, String tenantId,
                                     boolean isAutomatic, Instant closedAt, Instant windowStart,
                                     ReportChannel deliveryChannel) {
            this(storeId, actorId, tenantId, isAutomatic, closedAt, windowStart, null, deliveryChannel);
        }
    }

    EndOfDayReport generateReport(GenerateReportCommand command);
}

