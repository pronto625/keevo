package com.keevo.commerce.sale.domain.port.out;

import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * P07 (C-2, C-4) — what a sale's history line shows beyond the sale itself: the registered client's name and phone,
 * the last change of the sale, and — for a cancelled sale — when and why it was cancelled. Read for a whole page at
 * once (one set-based statement), never per sale.
 */
public interface SaleExtrasPort {

    /**
     * @param clientName          the client's name, null when the sale has no client (or the client is unknown)
     * @param clientPhone         the client's phone, null likewise
     * @param updatedAt           the sale's last change ({@code sales.updated_at})
     * @param cancelledAt         {@code updatedAt} when the sale is cancelled, else null
     * @param cancellationReason  the justification of its cancellation (audit {@code SALE_CANCELLED}), null when none
     */
    record Extras(String clientName, String clientPhone, Instant updatedAt, Instant cancelledAt,
                  String cancellationReason) {
        public static final Extras NONE = new Extras(null, null, null, null, null);
    }

    /** Extras of the given sales, by sale id (a sale that does not exist is absent). */
    Map<UUID, Extras> find(Collection<UUID> saleIds);

    /** No database: no extras (unit tests). */
    SaleExtrasPort NONE = ids -> Map.of();
}
