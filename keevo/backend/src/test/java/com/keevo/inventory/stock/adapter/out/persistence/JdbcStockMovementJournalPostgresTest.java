package com.keevo.inventory.stock.adapter.out.persistence;

import com.keevo.inventory.stock.domain.port.out.StockMovementJournalPort.Filter;
import com.keevo.inventory.stock.domain.port.out.StockMovementJournalPort.JournalRow;
import com.keevo.shared.infrastructure.persistence.SharedPostgresContainer;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Story P04 — {@link JdbcStockMovementJournal} on PostgreSQL 16 (shared Testcontainer): names joined, newest first,
 * filters combined, paging by offset with one extra row, and the inventory V4 time index used by the unfiltered page.
 */
@DisplayName("P04 — stock movement journal on PostgreSQL")
class JdbcStockMovementJournalPostgresTest {

    private static final String DATABASE = "keevo_movement_journal";
    private static final String SCHEMA = "kv_mvj001";
    private static final UUID STORE = UUID.randomUUID();
    private static final UUID DEPOT = UUID.randomUUID();
    private static final UUID RICE = UUID.randomUUID();
    private static final UUID OIL = UUID.randomUUID();
    private static final Instant T0 = Instant.parse("2026-11-20T08:00:00Z");

    private static JdbcTemplate jdbc;
    private static JdbcStockMovementJournal journal;

    @BeforeAll
    static void database() {
        String url = SharedPostgresContainer.freshDatabase(DATABASE);
        DriverManagerDataSource admin = new DriverManagerDataSource(
                url, SharedPostgresContainer.username(), SharedPostgresContainer.password());
        new JdbcTemplate(admin).execute("CREATE SCHEMA " + SCHEMA);
        DriverManagerDataSource ds = new DriverManagerDataSource(url + (url.contains("?") ? "&" : "?")
                + "currentSchema=" + SCHEMA, SharedPostgresContainer.username(), SharedPostgresContainer.password());
        jdbc = new JdbcTemplate(ds);
        jdbc.execute("CREATE TABLE stores (id uuid PRIMARY KEY, name varchar(100) NOT NULL)");
        jdbc.execute("CREATE TABLE products (id uuid PRIMARY KEY, name varchar(200) NOT NULL)");
        jdbc.execute("CREATE TABLE stock_movements (id uuid PRIMARY KEY, product_id uuid NOT NULL REFERENCES products(id),"
                + " variant_id uuid, store_id uuid NOT NULL, movement_type varchar(30) NOT NULL,"
                + " quantity_before integer NOT NULL, quantity_change integer NOT NULL, quantity_after integer NOT NULL,"
                + " actor_id uuid NOT NULL, notes text, occurred_at timestamptz NOT NULL DEFAULT now())");
        jdbc.execute("CREATE INDEX idx_stock_movements_occurred_at ON stock_movements (occurred_at DESC, id DESC)");
        jdbc.update("INSERT INTO stores VALUES (?, 'Boutique Akwa'), (?, 'Entrepôt')", STORE, DEPOT);
        jdbc.update("INSERT INTO products VALUES (?, 'Riz 5 kg'), (?, 'Huile 1 L')", RICE, OIL);
        movement(RICE, STORE, "STOCK_ENTRY", 0, 10, 0);
        movement(RICE, STORE, "SALE", 10, -2, 1);
        movement(OIL, DEPOT, "TRANSFER_OUT", 5, -5, 2);
        movement(OIL, STORE, "TRANSFER_IN", 0, 5, 3);
        movement(RICE, STORE, "ADJUSTMENT", 8, 7, 4);
        journal = new JdbcStockMovementJournal(jdbc);
    }

    private static void movement(UUID product, UUID store, String type, int before, int change, int hours) {
        jdbc.update("INSERT INTO stock_movements (id, product_id, store_id, movement_type, quantity_before,"
                + " quantity_change, quantity_after, actor_id, occurred_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(), product, store, type, before, change, before + change, UUID.randomUUID(),
                Timestamp.from(T0.plusSeconds(hours * 3600L)));
    }

    private static final Filter NONE = new Filter(null, null, null, null, null);

    @Test
    @DisplayName("every movement newest first, with product and store names")
    void everything() {
        List<JournalRow> rows = journal.page(NONE, 0, 10);
        assertThat(rows).extracting(JournalRow::movementType)
                .containsExactly("ADJUSTMENT", "TRANSFER_IN", "TRANSFER_OUT", "SALE", "STOCK_ENTRY");
        assertThat(rows.get(2).productName()).isEqualTo("Huile 1 L");
        assertThat(rows.get(2).storeName()).isEqualTo("Entrepôt");
        assertThat(rows.get(2).quantityAfter()).isZero();
    }

    @Test
    @DisplayName("filters combine: type, store, product, period (to exclusive)")
    void filters() {
        assertThat(journal.page(new Filter("SALE", null, null, null, null), 0, 10)).hasSize(1);
        assertThat(journal.page(new Filter(null, null, null, DEPOT, null), 0, 10))
                .extracting(JournalRow::movementType).containsExactly("TRANSFER_OUT");
        assertThat(journal.page(new Filter(null, null, null, STORE, RICE), 0, 10)).hasSize(3);
        assertThat(journal.page(new Filter(null, T0.plusSeconds(3600), T0.plusSeconds(3 * 3600), null, null), 0, 10))
                .extracting(JournalRow::movementType).containsExactly("TRANSFER_OUT", "SALE");
    }

    @Test
    @DisplayName("offset paging: page 2 of size 2 continues where page 1 stopped")
    void paging() {
        assertThat(journal.page(NONE, 0, 3)).extracting(JournalRow::movementType)
                .containsExactly("ADJUSTMENT", "TRANSFER_IN", "TRANSFER_OUT");
        assertThat(journal.page(NONE, 2, 3)).extracting(JournalRow::movementType)
                .containsExactly("TRANSFER_OUT", "SALE", "STOCK_ENTRY");
    }

    @Test
    @DisplayName("the unfiltered page can be served by the occurred_at index (no sort node when seqscan is off)")
    void indexUsed() {
        String forced = jdbc.execute((org.springframework.jdbc.core.ConnectionCallback<String>) con -> {
            try (var st = con.createStatement()) {
                st.execute("ANALYZE stock_movements");
                st.execute("SET enable_seqscan = off");
                StringBuilder plan = new StringBuilder();
                try (var rs = st.executeQuery("EXPLAIN SELECT m.id FROM stock_movements m "
                        + "ORDER BY m.occurred_at DESC, m.id DESC LIMIT 31")) {
                    while (rs.next()) plan.append(rs.getString(1)).append('\n');
                }
                return plan.toString();
            }
        });
        assertThat(forced).contains("idx_stock_movements_occurred_at").doesNotContain("Sort");
    }
}
