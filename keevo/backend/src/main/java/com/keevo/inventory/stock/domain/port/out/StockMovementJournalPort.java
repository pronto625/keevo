package com.keevo.inventory.stock.domain.port.out;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Story P04 (parité V1) — the company-wide stock movement journal: every product's movements, newest first, with the
 * product and store names joined in the same statement (no per-row lookup).
 */
public interface StockMovementJournalPort {

    /**
     * One page of movements ({@code occurred_at DESC, id DESC}); {@code limit + 1} rows are read so the caller knows
     * whether a next page exists without a count query. Every filter is optional ({@code null} = all).
     */
    List<JournalRow> page(Filter filter, int offset, int limit);

    record Filter(String movementType, Instant from, Instant to, UUID storeId, UUID productId) {
    }

    record JournalRow(UUID id, UUID productId, String productName, UUID storeId, String storeName,
                      String movementType, int quantityBefore, int quantityChange, int quantityAfter,
                      UUID actorId, String notes, Instant occurredAt) {
    }
}
