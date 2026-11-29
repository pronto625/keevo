package com.keevo.commerce.sale.adapter.in.rest;

import com.keevo.commerce.sale.adapter.in.SalesReadScope;
import com.keevo.commerce.sale.adapter.in.rest.dto.*;
import com.keevo.commerce.sale.domain.model.Sale;
import com.keevo.commerce.sale.domain.port.out.SaleExtrasPort;
import com.keevo.commerce.sale.domain.port.in.GetSalesHistoryUseCase;
import com.keevo.commerce.sale.domain.port.in.GetSalesHistoryUseCase.SalesHistoryQuery;
import com.keevo.shared.infrastructure.web.ApiResponseWrapper;
import com.keevo.shared.module.RequiresEntitlement;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * SaleHistoryController — REST controller for sales history queries.
 * Story 4.4 — Clôture Journalière & Historique des Ventes
 */
@RestController
@RequestMapping("/api/v1/sales/history")
@PreAuthorize("hasAnyRole('OWNER','MANAGER','EMPLOYEE','VIEWER')")
public class SaleHistoryController {

    private static final ZoneId WAT = ZoneId.of("Africa/Lagos");

    private final GetSalesHistoryUseCase getSalesHistoryUseCase;
    private final SalesReadScope scope; // Story 19.5b
    private final SaleExtrasPort extras; // P07 — client, cancellation (one statement per page)

    @org.springframework.beans.factory.annotation.Autowired
    public SaleHistoryController(GetSalesHistoryUseCase getSalesHistoryUseCase, SalesReadScope scope,
                                 SaleExtrasPort extras) {
        this.getSalesHistoryUseCase = getSalesHistoryUseCase;
        this.scope = scope;
        this.extras = extras;
    }

    public SaleHistoryController(GetSalesHistoryUseCase getSalesHistoryUseCase, SalesReadScope scope) {
        this(getSalesHistoryUseCase, scope, SaleExtrasPort.NONE);
    }

    /**
     * GET /api/v1/sales/history — Get sales history for a store.
     *
     * <p>Query parameters:
     * - storeId (required): UUID of the store
     * - from (optional): Start date (YYYY-MM-DD), defaults to today - 30 days
     * - to (optional): End date (YYYY-MM-DD), defaults to today
     * - employeeId (optional): Filter by employee (OWNER, and a member who sees his whole store — Story 19.5b)
     * - page (optional): Page number (0-indexed), default 0
     * - size (optional): Page size, default 20, max 100
     *
     * @return 200 OK with paginated SaleHistoryPageDto
     */
    @RequiresEntitlement(value = "pos", access = RequiresEntitlement.Access.READ)
    @GetMapping
    public ResponseEntity<ApiResponseWrapper<SaleHistoryPageDto>> getSalesHistory(
            @RequestParam UUID storeId,
            @RequestParam(required = false) String from,
            @RequestParam(required = false) String to,
            @RequestParam(required = false) UUID employeeId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        // Validate size
        size = Math.min(size, 100);

        // Parse dates
        LocalDate fromDate = from != null ? LocalDate.parse(from) : LocalDate.now(WAT).minusDays(30);
        LocalDate toDate = to != null ? LocalDate.parse(to) : LocalDate.now(WAT);

        // Convert to Instant range (start of fromDate to end of toDate)
        Instant fromInstant = fromDate.atStartOfDay(WAT).toInstant();
        Instant toInstant = toDate.plusDays(1).atStartOfDay(WAT).toInstant();

        // Story 19.5b — one policy decides the store and the employee filter (store-wide for STORE_SALES_VIEW, own
        // sales for any other store member, 403 for another store)
        SalesReadScope.Resolved resolved = scope.resolve(storeId, employeeId);

        SalesHistoryQuery query = new SalesHistoryQuery(
                resolved.store(),
                resolved.employeeFilter(),
                fromInstant,
                toInstant,
                page,
                size
        );

        Page<Sale> salesPage = getSalesHistoryUseCase.getSalesHistory(query);

        // Map to DTOs — P07: the extras of the whole page in one statement
        Map<UUID, SaleExtrasPort.Extras> pageExtras = extras.find(
                salesPage.getContent().stream().map(Sale::getId).toList());
        List<SaleHistoryItemDto> items = salesPage.getContent().stream()
                .map(sale -> SaleHistoryItemDto.of(sale, pageExtras.get(sale.getId())))
                .toList();

        SaleHistoryPageDto response = new SaleHistoryPageDto(
                items,
                salesPage.getNumber(),
                salesPage.getSize(),
                salesPage.getTotalElements(),
                salesPage.getTotalPages()
        );

        return ResponseEntity.ok(ApiResponseWrapper.ok(response));
    }
}
