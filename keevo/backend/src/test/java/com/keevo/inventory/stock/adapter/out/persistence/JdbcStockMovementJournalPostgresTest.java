package com.keevo.inventory.stock.adapter.out.persistence;

import com.keevo.inventory.stock.domain.port.out.StockMovementJournalPort.Filter;
import com.keevo.inventory.stock.domain.port.out.StockMovementJournalPort.JournalRow;
import com.keevo.inventory.stock.domain.port.out.StockMovementJournalPort.Position;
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
 * filters combined, paging by offset with one extra row, keyset paging, and the keyset pull index used by the unfiltered page.
 */
@DisplayName("P04 — stock movement journal on PostgreSQL")
class JdbcStockMovementJournalPostgresTest {

    private static final String DATABASE = "keevo_movement_journal";
    private static final String SCHEMA = "kv_mvj001";
    private static final UUID STORE = UUID.randomUUID();
    private static final UUID DEPOT = UUID.randomUUID();
    private static final UUID RICE = UUID.randomUUID();
    private static final UUID OIL = UUID.randomUUID();
    private static final UUID GONE = UUID.randomUUID();
    private static final UUID OWNER = UUID.randomUUID();
    private static final UUID CASHIER = UUID.randomUUID();
    private static final Instant T0 = Instant.parse("2026-11-20T08:00:00Z");

    private static JdbcTemplate jdbc;
    private static JdbcStockMovementJournal journal;

    @BeforeAll
    static void database() {
        String url = SharedPostgresContainer.freshDatabase(DATABASE);
        DriverManagerDataSource admin = new DriverManagerDataSource(
                url, SharedPostgresContainer.username(), SharedPostgresContainer.password());
        JdbcTemplate pub = new JdbcTemplate(admin);
        pub.execute("CREATE SCHEMA " + SCHEMA);
        // P04 review — the actor name joins (ExportValues.actorJoins): employee name, else « Propriétaire »
        pub.execute("CREATE TABLE public.tenants (id uuid PRIMARY KEY, schema_name varchar(63) UNIQUE NOT NULL)");
        pub.execute("CREATE TABLE public.user_tenant_memberships (user_id uuid NOT NULL, tenant_id uuid NOT NULL,"
                + " role varchar(20) NOT NULL, UNIQUE (user_id, tenant_id))");
        UUID tenant = UUID.randomUUID();
        pub.update("INSERT INTO public.tenants VALUES (?, ?)", tenant, SCHEMA);
        pub.update("INSERT INTO public.user_tenant_memberships VALUES (?, ?, 'OWNER'), (?, ?, 'MEMBER')",
                OWNER, tenant, CASHIER, tenant);
        DriverManagerDataSource ds = new DriverManagerDataSource(url + (url.contains("?") ? "&" : "?")
                + "currentSchema=" + SCHEMA, SharedPostgresContainer.username(), SharedPostgresContainer.password());
        jdbc = new JdbcTemplate(ds);
        jdbc.execute("CREATE TABLE stores (id uuid PRIMARY KEY, name varchar(100) NOT NULL)");
        jdbc.execute("CREATE TABLE products (id uuid PRIMARY KEY, name varchar(200) NOT NULL)");
        jdbc.execute("CREATE TABLE stock_movements (id uuid PRIMARY KEY, product_id uuid NOT NULL,"
                + " variant_id uuid, store_id uuid NOT NULL, movement_type varchar(30) NOT NULL,"
                + " quantity_before integer NOT NULL, quantity_change integer NOT NULL, quantity_after integer NOT NULL,"
                + " actor_id uuid NOT NULL, notes text, occurred_at timestamptz NOT NULL DEFAULT now(),"
                + " counterpart_store_id uuid)"); // P07 (S2) — inventory V5
        jdbc.execute("CREATE TABLE employees (id uuid PRIMARY KEY, user_id uuid, first_name varchar(100),"
                + " last_name varchar(100), updated_at timestamptz NOT NULL DEFAULT now())");
        jdbc.update("INSERT INTO employees (id, user_id, first_name, last_name) VALUES (?, ?, 'Awa', 'Ngono')",
                UUID.randomUUID(), CASHIER);
        // P04 review — the journal walks the keyset pull index, created exactly as provisioning does
        jdbc.execute(com.keevo.shared.infrastructure.persistence.SyncKeysetIndex.SYNC_KEYSET_INDEXES.stream()
                .filter(i -> i.table().equals("stock_movements")).findFirst().orElseThrow().createSql());
        jdbc.update("INSERT INTO stores VALUES (?, 'Boutique Akwa'), (?, 'Entrepôt')", STORE, DEPOT);
        jdbc.update("INSERT INTO products VALUES (?, 'Riz 5 kg'), (?, 'Huile 1 L')", RICE, OIL);
        movement(RICE, STORE, "STOCK_ENTRY", 0, 10, 0, OWNER);
        movement(RICE, STORE, "SALE", 10, -2, 1, CASHIER);
        movement(OIL, DEPOT, "TRANSFER_OUT", 5, -5, 2, OWNER);
        movement(OIL, STORE, "TRANSFER_IN", 0, 5, 3, OWNER);
        movement(RICE, STORE, "ADJUSTMENT", 8, 7, 4, OWNER);
        movement(GONE, STORE, "SALE", 3, -1, -1, UUID.randomUUID()); // product row gone, unknown actor
        // P07 (S2) — the other store of the transfer pair
        jdbc.update("UPDATE stock_movements SET counterpart_store_id = ? WHERE movement_type = 'TRANSFER_OUT'", STORE);
        jdbc.update("UPDATE stock_movements SET counterpart_store_id = ? WHERE movement_type = 'TRANSFER_IN'", DEPOT);
        journal = new JdbcStockMovementJournal(jdbc);
    }

    private static void movement(UUID product, UUID store, String type, int before, int change, int hours,
                                 UUID actor) {
        jdbc.update("INSERT INTO stock_movements (id, product_id, store_id, movement_type, quantity_before,"
                + " quantity_change, quantity_after, actor_id, occurred_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                UUID.randomUUID(), product, store, type, before, change, before + change, actor,
                Timestamp.from(T0.plusSeconds(hours * 3600L)));
    }

    private static final Filter NONE = new Filter(null, null, null, null, null);

    @Test
    @DisplayName("every movement newest first, with product and store names")
    void everything() {
        List<JournalRow> rows = journal.page(NONE, null, 0, 10);
        assertThat(rows).extracting(JournalRow::movementType)
                .containsExactly("ADJUSTMENT", "TRANSFER_IN", "TRANSFER_OUT", "SALE", "STOCK_ENTRY", "SALE");
        assertThat(rows.get(2).productName()).isEqualTo("Huile 1 L");
        assertThat(rows.get(0).actorName()).isEqualTo("Propriétaire");
        assertThat(rows.get(3).actorName()).isEqualTo("Awa Ngono");
        // P04 review — LEFT JOIN products: the movement of a deleted product stays, without a name
        assertThat(rows.get(5).productId()).isEqualTo(GONE);
        assertThat(rows.get(5).productName()).isNull();
        assertThat(rows.get(5).actorName()).isNull();
        assertThat(rows.get(2).storeName()).isEqualTo("Entrepôt");
        assertThat(rows.get(2).quantityAfter()).isZero();
        // P07 (S2) — « Transfert envoyé → Boutique Akwa » / « Transfert reçu ← Entrepôt »
        assertThat(rows.get(2).counterpartStoreId()).isEqualTo(STORE);
        assertThat(rows.get(2).counterpartStoreName()).isEqualTo("Boutique Akwa");
        assertThat(rows.get(1).counterpartStoreName()).isEqualTo("Entrepôt");
        assertThat(rows.get(0).counterpartStoreName()).isNull();
    }

    @Test
    @DisplayName("filters combine: type, store, product, period (to exclusive)")
    void filters() {
        assertThat(journal.page(new Filter("SALE", null, null, null, null), null, 0, 10)).hasSize(2);
        assertThat(journal.page(new Filter(null, null, null, DEPOT, null), null, 0, 10))
                .extracting(JournalRow::movementType).containsExactly("TRANSFER_OUT");
        assertThat(journal.page(new Filter(null, null, null, STORE, RICE), null, 0, 10)).hasSize(3);
        // P07 (PIL-06) — one actor's movements
        assertThat(journal.page(new Filter(null, null, null, null, null, CASHIER), null, 0, 10))
                .extracting(JournalRow::movementType).containsExactly("SALE");
        assertThat(journal.page(new Filter(null, T0.plusSeconds(3600), T0.plusSeconds(3 * 3600), null, null), null, 0, 10))
                .extracting(JournalRow::movementType).containsExactly("TRANSFER_OUT", "SALE");
    }

    @Test
    @DisplayName("offset paging: page 2 of size 2 continues where page 1 stopped")
    void paging() {
        assertThat(journal.page(NONE, null, 0, 3)).extracting(JournalRow::movementType)
                .containsExactly("ADJUSTMENT", "TRANSFER_IN", "TRANSFER_OUT");
        assertThat(journal.page(NONE, null, 2, 3)).extracting(JournalRow::movementType)
                .containsExactly("TRANSFER_OUT", "SALE", "STOCK_ENTRY");
    }

    @Test
    @DisplayName("review — keyset paging: the page after a position continues exactly there, filters kept")
    void keysetPaging() {
        List<JournalRow> first = journal.page(NONE, null, 0, 2);
        JournalRow last = first.get(1);
        assertThat(journal.page(NONE, new Position(last.occurredAt(), last.id()), 0, 10))
                .extracting(JournalRow::movementType).containsExactly("TRANSFER_OUT", "SALE", "STOCK_ENTRY", "SALE");
        assertThat(journal.page(new Filter(null, null, null, STORE, null),
                new Position(last.occurredAt(), last.id()), 0, 10)).extracting(JournalRow::movementType)
                .containsExactly("SALE", "STOCK_ENTRY", "SALE");
    }

    @Test
    @DisplayName("the unfiltered page can be served by the occurred_at index (keyset as an index condition, no sort node when seqscan is off)")
    void indexUsed() {
        String forced = jdbc.execute((org.springframework.jdbc.core.ConnectionCallback<String>) con -> {
            try (var st = con.createStatement()) {
                st.execute("ANALYZE stock_movements");
                st.execute("SET enable_seqscan = off");
                StringBuilder plan = new StringBuilder();
                try (var rs = st.executeQuery("EXPLAIN SELECT m.id FROM stock_movements m "
                        + "WHERE (m.occurred_at, CAST(m.id AS text)) < ('2026-11-20T10:00:00Z', 'f') "
                        + "ORDER BY m.occurred_at DESC, CAST(m.id AS text) DESC LIMIT 31")) {
                    while (rs.next()) plan.append(rs.getString(1)).append('\n');
                }
                return plan.toString();
            }
        });
        assertThat(forced).contains("idx_stock_movements_sync_keyset").contains("Index Cond").doesNotContain("Sort");
    }
}
