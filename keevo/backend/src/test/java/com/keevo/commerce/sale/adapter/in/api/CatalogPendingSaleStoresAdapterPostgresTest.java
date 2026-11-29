package com.keevo.commerce.sale.adapter.in.api;

import com.keevo.catalog.api.DraftPendingSaleStores.PendingSaleStore;
import com.keevo.shared.infrastructure.persistence.SharedPostgresContainer;
import com.keevo.shared.infrastructure.persistence.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * P05 (K10a) — {@link CatalogPendingSaleStoresAdapter} on PostgreSQL 16 (shared Testcontainer): the store of a draft's
 * pending sales when they are all in one active store, nothing when they span several stores, when the store is
 * deactivated or when the sale is no longer pending; one statement for the whole page.
 */
@DisplayName("P05 — boutique des ventes en attente d'un brouillon (PostgreSQL)")
class CatalogPendingSaleStoresAdapterPostgresTest {

    private static final String SCHEMA = "kv_pss001";
    private static final UUID AKWA = UUID.randomUUID();
    private static final UUID BONABERI = UUID.randomUUID();
    private static final UUID CLOSED = UUID.randomUUID();
    private static final UUID BISCUIT = UUID.randomUUID();   // pending in Akwa only (2 sales)
    private static final UUID JUS = UUID.randomUUID();       // pending in Akwa and Bonaberi
    private static final UUID PAIN = UUID.randomUUID();      // pending in a deactivated store
    private static final UUID THE = UUID.randomUUID();       // sale already completed
    private static final UUID CAFE = UUID.randomUUID();      // never sold

    private static JdbcTemplate jdbc;
    private static CatalogPendingSaleStoresAdapter adapter;

    @BeforeAll
    static void database() {
        String url = SharedPostgresContainer.freshDatabase("keevo_pending_sale_stores");
        jdbc = new JdbcTemplate(new DriverManagerDataSource(
                url, SharedPostgresContainer.username(), SharedPostgresContainer.password()));
        jdbc.execute("CREATE SCHEMA " + SCHEMA);
        jdbc.execute("CREATE TABLE " + SCHEMA + ".stores (id uuid PRIMARY KEY, name varchar(100) NOT NULL,"
                + " is_active boolean NOT NULL DEFAULT true)");
        jdbc.execute("CREATE TABLE " + SCHEMA + ".sales (id uuid PRIMARY KEY, store_id uuid NOT NULL,"
                + " status varchar(20) NOT NULL)");
        jdbc.execute("CREATE TABLE " + SCHEMA + ".sale_items (id uuid PRIMARY KEY, sale_id uuid NOT NULL,"
                + " product_id uuid NOT NULL)");
        jdbc.execute("CREATE INDEX idx_sales_pending_validation ON " + SCHEMA
                + ".sales (store_id) WHERE status = 'PENDING_VALIDATION'");
        jdbc.update("INSERT INTO " + SCHEMA + ".stores VALUES (?, 'Akwa', true), (?, 'Bonaberi', true),"
                + " (?, 'Fermée', false)", AKWA, BONABERI, CLOSED);
        sale(AKWA, "PENDING_VALIDATION", BISCUIT, JUS);
        sale(AKWA, "PENDING_VALIDATION", BISCUIT);
        sale(BONABERI, "PENDING_VALIDATION", JUS);
        sale(CLOSED, "PENDING_VALIDATION", PAIN);
        sale(BONABERI, "COMPLETED", THE);
        adapter = new CatalogPendingSaleStoresAdapter(jdbc);
    }

    private static void sale(UUID store, String status, UUID... products) {
        UUID sale = UUID.randomUUID();
        jdbc.update("INSERT INTO " + SCHEMA + ".sales VALUES (?, ?, ?)", sale, store, status);
        for (UUID product : products) {
            jdbc.update("INSERT INTO " + SCHEMA + ".sale_items VALUES (?, ?, ?)", UUID.randomUUID(), sale, product);
        }
    }

    @BeforeEach
    void bind() {
        TenantContext.setCurrentTenant(SCHEMA);
    }

    @AfterEach
    void clear() {
        TenantContext.clear();
    }

    @Test
    void onlyTheDraftsPendingInOneActiveStore_getTheirStore() {
        Map<UUID, PendingSaleStore> stores = adapter.storesOfPendingSales(SCHEMA,
                List.of(BISCUIT, JUS, PAIN, THE, CAFE));

        assertThat(stores).containsOnlyKeys(BISCUIT);
        assertThat(stores.get(BISCUIT)).isEqualTo(new PendingSaleStore(AKWA, "Akwa"));
    }

    @Test
    void noIds_noQuery() {
        assertThat(adapter.storesOfPendingSales(SCHEMA, List.of())).isEmpty();
    }
}
