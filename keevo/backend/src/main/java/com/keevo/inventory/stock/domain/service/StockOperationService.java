package com.keevo.inventory.stock.domain.service;

import com.keevo.shared.event.catalog.stock.MovementKind;
import com.keevo.shared.domain.exception.DomainException;
import com.keevo.shared.infrastructure.persistence.TenantContext;
import com.keevo.shared.infrastructure.security.CurrentActor;
import com.keevo.catalog.api.ProductQueryPort;
import com.keevo.catalog.api.ProductStockCounterPort;
import com.keevo.inventory.api.StockFloor;
import com.keevo.inventory.stock.domain.entity.MovementType;
import com.keevo.inventory.stock.domain.entity.StockLevel;
import com.keevo.inventory.stock.domain.entity.StockMovement;
import com.keevo.shared.event.catalog.stock.StockAdjustedEvent;
import com.keevo.shared.event.catalog.stock.StockThresholdBreachedEvent;
import com.keevo.inventory.stock.domain.port.out.StockLevelRepository;
import com.keevo.inventory.stock.domain.port.out.StockMovementRepository;
import com.keevo.shared.domain.exception.ErrorCode;
import com.keevo.store.api.StoreQueryPort;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

/**
 * StockOperationService — coordinates all stock-modifying operations.
 *
 * <p>Single responsibility: manage the lifecycle of a stock change:
 * load state → validate → record movement → update level → emit events.
 *
 * <p>GoF Patterns:
 * <ul>
 *   <li><b>Domain Service</b>: encapsulates multi-entity business logic.
 *       Use cases stay thin and delegate here.</li>
 *   <li><b>Observer</b>: publishes {@link StockAdjustedEvent} and
 *       {@link StockThresholdBreachedEvent} via Spring's ApplicationEventPublisher.
 *       Audit and notification handlers react without coupling.</li>
 * </ul>
 *
 * <p><b>@Transactional</b>: all steps are atomic. If the transaction rolls back,
 * no events are published (Spring publishes after commit by default).
 *
 * Story 2.3.
 */
@Service
public class StockOperationService {

    private static final Logger log = LoggerFactory.getLogger(StockOperationService.class);

    private final StockLevelRepository stockLevelRepository;
    private final StockMovementRepository stockMovementRepository;
    private final ProductQueryPort productQuery; // 12.2a: catalog public API
    private final ApplicationEventPublisher eventPublisher;
    private final StoreQueryPort storeQuery; // Story 14.10
    /** Story 22.19 (D11) — the legacy counter kept equal to the levels' sum ({@code null} in unit tests: untouched). */
    private final ProductStockCounterPort stockCounter;

    public StockOperationService(StockLevelRepository stockLevelRepository,
                                 StockMovementRepository stockMovementRepository,
                                 ProductQueryPort productQuery,
                                 ApplicationEventPublisher eventPublisher,
                                 StoreQueryPort storeQuery,
                                 ProductStockCounterPort stockCounter) {
        this.stockCounter = stockCounter;
        this.stockLevelRepository    = stockLevelRepository;
        this.stockMovementRepository = stockMovementRepository;
        this.productQuery            = productQuery;
        this.eventPublisher          = eventPublisher;
        this.storeQuery         = storeQuery;
    }

    /**
     * Record a stock operation and update the stock level atomically.
     *
     * @param productId      target product
     * @param variantId      null for simple products
     * @param storeId        target store
     * @param movementType   operation type
     * @param quantityChange signed delta (positive=in, negative=out)
     * @param actorId        user performing the operation
     * @param notes          optional reason/notes
     * @return the saved StockMovement record
     * @throws DomainException PRODUCT_NOT_FOUND if product does not exist
     * @throws DomainException INSUFFICIENT_STOCK if quantityAfter would be negative
     * @throws DomainException STOCK_NOT_TRACKED if the product's stock tracking is off (Story 17.12)
     */
    @Transactional
    public StockMovement recordOperation(UUID productId, UUID variantId, UUID storeId,
                                         MovementType movementType, int quantityChange,
                                         UUID actorId, String notes) {
        return recordOperation(productId, variantId, storeId, movementType, quantityChange,
                actorId, notes, null, false);
    }

    /**
     * Same as {@link #recordOperation(UUID, UUID, UUID, MovementType, int, UUID, String)} for
     * operations replayed from an offline device.
     *
     * @param movementId    client-generated movement id (null → server generates). Keeping the
     *                      local id lets the pull upsert the device's own movement row instead of
     *                      adding a second copy to the history.
     * @param allowNegative true only for an offline sale that already happened: applied even beyond the stock;
     *                      Story 22.19 (D11) — the level is then floored at 0 by an automatic adjustment
     *                      « Écart constaté à la synchronisation » ({@link StockFloor}) and a stock alert is raised.
     */
    @Transactional
    public StockMovement recordOperation(UUID productId, UUID variantId, UUID storeId,
                                         MovementType movementType, int quantityChange,
                                         UUID actorId, String notes,
                                         UUID movementId, boolean allowNegative) {
        return recordOperation(productId, variantId, storeId, movementType, quantityChange,
                actorId, notes, movementId, allowNegative, null, null);
    }

    /**
     * P05 review — same, with the note of the automatic floor adjustment when the level would go below 0
     * ({@code null} → {@link StockFloor#NOTE}, the offline-sync wording); e.g. an online manual sale validation.
     */
    @Transactional
    public StockMovement recordOperation(UUID productId, UUID variantId, UUID storeId,
                                         MovementType movementType, int quantityChange,
                                         UUID actorId, String notes,
                                         UUID movementId, boolean allowNegative, String floorNote) {
        return recordOperation(productId, variantId, storeId, movementType, quantityChange,
                actorId, notes, movementId, allowNegative, null, floorNote);
    }

    /**
     * Transfer leg — same as {@link #recordOperation(UUID, UUID, UUID, MovementType, int, UUID, String)}
     * plus the other store of the transfer, whose name is carried by {@link StockAdjustedEvent}
     * into the audit trail (« vers B » / « depuis A »). v1s-16-23.
     *
     * @param counterpartStoreId destination store on TRANSFER_OUT, source store on TRANSFER_IN
     */
    @Transactional
    public StockMovement recordOperation(UUID productId, UUID variantId, UUID storeId,
                                         MovementType movementType, int quantityChange,
                                         UUID actorId, String notes, UUID counterpartStoreId) {
        return recordOperation(productId, variantId, storeId, movementType, quantityChange,
                actorId, notes, null, false, counterpartStoreId, null);
    }

    private StockMovement recordOperation(UUID productId, UUID variantId, UUID storeId,
                                          MovementType movementType, int quantityChange,
                                          UUID actorId, String notes,
                                          UUID movementId, boolean allowNegative,
                                          UUID counterpartStoreId, String floorNote) {
        String floorWording = floorNote != null ? floorNote : StockFloor.NOTE;
        // 1. Load product (for name + threshold)
        var product = productQuery.findById(TenantContext.getCurrentTenant(), productId)
                .orElseThrow(() -> new DomainException(ErrorCode.PRODUCT_NOT_FOUND,
                        "Product not found: " + productId));
        // Story 17.12: no movement at all on an untracked product — its levels stay frozen. Sales of such a
        // product never get here (StockCommandAdapter skips them); entries, adjustments, transfers and
        // inventory adjustments are refused with a stable code.
        StockTrackingPolicy.requireTracked(product);

        // 2. Load current stock level (creating one at 0 if first operation)
        StockLevel currentLevel;
        if (variantId != null) {
            currentLevel = stockLevelRepository
                    .findByProductVariantAndStore(productId, variantId, storeId)
                    .orElse(newZeroLevel(productId, variantId, storeId));
        } else {
            currentLevel = stockLevelRepository
                    .findByProductAndStore(productId, storeId)
                    .orElse(newZeroLevel(productId, null, storeId));
        }

        int quantityBefore = currentLevel.getQuantity();
        int quantityAfter  = quantityBefore + quantityChange;

        // 3. Guard: no negative stock (except explicit adjustment to 0 via AdjustStockUseCase)
        if (quantityAfter < 0 && !allowNegative) {
            throw new DomainException(ErrorCode.INSUFFICIENT_STOCK,
                    "Stock insuffisant: avant=" + quantityBefore + " delta=" + quantityChange);
        }

        // 4. Build and persist the immutable movement record
        var now = Instant.now();
        var movement = new StockMovement(
            movementId != null ? movementId : UUID.randomUUID(),
            productId, variantId, storeId,
            movementType,
            quantityBefore, quantityChange, quantityAfter,
            actorId, notes, now,
            isTransfer(movementType) ? counterpartStoreId : null // P07 (S2)
        );
        var savedMovement = stockMovementRepository.save(movement);

        // 4b. Story 22.19 (D11) — an offline sale beyond the stock already happened: applied, then the level is
        //     floored at 0 by an automatic adjustment (id derived from the sale movement's, see StockFloor)
        StockMovement floor = null;
        if (quantityAfter < 0 && allowNegative) {
            floor = stockMovementRepository.save(new StockMovement(
                    StockFloor.adjustmentIdOf(savedMovement.getId()),
                    productId, variantId, storeId,
                    MovementType.ADJUSTMENT,
                    quantityAfter, -quantityAfter, 0,
                    actorId, floorWording, now));
        }
        int levelAfter = floor != null ? 0 : quantityAfter;

        // 5. Update (or create) the stock level
        StockLevel updatedLevel = currentLevel.withQuantity(levelAfter);
        stockLevelRepository.save(updatedLevel);

        String tenantId = TenantContext.getCurrentTenant();

        // 5b. Story 22.19 (D11) — products.stock_quantity = the sum of the store levels (one aggregate, one
        //     conditional UPDATE), so the apps reading the legacy counter see the real stock
        if (stockCounter != null) {
            stockCounter.syncStockQuantity(tenantId, productId, stockLevelRepository.sumQuantityByProduct(productId));
        }

        // 6. Publish stock adjusted event (Observer — decouples audit from domain)
        // Story 14.10: actorRole/actorName/storeName from the authenticated actor.
        // v1s-15-9: CurrentActor — the label falls back to a role label, never a raw UUID.
        String actorRole = null;
        String actorName = null;
        String storeName = null;
        try {
            if (CurrentActor.authentication() != null) {
                actorRole = CurrentActor.role();
                actorName = CurrentActor.actorLabel();
                // Resolve store name from repository
                storeName = storeQuery.findById(TenantContext.getCurrentTenant(), storeId)
                        .map(s -> s.name())
                        .orElse(null);
            }
        } catch (Exception e) {
            log.warn("[STOCK] Actor-context extraction failed for actorId={}: {}", actorId, e.getMessage());
        }
        // v1s-16-23: name of the other store of a transfer — absent store → no name, no failure.
        String counterpartStoreName = null;
        if (counterpartStoreId != null) {
            try {
                counterpartStoreName = storeQuery.findById(TenantContext.getCurrentTenant(), counterpartStoreId)
                        .map(s -> s.name())
                        .orElse(null);
            } catch (Exception e) {
                log.warn("[STOCK] Counterpart store lookup failed for storeId={}: {}",
                        counterpartStoreId, e.getMessage());
            }
        }
        eventPublisher.publishEvent(new StockAdjustedEvent(
            productId, variantId, storeId,
            movementType == null ? null : MovementKind.valueOf(movementType.name()),
            quantityBefore, quantityChange, quantityAfter,
            actorId, notes,
            tenantId,
            actorRole, actorName, storeName, product.name(),
            now,
            counterpartStoreName
        ));

        if (floor != null) {
            eventPublisher.publishEvent(new StockAdjustedEvent(
                productId, variantId, storeId, MovementKind.ADJUSTMENT,
                quantityAfter, -quantityAfter, 0,
                actorId, floorWording,
                tenantId,
                actorRole, actorName, storeName, product.name(),
                now,
                null
            ));
            log.warn("STOCK_FLOORED: product={} store={} shortfall={}", productId, storeId, -quantityAfter);
        }

        // 7. Threshold check — server-side enforcement (cannot be bypassed client-side). Story 22.19: a floored
        //    level (the store ran out) always raises the alert.
        int threshold = product.minimumThreshold();
        if ((threshold > 0 && levelAfter <= threshold) || floor != null) {
            eventPublisher.publishEvent(new StockThresholdBreachedEvent(
                productId,
                product.name(),
                storeId,
                levelAfter,
                Math.max(threshold, 0),
                actorId,
                tenantId,
                now
            ));
            log.warn("STOCK_THRESHOLD_BREACHED: product={} store={} quantity={} threshold={}",
                productId, storeId, levelAfter, threshold);
        }

        log.info("STOCK_OPERATION: type={} product={} store={} before={} change={} after={}",
            movementType, productId, storeId, quantityBefore, quantityChange, quantityAfter);

        return savedMovement;
    }

    private StockLevel newZeroLevel(UUID productId, UUID variantId, UUID storeId) {
        return new StockLevel(UUID.randomUUID(), productId, variantId, storeId, 0, Instant.now(), 0L);
    }

    private static boolean isTransfer(MovementType type) {
        return type == MovementType.TRANSFER_OUT || type == MovementType.TRANSFER_IN;
    }
}
