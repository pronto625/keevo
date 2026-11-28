package com.keevo.inventory.stock.adapter.in.web;

import com.keevo.inventory.stock.domain.entity.MovementType;
import com.keevo.inventory.stock.domain.port.out.StockMovementJournalPort;
import com.keevo.inventory.stock.domain.port.out.StockMovementJournalPort.Filter;
import com.keevo.inventory.stock.domain.port.out.StockMovementJournalPort.JournalRow;
import com.keevo.shared.infrastructure.web.ApiResponseWrapper;
import com.keevo.shared.infrastructure.web.InvalidRequestParameterException;
import com.keevo.shared.module.RequiresEntitlement;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Story P04 (parité V1) — {@code GET /api/v1/stock/movements}: the owner's journal of every stock movement of the
 * company (V1 « Mouvements de stock »), newest first, each row with its product and store names. Additive, read only.
 *
 * <p>Filters (all optional): {@code type} (a movement type), {@code from} / {@code to} (ISO instants, {@code to}
 * exclusive), {@code storeId}, {@code productId}; {@code page} (0-based) and {@code size} (1–100, default 30). The
 * answer is {@code {items, page, size, hasMore}} (no count query: one extra row tells whether a next page exists).
 */
@RestController
@RequestMapping("/api/v1/stock/movements")
@PreAuthorize("hasRole('OWNER')")
public class StockMovementJournalController {

    static final int MAX_SIZE = 100;

    private final StockMovementJournalPort journal;

    public StockMovementJournalController(StockMovementJournalPort journal) {
        this.journal = journal;
    }

    public record JournalPage(List<JournalRow> items, int page, int size, boolean hasMore) {
    }

    @RequiresEntitlement(value = "inventory", access = RequiresEntitlement.Access.READ)
    @GetMapping
    public ResponseEntity<ApiResponseWrapper<JournalPage>> list(
            @RequestParam(required = false) MovementType type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(required = false) UUID storeId,
            @RequestParam(required = false) UUID productId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "30") int size) {
        if (page < 0) {
            throw new InvalidRequestParameterException("page", "page must be >= 0");
        }
        if (size < 1 || size > MAX_SIZE) {
            throw new InvalidRequestParameterException("size", "size must be between 1 and " + MAX_SIZE);
        }
        Filter filter = new Filter(type == null ? null : type.name(), from, to, storeId, productId);
        List<JournalRow> rows = journal.page(filter, page * size, size + 1);
        boolean hasMore = rows.size() > size;
        List<JournalRow> items = hasMore ? rows.subList(0, size) : rows;
        return ResponseEntity.ok(ApiResponseWrapper.ok(new JournalPage(List.copyOf(items), page, size, hasMore)));
    }
}
