package com.keevo.commerce.sale.domain.port.out;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * P07 decision 4 (review) — the last time the automatic closure of a store was switched back on, read from the
 * company's audit log: the end-of-day report re-enabled ({@code REPORT_PREFERENCES_UPDATED} with
 * {@code eodReportEnabled: true}), the till module re-enabled by the owner ({@code MODULE_ENABLED_BY_OWNER}
 * « Point de vente ») or the store reactivated ({@code STORE_REACTIVATED}). The catch-up never closes a day before it:
 * auto-close was off then. Empty when none is recorded.
 */
public interface ClosureCatchUpBoundPort {

    Optional<Instant> lastEnabledAt(String tenantSchema, UUID storeId);

    /** Nothing recorded (unit tests). */
    ClosureCatchUpBoundPort NONE = (schema, store) -> Optional.empty();
}
