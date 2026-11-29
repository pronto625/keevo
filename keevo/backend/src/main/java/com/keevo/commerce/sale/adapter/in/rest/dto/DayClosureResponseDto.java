package com.keevo.commerce.sale.adapter.in.rest.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.UUID;

/**
 * DayClosureResponseDto — Response body for day closure.
 * Story 4.4 — Clôture Journalière & Historique des Ventes
 *
 * <p>P05 (K18) — additive {@code periodStart} / {@code periodEnd}: the real period the closure counts (an automatic
 * closure catches up the days never closed); absent where not computed.
 */
public record DayClosureResponseDto(
        UUID id,
        UUID storeId,
        UUID actorId,
        Instant closedAt,
        boolean isAutomatic,
        DayClosureSummaryDto summary,
        @JsonInclude(JsonInclude.Include.NON_NULL) Instant periodStart,
        @JsonInclude(JsonInclude.Include.NON_NULL) Instant periodEnd
) {
    /** Without the period (unchanged shape). */
    public DayClosureResponseDto(UUID id, UUID storeId, UUID actorId, Instant closedAt, boolean isAutomatic,
                                 DayClosureSummaryDto summary) {
        this(id, storeId, actorId, closedAt, isAutomatic, summary, null, null);
    }
}
