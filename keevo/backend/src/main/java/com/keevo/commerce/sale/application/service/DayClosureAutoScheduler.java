package com.keevo.commerce.sale.application.service;

import com.keevo.commerce.sale.domain.port.in.CloseDayUseCase;
import com.keevo.commerce.sale.domain.port.in.CloseDayUseCase.CloseDayCommand;
import com.keevo.commerce.sale.domain.port.out.DayClosureRepository;
import com.keevo.identity.api.TenantView;
import com.keevo.identity.api.TenantStatus;
import com.keevo.identity.api.TenantQueryPort;
import com.keevo.identity.api.TenantPreferencesView;
import com.keevo.identity.api.TenantPreferencesQueryPort;
import com.keevo.shared.domain.exception.DomainException;
import com.keevo.shared.domain.exception.ErrorCode;
import com.keevo.shared.infrastructure.persistence.TenantContext;
import com.keevo.shared.module.ModuleRegistry;
import com.keevo.shared.module.ModuleState;
import com.keevo.shared.module.ModuleStateScope;
import com.keevo.store.api.StoreType;
import com.keevo.store.api.StoreQueryPort;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.UUID;

/**
 * DayClosureAutoScheduler — Per-tenant automatic day closure.
 * Story 4.4 — Clôture Journalière & Historique des Ventes
 * Story 7.6 — Hourly cron, per-tenant eodReportTime (via TenantPreferencesRepository)
 * Story 13.3 — Fix: hourly cron + per-tenant eodReportTime + fallback 20h WAT (Option A).
 *
 * <p>Runs every hour (same cron as WeeklyReportScheduler).
 * Per-tenant eodReportTime and eodReportEnabled are read live from
 * tenant_preferences on each tick — no restart needed after config change.
 *
 * <p>GoF Strategy: uses isAutomatic=true which triggers AutoReportStrategy in listener.
 * CloseDayService will derive reportDate = LocalDate.now(WAT) for automatic closures
 * (Story 13.3: no more minusDays(1) — scheduler fires at configured time, closes current day).
 *
 * <p>Clock injection via package-private constructor for deterministic unit tests.
 *
 * <p><b>P07 decision 4 — catch-up, capped at {@value #CATCH_UP_DAYS} days.</b> A store left unclosed for several days
 * (owner away, phone off, scheduler down) gets one closure per day instead of one closure for everything: for each
 * store, every WAT date from {@code max(day after its last closure, today − 6)} to today, in ascending order. A past
 * day is closed at the end of that WAT day ({@code 23:59:59}) with that day's sales and its own reports, silently
 * ({@link CloseDayCommand#catchUp}: reports kept in the app as « Dans l'app », no WhatsApp, no push, no multi-store
 * summary); today is closed now and behaves as before (notified, report sent). Older days (beyond 7) are not closed one
 * by one: their sales fall in the first catch-up closure's period (its window starts after the previous closure). A
 * store never closed is only closed for today. Nor before auto-close was last switched back on for the store
 * ({@link com.keevo.commerce.sale.domain.port.out.ClosureCatchUpBoundPort}: end-of-day report re-enabled, till module
 * re-enabled by the owner, store reactivated — read from the audit log; a company suspension is not tracked there):
 * days auto-close was off are not closed after the fact. A day that fails to close stops the catch-up of that store
 * (its sales must not slip into the next day's closure); a store whose catch-up cannot be computed is closed for
 * today only. Cost per store per run: one last-closure read, one audit aggregate, ≤ 7 closures.
 */
@Component
public class DayClosureAutoScheduler {

    private static final Logger log = LoggerFactory.getLogger(DayClosureAutoScheduler.class);
    private static final UUID SYSTEM_UUID = UUID.fromString("00000000-0000-0000-0000-000000000000");
    private static final ZoneId WAT = ZoneId.of("Africa/Lagos");
    private static final LocalTime DEFAULT_EOD_TIME = LocalTime.of(20, 0);

    private final TenantQueryPort tenantQuery;
    private final StoreQueryPort storeQuery;
    private final DayClosureRepository dayClosureRepository;
    private final CloseDayUseCase closeDayUseCase;
    private final TenantPreferencesQueryPort preferencesQuery;
    private final Clock clock;
    /** Story 19.13 — gate on {@code pos} (till disabled by the owner or the subscription); {@code null} only in unit
     *  tests built without it (no gate). */
    private final ModuleRegistry modules;
    /** P07 decision 4 (review) — when auto-close was last switched back on; NONE in unit tests built without it. */
    private com.keevo.commerce.sale.domain.port.out.ClosureCatchUpBoundPort catchUpBound =
            com.keevo.commerce.sale.domain.port.out.ClosureCatchUpBoundPort.NONE;

    @Autowired(required = false)
    void setCatchUpBound(com.keevo.commerce.sale.domain.port.out.ClosureCatchUpBoundPort catchUpBound) {
        this.catchUpBound = catchUpBound != null ? catchUpBound
                : com.keevo.commerce.sale.domain.port.out.ClosureCatchUpBoundPort.NONE;
    }

    static final String POS = "pos";

    /** P07 decision 4 — the most days one run closes for a store (today included). */
    static final int CATCH_UP_DAYS = 7;

    /** Production constructor — Spring calls this; system clock is used. */
    @Autowired
    public DayClosureAutoScheduler(TenantQueryPort tenantQuery,
                                   StoreQueryPort storeQuery,
                                   DayClosureRepository dayClosureRepository,
                                   CloseDayUseCase closeDayUseCase,
                                   TenantPreferencesQueryPort preferencesQuery,
                                   ModuleRegistry modules) {
        this(tenantQuery, storeQuery, dayClosureRepository,
             closeDayUseCase, preferencesQuery, Clock.systemDefaultZone(), modules);
    }

    /** Package-private constructor for tests with an injected clock. */
    DayClosureAutoScheduler(TenantQueryPort tenantQuery,
                            StoreQueryPort storeQuery,
                            DayClosureRepository dayClosureRepository,
                            CloseDayUseCase closeDayUseCase,
                            TenantPreferencesQueryPort preferencesQuery,
                            Clock clock) {
        this(tenantQuery, storeQuery, dayClosureRepository, closeDayUseCase, preferencesQuery, clock, null);
    }

    /** Package-private constructor for tests with an injected clock and the module gate. */
    DayClosureAutoScheduler(TenantQueryPort tenantQuery,
                            StoreQueryPort storeQuery,
                            DayClosureRepository dayClosureRepository,
                            CloseDayUseCase closeDayUseCase,
                            TenantPreferencesQueryPort preferencesQuery,
                            Clock clock,
                            ModuleRegistry modules) {
        this.modules = modules;
        this.tenantQuery = tenantQuery;
        this.storeQuery = storeQuery;
        this.dayClosureRepository = dayClosureRepository;
        this.closeDayUseCase = closeDayUseCase;
        this.preferencesQuery = preferencesQuery;
        this.clock = clock;
    }

    /**
     * Hourly tick — reads per-tenant eodReportTime and eodReportEnabled live.
     * Pattern: 0 0 * * * * = second 0, minute 0, every hour.
     */
    @Scheduled(cron = "0 0 * * * *")
    @SchedulerLock(name = "dayClosureAutoScheduler.runAutoClosure", lockAtMostFor = "PT50M", lockAtLeastFor = "PT1M")
    public void runAutoClosure() {
        LocalDate todayWAT = LocalDate.now(clock.withZone(WAT));
        LocalTime nowWAT   = LocalTime.now(clock.withZone(WAT));
        long startNanos    = System.nanoTime();
        int[] tenantCount  = {0};

        tenantQuery.findAll().forEach(tenant -> {
            if (tenant.status() != TenantStatus.ACTIVE) {
                return;
            }
            TenantContext.setCurrentTenant(tenant.schemaName());
            // one module-state lookup per tenant: the preferences port and the EOD report listener's gate share it
            try (var moduleStates = ModuleStateScope.open()) {
                // Story 19.13 — till disabled (by the owner or by the subscription): no automatic closure (nor its
                // notifications), and the tenant is not counted as processed
                if (modules != null && modules.moduleState(tenant.schemaName(), POS) == ModuleState.DISABLED) {
                    log.debug("EOD auto-close skipped for tenant={}: till disabled (owner or subscription)",
                            tenant.schemaName());
                    return;
                }
                tenantCount[0]++;
                processTenant(tenant, todayWAT, nowWAT);
            } catch (Exception e) {
                log.error("DayClosureAutoScheduler error for tenant={}: {}", tenant.schemaName(), e.getMessage(), e);
            } finally {
                TenantContext.clear();
            }
        });

        // Story 13.9 (item 4): monitoring hook for the hourly cost (N tenants x M stores).
        log.info("DayClosureAutoScheduler tick: {} active tenant(s) processed in {} ms",
                tenantCount[0], (System.nanoTime() - startNanos) / 1_000_000);
    }

    private void processTenant(TenantView tenant, LocalDate todayWAT, LocalTime nowWAT) {
        TenantPreferencesView prefs = preferencesQuery.find(TenantContext.getCurrentTenant()).orElse(null);

        boolean enabled     = prefs != null ? prefs.eodReportEnabled() : true;
        LocalTime triggerAt = prefs != null ? parseTime(prefs.eodReportTime()) : DEFAULT_EOD_TIME;

        if (!enabled) {
            log.debug("EOD auto-close disabled for tenant={}", tenant.schemaName());
            return;
        }
        if (nowWAT.isBefore(triggerAt)) {
            return;
        }

        // closureDate = todayWAT (Story 13.3: closes the day that ends at configured time)
        storeQuery.findAllActive(TenantContext.getCurrentTenant()).forEach(store -> {
            // J21: a warehouse is a stock origin, not a point of sale (FR34) — no automatic
            // closure (nor « 0 vente » push). A sale ever recorded there is not lost: a later
            // closure covers every sale since the previous one (FR51 D1).
            if (store.type() == StoreType.WAREHOUSE) {
                return;
            }
            // v1s-16-22: each store in its own tenant schema, whatever a closure listener
            // left in the context (else closures land in public and the store is never closed).
            TenantContext.setCurrentTenant(tenant.schemaName());
            if (dayClosureRepository.existsByStoreIdAndDate(store.id(), todayWAT)) {
                log.debug("Store {} already closed for {}", store.id(), todayWAT);
                return;
            }

            log.info("Auto-closing store {} for tenant {} at {} WAT", store.id(), tenant.schemaName(), nowWAT);
            java.util.List<LocalDate> days;
            try {
                days = daysToClose(tenant.schemaName(), store.id(), todayWAT);
            } catch (RuntimeException e) {
                log.error("Catch-up days of store {} not computed ({}): today only", store.id(), e.getMessage());
                days = java.util.List.of(todayWAT);
            }
            for (LocalDate day : days) {
                TenantContext.setCurrentTenant(tenant.schemaName()); // a listener may have left another context
                boolean past = day.isBefore(todayWAT);
                try {
                    closeDayUseCase.closeDay(past
                            // P07 decision 4 — a past day: closed at its end (WAT), silently
                            ? CloseDayCommand.catchUp(store.id(), SYSTEM_UUID, tenant.schemaName(), endOfDay(day))
                            : new CloseDayCommand(
                                    store.id(),
                                    SYSTEM_UUID,
                                    tenant.schemaName(),
                                    true  // isAutomatic = true
                            ));
                } catch (DomainException e) {
                    if (e.getErrorCode() == ErrorCode.DAY_ALREADY_CLOSED) {
                        // Closed concurrently (manual/sync close won the advisory lock): expected.
                        log.debug("Store {} closed concurrently for {}", store.id(), day);
                    } else {
                        log.error("Failed to auto-close store {} for {}: {} — catch-up stopped", store.id(), day,
                                e.getMessage());
                        break; // P07 review: a later day must not swallow this day's sales
                    }
                } catch (Exception e) {
                    log.error("Failed to auto-close store {} for {}: {} — catch-up stopped", store.id(), day,
                            e.getMessage());
                    break;
                }
            }
        });
    }

    /**
     * P07 decision 4 — the WAT dates to close for a store, ascending: from the day after its last closure (today when
     * it was never closed), but never before today − {@value #CATCH_UP_DAYS} + 1, up to today.
     */
    java.util.List<LocalDate> daysToClose(String tenantSchema, UUID storeId, LocalDate today) {
        LocalDate oldest = today.minusDays(CATCH_UP_DAYS - 1L);
        LocalDate from = dayClosureRepository.findLastClosureForStore(storeId)
                .map(c -> c.getClosedAt().atZone(WAT).toLocalDate().plusDays(1))
                .orElse(today);
        if (from.isBefore(oldest)) {
            from = oldest;
        }
        if (from.isBefore(today)) { // only a catch-up needs the bound (one audit aggregate)
            LocalDate enabled = catchUpBound.lastEnabledAt(tenantSchema, storeId)
                    .map(at -> at.atZone(WAT).toLocalDate()).orElse(null);
            if (enabled != null && from.isBefore(enabled)) {
                from = enabled.isAfter(today) ? today : enabled;
            }
        }
        java.util.List<LocalDate> days = new java.util.ArrayList<>();
        for (LocalDate d = from; !d.isAfter(today); d = d.plusDays(1)) {
            days.add(d);
        }
        return days;
    }

    /** 23:59:59 WAT of the day: the closure time of a caught-up past day. */
    static java.time.Instant endOfDay(LocalDate day) {
        return day.plusDays(1).atStartOfDay(WAT).toInstant().minusSeconds(1);
    }

    // Defensive only (v1s-13-11): eod_report_time is a TIME column and writes are validated
    // (HH:mm:ss, 422 VALIDATION_ERROR on PUT /tenant/report-preferences), so the 20:00
    // fallback never fires on stored data.
    private LocalTime parseTime(String hhMmSs) {
        if (hhMmSs == null) return DEFAULT_EOD_TIME;
        try {
            return LocalTime.parse(hhMmSs);
        } catch (Exception e) {
            log.warn("Invalid eodReportTime '{}', falling back to 20:00", hhMmSs);
            return DEFAULT_EOD_TIME;
        }
    }
}

