package com.keevo.inventory.stock.domain.port.out;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Story P04 (parité V1) — the company-wide stock movement journal: every product's movements, newest first, with the
 * product, store and actor names joined in the same statement (no per-row lookup).
 */
public interface StockMovementJournalPort {

    /**
     * One page of movements ({@code occurred_at DESC}, then id as text {@code DESC}); the caller reads {@code limit + 1} rows to know
     * whether a next page exists without a count query. Every filter is optional ({@code null} = all).
     *
     * @param after  P04 review — keyset position: only the movements strictly after it in the journal order
     *               ({@code null} = from the newest); used instead of {@code offset} by the cursor paging
     * @param offset legacy page paging (0 with a cursor), bounded by the caller
     */
    List<JournalRow> page(Filter filter, Position after, long offset, int limit);

    record Filter(String movementType, Instant from, Instant to, UUID storeId, UUID productId) {
    }

    /** P04 review — keyset position of a journal row (its {@code occurred_at} and id). */
    record Position(Instant occurredAt, UUID id) {
    }

    /**
     * @param productName null when the product row is gone (LEFT JOIN: the movement is still listed)
     * @param actorName   P04 review — the actor's display name (employee name, else « Propriétaire »), null when
     *                    unknown
     */
    record JournalRow(UUID id, UUID productId, String productName, UUID storeId, String storeName,
                      String movementType, int quantityBefore, int quantityChange, int quantityAfter,
                      UUID actorId, String actorName, String notes, Instant occurredAt) {

        /** P05 (K10) — additive: the note without identifiers (no UUID on screen); {@code null} when empty. */
        @com.fasterxml.jackson.annotation.JsonProperty("notesLabel")
        public String notesLabel() {
            return com.keevo.inventory.api.MovementNotesLabel.of(notes);
        }
    }
}
