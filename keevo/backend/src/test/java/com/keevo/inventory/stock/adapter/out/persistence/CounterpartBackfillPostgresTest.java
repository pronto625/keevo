package com.keevo.inventory.stock.adapter.out.persistence;

import com.keevo.shared.infrastructure.persistence.SharedPostgresContainer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * P07 review (S2) — the counterpart backfill of pre-P07 transfer movements (inventory V5, corrected by V7) on
 * PostgreSQL: a unique matching transfer gives the other store; two transfers of the same product and quantity to
 * different stores leave the movement without counterpart; a movement written after V5 is never touched.
 */
@DisplayName("Counterpart backfill (inventory V5 + V7) on PostgreSQL")
class CounterpartBackfillPostgresTest {

    private static final String DATABASE = "keevo_counterpart_backfill";
    private static final String SCHEMA = "kv_cpb001";
    private static final UUID A = UUID.randomUUID();
    private static final UUID B = UUID.randomUUID();
    private static final UUID C = UUID.randomUUID();
    private static final UUID RICE = UUID.randomUUID();
    private static final UUID OIL = UUID.randomUUID();
    private static final Instant T0 = Instant.parse("2026-11-20T08:00:00Z");

    private static JdbcTemplate jdbc;

    @BeforeAll
    static void database() {
        String url = SharedPostgresContainer.freshDatabase(DATABASE);
        DriverManagerDataSource ds = new DriverManagerDataSource(url + (url.contains("?") ? "&" : "?")
                + "currentSchema=" + SCHEMA, SharedPostgresContainer.username(), SharedPostgresContainer.password());
        jdbc = new JdbcTemplate(ds);
        jdbc.execute("CREATE SCHEMA " + SCHEMA);
        jdbc.execute("CREATE TABLE " + SCHEMA + ".stores (id uuid PRIMARY KEY, name varchar(100) NOT NULL)");
        jdbc.execute("CREATE TABLE " + SCHEMA + ".stock_movements (id uuid PRIMARY KEY, product_id uuid NOT NULL,"
                + " store_id uuid NOT NULL, movement_type varchar(30) NOT NULL, quantity_change integer NOT NULL,"
                + " occurred_at timestamptz NOT NULL)");
        jdbc.execute("CREATE TABLE " + SCHEMA + ".stock_transfers (id uuid PRIMARY KEY, source_store_id uuid NOT NULL,"
                + " destination_store_id uuid NOT NULL, product_id uuid NOT NULL, quantity integer NOT NULL,"
                + " occurred_at timestamptz NOT NULL)");
        jdbc.execute("CREATE TABLE " + SCHEMA + ".audit_log (id uuid PRIMARY KEY, action varchar(80), entity_id uuid,"
                + " store_id uuid, occurred_at timestamptz, metadata jsonb)");
        jdbc.update("INSERT INTO " + SCHEMA + ".stores VALUES (?, 'A'), (?, 'B'), (?, 'C')", A, B, C);
    }

    @AfterAll
    static void drop() {
        SharedPostgresContainer.dropDatabase(DATABASE);
    }

    private static UUID movement(UUID product, UUID store, String type, int change, Instant at) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO " + SCHEMA + ".stock_movements VALUES (?, ?, ?, ?, ?, ?)", id, product, store, type,
                change, Timestamp.from(at));
        return id;
    }

    private static void transfer(UUID from, UUID to, UUID product, int quantity, Instant at) {
        jdbc.update("INSERT INTO " + SCHEMA + ".stock_transfers VALUES (?, ?, ?, ?, ?, ?)", UUID.randomUUID(), from, to,
                product, quantity, Timestamp.from(at));
    }

    private static void run(String script) throws Exception {
        String sql = new String(new ClassPathResource("db/modules/inventory/" + script).getInputStream()
                .readAllBytes(), StandardCharsets.UTF_8);
        jdbc.execute("BEGIN; " + sql + " COMMIT;");
    }

    private static UUID counterpart(UUID movement) {
        return jdbc.queryForObject("SELECT counterpart_store_id FROM " + SCHEMA + ".stock_movements WHERE id = ?",
                UUID.class, movement);
    }

    @Test
    @DisplayName("unique match → the other store; ambiguous match → NULL; a movement written after V5 → untouched")
    void backfill() throws Exception {
        // unique: rice A → B
        transfer(A, B, RICE, 3, T0);
        UUID riceOut = movement(RICE, A, "TRANSFER_OUT", -3, T0);
        UUID riceIn = movement(RICE, B, "TRANSFER_IN", 3, T0.plusSeconds(3600));
        // ambiguous: oil A → B and oil A → C, same quantity, same minute
        transfer(A, B, OIL, 2, T0.plusSeconds(7200));
        transfer(A, C, OIL, 2, T0.plusSeconds(7230));
        UUID oilOut = movement(OIL, A, "TRANSFER_OUT", -2, T0.plusSeconds(7210));

        run("V5__stock_movements_counterpart_store.sql");
        assertThat(counterpart(riceOut)).isEqualTo(B);
        assertThat(counterpart(riceIn)).isEqualTo(A);
        assertThat(counterpart(oilOut)).isNotNull(); // V5 guessed one of them

        // V5 recorded in the module history (as Flyway does), then a movement written by the code after it
        jdbc.execute("CREATE TABLE " + SCHEMA + ".flyway_history_inventory (installed_rank int, version varchar(50),"
                + " installed_on timestamp, success boolean)");
        jdbc.update("INSERT INTO " + SCHEMA + ".flyway_history_inventory VALUES (1, '5', ?, true)",
                java.time.LocalDateTime.of(2026, 11, 25, 12, 0)); // Douala time, after every movement above
        transfer(A, B, OIL, 2, Instant.parse("2026-11-26T10:00:00Z"));
        transfer(A, C, OIL, 2, Instant.parse("2026-11-26T10:00:30Z"));
        UUID written = movement(OIL, A, "TRANSFER_OUT", -2, Instant.parse("2026-11-26T10:00:10Z"));
        jdbc.update("UPDATE " + SCHEMA + ".stock_movements SET counterpart_store_id = ? WHERE id = ?", C, written);

        run("V7__stock_movements_counterpart_ambiguous.sql");
        assertThat(counterpart(riceOut)).isEqualTo(B);
        assertThat(counterpart(riceIn)).isEqualTo(A);
        assertThat(counterpart(oilOut)).isNull();
        assertThat(counterpart(written)).isEqualTo(C);

        run("V7__stock_movements_counterpart_ambiguous.sql"); // idempotent
        assertThat(counterpart(riceOut)).isEqualTo(B);
    }
}
