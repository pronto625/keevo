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

    @Transactional(readOnly = true)
    public ClosurePeriod periodOf(DayClosure closure) {
        var previous = dayClosureRepository.findPreviousForStore(closure.getStoreId(), closure.getClosedAt());
        ClosureWindow window = ClosureWindow.forClosure(closure.toView(), previous.map(DayClosure::toView));
        Instant dayStart = closure.getClosedAt().atZone(WAT).toLocalDate().atStartOfDay(WAT).toInstant();
        Instant start = saleRepository.findEarliestCountedForClosure(closure.getStoreId(), window)
                .orElse(window.start().isAfter(dayStart) ? window.start() : dayStart);
        return new ClosurePeriod(start, closure.getClosedAt());
    }
}
