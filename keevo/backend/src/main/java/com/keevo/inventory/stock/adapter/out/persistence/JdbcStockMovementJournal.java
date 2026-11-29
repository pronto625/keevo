package com.keevo.inventory.stock.adapter.out.persistence;

import com.keevo.inventory.stock.domain.port.out.StockMovementJournalPort;
import com.keevo.shared.infrastructure.export.ExportValues;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Story P04 — {@link StockMovementJournalPort} in one paged statement: {@code stock_movements} LEFT JOINed to
 * {@code products} (name; a movement whose product is gone is still listed), {@code stores} (name) and the actor's
 * name as the journals and exports resolve it ({@link ExportValues#actorJoins}). Filters are pushed into the WHERE
 * clause so PostgreSQL drives the page by {@code idx_stock_movements_store (store_id, occurred_at DESC)},
 * {@code idx_stock_movements_product} or, with no filter, the keyset pull index
 * {@code idx_stock_movements_sync_keyset (occurred_at, (id::text))} walked backward (listed in SyncKeysetIndex, built
 * CONCURRENTLY by SyncKeysetIndexJob on existing schemas — P04 review: no journal-only index). Pages after the first
 * follow a keyset position ({@code (occurred_at, CAST(id AS text)) < (?, ?)}). Runs in a read-only transaction so the tables resolve in the tenant's
 * search_path.
 */
@Component
public class JdbcStockMovementJournal implements StockMovementJournalPort {

    static final String SELECT = "SELECT m.id, m.product_id, p.name AS product_name, m.store_id, "
            + "s.name AS store_name, m.movement_type, m.quantity_before, m.quantity_change, m.quantity_after, "
            + "m.actor_id, " + ExportValues.actorNameSelect("a") + " AS actor_name, m.notes, m.occurred_at, "
            + "m.counterpart_store_id, cs.name AS counterpart_store_name "
            + "FROM stock_movements m LEFT JOIN products p ON p.id = m.product_id "
            + "LEFT JOIN stores s ON s.id = m.store_id "
            + "LEFT JOIN stores cs ON cs.id = m.counterpart_store_id" // P07 (S2): other store of a transfer
            + ExportValues.actorJoins("m.actor_id", "a") + " WHERE 1 = 1";
    /** P04 review — the order of idx_stock_movements_sync_keyset (occurred_at, (id::text)), walked backward. */
    static final String ORDER = " ORDER BY m.occurred_at DESC, CAST(m.id AS text) DESC LIMIT ? OFFSET ?";

    private final JdbcTemplate jdbc;

    public JdbcStockMovementJournal(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public List<JournalRow> page(Filter filter, Position after, long offset, int limit) {
        StringBuilder sql = new StringBuilder(SELECT);
        List<Object> args = new ArrayList<>(9);
        if (filter.movementType() != null) {
            sql.append(" AND m.movement_type = ?");
            args.add(filter.movementType());
        }
        if (filter.from() != null) {
            sql.append(" AND m.occurred_at >= ?");
            args.add(Timestamp.from(filter.from()));
        }
        if (filter.to() != null) {
            sql.append(" AND m.occurred_at < ?");
            args.add(Timestamp.from(filter.to()));
        }
        if (filter.storeId() != null) {
            sql.append(" AND m.store_id = ?");
            args.add(filter.storeId());
        }
        if (filter.productId() != null) {
            sql.append(" AND m.product_id = ?");
            args.add(filter.productId());
        }
        if (filter.actorId() != null) { // P07 (PIL-06) — idx_stock_movements_actor (actor_id, occurred_at DESC)
            sql.append(" AND m.actor_id = ?");
            args.add(filter.actorId());
        }
        if (after != null) {
            // P04 review — keyset: a row comparison the occurred_at index (or the store / product one) walks
            sql.append(" AND (m.occurred_at, CAST(m.id AS text)) < (?, ?)");
            args.add(Timestamp.from(after.occurredAt()));
            args.add(after.id().toString());
        }
        sql.append(ORDER);
        args.add(limit);
        args.add(offset);
        return jdbc.query(sql.toString(), (rs, n) -> new JournalRow(
                rs.getObject("id", UUID.class),
                rs.getObject("product_id", UUID.class),
                rs.getString("product_name"),
                rs.getObject("store_id", UUID.class),
                rs.getString("store_name"),
                rs.getString("movement_type"),
                rs.getInt("quantity_before"),
                rs.getInt("quantity_change"),
                rs.getInt("quantity_after"),
                rs.getObject("actor_id", UUID.class),
                rs.getString("actor_name"),
                rs.getString("notes"),
                rs.getTimestamp("occurred_at").toInstant(),
                rs.getObject("counterpart_store_id", UUID.class),
                rs.getString("counterpart_store_name")), args.toArray());
    }
}
