package com.keevo.inventory.stock.adapter.in.web.dto;

import java.time.Instant;
import java.util.UUID;

import com.keevo.inventory.stock.domain.entity.StockMovement;

/**
 * StockMovementResponseDto — REST representation of a single movement record.
 * Story 2.3.
 */
public record StockMovementResponseDto(
    UUID id,
    UUID productId,
    UUID variantId,
    UUID storeId,
    String movementType,
    int quantityBefore,
    int quantityChange,
    int quantityAfter,
    UUID actorId,
    String notes,
    Instant occurredAt,
    UUID counterpartStoreId, // P07 (S2): other store of a transfer, null otherwise
    String counterpartStoreName // P07 (S2): its name (read once per page), null otherwise
) {
    /** P05 (K10) — additive: the note without identifiers (no UUID on screen); {@code null} when empty. */
    @com.fasterxml.jackson.annotation.JsonProperty("notesLabel")
    public String notesLabel() {
        return com.keevo.inventory.api.MovementNotesLabel.of(notes);
    }

    /** The movement without counterpart (pre-P07 shape). */
    public StockMovementResponseDto(UUID id, UUID productId, UUID variantId, UUID storeId, String movementType,
                                    int quantityBefore, int quantityChange, int quantityAfter, UUID actorId,
                                    String notes, Instant occurredAt) {
        this(id, productId, variantId, storeId, movementType, quantityBefore, quantityChange, quantityAfter, actorId,
                notes, occurredAt, null, null);
    }

    public static StockMovementResponseDto from(StockMovement m) {
        return from(m, null);
    }

    /** P07 (S2) — with the name of the other store of a transfer (null when unknown). */
    public static StockMovementResponseDto from(StockMovement m, String counterpartStoreName) {
        return new StockMovementResponseDto(
            m.getId(),
            m.getProductId(),
            m.getVariantId(),
            m.getStoreId(),
            m.getMovementType().name(),
            m.getQuantityBefore(),
            m.getQuantityChange(),
            m.getQuantityAfter(),
            m.getActorId(),
            m.getNotes(),
            m.getOccurredAt(),
            m.getCounterpartStoreId(),
            counterpartStoreName
        );
    }
}
