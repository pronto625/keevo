package com.keevo.messaging.notification.application.listener;

import com.keevo.shared.infrastructure.event.ModuleListenerTestSupport;
import com.keevo.shared.infrastructure.persistence.TenantContext;
import com.keevo.store.store.adapter.in.api.StoreApiTestSupport;
import com.keevo.shared.event.catalog.sale.DayClosedEvent;
import com.keevo.shared.event.catalog.sale.DayClosureSummary;
import com.keevo.identity.api.OwnerRecipientResolver;
import com.keevo.shared.capability.notification.WhatsAppSender;
import com.keevo.store.store.domain.model.Store;
import com.keevo.store.api.StoreType;
import com.keevo.store.store.domain.port.out.StoreRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import com.keevo.shared.event.DeliverOnce;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.lang.reflect.Method;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * v1s-14-16 — the legacy day-closure report only ever goes to the closing tenant's owner.
 */
@ExtendWith(MockitoExtension.class)
class DayClosureWhatsAppListenerTest {

    private static final String TENANT = "kv_a";
    private static final String OWNER_PHONE = "+237600000001";
    private static final UUID STORE_ID = UUID.randomUUID();

    @Mock private WhatsAppSender whatsAppSender;
    @Mock private StoreRepository storeRepository;
    @Mock private OwnerRecipientResolver ownerRecipientResolver;

    private DayClosureWhatsAppListener listener;

    @BeforeEach
    void setUp() {
        com.keevo.shared.capability.notification.WhatsAppSenderMocks.forwardNotifications(whatsAppSender);
        // Story 12.4: wrapped in the production interceptor (@DeliverOnce receipts; the listener binds its tenant).
        listener = ModuleListenerTestSupport.bound(
                new DayClosureWhatsAppListener(whatsAppSender, StoreApiTestSupport.queryPort(storeRepository), ownerRecipientResolver));
    }

    @AfterEach
    void clearTenant() {
        TenantContext.clear();
    }

    private static DayClosedEvent event(String tenantId) {
        return event(tenantId, false);
    }

    private static DayClosedEvent event(String tenantId, boolean automatic) {
        Instant now = Instant.parse("2026-10-11T18:00:00Z");
        var summary = new DayClosureSummary(5, 100000, null, null, 0, 60000, 40000, 0, 0);
        return new DayClosedEvent(UUID.randomUUID(), STORE_ID, UUID.randomUUID(), summary,
                automatic, tenantId, now, now.minusSeconds(36000), now);
    }

    private void storeNamed(String name) {
        when(storeRepository.findById(STORE_ID)).thenReturn(Optional.of(
                new Store(STORE_ID, name, StoreType.STORE, null, null, true, Instant.now(), Instant.now())));
    }

    @Test
    void sendsToTenantOwnerPhone_withStoreNameInReport() {
        when(ownerRecipientResolver.resolveOwnerWhatsAppPhone(TENANT)).thenReturn(Optional.of(OWNER_PHONE));
        storeNamed("Boutique Akwa");

        listener.onDayClosed(event(TENANT));

        ArgumentCaptor<String> report = ArgumentCaptor.forClass(String.class);
        verify(whatsAppSender, times(1)).sendReport(eq(OWNER_PHONE), report.capture());
        // Story 19.9c — sent as a DAY_CLOSURE platform message (template keevo_cloture_caisse once approved)
        verify(whatsAppSender).sendNotification(eq(OWNER_PHONE), org.mockito.ArgumentMatchers.argThat(m ->
                m.kind() == com.keevo.shared.capability.notification.PlatformMessageKind.DAY_CLOSURE
                        && m.parameters().equals(java.util.List.of(m.text()))));
        verifyNoMoreInteractions(whatsAppSender);
        assertThat(report.getValue()).contains("Boutique Akwa");
    }

    /** v1s-14-17: no owner, null / blank / invalid phone all surface as an empty resolver result. */
    @Test
    void p07_silentCatchUp_skipsSend() {
        Instant now = Instant.parse("2026-10-11T18:00:00Z");
        listener.onDayClosed(new DayClosedEvent(UUID.randomUUID(), STORE_ID, UUID.randomUUID(),
                new DayClosureSummary(5, 100000, null, null, 0, 60000, 40000, 0, 0), true, TENANT, now,
                now.minusSeconds(36000), now, null, null, true));

        verifyNoInteractions(whatsAppSender, ownerRecipientResolver);
    }

    @Test
    void noOwnerRecipient_skipsSend() {
        when(ownerRecipientResolver.resolveOwnerWhatsAppPhone(TENANT)).thenReturn(Optional.empty());

        listener.onDayClosed(event(TENANT));

        verifyNoInteractions(whatsAppSender);
    }

    @Test
    void nullTenant_noSend() {
        listener.onDayClosed(event(null));

        // The resolver yields empty for a null tenant (OwnerRecipientResolverAdapterTest); nothing else runs.
        verifyNoInteractions(storeRepository, whatsAppSender);
    }

    @Test
    void blankTenant_noSend() {
        listener.onDayClosed(event("  "));

        verifyNoInteractions(storeRepository, whatsAppSender);
    }

    @Test
    void systemPropertyIsIgnored_sendsToOwnerOnly() {
        String previous = System.getProperty("keevo.owner.whatsapp");
        System.setProperty("keevo.owner.whatsapp", "+243000000000");
        try {
            when(ownerRecipientResolver.resolveOwnerWhatsAppPhone(TENANT)).thenReturn(Optional.of(OWNER_PHONE));
            storeNamed("Boutique Akwa");

            listener.onDayClosed(event(TENANT));

            verify(whatsAppSender).sendReport(eq(OWNER_PHONE), anyString());
            verify(whatsAppSender, never()).sendReport(eq("+243000000000"), anyString());
        } finally {
            if (previous == null) {
                System.clearProperty("keevo.owner.whatsapp");
            } else {
                System.setProperty("keevo.owner.whatsapp", previous);
            }
        }
    }

    @Test
    void lookupThrows_noSendNoException() {
        when(ownerRecipientResolver.resolveOwnerWhatsAppPhone(TENANT)).thenThrow(new RuntimeException("db down"));

        assertDoesNotThrow(() -> listener.onDayClosed(event(TENANT)));

        verifyNoInteractions(whatsAppSender);
    }

    @Test
    void sendReportThrows_propagatesForRetry_tenantRestored() {
        when(ownerRecipientResolver.resolveOwnerWhatsAppPhone(TENANT)).thenReturn(Optional.of(OWNER_PHONE));
        storeNamed("Boutique Akwa");
        doThrow(new RuntimeException("wa down")).when(whatsAppSender).sendReport(anyString(), anyString());
        TenantContext.setCurrentTenant("kv_other");

        // Story 12.4 (R2): after commit, so it never reaches CloseDayService; the registry retries it
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> listener.onDayClosed(event(TENANT)))
                .isInstanceOf(com.keevo.shared.event.DeliveryFailedException.class).hasRootCauseMessage("wa down");
        assertThat(TenantContext.getCurrentTenant()).isEqualTo("kv_other");
    }

    @Test
    void storeLookupThrows_noExceptionEscapes_nothingSent() {
        when(ownerRecipientResolver.resolveOwnerWhatsAppPhone(TENANT)).thenReturn(Optional.of(OWNER_PHONE));
        when(storeRepository.findById(any())).thenThrow(new RuntimeException("store db down"));

        assertDoesNotThrow(() -> listener.onDayClosed(event(TENANT)));

        verifyNoInteractions(whatsAppSender);
    }

    @Test
    void listenerRunsAfterCommit() throws NoSuchMethodException {
        Method m = DayClosureWhatsAppListener.class.getMethod("onDayClosed", DayClosedEvent.class);
        // Story 12.4 (R1): stays synchronous after commit (recorded by the registry), @DeliverOnce
        TransactionalEventListener ann = m.getAnnotation(TransactionalEventListener.class);

        assertThat(m.isAnnotationPresent(ApplicationModuleListener.class)).isFalse();
        assertThat(m.isAnnotationPresent(DeliverOnce.class)).isTrue();
        assertThat(ann).isNotNull();
        assertThat(ann.phase()).isEqualTo(TransactionPhase.AFTER_COMMIT);
    }

    @Test
    void storeLookupRunsInEventTenant_previousContextRestored() {
        when(ownerRecipientResolver.resolveOwnerWhatsAppPhone(TENANT)).thenReturn(Optional.of(OWNER_PHONE));
        AtomicReference<String> tenantDuringLookup = new AtomicReference<>();
        when(storeRepository.findById(STORE_ID)).thenAnswer(inv -> {
            tenantDuringLookup.set(TenantContext.getCurrentTenant());
            return Optional.empty();
        });
        TenantContext.setCurrentTenant("kv_other");

        listener.onDayClosed(event(TENANT));

        assertThat(tenantDuringLookup.get()).isEqualTo(TENANT);
        assertThat(TenantContext.getCurrentTenant()).isEqualTo("kv_other");
    }

    @Test
    void storeLookupRunsInEventTenant_contextClearedWhenNonePreviously() {
        when(ownerRecipientResolver.resolveOwnerWhatsAppPhone(TENANT)).thenReturn(Optional.of(OWNER_PHONE));
        AtomicReference<String> tenantDuringLookup = new AtomicReference<>();
        when(storeRepository.findById(STORE_ID)).thenAnswer(inv -> {
            tenantDuringLookup.set(TenantContext.getCurrentTenant());
            return Optional.empty();
        });
        TenantContext.clear();

        listener.onDayClosed(event(TENANT));

        assertThat(tenantDuringLookup.get()).isEqualTo(TENANT);
        assertThat(TenantContext.getCurrentTenant()).isNull();
    }

    @Test
    void automaticClosure_sendsToOwner() {
        when(ownerRecipientResolver.resolveOwnerWhatsAppPhone(TENANT)).thenReturn(Optional.of(OWNER_PHONE));
        storeNamed("Boutique Akwa");

        listener.onDayClosed(event(TENANT, true));

        ArgumentCaptor<String> report = ArgumentCaptor.forClass(String.class);
        verify(whatsAppSender).sendReport(eq(OWNER_PHONE), report.capture());
        assertThat(report.getValue()).contains("Boutique Akwa");
    }

    @Test
    void storeNotFound_sendsWithFallbackName() {
        when(ownerRecipientResolver.resolveOwnerWhatsAppPhone(TENANT)).thenReturn(Optional.of(OWNER_PHONE));
        when(storeRepository.findById(STORE_ID)).thenReturn(Optional.empty());

        listener.onDayClosed(event(TENANT));

        ArgumentCaptor<String> report = ArgumentCaptor.forClass(String.class);
        verify(whatsAppSender).sendReport(eq(OWNER_PHONE), report.capture());
        assertThat(report.getValue()).contains("Boutique #" + STORE_ID.toString().substring(0, 8));
    }
}
