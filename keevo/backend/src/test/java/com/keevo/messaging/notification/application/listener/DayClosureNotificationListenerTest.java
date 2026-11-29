package com.keevo.messaging.notification.application.listener;

import com.keevo.shared.infrastructure.persistence.TenantContext;
import com.keevo.shared.infrastructure.event.ModuleListenerTestSupport;
import com.keevo.store.store.adapter.in.api.StoreApiTestSupport;
import com.keevo.shared.event.catalog.sale.DayClosedEvent;
import com.keevo.shared.event.catalog.sale.DayClosureSummary;
import com.keevo.shared.capability.notification.NotificationPayload;
import com.keevo.shared.capability.notification.PushNotifier;
import com.keevo.store.store.domain.model.Store;
import com.keevo.store.api.StoreType;
import com.keevo.store.store.domain.port.out.StoreRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** J21 (device test): « Clôture automatique — 0 vente(s) · 0 FCFA » pushed for a warehouse. */
class DayClosureNotificationListenerTest {

    private static final String TENANT = "kv_test";
    private static final UUID STORE_ID = UUID.randomUUID();

    private PushNotifier pushNotifier;
    private StoreRepository storeRepository;
    private DayClosureNotificationListener listener;

    @BeforeEach
    void setUp() {
        pushNotifier = mock(PushNotifier.class);
        storeRepository = mock(StoreRepository.class);
        // 12.6a: module listener — wrapped like the application context does (tenant bound from the event)
        listener = ModuleListenerTestSupport.bound(
                new DayClosureNotificationListener(pushNotifier, StoreApiTestSupport.queryPort(storeRepository)));
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    private static DayClosedEvent event(boolean automatic, int sales, int revenue) {
        return new DayClosedEvent(UUID.randomUUID(), STORE_ID, UUID.randomUUID(),
                new DayClosureSummary(sales, revenue, null, null, 0, revenue, 0, 0, 0),
                automatic, TENANT, Instant.now(), Instant.now(), Instant.now());
    }

    private void storeIs(String name, StoreType type) {
        when(storeRepository.findById(STORE_ID)).thenReturn(Optional.of(
                new Store(STORE_ID, name, type, null, null, true, Instant.now(), Instant.now())));
    }

    private NotificationPayload pushed() {
        var captor = ArgumentCaptor.forClass(NotificationPayload.class);
        verify(pushNotifier).notifyOwners(eq(TENANT), captor.capture());
        return captor.getValue();
    }

    @Test
    void body_namesTheStore_andUsesFcfa() {
        storeIs("Boutique Akwa", StoreType.STORE);

        listener.onDayClosed(event(false, 3, 4400));

        String body = pushed().body();
        assertThat(body).startsWith("Boutique Akwa — Clôture manuelle : 3 vente(s) · 4 400 FCFA");
        assertThat(body).doesNotContain("XAF"); // P07: the currency as the owner reads it
        assertThat(pushed().metadata()).containsEntry("storeName", "Boutique Akwa");
    }

    @Test
    void automaticClosureWithSales_isPushed() {
        storeIs("Boutique Akwa", StoreType.STORE);

        listener.onDayClosed(event(true, 2, 1000));

        assertThat(pushed().body()).contains("Clôture automatique : 2 vente(s)");
    }

    @Test
    void p07_pastDayCaughtUp_isNotPushed() {
        Instant now = Instant.now();
        listener.onDayClosed(new DayClosedEvent(UUID.randomUUID(), STORE_ID, UUID.randomUUID(),
                new DayClosureSummary(3, 4500, null, null, 0, 4500, 0, 0, 0),
                true, TENANT, now, now, now, null, null, true));

        verify(pushNotifier, never()).notifyOwners(anyString(), any());
    }

    @Test
    void automaticClosureWithoutSales_isNotPushed() {
        storeIs("Boutique Akwa", StoreType.STORE);

        listener.onDayClosed(event(true, 0, 0));

        verify(pushNotifier, never()).notifyOwners(anyString(), any());
    }

    @Test
    void warehouseClosure_isNotPushed() {
        storeIs("Dépôt Bonaberi", StoreType.WAREHOUSE);

        listener.onDayClosed(event(false, 1, 500));

        verify(pushNotifier, never()).notifyOwners(anyString(), any());
    }

    @Test
    void unknownStore_fallsBackToGenericName_andRestoresNoTenant() {
        when(storeRepository.findById(STORE_ID)).thenReturn(Optional.empty());

        listener.onDayClosed(event(false, 1, 500));

        assertThat(pushed().body()).startsWith("Boutique — Clôture manuelle");
        assertThat(TenantContext.getCurrentTenant()).isNull();
    }

    @Test
    void p05_metadataCarriesTheClosureInstant() {
        storeIs("Boutique Akwa", StoreType.STORE);
        Instant closedAt = Instant.parse("2026-11-28T22:59:00Z");
        listener.onDayClosed(new DayClosedEvent(UUID.randomUUID(), STORE_ID, UUID.randomUUID(),
                new DayClosureSummary(1, 500, null, null, 0, 500, 0, 0, 0),
                true, TENANT, closedAt, closedAt, closedAt));

        assertThat(pushed().metadata()).containsEntry("closedAt", "2026-11-28T22:59:00Z");
    }
}
