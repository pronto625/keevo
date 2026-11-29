package com.keevo.inventory.stock.adapter.out.persistence;

import com.keevo.inventory.stock.domain.port.out.InventoryNamesPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * P07 (S2, S8) — {@link InventoryNamesPort}: one primary-key statement per kind for a whole page. Runs in a read-only
 * transaction so {@code products} / {@code stores} resolve in the tenant's search_path.
 */
@Component
public class JdbcInventoryNames implements InventoryNamesPort {

    private final JdbcTemplate jdbc;

    public JdbcInventoryNames(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, String> productNames(Collection<UUID> productIds) {
        return names("SELECT id, name FROM products WHERE id = ANY (?)", productIds);
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, String> storeNames(Collection<UUID> storeIds) {
        return names("SELECT id, name FROM stores WHERE id = ANY (?)", storeIds);
    }

    private Map<UUID, String> names(String sql, Collection<UUID> ids) {
        if (ids == null) return Map.of();
        Object[] distinct = ids.stream().filter(Objects::nonNull).distinct().toArray();
        if (distinct.length == 0) return Map.of();
        Map<UUID, String> byId = new HashMap<>(distinct.length * 2);
        jdbc.query(sql, ps -> ps.setArray(1, ps.getConnection().createArrayOf("uuid", distinct)),
                rs -> {
                    byId.put(rs.getObject(1, UUID.class), rs.getString(2));
                });
        return byId;
    }
}
