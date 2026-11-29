package com.keevo.shared.event.catalog.sale;

import com.keevo.shared.event.catalog.DomainEvent;

import java.time.Instant;
import java.util.UUID;

/**
 * StockForcedZeroEvent — published when manual validation forces stock to 0
 * because the product had insufficient quantity.
 * Story 4.3 AC9.
 */
public record StockForcedZeroEvent(
        UUID productId,
        UUID storeId,
        int requestedQuantity,
        int availableQuantity,
        UUID actorId,
        String tenantId,
        Instant occurredAt,
        String productName    // P07 (AUD-6): the sale line's product name (no lookup at audit time)
) implements DomainEvent {
    /** Without the name (pre-P07 shape). */
    public StockForcedZeroEvent(UUID productId, UUID storeId, int requestedQuantity, int availableQuantity,
                                UUID actorId, String tenantId, Instant occurredAt) {
        this(productId, storeId, requestedQuantity, availableQuantity, actorId, tenantId, occurredAt, null);
    }
}
