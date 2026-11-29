package com.keevo.commerce.sale.adapter.out.persistence;

import com.keevo.commerce.api.SaleExtrasSql;
import com.keevo.commerce.sale.domain.port.out.SaleExtrasPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * P07 (C-2, C-4) — {@link SaleExtrasPort}: one catalogue check and one statement per page ({@link SaleExtrasSql},
 * shared with the sync pull). {@code updatedAt} is the sale's last change; {@code cancelledAt} the time of its
 * cancellation (audit {@code SALE_CANCELLED}), null otherwise. Runs in a read-only transaction so the tables resolve
 * in the tenant's search_path.
 */
@Component
public class JdbcSaleExtras implements SaleExtrasPort {

    private final JdbcTemplate jdbc;

    public JdbcSaleExtras(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, Extras> find(Collection<UUID> saleIds) {
        if (saleIds == null || saleIds.isEmpty()) return Map.of();
        boolean clients = Boolean.TRUE.equals(jdbc.queryForObject(SaleExtrasSql.CLIENTS_PRESENT, Boolean.class));
        Object[] ids = saleIds.toArray();
        Map<UUID, Extras> byId = new HashMap<>(saleIds.size() * 2);
        jdbc.query(SaleExtrasSql.select(clients, "s.id = ANY (?)"),
                ps -> ps.setArray(1, ps.getConnection().createArrayOf("uuid", ids)),
                rs -> {
                    UUID id = UUID.fromString(rs.getString("sale_id"));
                    Timestamp up = rs.getTimestamp("updated_at");
                    Timestamp cancelled = rs.getTimestamp("cancelled_at");
                    byId.put(id, new Extras(rs.getString("client_name"), rs.getString("client_phone"),
                            up == null ? null : up.toInstant(), cancelled == null ? null : cancelled.toInstant(),
                            rs.getString("reason")));
                });
        return byId;
    }
}
