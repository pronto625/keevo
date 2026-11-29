package com.keevo.catalog.api;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * P05 (K10a) — port <em>required</em> by the catalogue's product list and implemented by the module that owns sales
 * (pos, optional). Declared here so the catalogue keeps no dependency on the sales module (same one-way rule as
 * {@link ProductStockQuantities}).
 */
public interface DraftPendingSaleStores {

    /** The store a draft was sold in (its id and name). */
    record PendingSaleStore(UUID storeId, String storeName) {
    }

    /**
     * For each given draft product sold in sales still waiting for validation, the store of those sales — only when
     * they all belong to exactly ONE store (several stores → absent: the app lets the owner choose). One grouped query
     * whatever the number of ids.
     */
    Map<UUID, PendingSaleStore> storesOfPendingSales(String tenantSchema, Collection<UUID> draftProductIds);
}
