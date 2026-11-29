package com.keevo.commerce.sale.adapter.in.api;

import com.keevo.catalog.api.DraftPendingSaleStores;
import com.keevo.shared.infrastructure.persistence.TenantContext;
import com.keevo.shared.infrastructure.persistence.TenantSchema;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * P05 (K10a) — the sales module's implementation of the catalogue's {@link DraftPendingSaleStores}: ONE grouped query
 * for a whole product page (array parameter), driven by the partial index of the pending sales
 * ({@code idx_sales_pending_validation}) and {@code idx_sale_items_sale_id}. A product whose pending sales span several
 * stores, or whose single store is deactivated, is left out (the owner chooses the store).
 */
@Component
class CatalogPendingSaleStoresAdapter implements DraftPendingSaleStores {

    static final String SQL_TPL = "SELECT si.product_id, MIN(CAST(s.store_id AS text)) AS store_id, "
            + "MIN(st.name) AS store_name, COUNT(DISTINCT s.store_id) AS stores, "
            + "BOOL_AND(COALESCE(st.is_active, false)) AS active "
            + "FROM %1$s.sales s JOIN %1$s.sale_items si ON si.sale_id = s.id "
            + "LEFT JOIN %1$s.stores st ON st.id = s.store_id "
            + "WHERE s.status = 'PENDING_VALIDATION' AND si.product_id = ANY(CAST(? AS uuid[])) "
            + "GROUP BY si.product_id";

    private final JdbcTemplate jdbc;

    CatalogPendingSaleStoresAdapter(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, PendingSaleStore> storesOfPendingSales(String tenantSchema, Collection<UUID> draftProductIds) {
        TenantContext.requireCurrent(tenantSchema);
        if (draftProductIds == null || draftProductIds.isEmpty()) {
            return Map.of();
        }
        String idArray = draftProductIds.stream().distinct().map(UUID::toString)
                .collect(Collectors.joining(",", "{", "}"));
        String sql = String.format(SQL_TPL, TenantSchema.validate(tenantSchema));
        Map<UUID, PendingSaleStore> out = new HashMap<>();
        jdbc.query(sql, rs -> {
            if (rs.getLong("stores") != 1 || !rs.getBoolean("active") || rs.getString("store_id") == null) {
                return;
            }
            out.put(UUID.fromString(rs.getString("product_id")),
                    new PendingSaleStore(UUID.fromString(rs.getString("store_id")), rs.getString("store_name")));
        }, idArray);
        return out;
    }
}
