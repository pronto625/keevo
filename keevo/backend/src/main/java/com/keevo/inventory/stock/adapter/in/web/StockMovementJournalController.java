package com.keevo.inventory.stock.adapter.in.web;

import com.keevo.inventory.stock.domain.entity.MovementType;
import com.keevo.inventory.stock.domain.port.out.StockMovementJournalPort;
import com.keevo.inventory.stock.domain.port.out.StockMovementJournalPort.Filter;
import com.keevo.inventory.stock.domain.port.out.StockMovementJournalPort.JournalRow;
import com.keevo.inventory.stock.domain.port.out.StockMovementJournalPort.Position;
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

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

/**
 * Story P04 (parité V1) — {@code GET /api/v1/stock/movements}: the owner's journal of every stock movement of the
 * company (V1 « Mouvements de stock »), newest first, each row with its product, store and actor names. Additive,
 * read only.
 *
 * <p>Filters (all optional): {@code type} (a movement type), {@code from} / {@code to} (ISO instants, {@code to}
 * exclusive), {@code storeId}, {@code productId}; {@code size} (1–100, default 30). Paging (P04 review): pass the
 * previous answer's {@code nextCursor} as {@code cursor} (keyset, any depth); the legacy {@code page} (0-based) is
 * still accepted up to {@value #MAX_OFFSET} rows deep, ignored when a cursor is sent. The answer is
 * {@code {items, page, size, hasMore, nextCursor}} (no count query: one extra row tells whether a next page exists;
 * {@code nextCursor} is null on the last page).
 */
@RestController
@RequestMapping("/api/v1/stock/movements")
@PreAuthorize("hasRole('OWNER')")
public class StockMovementJournalController {

    static final int MAX_SIZE = 100;
    /** P04 review — deepest legacy {@code page * size} offset; beyond it the cursor must be used. */
    static final long MAX_OFFSET = 10_000;

    private final StockMovementJournalPort journal;

    public StockMovementJournalController(StockMovementJournalPort journal) {
        this.journal = journal;
    }

    public record JournalPage(List<JournalRow> items, int page, int size, boolean hasMore, String nextCursor) {
    }

    @RequiresEntitlement(value = "inventory", access = RequiresEntitlement.Access.READ)
    @GetMapping
    public ResponseEntity<ApiResponseWrapper<JournalPage>> list(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(required = false) UUID storeId,
            @RequestParam(required = false) UUID productId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "30") int size,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) UUID actorId) { // P07 (PIL-06): one actor's movements
        if (page < 0) {
            throw new InvalidRequestParameterException("page", "page must be >= 0");
        }
        if (size < 1 || size > MAX_SIZE) {
            throw new InvalidRequestParameterException("size", "size must be between 1 and " + MAX_SIZE);
        }
        Position after = cursor == null || cursor.isBlank() ? null : decodeCursor(cursor);
        long offset = after != null ? 0 : (long) page * size;
        if (offset > MAX_OFFSET) {
            throw new InvalidRequestParameterException("page", "page too deep, use cursor",
                    "Page trop lointaine : utilisez le curseur de la page précédente.");
        }
        Filter filter = new Filter(movementType(type), from, to, storeId, productId, actorId);
        List<JournalRow> rows = journal.page(filter, after, offset, size + 1);
        boolean hasMore = rows.size() > size;
        List<JournalRow> items = hasMore ? rows.subList(0, size) : rows;
        String nextCursor = hasMore ? encodeCursor(items.get(items.size() - 1)) : null;
        return ResponseEntity.ok(ApiResponseWrapper.ok(
                new JournalPage(List.copyOf(items), page, size, hasMore, nextCursor)));
    }

    /** P04 review — a known movement type, else a French 400 (no raw value echoed). */
    static String movementType(String type) {
        if (type == null || type.isBlank()) {
            return null;
        }
        try {
            return MovementType.valueOf(type.trim()).name();
        } catch (IllegalArgumentException e) {
            throw new InvalidRequestParameterException("type", "unknown movement type",
                    "Type de mouvement inconnu.");
        }
    }

    /** P04 review — opaque cursor: base64url of {@code <occurredAt ISO>|<id>} of the page's last row. */
    static String encodeCursor(JournalRow last) {
        String raw = last.occurredAt() + "|" + last.id();
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    static Position decodeCursor(String cursor) {
        try {
            String raw = new String(Base64.getUrlDecoder().decode(cursor.trim()), StandardCharsets.UTF_8);
            int bar = raw.indexOf('|');
            return new Position(Instant.parse(raw.substring(0, bar)), UUID.fromString(raw.substring(bar + 1)));
        } catch (RuntimeException e) {
            throw new InvalidRequestParameterException("cursor", "invalid cursor",
                    "Curseur de pagination invalide : rechargez le journal.");
        }
    }
}
