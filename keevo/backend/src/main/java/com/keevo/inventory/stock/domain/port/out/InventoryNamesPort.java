package com.keevo.inventory.stock.domain.port.out;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/**
 * P07 (S2, S8) — names of the products and stores a page of movements or transfers refers to, read for the whole page
 * at once (one statement per kind, {@code id = ANY (?)}), never per row. Unknown ids are absent from the maps.
 */
public interface InventoryNamesPort {

    Map<UUID, String> productNames(Collection<UUID> productIds);

    Map<UUID, String> storeNames(Collection<UUID> storeIds);

    /** No database: no names (unit tests). */
    InventoryNamesPort NONE = new InventoryNamesPort() {
        @Override
        public Map<UUID, String> productNames(Collection<UUID> productIds) {
            return Map.of();
        }

        @Override
        public Map<UUID, String> storeNames(Collection<UUID> storeIds) {
            return Map.of();
        }
    };
}
