package com.keevo.inventory.transfer.adapter.in.web.dto;

import com.keevo.inventory.transfer.domain.model.StockTransfer;

import java.time.Instant;
import java.util.UUID;

/**
 * StockTransferResponseDto — response body for transfer operations.
 * Story 3.3.
 */
public record StockTransferResponseDto(
        UUID id,
        UUID sourceStoreId,
        UUID destinationStoreId,
        UUID productId,
        UUID variantId,
        int quantity,
        UUID actorId,
        Instant occurredAt,
        String status,
        String notes,
        String productName,          // P07 (S8): names read once per page, null when unknown
        String sourceStoreName,
        String destinationStoreName
) {
    public static StockTransferResponseDto from(StockTransfer t) {
        return from(t, java.util.Map.of(), java.util.Map.of());
    }

    /** P07 (S8) — with the product and store names of the page (maps by id; a missing id gives null). */
    public static StockTransferResponseDto from(StockTransfer t, java.util.Map<UUID, String> products,
                                                java.util.Map<UUID, String> stores) {
        return new StockTransferResponseDto(
                t.getId(),
                t.getSourceStoreId(),
                t.getDestinationStoreId(),
                t.getProductId(),
                t.getVariantId(),
                t.getQuantity(),
                t.getActorId(),
                t.getOccurredAt(),
                t.getStatus() != null ? t.getStatus().name() : null,
                t.getNotes(),
                t.getProductId() == null ? null : products.get(t.getProductId()),
                t.getSourceStoreId() == null ? null : stores.get(t.getSourceStoreId()),
                t.getDestinationStoreId() == null ? null : stores.get(t.getDestinationStoreId())
        );
    }
}
