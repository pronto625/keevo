package com.keevo.commerce.sale.adapter.out.persistence;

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
 * P07 (C-2, C-4) — {@link SaleExtrasPort} in one statement per page: {@code sales} LEFT JOINed to {@code clients}
 * (name, phone) and, for a cancelled sale only, the justification of its latest {@code SALE_CANCELLED} audit entry
 * (scalar sub-select driven by {@code idx_audit_log_entity (entity_type, entity_id)}). The {@code clients} table
 * belongs to the {@code crm} module: when the tenant does not have it (catalogue check {@code to_regclass}, one per
 * page) the client columns are null instead of aborting the transaction. Runs in a read-only transaction so the
 * tables resolve in the tenant's search_path.
 */
@Component
public class JdbcSaleExtras implements SaleExtrasPort {

    static final String CLIENTS_PRESENT = "SELECT to_regclass('clients') IS NOT NULL";

    private static final String REASON = "CASE WHEN s.status = 'CANCELLED' THEN (SELECT NULLIF(TRIM("
            + "a.metadata ->> 'justification'), '') FROM audit_log a WHERE a.entity_type = 'Sale' "
            + "AND a.entity_id = s.id AND a.action = 'SALE_CANCELLED' ORDER BY a.occurred_at DESC LIMIT 1) END";

    static final String WITH_CLIENTS = "SELECT s.id, s.status, s.updated_at, c.name AS client_name, "
            + "c.phone AS client_phone, " + REASON + " AS reason FROM sales s "
            + "LEFT JOIN clients c ON c.id = s.client_id WHERE s.id = ANY (?)";

    static final String WITHOUT_CLIENTS = "SELECT s.id, s.status, s.updated_at, NULL AS client_name, "
            + "NULL AS client_phone, " + REASON + " AS reason FROM sales s WHERE s.id = ANY (?)";

    private final JdbcTemplate jdbc;

    public JdbcSaleExtras(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, Extras> find(Collection<UUID> saleIds) {
        if (saleIds == null || saleIds.isEmpty()) return Map.of();
        boolean clients = Boolean.TRUE.equals(jdbc.queryForObject(CLIENTS_PRESENT, Boolean.class));
        Map<UUID, Extras> byId = new HashMap<>(saleIds.size() * 2);
        jdbc.query(clients ? WITH_CLIENTS : WITHOUT_CLIENTS,
                ps -> ps.setArray(1, ps.getConnection().createArrayOf("uuid", saleIds.toArray())),
                rs -> {
                    Timestamp updated = rs.getTimestamp("updated_at");
                    java.time.Instant updatedAt = updated == null ? null : updated.toInstant();
                    boolean cancelled = "CANCELLED".equals(rs.getString("status"));
                    byId.put(rs.getObject("id", UUID.class), new Extras(
                            rs.getString("client_name"), rs.getString("client_phone"), updatedAt,
                            cancelled ? updatedAt : null, rs.getString("reason")));
                });
        return byId;
    }
}
