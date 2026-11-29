package com.keevo.commerce.sale.application.service;

import com.keevo.shared.event.catalog.sale.DayClosureSummary;
import com.keevo.identity.onboarding.adapter.in.api.IdentityOnboardingApiTestSupport;
import com.keevo.store.store.adapter.in.api.StoreApiTestSupport;
import com.keevo.identity.auth.adapter.in.api.IdentityAuthApiTestSupport;
import com.keevo.commerce.sale.domain.model.*;
import com.keevo.shared.event.catalog.sale.*;
import com.keevo.commerce.api.*;
import com.keevo.commerce.sale.domain.port.in.CloseDayUseCase;
import com.keevo.commerce.sale.domain.port.in.CloseDayUseCase.CloseDayCommand;
import com.keevo.commerce.sale.domain.port.out.DayClosureRepository;
import com.keevo.identity.api.PlanType;
import com.keevo.identity.auth.domain.model.Tenant;
import com.keevo.identity.api.TenantStatus;
import com.keevo.identity.auth.domain.port.out.TenantRepository;
import com.keevo.identity.api.ReportChannel;
import com.keevo.identity.onboarding.domain.model.SectorType;
import com.keevo.identity.api.StockAlertChannel;
import com.keevo.identity.onboarding.domain.model.TenantPreferences;
import com.keevo.identity.onboarding.domain.port.out.TenantPreferencesRepository;
import com.keevo.shared.domain.exception.DomainException;
import com.keevo.shared.domain.exception.ErrorCode;
import com.keevo.store.store.domain.model.Store;
import com.keevo.store.api.StoreType;
import com.keevo.store.store.domain.port.out.StoreRepository;
import com.keevo.shared.infrastructure.persistence.TenantContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Tests for DayClosureAutoScheduler.
 * Story 13.3 — Per-tenant eodReportTime + fallback 20h WAT (Option A).
 */
@ExtendWith(MockitoExtension.class)
class DayClosureAutoSchedulerTest {

    @Mock private TenantRepository tenantRepository;
    @Mock private StoreRepository storeRepository;
    @Mock private DayClosureRepository dayClosureRepository;
    @Mock private CloseDayUseCase closeDayUseCase;
    @Mock private TenantPreferencesRepository tenantPreferencesRepository;

    private DayClosureAutoScheduler scheduler;

    private static final ZoneId WAT = ZoneId.of("Africa/Lagos");
    private static final UUID STORE_ID = UUID.randomUUID();
    private static final String TENANT_SCHEMA = "kv_test";
    private static final UUID SYSTEM_UUID = UUID.fromString("00000000-0000-0000-0000-000000000000");
    // 2026-01-05 = Monday
    private static final LocalDate MONDAY_DATE = LocalDate.of(2026, 1, 5);

    @BeforeEach
    void setUp() {
        // Default: Monday 20:05 WAT
        Clock defaultClock = fixedClockAt(MONDAY_DATE, "20:05:00", WAT);
        scheduler = new DayClosureAutoScheduler(
                IdentityAuthApiTestSupport.tenantQueryPort(tenantRepository), StoreApiTestSupport.queryPort(storeRepository), dayClosureRepository,
                closeDayUseCase, IdentityOnboardingApiTestSupport.preferencesQueryPort(tenantPreferencesRepository), defaultClock);
    }

    // ── Existing tests adapted for Clock + TenantPreferencesRepository ──────

    @Test
    void scheduler_whenNoClosureForDay_triggersAutoClose() {
        var tenant = createTenant(TENANT_SCHEMA, TenantStatus.ACTIVE);
        var store = createStore(STORE_ID, "Boutique Test");

        when(tenantRepository.findAll()).thenReturn(List.of(tenant));
        when(storeRepository.findAllActive()).thenReturn(List.of(store));
        when(tenantPreferencesRepository.findByCurrentTenant())
                .thenReturn(Optional.of(defaultEodPrefs("20:00:00", true)));
        when(dayClosureRepository.existsByStoreIdAndDate(eq(STORE_ID), any(LocalDate.class)))
                .thenReturn(false);
        when(closeDayUseCase.closeDay(any(CloseDayCommand.class)))
                .thenReturn(new DayClosure(UUID.randomUUID(), STORE_ID, SYSTEM_UUID, Instant.now(),
                        new DayClosureSummary(0, 0, null, null, 0, 0, 0, 0, 0), true, TENANT_SCHEMA));

        scheduler.runAutoClosure();

        verify(closeDayUseCase).closeDay(any(CloseDayCommand.class));
    }

    // ── P07 decision 4 — catch-up, one closure per day, capped at 7 ──────

    private List<CloseDayCommand> runWithLastClosure(LocalDate lastClosedDay) {
        var tenant = createTenant(TENANT_SCHEMA, TenantStatus.ACTIVE);
        when(tenantRepository.findAll()).thenReturn(List.of(tenant));
        when(storeRepository.findAllActive()).thenReturn(List.of(createStore(STORE_ID, "Boutique Test")));
        when(tenantPreferencesRepository.findByCurrentTenant())
                .thenReturn(Optional.of(defaultEodPrefs("20:00:00", true)));
        when(dayClosureRepository.existsByStoreIdAndDate(eq(STORE_ID), any(LocalDate.class))).thenReturn(false);
        Instant lastAt = lastClosedDay.atTime(20, 0).atZone(WAT).toInstant();
        when(dayClosureRepository.findLastClosureForStore(STORE_ID)).thenReturn(Optional.of(new DayClosure(
                UUID.randomUUID(), STORE_ID, SYSTEM_UUID, lastAt,
                new DayClosureSummary(0, 0, null, null, 0, 0, 0, 0, 0), true, TENANT_SCHEMA)));
        when(closeDayUseCase.closeDay(any(CloseDayCommand.class))).thenReturn(null);

        scheduler.runAutoClosure();

        var captor = org.mockito.ArgumentCaptor.forClass(CloseDayCommand.class);
        verify(closeDayUseCase, org.mockito.Mockito.atLeastOnce()).closeDay(captor.capture());
        return captor.getAllValues();
    }

    @Test
    void p07_lastClosedFourDaysAgo_getsFourAscendingClosures_onlyTodayNotSilent() {
        // last closure on Thursday 01/01 → Fri 02/01, Sat 03/01, Sun 04/01 (silent) and Mon 05/01 (today)
        List<CloseDayCommand> commands = runWithLastClosure(MONDAY_DATE.minusDays(4));

        assertThat(commands).hasSize(4); // 02/01, 03/01, 04/01 and today
        assertThat(commands.subList(0, 3)).allSatisfy(c -> {
            assertThat(c.silent()).isTrue();
            assertThat(c.isAutomatic()).isTrue();
        });
        assertThat(commands).extracting(CloseDayCommand::closedAt).containsExactly( // 23:59:59 WAT of each day
                LocalDate.of(2026, 1, 3).atStartOfDay(WAT).toInstant().minusSeconds(1),
                LocalDate.of(2026, 1, 4).atStartOfDay(WAT).toInstant().minusSeconds(1),
                LocalDate.of(2026, 1, 5).atStartOfDay(WAT).toInstant().minusSeconds(1),
                null);
        assertThat(commands.get(3).silent()).isFalse();
    }

    @Test
    void p07_gapOfTenDays_closesOnlyTheLastSevenDays() {
        List<CloseDayCommand> commands = runWithLastClosure(MONDAY_DATE.minusDays(10));

        assertThat(commands).hasSize(DayClosureAutoScheduler.CATCH_UP_DAYS);
        assertThat(commands.get(0).closedAt())
                .isEqualTo(MONDAY_DATE.minusDays(5).atStartOfDay(WAT).toInstant().minusSeconds(1)); // end of 30/12
        assertThat(commands).filteredOn(CloseDayCommand::silent).hasSize(DayClosureAutoScheduler.CATCH_UP_DAYS - 1);
    }

    @Test
    void p07_review_aFailedDayStopsTheCatchUp() {
        var tenant = createTenant(TENANT_SCHEMA, TenantStatus.ACTIVE);
        when(tenantRepository.findAll()).thenReturn(List.of(tenant));
        when(storeRepository.findAllActive()).thenReturn(List.of(createStore(STORE_ID, "Boutique Test")));
        when(tenantPreferencesRepository.findByCurrentTenant())
                .thenReturn(Optional.of(defaultEodPrefs("20:00:00", true)));
        when(dayClosureRepository.existsByStoreIdAndDate(eq(STORE_ID), any(LocalDate.class))).thenReturn(false);
        when(dayClosureRepository.findLastClosureForStore(STORE_ID)).thenReturn(Optional.of(new DayClosure(
                UUID.randomUUID(), STORE_ID, SYSTEM_UUID, MONDAY_DATE.minusDays(4).atTime(20, 0).atZone(WAT).toInstant(),
                new DayClosureSummary(0, 0, null, null, 0, 0, 0, 0, 0), true, TENANT_SCHEMA)));
        when(closeDayUseCase.closeDay(any(CloseDayCommand.class)))
                .thenThrow(new com.keevo.shared.domain.exception.DomainException(
                        com.keevo.shared.domain.exception.ErrorCode.VALIDATION_ERROR, "boom"));

        scheduler.runAutoClosure();

        verify(closeDayUseCase, org.mockito.Mockito.times(1)).closeDay(any(CloseDayCommand.class));
    }

    @Test
    void p07_review_catchUpNeverBeforeAutoCloseWasSwitchedBackOn() {
        // auto-close re-enabled on Sunday 04/01 at 10:00 WAT → only 04/01 (silent) and today
        scheduler.setCatchUpBound((schema, store) ->
                Optional.of(LocalDate.of(2026, 1, 4).atTime(10, 0).atZone(WAT).toInstant()));
        List<CloseDayCommand> commands = runWithLastClosure(MONDAY_DATE.minusDays(4));

        assertThat(commands).hasSize(2);
        assertThat(commands.get(0).silent()).isTrue();
        assertThat(commands.get(1).silent()).isFalse();
    }

    @Test
    void p07_review_catchUpDaysNotComputed_todayOnly() {
        when(dayClosureRepository.findLastClosureForStore(STORE_ID)).thenThrow(new IllegalStateException("db"));
        var tenant = createTenant(TENANT_SCHEMA, TenantStatus.ACTIVE);
        when(tenantRepository.findAll()).thenReturn(List.of(tenant));
        when(storeRepository.findAllActive()).thenReturn(List.of(createStore(STORE_ID, "Boutique Test")));
        when(tenantPreferencesRepository.findByCurrentTenant())
                .thenReturn(Optional.of(defaultEodPrefs("20:00:00", true)));
        when(dayClosureRepository.existsByStoreIdAndDate(eq(STORE_ID), any(LocalDate.class))).thenReturn(false);

        scheduler.runAutoClosure();

        var captor = org.mockito.ArgumentCaptor.forClass(CloseDayCommand.class);
        verify(closeDayUseCase).closeDay(captor.capture());
        assertThat(captor.getValue().silent()).isFalse();
    }

    @Test
    void scheduler_whenPosDisabledByOwner_closesNothing() {
        // Story 19.13 — the till disabled in « Mes modules »: no automatic closure for that tenant, others unaffected
        var off = createTenant(TENANT_SCHEMA, TenantStatus.ACTIVE);
        var on = createTenant("kv_other", TenantStatus.ACTIVE);
        com.keevo.shared.module.ModuleRegistry modules = org.mockito.Mockito.mock(
                com.keevo.shared.module.ModuleRegistry.class);
        when(modules.moduleState(TENANT_SCHEMA, "pos")).thenReturn(com.keevo.shared.module.ModuleState.DISABLED);
        when(modules.moduleState("kv_other", "pos")).thenReturn(com.keevo.shared.module.ModuleState.ENABLED);
        scheduler = new DayClosureAutoScheduler(
                IdentityAuthApiTestSupport.tenantQueryPort(tenantRepository), StoreApiTestSupport.queryPort(storeRepository),
                dayClosureRepository, closeDayUseCase,
                IdentityOnboardingApiTestSupport.preferencesQueryPort(tenantPreferencesRepository),
                fixedClockAt(MONDAY_DATE, "20:05:00", WAT), modules);
        when(tenantRepository.findAll()).thenReturn(List.of(off, on));
        when(storeRepository.findAllActive()).thenReturn(List.of(createStore(STORE_ID, "Boutique Test")));
        when(tenantPreferencesRepository.findByCurrentTenant())
                .thenReturn(Optional.of(defaultEodPrefs("20:00:00", true)));
        when(dayClosureRepository.existsByStoreIdAndDate(eq(STORE_ID), any(LocalDate.class))).thenReturn(false);

        scheduler.runAutoClosure();

        var commandCaptor = ArgumentCaptor.forClass(CloseDayCommand.class);
        verify(closeDayUseCase).closeDay(commandCaptor.capture());
        assertThat(commandCaptor.getValue().tenantId()).isEqualTo("kv_other");
    }

    @Test
    void scheduler_whenClosureExists_skipsTrigger() {
        var tenant = createTenant(TENANT_SCHEMA, TenantStatus.ACTIVE);
        var store = createStore(STORE_ID, "Boutique Test");

        when(tenantRepository.findAll()).thenReturn(List.of(tenant));
        when(storeRepository.findAllActive()).thenReturn(List.of(store));
        when(tenantPreferencesRepository.findByCurrentTenant())
                .thenReturn(Optional.of(defaultEodPrefs("20:00:00", true)));
        when(dayClosureRepository.existsByStoreIdAndDate(eq(STORE_ID), any(LocalDate.class)))
                .thenReturn(true);

        scheduler.runAutoClosure();

        verify(closeDayUseCase, never()).closeDay(any());
    }

    @Test
    void scheduler_autoClose_setsIsAutomaticTrue() {
        var tenant = createTenant(TENANT_SCHEMA, TenantStatus.ACTIVE);
        var store = createStore(STORE_ID, "Boutique Test");

        when(tenantRepository.findAll()).thenReturn(List.of(tenant));
        when(storeRepository.findAllActive()).thenReturn(List.of(store));
        when(tenantPreferencesRepository.findByCurrentTenant())
                .thenReturn(Optional.of(defaultEodPrefs("20:00:00", true)));
        when(dayClosureRepository.existsByStoreIdAndDate(eq(STORE_ID), any(LocalDate.class)))
                .thenReturn(false);
        when(closeDayUseCase.closeDay(any()))
                .thenReturn(new DayClosure(UUID.randomUUID(), STORE_ID, SYSTEM_UUID, Instant.now(),
                        new DayClosureSummary(0, 0, null, null, 0, 0, 0, 0, 0), true, TENANT_SCHEMA));

        scheduler.runAutoClosure();

        var commandCaptor = ArgumentCaptor.forClass(CloseDayCommand.class);
        verify(closeDayUseCase).closeDay(commandCaptor.capture());
        CloseDayCommand command = commandCaptor.getValue();
        assertThat(command.isAutomatic()).isTrue();
        assertThat(command.storeId()).isEqualTo(STORE_ID);
    }

    @Test
    void scheduler_skipsInactiveTenants() {
        var tenant = createTenant(TENANT_SCHEMA, TenantStatus.SUSPENDED);
        when(tenantRepository.findAll()).thenReturn(List.of(tenant));

        scheduler.runAutoClosure();

        verify(storeRepository, never()).findAllActive();
        verify(closeDayUseCase, never()).closeDay(any());
    }

    @Test
    void scheduler_processesMultipleStores() {
        var tenant = createTenant(TENANT_SCHEMA, TenantStatus.ACTIVE);
        UUID store1Id = UUID.randomUUID();
        UUID store2Id = UUID.randomUUID();
        var store1 = createStore(store1Id, "Store 1");
        var store2 = createStore(store2Id, "Store 2");

        when(tenantRepository.findAll()).thenReturn(List.of(tenant));
        when(storeRepository.findAllActive()).thenReturn(List.of(store1, store2));
        when(tenantPreferencesRepository.findByCurrentTenant())
                .thenReturn(Optional.of(defaultEodPrefs("20:00:00", true)));
        when(dayClosureRepository.existsByStoreIdAndDate(eq(store1Id), any(LocalDate.class)))
                .thenReturn(true);
        when(dayClosureRepository.existsByStoreIdAndDate(eq(store2Id), any(LocalDate.class)))
                .thenReturn(false);
        when(closeDayUseCase.closeDay(any()))
                .thenReturn(new DayClosure(UUID.randomUUID(), store2Id, SYSTEM_UUID, Instant.now(),
                        new DayClosureSummary(0, 0, null, null, 0, 0, 0, 0, 0), true, TENANT_SCHEMA));

        scheduler.runAutoClosure();

        var commandCaptor = ArgumentCaptor.forClass(CloseDayCommand.class);
        verify(closeDayUseCase, times(1)).closeDay(commandCaptor.capture());
        assertThat(commandCaptor.getValue().storeId()).isEqualTo(store2Id);
    }

    /**
     * v1s-16-22 — the AFTER_COMMIT report listener runs on the scheduler thread and used
     * to clear the tenant context: every store after the first was closed in public.
     */
    @Test
    void scheduler_closesEveryStoreInTenantSchema_evenWhenAListenerClearsTheContext() {
        var tenant = createTenant(TENANT_SCHEMA, TenantStatus.ACTIVE);
        UUID store1Id = UUID.randomUUID();
        UUID store2Id = UUID.randomUUID();
        UUID store3Id = UUID.randomUUID();
        List<String> schemaAtCheck = new ArrayList<>();
        List<String> schemaAtClose = new ArrayList<>();

        when(tenantRepository.findAll()).thenReturn(List.of(tenant));
        when(storeRepository.findAllActive()).thenReturn(List.of(
                createStore(store1Id, "Store 1"), createStore(store2Id, "Store 2"),
                createStore(store3Id, "Store 3")));
        when(tenantPreferencesRepository.findByCurrentTenant())
                .thenReturn(Optional.of(defaultEodPrefs("20:00:00", true)));
        when(dayClosureRepository.existsByStoreIdAndDate(any(UUID.class), any(LocalDate.class)))
                .thenAnswer(inv -> {
                    schemaAtCheck.add(TenantContext.getCurrentTenant());
                    return false;
                });
        when(closeDayUseCase.closeDay(any())).thenAnswer(inv -> {
            schemaAtClose.add(TenantContext.getCurrentTenant());
            TenantContext.clear(); // what the report listener used to do
            return null;
        });

        scheduler.runAutoClosure();

        verify(closeDayUseCase, times(3)).closeDay(any());
        assertThat(schemaAtCheck).containsExactly(TENANT_SCHEMA, TENANT_SCHEMA, TENANT_SCHEMA);
        assertThat(schemaAtClose).containsExactly(TENANT_SCHEMA, TENANT_SCHEMA, TENANT_SCHEMA);
        assertThat(TenantContext.getCurrentTenant()).isNull();
    }

    // ── New tests for AC4 (per-tenant eodReportTime + fallback 20h WAT) ─────

    @Test
    void shouldFireEodAtConfiguredTenantTime() {
        // Given: Monday 20:05 WAT + prefs eodReportTime="20:00:00" + enabled
        var tenant = createTenant(TENANT_SCHEMA, TenantStatus.ACTIVE);
        var store = createStore(STORE_ID, "Boutique Test");

        when(tenantRepository.findAll()).thenReturn(List.of(tenant));
        when(storeRepository.findAllActive()).thenReturn(List.of(store));
        when(tenantPreferencesRepository.findByCurrentTenant())
                .thenReturn(Optional.of(defaultEodPrefs("20:00:00", true)));
        when(dayClosureRepository.existsByStoreIdAndDate(eq(STORE_ID), eq(MONDAY_DATE)))
                .thenReturn(false);
        when(closeDayUseCase.closeDay(any()))
                .thenReturn(new DayClosure(UUID.randomUUID(), STORE_ID, SYSTEM_UUID, Instant.now(),
                        new DayClosureSummary(0, 0, null, null, 0, 0, 0, 0, 0), true, TENANT_SCHEMA));

        scheduler.runAutoClosure();

        verify(closeDayUseCase).closeDay(any());
    }

    @Test
    void shouldNotFireEodBeforeConfiguredTime() {
        // Given: Monday 19:30 WAT + prefs eodReportTime="20:00:00"
        Clock earlyClock = fixedClockAt(MONDAY_DATE, "19:30:00", WAT);
        scheduler = new DayClosureAutoScheduler(IdentityAuthApiTestSupport.tenantQueryPort(tenantRepository), StoreApiTestSupport.queryPort(storeRepository),
                dayClosureRepository, closeDayUseCase, IdentityOnboardingApiTestSupport.preferencesQueryPort(tenantPreferencesRepository), earlyClock);

        var tenant = createTenant(TENANT_SCHEMA, TenantStatus.ACTIVE);
        when(tenantRepository.findAll()).thenReturn(List.of(tenant));
        when(tenantPreferencesRepository.findByCurrentTenant())
                .thenReturn(Optional.of(defaultEodPrefs("20:00:00", true)));

        scheduler.runAutoClosure();

        verify(storeRepository, never()).findAllActive();
        verifyNoInteractions(closeDayUseCase);
    }

    @Test
    void shouldSkipEodWhenDisabled() {
        // Given: Monday 20:05 WAT + prefs eodReportEnabled=false
        var tenant = createTenant(TENANT_SCHEMA, TenantStatus.ACTIVE);
        when(tenantRepository.findAll()).thenReturn(List.of(tenant));
        when(tenantPreferencesRepository.findByCurrentTenant())
                .thenReturn(Optional.of(defaultEodPrefs("20:00:00", false)));

        scheduler.runAutoClosure();

        verify(storeRepository, never()).findAllActive();
        verifyNoInteractions(closeDayUseCase);
    }

    /** Story 17.8: Free tenant whose trial preferences disable the EOD at 23:00 → closed at 20:05 WAT anyway. */
    @Test
    void reportConfigDisabled_ignoresTrialPreferences_closesAtFixedTime() {
        scheduler = new DayClosureAutoScheduler(
                IdentityAuthApiTestSupport.tenantQueryPort(tenantRepository), StoreApiTestSupport.queryPort(storeRepository),
                dayClosureRepository, closeDayUseCase,
                IdentityOnboardingApiTestSupport.preferencesQueryPort(tenantPreferencesRepository,
                        com.keevo.shared.module.ModuleState.DISABLED),
                fixedClockAt(MONDAY_DATE, "20:05:00", WAT));
        var tenant = createTenant(TENANT_SCHEMA, TenantStatus.ACTIVE);
        when(tenantRepository.findAll()).thenReturn(List.of(tenant));
        when(storeRepository.findAllActive()).thenReturn(List.of(createStore(STORE_ID, "Boutique Test")));
        when(tenantPreferencesRepository.findByCurrentTenant())
                .thenReturn(Optional.of(defaultEodPrefs("23:00:00", false)));
        when(dayClosureRepository.existsByStoreIdAndDate(eq(STORE_ID), eq(MONDAY_DATE))).thenReturn(false);

        scheduler.runAutoClosure();

        verify(closeDayUseCase).closeDay(any(CloseDayCommand.class));
    }

    /** Story 17.8 converse: DISABLED with a stored earlier time (18:00) → the fixed 20:00 applies, no closure at 19:05. */
    @Test
    void reportConfigDisabled_ignoresStoredEarlierTime_noClosureBeforeFixedTime() {
        scheduler = new DayClosureAutoScheduler(
                IdentityAuthApiTestSupport.tenantQueryPort(tenantRepository), StoreApiTestSupport.queryPort(storeRepository),
                dayClosureRepository, closeDayUseCase,
                IdentityOnboardingApiTestSupport.preferencesQueryPort(tenantPreferencesRepository,
                        com.keevo.shared.module.ModuleState.DISABLED),
                fixedClockAt(MONDAY_DATE, "19:05:00", WAT));
        when(tenantRepository.findAll()).thenReturn(List.of(createTenant(TENANT_SCHEMA, TenantStatus.ACTIVE)));
        when(tenantPreferencesRepository.findByCurrentTenant())
                .thenReturn(Optional.of(defaultEodPrefs("18:00:00", true)));
        // an open store, not yet closed: only the fixed 20:00 rule stands between it and a closure (lenient: unused
        // when the rule holds)
        lenient().when(storeRepository.findAllActive()).thenReturn(List.of(createStore(STORE_ID, "Boutique Test")));
        lenient().when(dayClosureRepository.existsByStoreIdAndDate(eq(STORE_ID), eq(MONDAY_DATE))).thenReturn(false);

        scheduler.runAutoClosure();

        verifyNoInteractions(closeDayUseCase);
    }

    @Test
    void shouldUseDefaultEodTimeWhenPrefsNull() {
        // Given: no prefs → fallback 20:00 WAT, trigger at 20:05
        var tenant = createTenant(TENANT_SCHEMA, TenantStatus.ACTIVE);
        var store = createStore(STORE_ID, "Boutique Test");

        when(tenantRepository.findAll()).thenReturn(List.of(tenant));
        when(storeRepository.findAllActive()).thenReturn(List.of(store));
        when(tenantPreferencesRepository.findByCurrentTenant())
                .thenReturn(Optional.empty());  // no prefs
        when(dayClosureRepository.existsByStoreIdAndDate(eq(STORE_ID), eq(MONDAY_DATE)))
                .thenReturn(false);
        when(closeDayUseCase.closeDay(any()))
                .thenReturn(new DayClosure(UUID.randomUUID(), STORE_ID, SYSTEM_UUID, Instant.now(),
                        new DayClosureSummary(0, 0, null, null, 0, 0, 0, 0, 0), true, TENANT_SCHEMA));

        scheduler.runAutoClosure();

        verify(closeDayUseCase).closeDay(any());
    }

    // ── Helper methods ────────────────────────────────────────────────────────

    // Story 13.9: a manual/sync close of the same store won the advisory lock between our
    // exists-check and closeDay — DAY_ALREADY_CLOSED is expected, not an error, and the
    // tick carries on with the next store.
    @Test
    void scheduler_dayClosedConcurrently_swallowsDayAlreadyClosed_andContinues() {
        UUID store1Id = UUID.randomUUID();
        UUID store2Id = UUID.randomUUID();
        var tenant = createTenant(TENANT_SCHEMA, TenantStatus.ACTIVE);

        when(tenantRepository.findAll()).thenReturn(List.of(tenant));
        when(storeRepository.findAllActive())
                .thenReturn(List.of(createStore(store1Id, "Store 1"), createStore(store2Id, "Store 2")));
        when(tenantPreferencesRepository.findByCurrentTenant())
                .thenReturn(Optional.of(defaultEodPrefs("20:00:00", true)));
        when(dayClosureRepository.existsByStoreIdAndDate(any(UUID.class), any(LocalDate.class)))
                .thenReturn(false);
        when(closeDayUseCase.closeDay(any(CloseDayCommand.class)))
                .thenThrow(new DomainException(ErrorCode.DAY_ALREADY_CLOSED, "déjà clôturée"))
                .thenReturn(null);

        scheduler.runAutoClosure();

        var captor = ArgumentCaptor.forClass(CloseDayCommand.class);
        verify(closeDayUseCase, times(2)).closeDay(captor.capture());
        assertThat(captor.getAllValues()).extracting(CloseDayCommand::storeId)
                .containsExactly(store1Id, store2Id);
    }

    // J21 (device test): the warehouse « Dépôt Bonaberi » was auto-closed with 0 sales.
    @Test
    void scheduler_skipsWarehouse_closesStoresOnly() {
        var tenant = createTenant(TENANT_SCHEMA, TenantStatus.ACTIVE);
        var warehouseId = UUID.randomUUID();
        var warehouse = new Store(warehouseId, "Dépôt Bonaberi", StoreType.WAREHOUSE, null, null, true,
                Instant.now(), Instant.now());
        var store = createStore(STORE_ID, "Boutique Test");

        when(tenantRepository.findAll()).thenReturn(List.of(tenant));
        when(storeRepository.findAllActive()).thenReturn(List.of(warehouse, store));
        when(tenantPreferencesRepository.findByCurrentTenant())
                .thenReturn(Optional.of(defaultEodPrefs("20:00:00", true)));
        when(dayClosureRepository.existsByStoreIdAndDate(eq(STORE_ID), any(LocalDate.class)))
                .thenReturn(false);

        scheduler.runAutoClosure();

        var captor = org.mockito.ArgumentCaptor.forClass(CloseDayCommand.class);
        verify(closeDayUseCase).closeDay(captor.capture());
        assertThat(captor.getValue().storeId()).isEqualTo(STORE_ID);
        verify(dayClosureRepository, never()).existsByStoreIdAndDate(eq(warehouseId), any(LocalDate.class));
    }

    private Tenant createTenant(String schemaName, TenantStatus status) {
        return new Tenant(UUID.randomUUID(), "KV-TEST", schemaName, "Test Tenant",
                status, PlanType.PREMIUM_TRIAL, Instant.now());
    }

    private Store createStore(UUID storeId, String name) {
        return new Store(storeId, name, StoreType.STORE, "Address", null, true, Instant.now(), Instant.now());
    }

    private TenantPreferences defaultEodPrefs(String eodReportTime, boolean eodReportEnabled) {
        return new TenantPreferences(
                UUID.randomUUID(), SectorType.OTHER, eodReportTime, true, Instant.now(),
                eodReportEnabled, ReportChannel.WHATSAPP,
                true, 0, "20:00:00", ReportChannel.WHATSAPP,
                true, ReportChannel.WHATSAPP, StockAlertChannel.PUSH,
                true
        );
    }

    private Clock fixedClockAt(LocalDate date, String hhMmSs, ZoneId zone) {
        String[] parts = hhMmSs.split(":");
        Instant fixedInstant = LocalDateTime.of(
                date.getYear(), date.getMonth(), date.getDayOfMonth(),
                Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]))
                .atZone(zone)
                .toInstant();
        return Clock.fixed(fixedInstant, zone);
    }
}
