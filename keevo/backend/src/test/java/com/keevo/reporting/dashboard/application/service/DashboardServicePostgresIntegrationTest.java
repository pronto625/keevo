package com.keevo.reporting.dashboard.application.service;

import com.keevo.reporting.revenue.FixedRevenueSource;
import com.keevo.reporting.dashboard.domain.model.DashboardSummary;
import com.keevo.reporting.dashboard.domain.model.DashboardSummary.DailyCAEntry;
import com.keevo.reporting.dashboard.domain.port.in.GetDashboardSummaryUseCase.GetDashboardSummaryQuery;
import com.keevo.shared.infrastructure.persistence.PostgresIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * v1s-16-19 — dashboard chart buckets follow the WAT calendar on a real PostgreSQL (the DB
 * session runs in UTC). Assertions are scoped to a store created by each test: the shared
 * database may hold sales committed by other tests.
 */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@DisplayName("DashboardService on PostgreSQL — WAT buckets")
class DashboardServicePostgresIntegrationTest extends PostgresIntegrationTest {

    @Autowired JdbcTemplate jdbc;

    @Test
    @DisplayName("a Monday 00:30 WAT sale (Sunday 23:30 UTC) counts in its own week and day")
    void mondayJustAfterMidnightWat() {
        UUID store = insertStore();
        insertSale(store, Instant.parse("2026-01-04T23:30:00Z"), 1000); // Mon 2026-01-05 00:30 WAT
        // Oldest weekly slot Monday (2025-10-20) at 00:30 WAT: inside the WAT-computed window.
        insertSale(store, Instant.parse("2025-10-19T23:30:00Z"), 70);
        // Sunday 2025-10-19 23:30 WAT: week of 2025-10-13, before the window — excluded.
        insertSale(store, Instant.parse("2025-10-19T22:30:00Z"), 5);

        DashboardSummary summary = summary(at("2026-01-05T12:00:00Z"));
        var overview = storeOverview(summary, store);

        assertThat(overview.weeklyCA()).containsExactly(
                new DailyCAEntry("2025-10-20", 70),
                new DailyCAEntry("2026-01-05", 1000));
        assertThat(overview.weeklyCA()).extracting(DailyCAEntry::date).doesNotContain("2025-10-13");
        assertThat(overview.dailyCA()).containsExactly(new DailyCAEntry("2026-01-05", 1000));

        // All-stores series (shared DB: containment, amount >= what this test inserted).
        assertHasAtLeast(summary.weeklyCA(), "2026-01-05", 1000);
        assertHasAtLeast(summary.weeklyCA(), "2025-10-20", 70);
        assertHasAtLeast(summary.dailyCALast30(), "2026-01-05", 1000);
        assertHasAtLeast(summary.monthlyCA(), "2026-01-01", 1000);
        assertHasAtLeast(summary.yearlyCA(), "2026-01-01", 1000);
    }

    @Test
    @DisplayName("a week straddling 31 Dec / 1 Jan is a single weekly row keyed by its Monday")
    void yearStraddlingWeek() {
        UUID store = insertStore();
        insertSale(store, Instant.parse("2025-12-30T09:00:00Z"), 500); // Tue 30 Dec 10:00 WAT
        insertSale(store, Instant.parse("2026-01-02T09:00:00Z"), 300); // Fri 2 Jan 10:00 WAT

        DashboardSummary summary = summary(at("2026-01-07T12:00:00Z"));

        assertThat(storeOverview(summary, store).weeklyCA())
                .containsExactly(new DailyCAEntry("2025-12-29", 800));
        assertHasAtLeast(summary.weeklyCA(), "2025-12-29", 800);
    }

    @Test
    @DisplayName("1 January 00:30 WAT (31 Dec 23:30 UTC) counts in its WAT month and year")
    void newYearJustAfterMidnightWat() {
        UUID store = insertStore();
        insertSale(store, Instant.parse("2025-12-31T23:30:00Z"), 1000); // 2026-01-01 00:30 WAT

        DashboardSummary summary = summary(at("2026-01-10T12:00:00Z"));
        var overview = storeOverview(summary, store);

        assertThat(overview.monthlyCA()).containsExactly(new DailyCAEntry("2026-01-01", 1000));
        assertThat(overview.yearlyCA()).containsExactly(new DailyCAEntry("2026-01-01", 1000));
        assertThat(overview.dailyCA()).containsExactly(new DailyCAEntry("2026-01-01", 1000));
        assertHasAtLeast(summary.monthlyCA(), "2026-01-01", 1000);
        assertHasAtLeast(summary.yearlyCA(), "2026-01-01", 1000);
        assertHasAtLeast(summary.dailyCALast30(), "2026-01-01", 1000);
    }

    @Test
    @DisplayName("period totals: WAT week/month/year boundaries, COMPLETED only, corrected amount")
    void periodTotals() {
        // Clock: Wednesday 2041-05-15 13:00 WAT — a far year no other test writes sales in.
        UUID store = insertStore();
        insertSale(store, Instant.parse("2041-05-12T22:59:00Z"), 700);   // Sun 12 May 23:59 WAT
        insertSale(store, Instant.parse("2041-05-12T23:30:00Z"), 1000);  // Mon 13 May 00:30 WAT
        insertSale(store, Instant.parse("2041-05-14T09:00:00Z"), 5000, "CANCELLED");
        insertSale(store, Instant.parse("2041-05-14T09:00:00Z"), 4000, "PENDING_VALIDATION");
        UUID corrected = insertSale(store, Instant.parse("2041-05-14T10:00:00Z"), 3000);
        // A correction rewrites total_amount in place (CorrectSaleService).
        jdbc.update("UPDATE sales SET total_amount = 1500 WHERE id = ?", corrected);
        insertSale(store, Instant.parse("2041-04-30T22:59:00Z"), 300);   // 30 Apr 23:59 WAT
        insertSale(store, Instant.parse("2040-12-31T22:59:00Z"), 200);   // 31 Dec 2040 23:59 WAT

        DashboardSummary.PeriodTotals totals = summary(at("2041-05-15T12:00:00Z")).periodTotals();

        assertThat(totals.week()).isEqualTo(new DashboardSummary.PeriodTotal(2500, 2));
        assertThat(totals.month()).isEqualTo(new DashboardSummary.PeriodTotal(3200, 3));
        assertThat(totals.year()).isEqualTo(new DashboardSummary.PeriodTotal(3500, 4));
        // Shared DB: other tests' sales are older, so all time is at least ours.
        assertThat(totals.allTime().amount()).isGreaterThanOrEqualTo(3700);
        assertThat(totals.allTime().salesCount()).isGreaterThanOrEqualTo(5);
    }

    @Test
    @DisplayName("P05 K07: restock lines = (active store × product) at or below the threshold, drafts/archived/untracked and inactive stores left out")
    void restockLineCount() {
        Clock clock = at("2041-06-01T12:00:00Z");
        int before = summary(clock).restockLineCount();
        int lowBefore = summary(clock).lowStockCount();
        UUID active = insertStore();
        UUID inactive = insertStore();
        jdbc.update("UPDATE stores SET is_active = false WHERE id = ?", inactive);
        UUID atDefault = insertProduct("ACTIVE", false, true, 0);   // default threshold 5
        UUID ownThreshold = insertProduct("ACTIVE", false, true, 12);
        UUID plenty = insertProduct("ACTIVE", false, true, 0);
        UUID draft = insertProduct("DRAFT", false, true, 0);
        UUID archived = insertProduct("ACTIVE", true, true, 0);
        UUID untracked = insertProduct("ACTIVE", false, false, 0);
        insertLevel(atDefault, active, 5);        // counted (at the threshold)
        insertLevel(atDefault, inactive, 0);      // inactive store: no
        insertLevel(ownThreshold, active, 12);    // counted
        insertLevel(plenty, active, 30);          // above: no
        insertLevel(draft, active, 0);            // draft: no
        insertLevel(archived, active, 0);         // archived: no
        insertLevel(untracked, active, 0);        // untracked: no

        DashboardSummary after = summary(clock);

        assertThat(after.restockLineCount() - before).isEqualTo(2);
        // V1 lowStockCount keeps its own rule (distinct products, any store)
        assertThat(after.lowStockCount()).isGreaterThanOrEqualTo(lowBefore);
    }

    // ── helpers ──

    private static Clock at(String instant) {
        return Clock.fixed(Instant.parse(instant), ZoneOffset.UTC);
    }

    private DashboardSummary summary(Clock clock) {
        return new DashboardService(jdbc, clock, FixedRevenueSource.POS_ONLY).execute(new GetDashboardSummaryQuery("public"));
    }

    @Test
    @DisplayName("P07 (PIL-03) — each store card carries its best and least sold products of the last 7 days")
    void storeTopAndWorstProducts() {
        UUID store = insertStore();
        UUID other = insertStore();
        UUID rice = insertProduct("ACTIVE", false, true, 0);
        UUID oil = insertProduct("ACTIVE", false, true, 0);
        UUID soap = insertProduct("ACTIVE", false, true, 0);
        Instant day = Instant.parse("2026-03-10T10:00:00Z");
        insertItem(insertSale(store, day, 5000), rice, 5, 1000, day);
        insertItem(insertSale(store, day, 1500), oil, 1, 1500, day);
        insertItem(insertSale(store, day, 600), soap, 2, 300, day);
        insertItem(insertSale(other, day, 900), soap, 9, 100, day);
        insertItem(insertSale(store, day.minusSeconds(10 * 86400L), 99), oil, 50, 2, day.minusSeconds(10 * 86400L));

        DashboardSummary summary = summary(at("2026-03-11T12:00:00Z"));
        var card = storeOverview(summary, store);

        assertThat(card.topProducts()).extracting(DashboardSummary.TopProductEntry::productId)
                .containsExactly(rice.toString(), soap.toString(), oil.toString());
        assertThat(card.topProducts().get(0).unitsSold()).isEqualTo(5);
        assertThat(card.topProducts().get(0).revenue()).isEqualTo(5000);
        assertThat(card.worstProducts()).extracting(DashboardSummary.TopProductEntry::productId)
                .containsExactly(oil.toString(), soap.toString(), rice.toString());
        assertThat(storeOverview(summary, other).topProducts()).singleElement()
                .satisfies(e -> assertThat(e.unitsSold()).isEqualTo(9));
    }

    private void insertItem(UUID sale, UUID product, int quantity, int unitPrice, Instant at) {
        jdbc.update("INSERT INTO sale_items (id, applied_unit_price, created_at, product_id, product_name, quantity, "
                        + "subtotal, sale_id, catalogue_unit_price) VALUES (?, ?, ?, ?, 'Article', ?, ?, ?, ?)",
                UUID.randomUUID(), unitPrice, Timestamp.from(at), product, quantity, quantity * unitPrice, sale,
                unitPrice);
    }

    private static void assertHasAtLeast(List<DailyCAEntry> series, String period, long amount) {
        assertThat(series).filteredOn(e -> e.date().equals(period)).singleElement()
                .satisfies(e -> assertThat(e.amount()).isGreaterThanOrEqualTo(amount));
    }

    private static DashboardSummary.StoreOverviewEntry storeOverview(DashboardSummary summary, UUID store) {
        return summary.storeOverviews().stream()
                .filter(o -> o.storeId().equals(store.toString()))
                .findFirst().orElseThrow();
    }

    private UUID insertProduct(String status, boolean archived, boolean tracked, int threshold) {
        UUID id = UUID.randomUUID();
        Timestamp now = Timestamp.from(Instant.parse("2025-01-01T00:00:00Z"));
        jdbc.update("INSERT INTO products (id, archived, buy_price, created_at, name, price, sku, status, "
                        + "stock_quantity, updated_at, minimum_threshold, track_stock) "
                        + "VALUES (?, ?, 0, ?, ?, 100, ?, ?, 0, ?, ?, ?)",
                id, archived, now, "P05 " + id, "KEV-" + id.toString().substring(0, 6).toUpperCase(), status, now,
                threshold, tracked);
        return id;
    }

    private void insertLevel(UUID product, UUID store, int quantity) {
        jdbc.update("INSERT INTO stock_levels (id, product_id, quantity, store_id, updated_at, minimum_threshold) "
                + "VALUES (?, ?, ?, ?, now(), 0)", UUID.randomUUID(), product, quantity, store);
    }

    private UUID insertStore() {
        UUID id = UUID.randomUUID();
        Timestamp now = Timestamp.from(Instant.parse("2025-01-01T00:00:00Z"));
        jdbc.update("INSERT INTO stores (id, created_at, updated_at, is_active, name, type) "
                + "VALUES (?, ?, ?, true, 'Boutique WAT', 'STORE')", id, now, now);
        return id;
    }

    private UUID insertSale(UUID store, Instant occurredAt, int total) {
        return insertSale(store, occurredAt, total, "COMPLETED");
    }

    private UUID insertSale(UUID store, Instant occurredAt, int total, String status) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO sales (id, created_at, employee_id, occurred_at, payment_mode, status, store_id, "
                        + "total_amount, discount_amount) VALUES (?, ?, ?, ?, 'CASH', ?, ?, ?, 0)",
                id, Timestamp.from(occurredAt), UUID.randomUUID(), Timestamp.from(occurredAt),
                status, store, total);
        return id;
    }
}
