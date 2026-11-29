package com.keevo.commerce.sale.application.service;

import com.keevo.commerce.api.ClosureWindow;
import com.keevo.commerce.sale.domain.model.DayClosure;
import com.keevo.commerce.sale.domain.port.out.DayClosureRepository;
import com.keevo.commerce.sale.domain.port.out.SaleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneId;

/**
 * P05 (K18) — the real period a day closure counts. The automatic closure keeps catching up the days never closed
 * (decision D1, {@link ClosureWindow}): a closure dated 28/11 may count sales since 23/11. The answer states it:
 * {@code start} = the earliest sale the closure counts (completed or pending; cancelled ones left out), or, when it
 * counts none, the start of the closure's day (or the window start when later); {@code end} = the closure time.
 * Two indexed reads per closure (previous closure, one MIN aggregate) — never per sale.
 */
@Service
public class ClosurePeriodService {

    private static final ZoneId WAT = ZoneId.of("Africa/Lagos");

    /** The period a closure counts; the app shows « Période : du … au … » when the two days differ. */
    public record ClosurePeriod(Instant start, Instant end) {
    }

    private final DayClosureRepository dayClosureRepository;
    private final SaleRepository saleRepository;

    public ClosurePeriodService(DayClosureRepository dayClosureRepository, SaleRepository saleRepository) {
        this.dayClosureRepository = dayClosureRepository;
        this.saleRepository = saleRepository;
    }

    /** P07 (C-10 / PIL-07) — how many best sellers a closure shows. */
    public static final int TOP_PRODUCTS = DayClosureSummaryBuilder.TOP_PRODUCTS;

    /** P07 — what a closure read shows beyond its stored summary: its real period and its best sellers. */
    public record ClosureDetails(ClosurePeriod period,
                                 java.util.List<com.keevo.shared.event.catalog.sale.DayClosureSummary.TopProduct> topProducts) {
    }

    /**
     * P07 — the period and the best sellers of a closure, the previous closure read once. The best sellers are those
     * frozen in its summary (closures made since P07: no query); for an older closure, one aggregate over its window.
     */
    @Transactional(readOnly = true)
    public ClosureDetails detailsOf(DayClosure closure) {
        var previous = dayClosureRepository.findPreviousForStore(closure.getStoreId(), closure.getClosedAt());
        ClosureWindow window = ClosureWindow.forClosure(closure.toView(), previous.map(DayClosure::toView));
        var stored = closure.getSummary() == null ? null : closure.getSummary().topProducts();
        var top = stored != null ? stored
                : saleRepository.findTopProductsForClosure(closure.getStoreId(), window, TOP_PRODUCTS).stream()
                        .map(t -> new com.keevo.shared.event.catalog.sale.DayClosureSummary.TopProduct(
                                t.productName(), t.quantity(), t.revenue()))
                        .toList();
        return new ClosureDetails(periodOf(closure, window), top);
    }

    @Transactional(readOnly = true)
    public ClosurePeriod periodOf(DayClosure closure) {
        var previous = dayClosureRepository.findPreviousForStore(closure.getStoreId(), closure.getClosedAt());
        return periodOf(closure, ClosureWindow.forClosure(closure.toView(), previous.map(DayClosure::toView)));
    }

    private ClosurePeriod periodOf(DayClosure closure, ClosureWindow window) {
        Instant dayStart = closure.getClosedAt().atZone(WAT).toLocalDate().atStartOfDay(WAT).toInstant();
        Instant start = saleRepository.findEarliestCountedForClosure(closure.getStoreId(), window)
                .orElse(window.start().isAfter(dayStart) ? window.start() : dayStart);
        return new ClosurePeriod(start, closure.getClosedAt());
    }
}
