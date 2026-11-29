package com.keevo.inventory.transfer.adapter.in.web;

import com.keevo.shared.infrastructure.security.CurrentActor;
import com.keevo.inventory.transfer.adapter.in.web.dto.StockTransferResponseDto;
import com.keevo.inventory.transfer.adapter.in.web.dto.TransferStockRequestDto;
import com.keevo.inventory.transfer.application.usecase.CompleteTransferService;
import com.keevo.inventory.transfer.application.usecase.ExecuteTransferService;
import com.keevo.inventory.transfer.application.usecase.GetTransferHistoryService;
import com.keevo.inventory.transfer.domain.model.StockTransfer.TransferStatus;
import com.keevo.inventory.transfer.domain.port.in.CompleteTransferCommand;
import com.keevo.inventory.transfer.domain.port.in.GetTransferHistoryQuery;
import com.keevo.inventory.transfer.domain.port.in.TransferStockCommand;
import com.keevo.shared.domain.exception.DomainException;
import com.keevo.shared.domain.exception.ErrorCode;
import com.keevo.shared.infrastructure.web.ApiResponseWrapper;
import com.keevo.shared.module.RequiresEntitlement;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * StockTransferController — REST API for inter-store stock transfers (Story 3.3).
 *
 * <p>All endpoints require JWT auth ({@code hasRole('USER')}).
 * TenantContext is set upstream by the JWT filter.
 *
 * <pre>
 * POST /api/v1/stock/transfers              → initiate transfer (Step 1), returns 201 IN_TRANSIT
 * POST /api/v1/stock/transfers/{id}/complete → receive transfer  (Step 2), returns 200 COMPLETED
 * GET  /api/v1/stock/transfers              → paginated transfer history
 * </pre>
 */
@RestController
@RequestMapping("/api/v1/stock/transfers")
@PreAuthorize("hasAnyRole('OWNER','MANAGER','EMPLOYEE','VIEWER')")
public class StockTransferController {

    private final ExecuteTransferService executeTransferService;
    private final CompleteTransferService completeTransferService;
    private final GetTransferHistoryService getTransferHistoryService;
    private final com.keevo.inventory.stock.domain.port.out.InventoryNamesPort names; // P07 (S8)

    public StockTransferController(ExecuteTransferService executeTransferService,
                                   CompleteTransferService completeTransferService,
                                   GetTransferHistoryService getTransferHistoryService) {
        this(executeTransferService, completeTransferService, getTransferHistoryService, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public StockTransferController(ExecuteTransferService executeTransferService,
                                   CompleteTransferService completeTransferService,
                                   GetTransferHistoryService getTransferHistoryService,
                                   com.keevo.inventory.stock.domain.port.out.InventoryNamesPort names) {
        this.names = names != null ? names : com.keevo.inventory.stock.domain.port.out.InventoryNamesPort.NONE;
        this.executeTransferService    = executeTransferService;
        this.completeTransferService   = completeTransferService;
        this.getTransferHistoryService = getTransferHistoryService;
    }

    // ──────────────────────────────────────────────────────────────────
    // POST /api/v1/stock/transfers
    // ──────────────────────────────────────────────────────────────────

    /**
     * Step 1 — Initiate an inter-store stock transfer.
     * Deducts stock from source. Returns 201 Created with status IN_TRANSIT.
     *
     * <p>Story v1s-12-11 (FR36, PO decision 2026-10-11): OWNER may transfer from any
     * store of the tenant; EMPLOYEE may transfer only out of their JWT-assigned store
     * ({@code sourceStoreId} must equal it), else 403 FORBIDDEN before the use case runs.
     * Destination may be any store of the tenant. Mirrored in {@code TransferSyncHandler}.
     */
    @RequiresEntitlement("multi-store")
    @PostMapping
    public ResponseEntity<ApiResponseWrapper<StockTransferResponseDto>> transfer(
            @Valid @RequestBody TransferStockRequestDto request) {

        UUID actorId = extractActorId();
        UUID assignedStoreId = CurrentActor.assignedStoreId();
        if (assignedStoreId != null && !assignedStoreId.equals(request.sourceStoreId())) {
            throw new DomainException(ErrorCode.FORBIDDEN,
                    "EMPLOYEE can only transfer stock from their assigned store");
        }

        var command = new TransferStockCommand(
                request.sourceStoreId(),
                request.destinationStoreId(),
                request.productId(),
                request.variantId(),
                request.quantity(),
                actorId,
                request.notes()
        );

        var result = executeTransferService.execute(command);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponseWrapper.ok(named(result)));
    }

    // ──────────────────────────────────────────────────────────────────
    // POST /api/v1/stock/transfers/{id}/complete
    // ──────────────────────────────────────────────────────────────────

    /**
     * Step 2 — Receive (complete) an IN_TRANSIT transfer at the destination store.
     * Credits stock at the destination. Returns 200 OK with status COMPLETED.
     * Story v1s-12-9 — EMPLOYEE scoped to assigned store (FR36).
     */
    @RequiresEntitlement("multi-store")
    @PostMapping("/{id}/complete")
    public ResponseEntity<ApiResponseWrapper<StockTransferResponseDto>> complete(
            @PathVariable UUID id) {

        UUID actorId = extractActorId();
        UUID assignedStoreId = CurrentActor.assignedStoreId();
        var command  = new CompleteTransferCommand(id, actorId, assignedStoreId);
        var result   = completeTransferService.execute(command);
        return ResponseEntity.ok(ApiResponseWrapper.ok(named(result)));
    }

    // ──────────────────────────────────────────────────────────────────
    // GET /api/v1/stock/transfers
    // ──────────────────────────────────────────────────────────────────

    /**
     * Paginated transfer history with optional filters.
     * Story 16.10 — an EMPLOYEE only sees transfers its assigned store sent or received; a filter on
     * another store yields an empty page (no 403, nothing revealed about other stores).
     */
    @RequiresEntitlement(value = "multi-store", access = RequiresEntitlement.Access.READ)
    @GetMapping
    public ResponseEntity<ApiResponseWrapper<Map<String, Object>>> getHistory(
            @RequestParam(required = false) UUID source,
            @RequestParam(required = false) UUID destination,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size,
            @RequestParam(required = false) UUID store,
            @RequestParam(required = false) TransferStatus status) {

        // v1s-16-23: store (source OR destination) and status are optional — old apps unchanged.
        var query = new GetTransferHistoryQuery(source, destination, from, to, page, size, store, status,
                CurrentActor.assignedStoreId());
        var transfers = getTransferHistoryService.execute(query);
        // P07 (S8) — product and store names of the whole page: one statement each
        var content = transfers.getContent();
        java.util.Map<UUID, String> productNames = names.productNames(content.stream()
                .map(com.keevo.inventory.transfer.domain.model.StockTransfer::getProductId).toList());
        java.util.Map<UUID, String> storeNames = names.storeNames(content.stream()
                .flatMap(t -> java.util.stream.Stream.of(t.getSourceStoreId(), t.getDestinationStoreId())).toList());
        Page<StockTransferResponseDto> result =
                transfers.map(t -> StockTransferResponseDto.from(t, productNames, storeNames));

        // Manually flatten Page to avoid Jackson serialization issues with Unpaged pageable
        Map<String, Object> pageData = Map.of(
                "content", result.getContent(),
                "totalElements", result.getTotalElements(),
                "totalPages", result.getTotalPages(),
                "number", result.getNumber(),
                "size", result.getSize()
        );

        return ResponseEntity.ok(ApiResponseWrapper.ok(pageData));
    }

    // ── Internal ──────────────────────────────────────────────────────────────

    private UUID extractActorId() {
        var principal = SecurityContextHolder.getContext()
                .getAuthentication()
                .getPrincipal();
        return UUID.fromString(principal.toString());
    }

    /** P07 (S8) — one transfer with its product and store names (two primary-key reads). */
    private StockTransferResponseDto named(com.keevo.inventory.transfer.domain.model.StockTransfer t) {
        return StockTransferResponseDto.from(t, names.productNames(java.util.Collections.singletonList(t.getProductId())),
                names.storeNames(java.util.Arrays.asList(t.getSourceStoreId(), t.getDestinationStoreId())));
    }
}
