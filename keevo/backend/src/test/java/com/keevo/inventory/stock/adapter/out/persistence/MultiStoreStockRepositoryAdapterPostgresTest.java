package com.keevo.inventory.stock.adapter.out.persistence;

import com.keevo.inventory.stock.domain.model.StockStatus;
import com.keevo.inventory.stock.domain.model.StoreProductStockEntry;
import com.keevo.inventory.stock.domain.model.StoreStockSummary;
import com.keevo.shared.infrastructure.persistence.SharedPostgresContainer;
import com.keevo.shared.infrastructure.persistence.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Real-SQL check of the multi-store stock queries on PostgreSQL 16 (shared Testcontainer).
 *
 * <p>A product never stocked in a store has no {@code stock_levels} row there: it must still be
 * listed (quantity 0, CRITIQUE) and counted, and archived products stay hidden. Negative stock
 * is CRITIQUE too.
 */
@DisplayName("MultiStoreStockRepositoryAdapter — SQL on PostgreSQL (rowless & negative stock)")
class MultiStoreStockRepositoryAdapterPostgresTest {

    private static final String DATABASE = "keevo_multistore_stock";
    private static final String SCHEMA = "kv_mss001";

    private static JdbcTemplate jdbc;
    private MultiStoreStockRepositoryAdapter adapter;

    private final UUID store = UUID.randomUUID();
    private final UUID otherStore = UUID.randomUUID();
    private final UUID stocked = UUID.randomUUID();   // 10 in store
    private final UUID rowless = UUID.randomUUID();   // stocked only in otherStore
    private final UUID negative = UUID.randomUUID();  // -1 in store
    private final UUID archived = UUID.randomUUID();  // archived, 3 in store

    @BeforeAll
    static void database() {
        String url = SharedPostgresContainer.freshDatabase(DATABASE);
        DriverManagerDataSource ds = new DriverManagerDataSource(
                url, SharedPostgresContainer.username(), SharedPostgresContainer.password());
        jdbc = new JdbcTemplate(ds);
        jdbc.execute("CREATE SCHEMA " + SCHEMA);
        jdbc.execute("CREATE TABLE " + SCHEMA + ".stores (id uuid PRIMARY KEY, name varchar(100) NOT NULL,"
                + " type varchar(20) NOT NULL, is_active boolean NOT NULL, created_at timestamptz NOT NULL)");
        jdbc.execute("CREATE TABLE " + SCHEMA + ".products (id uuid PRIMARY KEY, name varchar(200) NOT NULL,"
                + " price integer NOT NULL, archived boolean NOT NULL,"
                + " minimum_threshold integer NOT NULL DEFAULT 0, track_stock boolean NOT NULL DEFAULT true,"
                + " status varchar(20) NOT NULL DEFAULT 'ACTIVE')");
        jdbc.execute("CREATE TABLE " + SCHEMA + ".stock_levels (id uuid PRIMARY KEY, product_id uuid NOT NULL,"
                + " variant_id uuid, store_id uuid NOT NULL, quantity integer NOT NULL,"
                + " minimum_threshold integer NOT NULL DEFAULT 0, updated_at timestamptz NOT NULL)");
    }

    @BeforeEach
    void seed() {
        TenantContext.setCurrentTenant(SCHEMA);
        adapter = new MultiStoreStockRepositoryAdapter(jdbc);
        jdbc.execute("TRUNCATE " + SCHEMA + ".stores, " + SCHEMA + ".products, " + SCHEMA + ".stock_levels");
        jdbc.update("INSERT INTO " + SCHEMA + ".stores VALUES (?, 'Boutique', 'STORE', true, now()),"
                + " (?, 'Entrepôt', 'WAREHOUSE', true, now())", store, otherStore);
        jdbc.update("INSERT INTO " + SCHEMA + ".products VALUES"
                + " (?, 'Ananas', 100, false, 0), (?, 'Bissap', 200, false, 0),"
                + " (?, 'Sardines Boîte', 300, false, 0), (?, 'Zzz archivé', 50, true, 0)",
                stocked, rowless, negative, archived);
        level(stocked, store, 10);
        level(negative, store, -1);
        level(archived, store, 3);
        level(rowless, otherStore, 7);
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    private void level(UUID product, UUID storeId, int qty) {
        jdbc.update("INSERT INTO " + SCHEMA + ".stock_levels (id, product_id, store_id, quantity, updated_at)"
                + " VALUES (?, ?, ?, ?, now())", UUID.randomUUID(), product, storeId, qty);
    }

    private static StoreProductStockEntry find(Page<StoreProductStockEntry> page, UUID productId) {
        return page.getContent().stream().filter(e -> e.productId().equals(productId)).findFirst().orElse(null);
    }

    @Test
    void detail_listsProductNeverStockedInStore_withZeroAndCritique_hidesArchived() {
        Page<StoreProductStockEntry> page = adapter.getStoreStockDetail(store, false, false, PageRequest.of(0, 25));

        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getContent()).extracting(StoreProductStockEntry::productId)
                .containsExactly(stocked, rowless, negative); // sorted by name
        StoreProductStockEntry r = find(page, rowless);
        assertThat(r.quantity()).isZero();
        assertThat(r.storeId()).isEqualTo(store);
        assertThat(r.status()).isEqualTo(StockStatus.CRITIQUE);
        assertThat(find(page, archived)).isNull();
    }

    @Test
    void detail_negativeStock_isCritique() {
        Page<StoreProductStockEntry> page = adapter.getStoreStockDetail(store, false, false, PageRequest.of(0, 25));

        StoreProductStockEntry n = find(page, negative);
        assertThat(n.quantity()).isEqualTo(-1);
        assertThat(n.isCritical()).isTrue();
        assertThat(n.status()).isEqualTo(StockStatus.CRITIQUE);
        assertThat(find(page, stocked).status()).isEqualTo(StockStatus.NORMAL);
    }

    @Test
    // P05 (K07): « à racheter » = products stocked in the store (a row) at or below the threshold, as the overview and
    // the home card — a product never stocked here is not a line to restock
    void detail_lowOnly_onlyStockedRows_negativeIncluded_countMatches() {
        Page<StoreProductStockEntry> page = adapter.getStoreStockDetail(store, true, true, PageRequest.of(0, 25));

        assertThat(page.getContent()).extracting(StoreProductStockEntry::productId).containsExactly(negative);
        assertThat(page.getTotalElements()).isEqualTo(1);
    }

    @Test
    void p05_draftAtZero_isNeitherInTheLowCountNorInTheLowList() {
        UUID draft = UUID.randomUUID();
        jdbc.update("INSERT INTO " + SCHEMA + ".products (id, name, price, archived, minimum_threshold, status)"
                + " VALUES (?, 'Biscuit brouillon', 100, false, 0, 'DRAFT')", draft);
        level(draft, store, 0);

        StoreStockSummary boutique = adapter.getStoreOverviews(null).stream()
                .filter(o -> o.storeId().equals(store)).findFirst().orElseThrow();
        assertThat(boutique.lowStockCount()).isEqualTo(1); // still the negative one only
        assertThat(adapter.getStoreStockDetail(store, true, true, PageRequest.of(0, 25)).getContent())
                .extracting(StoreProductStockEntry::productId).doesNotContain(draft);
    }

    @Test
    void detail_pagination_countsRowlessProducts() {
        Page<StoreProductStockEntry> page = adapter.getStoreStockDetail(store, false, false, PageRequest.of(1, 2));

        assertThat(page.getTotalElements()).isEqualTo(3);
        assertThat(page.getContent()).extracting(StoreProductStockEntry::productId).containsExactly(negative);
    }

    @Test
    // J29 (device test): never-stocked products made the Catalogue badge « 9+ » for good.
    void overview_lowStockCount_onlyStockedProducts_negativeIncluded_excludesArchived() {
        List<StoreStockSummary> overviews = adapter.getStoreOverviews(null);

        StoreStockSummary boutique = overviews.stream().filter(o -> o.storeId().equals(store)).findFirst().orElseThrow();
        assertThat(boutique.productCount()).isEqualTo(2);     // stocked + negative (archived excluded)
        assertThat(boutique.lowStockCount()).isEqualTo(1);    // negative (-1); rowless is not an alert
        StoreStockSummary entrepot = overviews.stream().filter(o -> o.storeId().equals(otherStore)).findFirst().orElseThrow();
        assertThat(entrepot.productCount()).isEqualTo(1);
        assertThat(entrepot.lowStockCount()).isZero();        // 7 > default threshold 5; others never stocked
    }

    @Test
    // Story 17.12: a product without stock tracking is absent from the store detail, the low-stock count and the value.
    void untrackedProduct_isAbsentFromDetailOverviewAndValue() {
        UUID untracked = UUID.randomUUID();
        jdbc.update("INSERT INTO " + SCHEMA + ".products VALUES (?, 'Livraison', 1000, false, 0, false)", untracked);
        level(untracked, store, -4); // frozen level of a product whose tracking was turned off

        Page<StoreProductStockEntry> page = adapter.getStoreStockDetail(store, false, false, PageRequest.of(0, 25));
        assertThat(find(page, untracked)).isNull();
        assertThat(page.getTotalElements()).isEqualTo(3);

        StoreStockSummary boutique = adapter.getStoreOverviews(null).stream()
                .filter(o -> o.storeId().equals(store)).findFirst().orElseThrow();
        assertThat(boutique.productCount()).isEqualTo(2);
        assertThat(boutique.lowStockCount()).isEqualTo(1);
        assertThat(boutique.totalValueXaf()).isEqualTo(10 * 100 + (-1) * 300);
    }

    // ── Story 16.13 (reprise 10/11/2026) ─────────────────────────────────────────────────────────────

    @Test
    void overview_storeFilter_returnsOnlyThatStore_unknownStoreNothing() {
        List<StoreStockSummary> only = adapter.getStoreOverviews(store);
        assertThat(only).extracting(StoreStockSummary::storeId).containsExactly(store);
        assertThat(only.get(0).productCount()).isEqualTo(2);
        assertThat(only.get(0).lowStockCount()).isEqualTo(1);
        assertThat(only.get(0).totalValueXaf()).isEqualTo(10 * 100 + (-1) * 300);
        assertThat(adapter.getStoreOverviews(UUID.randomUUID())).isEmpty(); // e.g. another tenant's store
    }

    @Test
    void overview_storeWithoutAnyLevel_isListedAtZero() {
        UUID empty = UUID.randomUUID();
        jdbc.update("INSERT INTO " + SCHEMA + ".stores VALUES (?, 'Vide', 'STORE', true, now())", empty);
        StoreStockSummary s = adapter.getStoreOverviews(null).stream()
                .filter(o -> o.storeId().equals(empty)).findFirst().orElseThrow();
        assertThat(s.productCount()).isZero();
        assertThat(s.totalValueXaf()).isZero();
        assertThat(s.lowStockCount()).isZero();
    }

    @Test
    void overview_valueSummedIn64Bits() {
        UUID costly = UUID.randomUUID();
        jdbc.update("INSERT INTO " + SCHEMA + ".products VALUES (?, 'Groupe électrogène', 2000000, false, 0, true)",
                costly);
        level(costly, otherStore, 2000); // 2 000 × 2 000 000 = 4e9 > 2^31
        StoreStockSummary entrepot = adapter.getStoreOverviews(otherStore).get(0);
        assertThat(entrepot.totalValueXaf()).isEqualTo(4_000_000_000L + 7L * 200);
    }

    @Test
    void detail_pagePastTheEnd_keepsTheRealTotal() {
        Page<StoreProductStockEntry> page = adapter.getStoreStockDetail(store, false, false, PageRequest.of(5, 2));
        assertThat(page.getContent()).isEmpty();
        assertThat(page.getTotalElements()).isEqualTo(3);
    }

    @Test
    void availability_storeFilter_onlyThatStore() {
        assertThat(adapter.getProductAvailability(rowless, null)).hasSize(2);
        var only = adapter.getProductAvailability(rowless, otherStore);
        assertThat(only).hasSize(1);
        assertThat(only.get(0).storeId()).isEqualTo(otherStore);
        assertThat(only.get(0).quantity()).isEqualTo(7);
        assertThat(adapter.getProductAvailability(rowless, UUID.randomUUID())).isEmpty();
    }
}
