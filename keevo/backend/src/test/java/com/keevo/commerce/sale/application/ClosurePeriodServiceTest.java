package com.keevo.commerce.sale.application;

import com.keevo.commerce.api.ClosureWindow;
import com.keevo.commerce.sale.application.service.ClosurePeriodService;
import com.keevo.commerce.sale.domain.model.DayClosure;
import com.keevo.shared.event.catalog.sale.DayClosureSummary;
import com.keevo.commerce.sale.domain.port.out.DayClosureRepository;
import com.keevo.commerce.sale.domain.port.out.SaleRepository;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** P05 (K18) — the real period a (catching-up) day closure counts. */
class ClosurePeriodServiceTest {

    private static final UUID STORE = UUID.randomUUID();
    private static final DayClosureSummary SUMMARY = new DayClosureSummary(0, 0, null, null, 0, 0, 0, 0, 0);

    private final DayClosureRepository closures = mock(DayClosureRepository.class);
    private final SaleRepository sales = mock(SaleRepository.class);
    private final ClosurePeriodService service = new ClosurePeriodService(closures, sales);

    private static DayClosure closure(Instant closedAt) {
        return new DayClosure(UUID.randomUUID(), STORE, null, closedAt, SUMMARY, true, "kv_test", closedAt);
    }

    @Test
    void catchingUpClosure_startsAtTheEarliestSaleItCounts() {
        Instant previousAt = Instant.parse("2026-11-22T22:59:00Z");
        Instant closedAt = Instant.parse("2026-11-28T22:59:00Z");
        DayClosure c = closure(closedAt);
        when(closures.findPreviousForStore(STORE, closedAt)).thenReturn(Optional.of(closure(previousAt)));
        when(sales.findEarliestCountedForClosure(eq(STORE), argThat((ClosureWindow w) ->
                w.start().isAfter(previousAt) && w.end().equals(closedAt))))
                .thenReturn(Optional.of(Instant.parse("2026-11-23T08:10:00Z")));

        var period = service.periodOf(c);

        assertThat(period.start()).isEqualTo(Instant.parse("2026-11-23T08:10:00Z"));
        assertThat(period.end()).isEqualTo(closedAt);
    }

    @Test
    void p07_topProducts_areTheThreeBestSellersOfTheClosureWindow() {
        Instant previousAt = Instant.parse("2026-11-27T19:00:00Z");
        Instant closedAt = Instant.parse("2026-11-28T19:00:00Z");
        when(closures.findPreviousForStore(STORE, closedAt)).thenReturn(Optional.of(closure(previousAt)));
        var top = java.util.List.of(new SaleRepository.ClosureTopProduct("Huile Mayor 1L", 6, 9000),
                new SaleRepository.ClosureTopProduct("Riz 5 kg", 2, 9000));
        when(sales.findTopProductsForClosure(eq(STORE), argThat((ClosureWindow w) ->
                w.start().isAfter(previousAt) && w.end().equals(closedAt)), eq(3))).thenReturn(top);

        assertThat(service.topProductsOf(closure(closedAt))).isEqualTo(top);
    }

    @Test
    void noSaleCounted_startsAtTheClosureDay() {
        Instant closedAt = Instant.parse("2026-11-28T20:00:00Z");
        when(closures.findPreviousForStore(STORE, closedAt))
                .thenReturn(Optional.of(closure(Instant.parse("2026-11-20T20:00:00Z"))));
        when(sales.findEarliestCountedForClosure(eq(STORE), any())).thenReturn(Optional.empty());

        var period = service.periodOf(closure(closedAt));

        // midnight of 28/11 in Africa/Douala (UTC+1)
        assertThat(period.start()).isEqualTo(Instant.parse("2026-11-27T23:00:00Z"));
    }

    @Test
    void noSaleCounted_windowStartingLaterThanMidnight_keepsTheWindowStart() {
        Instant previousAt = Instant.parse("2026-11-28T10:00:00Z");
        Instant closedAt = Instant.parse("2026-11-28T20:00:00Z");
        when(closures.findPreviousForStore(STORE, closedAt)).thenReturn(Optional.of(closure(previousAt)));
        when(sales.findEarliestCountedForClosure(eq(STORE), any())).thenReturn(Optional.empty());

        var period = service.periodOf(closure(closedAt));

        assertThat(period.start()).isAfter(previousAt).isBefore(previousAt.plusSeconds(1));
    }
}
