package com.keevo.inventory.stock.adapter.in.web;

import com.keevo.shared.infrastructure.security.CurrentActor;
import com.keevo.shared.infrastructure.security.PurchasePriceVisibility;
import com.keevo.inventory.stock.adapter.in.StockReadScopes;
import com.keevo.inventory.stock.adapter.in.web.dto.AdjustStockRequestDto;
import com.keevo.inventory.stock.adapter.in.web.dto.RecordStockEntryRequestDto;
import com.keevo.inventory.stock.adapter.in.web.dto.ProductThresholdResponseDto;
import com.keevo.inventory.stock.adapter.in.web.dto.SetThresholdRequestDto;
import com.keevo.inventory.stock.adapter.in.web.dto.StockLevelResponseDto;
import com.keevo.inventory.stock.adapter.in.web.dto.StockMovementResponseDto;
import com.keevo.inventory.stock.adapter.in.web.dto.StockTrackingRequestDto;
import com.keevo.inventory.stock.adapter.in.web.dto.StockTrackingResponseDto;
import com.keevo.inventory.api.StockTrackingChange;
import com.keevo.inventory.stock.application.usecase.ChangeStockTrackingUseCase;
import com.keevo.inventory.stock.application.usecase.AdjustStockUseCase;
import com.keevo.inventory.stock.application.usecase.GetCurrentStockUseCase;
import com.keevo.inventory.stock.application.usecase.GetStockMovementHistoryUseCase;
import com.keevo.inventory.stock.application.usecase.RecordStockEntryUseCase;
import com.keevo.inventory.stock.application.usecase.SetStockThresholdUseCase;
import com.keevo.inventory.stock.domain.entity.MovementType;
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
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * StockController — REST API for stock management (Story 2.3).
 *
 * <p>All endpoints require JWT auth ({@code hasRole('USER')}).
 * TenantContext is set upstream by the JWT filter — no manual management needed.
 *
 * <pre>
 * GET    /api/v1/products/{productId}/stock             → current levels
 * POST   /api/v1/products/{productId}/stock/entry       → receive stock
 * POST   /api/v1/products/{productId}/stock/adjust      → set absolute quantity
 * PATCH  /api/v1/products/{productId}/threshold         → set alert threshold
 * GET    /api/v1/products/{productId}/stock/history     → paginated movements
 * PUT    /api/v1/products/{productId}/stock-tracking    → enable / disable stock tracking (17.12)
 * </pre>
 */
@RestController
@RequestMapping("/api/v1/products/{productId}")
@PreAuthorize("hasAnyRole('OWNER','MANAGER','EMPLOYEE','VIEWER')")
public class StockController {

    private final GetCurrentStockUseCase getCurrentStockUseCase;
    private final RecordStockEntryUseCase recordStockEntryUseCase;
    private final AdjustStockUseCase adjustStockUseCase;
    private final SetStockThresholdUseCase setStockThresholdUseCase;
    private final GetStockMovementHistoryUseCase getStockMovementHistoryUseCase;
    private final ChangeStockTrackingUseCase changeStockTrackingUseCase;
    private final PurchasePriceVisibility purchasePrices;
    private final com.keevo.inventory.stock.domain.port.out.InventoryNamesPort names; // P07 (S2)

    public StockController(GetCurrentStockUseCase getCurrentStockUseCase,
                           RecordStockEntryUseCase recordStockEntryUseCase,
                           AdjustStockUseCase adjustStockUseCase,
                           SetStockThresholdUseCase setStockThresholdUseCase,
                           GetStockMovementHistoryUseCase getStockMovementHistoryUseCase,
                           ChangeStockTrackingUseCase changeStockTrackingUseCase,
                           PurchasePriceVisibility purchasePrices) {
        this(getCurrentStockUseCase, recordStockEntryUseCase, adjustStockUseCase, setStockThresholdUseCase,
                getStockMovementHistoryUseCase, changeStockTrackingUseCase, purchasePrices, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public StockController(GetCurrentStockUseCase getCurrentStockUseCase,
                           RecordStockEntryUseCase recordStockEntryUseCase,
                           AdjustStockUseCase adjustStockUseCase,
                           SetStockThresholdUseCase setStockThresholdUseCase,
                           GetStockMovementHistoryUseCase getStockMovementHistoryUseCase,
                           ChangeStockTrackingUseCase changeStockTrackingUseCase,
                           PurchasePriceVisibility purchasePrices,
                           com.keevo.inventory.stock.domain.port.out.InventoryNamesPort names) {
        this.names = names != null ? names : com.keevo.inventory.stock.domain.port.out.InventoryNamesPort.NONE;
        this.purchasePrices                = purchasePrices;
        this.changeStockTrackingUseCase    = changeStockTrackingUseCase;
        this.getCurrentStockUseCase        = getCurrentStockUseCase;
        this.recordStockEntryUseCase       = recordStockEntryUseCase;
        this.adjustStockUseCase            = adjustStockUseCase;
        this.setStockThresholdUseCase      = setStockThresholdUseCase;
        this.getStockMovementHistoryUseCase = getStockMovementHistoryUseCase;
    }

    // ──────────────────────────────────────────────────────────────────
    // GET /api/v1/products/{productId}/stock
    // ──────────────────────────────────────────────────────────────────

    /**
     * Returns the stock levels of the product: every store for the OWNER, the member's own store only (Story 16.13).
     * Response includes minimumThreshold and isLow per level.
     */
    @RequiresEntitlement(value = "inventory", access = RequiresEntitlement.Access.READ)
    @GetMapping("/stock")
    public ResponseEntity<ApiResponseWrapper<List<StockLevelResponseDto>>> getCurrentStock(
            @PathVariable UUID productId) {

        var snapshot = getCurrentStockUseCase.execute(productId, StockReadScopes.current()); // 16.13: member → own store
        int threshold = snapshot.product().minimumThreshold();

        List<StockLevelResponseDto> dtos = snapshot.stockLevels().stream()
                .map(level -> StockLevelResponseDto.from(level, threshold))
                .toList();

        return ResponseEntity.ok(ApiResponseWrapper.ok(dtos));
    }

    // ──────────────────────────────────────────────────────────────────
    // POST /api/v1/products/{productId}/stock/entry
    // ──────────────────────────────────────────────────────────────────

    /**
     * Records an incoming stock delivery (STOCK_ENTRY movement).
     * Story 12.6 — EMPLOYEE scoped to assigned store (FR36).
     */
    @RequiresEntitlement("inventory")
    @PostMapping("/stock/entry")
    public ResponseEntity<ApiResponseWrapper<StockMovementResponseDto>> recordStockEntry(
            @PathVariable UUID productId,
            @Valid @RequestBody RecordStockEntryRequestDto request) {

        UUID assignedStoreId = CurrentActor.assignedStoreId();
        if (assignedStoreId != null && !assignedStoreId.equals(request.storeId())) {
            throw new DomainException(ErrorCode.FORBIDDEN,
                    "EMPLOYEE cannot record stock entry for another store");
        }

        UUID actorId = CurrentActor.actorId();
        var movement = recordStockEntryUseCase.execute(
                productId, request.variantId(), request.storeId(),
                request.quantity(), actorId, request.notes());

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponseWrapper.ok(StockMovementResponseDto.from(movement)));
    }

    // ──────────────────────────────────────────────────────────────────
    // POST /api/v1/products/{productId}/stock/adjust
    // ──────────────────────────────────────────────────────────────────

    /**
     * Sets the stock to an absolute quantity (ADJUSTMENT movement).
     * Story 12.6 — EMPLOYEE scoped to assigned store (FR36).
     */
    @RequiresEntitlement("inventory")
    @PostMapping("/stock/adjust")
    public ResponseEntity<ApiResponseWrapper<StockMovementResponseDto>> adjustStock(
            @PathVariable UUID productId,
            @Valid @RequestBody AdjustStockRequestDto request) {

        UUID assignedStoreId = CurrentActor.assignedStoreId();
        if (assignedStoreId != null && !assignedStoreId.equals(request.storeId())) {
            throw new DomainException(ErrorCode.FORBIDDEN,
                    "EMPLOYEE cannot adjust stock for another store");
        }

        UUID actorId = CurrentActor.actorId();
        var movement = adjustStockUseCase.execute(
                productId, request.variantId(), request.storeId(),
                request.newQuantity(), actorId, request.notes());

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponseWrapper.ok(StockMovementResponseDto.from(movement)));
    }

    // ──────────────────────────────────────────────────────────────────
    // PATCH /api/v1/products/{productId}/threshold
    // ──────────────────────────────────────────────────────────────────

    /**
     * Sets the minimum stock threshold for alert evaluation.
     */
    @RequiresEntitlement("inventory")
    @PatchMapping("/threshold")
    public ResponseEntity<ApiResponseWrapper<ProductThresholdResponseDto>> setThreshold(
            @PathVariable UUID productId,
            @Valid @RequestBody SetThresholdRequestDto request) {

        UUID actorId = CurrentActor.actorId();
        var product = setStockThresholdUseCase.execute(productId, request.minimumThreshold(), actorId);
        // Story 16.13 (reprise, D2): purchase price only for the actors holding PURCHASE_PRICE_VIEW
        return ResponseEntity.ok(ApiResponseWrapper.ok(
                ProductThresholdResponseDto.from(product, purchasePrices.currentActorCanView())));
    }

    // ──────────────────────────────────────────────────────────────────
    // PUT /api/v1/products/{productId}/stock-tracking
    // ──────────────────────────────────────────────────────────────────

    /**
     * Story 17.12 — turns the product's stock tracking on or off (OWNER only, 403 otherwise). Enabling may carry
     * a starting quantity for one store (one STOCK_ENTRY); disabling freezes the levels. Same value → no-op.
     */
    @RequiresEntitlement("inventory")
    @PutMapping("/stock-tracking")
    public ResponseEntity<ApiResponseWrapper<StockTrackingResponseDto>> changeStockTracking(
            @PathVariable UUID productId,
            @Valid @RequestBody StockTrackingRequestDto request) {

        var result = changeStockTrackingUseCase.execute(new StockTrackingChange(
                productId, request.tracked(), request.initialQuantity(), request.storeId(),
                null, CurrentActor.actorId(), CurrentActor.role()));
        return ResponseEntity.ok(ApiResponseWrapper.ok(StockTrackingResponseDto.from(result)));
    }

    // ──────────────────────────────────────────────────────────────────
    // GET /api/v1/products/{productId}/stock/history
    // ──────────────────────────────────────────────────────────────────

    /**
     * Returns paginated stock movement history with optional filters.
     *
     * @param type    optional movement type filter
     * @param from    optional ISO-8601 start timestamp
     * @param to      optional ISO-8601 end timestamp
     * @param storeId optional store filter
     * @param page    0-based page (default 0)
     * @param size    page size (default 20)
     */
    @RequiresEntitlement(value = "inventory", access = RequiresEntitlement.Access.READ)
    @GetMapping("/stock/history")
    public ResponseEntity<ApiResponseWrapper<Page<StockMovementResponseDto>>> getHistory(
            @PathVariable UUID productId,
            @RequestParam(required = false) MovementType type,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(required = false) UUID storeId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {

        // Story 16.13 (reprise): a store member reads their own store's history only (another store → 403)
        UUID readable = StockReadScopes.current().requireReadable(storeId);
        var movements = getStockMovementHistoryUseCase.execute(productId, type, from, to, readable, page, size);
        // P07 (S2) — the other store of each transfer, named for the whole page in one statement
        java.util.Map<UUID, String> counterparts = names.storeNames(movements.getContent().stream()
                .map(com.keevo.inventory.stock.domain.entity.StockMovement::getCounterpartStoreId)
                .filter(java.util.Objects::nonNull).toList());
        Page<StockMovementResponseDto> dtos = movements.map(m -> StockMovementResponseDto.from(m,
                m.getCounterpartStoreId() == null ? null : counterparts.get(m.getCounterpartStoreId())));

        return ResponseEntity.ok(ApiResponseWrapper.ok(dtos));
    }

    // ──────────────────────────────────────────────────────────────────
}
