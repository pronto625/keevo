package com.keevo.catalog.product.adapter.in.web;

import com.keevo.shared.infrastructure.persistence.TenantContext;
import com.keevo.shared.infrastructure.security.CurrentActor;
import com.keevo.shared.infrastructure.security.PurchasePriceVisibility;
import com.keevo.crm.api.SupplierQueryPort;
import com.keevo.catalog.product.adapter.in.web.dto.CreateProductRequestDto;
import com.keevo.catalog.product.adapter.in.web.dto.UpdateProductRequestDto;
import com.keevo.catalog.product.adapter.in.web.dto.ProductResponseDto;
import com.keevo.catalog.product.adapter.in.web.dto.ProductSupplierResponseDto;
import com.keevo.catalog.product.application.usecase.CreateProductUseCase;
import com.keevo.catalog.product.application.usecase.CreateOrRestoreProductUseCase;
import com.keevo.catalog.product.application.usecase.UpdateProductUseCase;
import com.keevo.catalog.product.application.usecase.ArchiveProductUseCase;
import com.keevo.catalog.product.application.usecase.GetProductPricingUseCase;
import com.keevo.catalog.product.application.usecase.LookupProductByBarcodeUseCase;
import com.keevo.catalog.product.application.usecase.MergeProductsUseCase;
import com.keevo.catalog.product.adapter.in.web.dto.MergeProductRequestDto;
import com.keevo.catalog.product.domain.port.out.ProductRepository;
import com.keevo.catalog.product.domain.entity.Product;
import com.keevo.shared.infrastructure.security.AuthDetails;
import com.keevo.shared.infrastructure.web.ApiResponseWrapper;
import com.keevo.shared.module.RequiresEntitlement;
import com.keevo.shared.module.RequiresPermission;
import com.keevo.store.api.StoreQueryPort;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.access.prepost.PreAuthorize;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;

/**
 * Product REST Controller
 * 
 * Handles CRUD operations for products with JWT authentication and tenant isolation
 *
 * <p>Story 16.13 (reprise 10/11/2026, D2): {@code buyPrice} / {@code transportCost} (and the pricing endpoint's costs
 * and margins) are {@code null} for a reader without {@code PURCHASE_PRICE_VIEW} (EMPLOYEE, VIEWER); an update from
 * such an actor never changes them (UpdateProductUseCase).
 */
@RestController
@RequestMapping("/api/v1/products")
@PreAuthorize("hasAnyRole('OWNER','MANAGER','EMPLOYEE','VIEWER')")
public class ProductController {

    /** Story 19.5b — merging products (declared by the {@code catalog} manifest). */
    public static final String MERGE_PERMISSION = "PRODUCT_MERGE";

    /** Story P04 review — at most this many archived products in {@code GET /products?archived=true}. */
    static final int ARCHIVED_LIST_LIMIT = 500;

    private final CreateOrRestoreProductUseCase createOrRestoreProductUseCase; // 17.13: archived name → restored
    private final UpdateProductUseCase updateProductUseCase;
    private final ArchiveProductUseCase archiveProductUseCase;
    private final ProductRepository productRepository;
    private final GetProductPricingUseCase getProductPricingUseCase;
    private final SupplierQueryPort supplierQueryPort; // 12.2a: crm through its public API
    private final StoreQueryPort storeQuery; // Story 14.10: resolve store names
    private final LookupProductByBarcodeUseCase lookupByBarcode; // Story 20.1
    private final MergeProductsUseCase mergeProducts;            // Story 20.1
    private final PurchasePriceVisibility purchasePrices;        // Story 16.13 (reprise, D2)
    /** Story 22.19 (D19) — optional (the catalogue starts without stock); {@code null} in tests built by hand. */
    private org.springframework.beans.factory.ObjectProvider<com.keevo.catalog.api.ProductStockQuantities> stockQuantities;

    /** Story 22.19 (D19) — {@code null} in tests built by hand: no offer checked for another store. */
    private com.keevo.shared.module.EntitlementService entitlements;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setEntitlements(com.keevo.shared.module.EntitlementService entitlements) {
        this.entitlements = entitlements;
    }

    /** P05 (K10a) — optional (the catalogue starts without sales); {@code null} in tests built by hand. */
    private org.springframework.beans.factory.ObjectProvider<com.keevo.catalog.api.DraftPendingSaleStores>
            pendingSaleStores;

    /** P05 (K10a) — the store of a draft's pending sales (sales module), when it is there. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setPendingSaleStores(
            org.springframework.beans.factory.ObjectProvider<com.keevo.catalog.api.DraftPendingSaleStores> stores) {
        this.pendingSaleStores = stores;
    }

    /**
     * P05 (K10a) — for the DRAFT products of a list, the store of their pending sales: ONE grouped query for the whole
     * list, none when it holds no draft (or no sales module).
     */
    private java.util.Map<UUID, com.keevo.catalog.api.DraftPendingSaleStores.PendingSaleStore> pendingSaleStores(
            List<Product> products) {
        var port = pendingSaleStores == null ? null : pendingSaleStores.getIfAvailable();
        if (port == null) {
            return java.util.Map.of();
        }
        List<UUID> drafts = products.stream()
                .filter(p -> p.getStatus() == com.keevo.catalog.product.domain.entity.ProductStatus.DRAFT)
                .map(Product::getId).toList();
        return drafts.isEmpty() ? java.util.Map.of()
                : port.storesOfPendingSales(TenantContext.getCurrentTenant(), drafts);
    }

    private static ProductResponseDto withPendingSaleStore(ProductResponseDto dto,
            java.util.Map<UUID, com.keevo.catalog.api.DraftPendingSaleStores.PendingSaleStore> stores) {
        var store = stores.get(dto.id());
        return store == null ? dto : dto.withPendingSaleStore(store.storeId(), store.storeName());
    }

    /** Story 22.19 (D19) — the per-store stock reader (inventory), when the stock module is there. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setStockQuantities(
            org.springframework.beans.factory.ObjectProvider<com.keevo.catalog.api.ProductStockQuantities> stock) {
        this.stockQuantities = stock;
    }

    public ProductController(CreateOrRestoreProductUseCase createOrRestoreProductUseCase,
                           UpdateProductUseCase updateProductUseCase,
                           ArchiveProductUseCase archiveProductUseCase,
                           ProductRepository productRepository,
                           GetProductPricingUseCase getProductPricingUseCase,
                           SupplierQueryPort supplierQueryPort,
                           StoreQueryPort storeQuery,
                           LookupProductByBarcodeUseCase lookupByBarcode,
                           MergeProductsUseCase mergeProducts,
                           PurchasePriceVisibility purchasePrices) {
        this.purchasePrices = purchasePrices;
        this.lookupByBarcode = lookupByBarcode;
        this.mergeProducts = mergeProducts;
        this.createOrRestoreProductUseCase = createOrRestoreProductUseCase;
        this.updateProductUseCase = updateProductUseCase;
        this.archiveProductUseCase = archiveProductUseCase;
        this.productRepository = productRepository;
        this.getProductPricingUseCase = getProductPricingUseCase;
        this.supplierQueryPort = supplierQueryPort;
        this.storeQuery = storeQuery;
    }

    /**
     * Create new product
     * POST /api/v1/products
     *
     * <p>Story 17.13 — a name held by an ARCHIVED product restores that product instead (200, {@code restored: true},
     * see {@link CreateOrRestoreProductUseCase}); nothing of the request is applied to it — in particular
     * {@code stockQuantity} is ignored. Story 22.19 (D11): a created, tracked product with {@code stockQuantity > 0} gets
     * that quantity as a stock entry « Stock initial » in {@code storeId} (else the default store).
     */
    @RequiresEntitlement("catalog")
    @PostMapping
    public ResponseEntity<ApiResponseWrapper<ProductResponseDto>> createProduct(
            @Valid @RequestBody CreateProductRequestDto request) {
        
        UUID actorId = CurrentActor.actorId();
        String actorRole = CurrentActor.role();
        String actorName = CurrentActor.actorLabel();
        String storeName = resolveEmployeeStoreName();
        
        var dto = new CreateProductUseCase.CreateProductDto(
                request.name(),
                request.description(),
                request.sku(),
                request.categoryId(),
                request.price(),
                request.buyPrice(),
                request.transportCost(),
                request.stockQuantity(),
                actorId,
                0,
                request.status(),
                actorRole,
                actorName,
                storeName,
                null, // clientId — online direct creation always generates the id server-side
                request.trackStock(), // Story 17.12 — null → tracked
                request.barcode()     // Story 20.1 — null / blank → none
        );
        
        // Story 17.13: a name held by an ARCHIVED product restores it (limit-checked, existing fields kept) → 200
        // with the existing product and restored = true; a draft creation whose restore is refused gets the archived
        // product as is (200, no marker); a visible product's name keeps the 409.
        // Story 22.19 (D11) — the initial quantity enters a store (stock entry « Stock initial »)
        var outcome = createOrRestoreProductUseCase.execute(dto, initialStockStore(request.storeId()));
        if (outcome.restored()) {
            return ResponseEntity.ok(ApiResponseWrapper.ok(respond(outcome.product(), true)));
        }
        if (outcome.merged()) {
            return ResponseEntity.ok(ApiResponseWrapper.ok(respond(outcome.product())));
        }
        ProductResponseDto response = respond(outcome.product());
        
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponseWrapper.ok(response));
    }

    /**
     * List all active products
     * GET /api/v1/products
     *
     * <p>Story P04 (parité V1) — {@code ?archived=true} lists the archived, non-merged products instead (V1 tab
     * « Archivés », restored by UNARCHIVE_PRODUCT); OWNER / MANAGER only (another role → 403). Absent / false =
     * unchanged (non-archived, drafts included). P04 review: the archived list is capped at
     * {@value #ARCHIVED_LIST_LIMIT} products, the most recently changed first.
     */
    @RequiresEntitlement(value = "catalog", access = RequiresEntitlement.Access.READ)
    @GetMapping
    public ResponseEntity<ApiResponseWrapper<List<ProductResponseDto>>> listProducts(
            @RequestParam(name = "storeId", required = false) UUID storeId,
            @RequestParam(name = "archived", required = false) Boolean archived) {
        boolean archivedOnly = Boolean.TRUE.equals(archived);
        if (archivedOnly && !CurrentActor.isOwner() && !CurrentActor.isManager()) {
            throw com.keevo.shared.domain.exception.DomainException.userFacing(
                    com.keevo.shared.domain.exception.ErrorCode.FORBIDDEN,
                    "Seuls le propriétaire et le gérant voient les produits archivés.");
        }
        List<Product> products = archivedOnly ? productRepository.findAllArchivedUnmerged(ARCHIVED_LIST_LIMIT)
                : productRepository.findAllActive();
        boolean purchasePriceVisible = purchasePrices.currentActorCanView(); // once for the whole list
        // Story 22.19 (D19, D20) — one grouped query each: the photo flags, and the stock of ?storeId= when asked
        List<UUID> ids = products.stream().map(Product::getId).toList();
        java.util.Set<UUID> withPhoto = productRepository.findPhotoUrlsByIds(ids).keySet();
        java.util.Map<UUID, Integer> storeStock = storeStock(ids, storeId);
        var draftStores = archivedOnly ? java.util.Map.<UUID, com.keevo.catalog.api.DraftPendingSaleStores
                .PendingSaleStore>of() : pendingSaleStores(products); // P05 (K10a): one query per list
        List<ProductResponseDto> response = products.stream()
                .map(p -> {
                    ProductResponseDto dto = ProductResponseDto.fromDomain(p).forReader(purchasePriceVisible)
                            .withHasPhoto(withPhoto.contains(p.getId()));
                    dto = withPendingSaleStore(dto, draftStores);
                    return storeStock == null ? dto : dto.withStoreStock(storeStock.getOrDefault(p.getId(), 0));
                })
                .toList();
        
        return ResponseEntity.ok(ApiResponseWrapper.ok(response));
    }

    /**
     * Story 22.19 (D19) — the stock of {@code storeId} for these products (absent level = 0), {@code null} when no store
     * is asked or no stock module is there. A store member reads his own store only (another one → 403).
     */
    private java.util.Map<UUID, Integer> storeStock(java.util.Collection<UUID> ids, UUID storeId) {
        if (storeId == null) {
            return null;
        }
        // one rule (same as GET /stock/stores/{id}/products): a member with a store → that store only; the owner or
        // a member without a store → any store, the default one freely, any other with the multi-store offer
        UUID own = CurrentActor.assignedStoreIdOrNull();
        if (own != null && !storeId.equals(own)) {
            throw com.keevo.shared.domain.exception.DomainException.userFacing(
                    com.keevo.shared.domain.exception.ErrorCode.FORBIDDEN,
                    "Vous ne pouvez consulter que le stock de votre boutique.");
        }
        String tenant = TenantContext.getCurrentTenant();
        if (own == null && entitlements != null
                && storeQuery.defaultStore(tenant).filter(storeId::equals).isEmpty()) {
            entitlements.assertEnabled(tenant, "multi-store");
        }
        var port = stockQuantities == null ? null : stockQuantities.getIfAvailable();
        if (port == null) {
            return null;
        }
        return ids.isEmpty() ? java.util.Map.of()
                : port.quantities(TenantContext.getCurrentTenant(), ids, storeId);
    }

    /**
     * Story 20.1 — the visible product a barcode / reference stands for (merged products redirect to their target).
     * GET /api/v1/products/lookup?barcode=… — the literal path wins over {@code /{id}}.
     * 404 PRODUCT_NOT_FOUND « Aucun produit avec ce code »; blank code → 422.
     */
    @RequiresEntitlement(value = "catalog", access = RequiresEntitlement.Access.READ)
    @GetMapping("/lookup")
    public ResponseEntity<ApiResponseWrapper<ProductResponseDto>> lookupByBarcode(
            @RequestParam(name = "barcode", required = false) String barcode) {
        return ResponseEntity.ok(ApiResponseWrapper.ok(respond(lookupByBarcode.execute(barcode))));
    }

    /**
     * Story 20.1 — merges the path product AWAY into {@code targetId} (Bref convention): the path product is archived
     * and redirected, the answer is the target. Story 19.5b — irreversible, so reserved to the holders of
     * {@value #MERGE_PERMISSION} (OWNER, MANAGER by default; 19-14: « Fusionner des produits »): EMPLOYEE → 403 (a VIEWER is refused by the write guard first).
     * POST /api/v1/products/{id}/merge
     */
    @RequiresPermission(MERGE_PERMISSION)
    @RequiresEntitlement("catalog")
    @PostMapping("/{id}/merge")
    public ResponseEntity<ApiResponseWrapper<ProductResponseDto>> mergeProduct(
            @PathVariable UUID id, @Valid @RequestBody MergeProductRequestDto request) {
        Product target = mergeProducts.execute(id, request.targetId(), CurrentActor.actorId());
        return ResponseEntity.ok(ApiResponseWrapper.ok(respond(target)));
    }

    /**
     * Get product by ID
     * GET /api/v1/products/{id}
     */
    @RequiresEntitlement(value = "catalog", access = RequiresEntitlement.Access.READ)
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponseWrapper<ProductResponseDto>> getProduct(@PathVariable UUID id,
            @RequestParam(name = "storeId", required = false) UUID storeId) {
        return productRepository.findById(id)
                .map(product -> {
                    ProductResponseDto response = withPendingSaleStore(respond(product),
                            pendingSaleStores(List.of(product))); // P05 (K10a)
                    java.util.Map<UUID, Integer> stock = storeStock(List.of(id), storeId); // Story 22.19 (D19)
                    if (stock != null) {
                        response = response.withStoreStock(stock.getOrDefault(id, 0));
                    }
                    return ResponseEntity.ok(ApiResponseWrapper.ok(response));
                })
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponseWrapper.error("Produit introuvable", "NOT_FOUND", "PRODUCT_NOT_FOUND", null)));
    }

    /**
     * Update product
     * PATCH /api/v1/products/{id}
     */
    @RequiresEntitlement("catalog")
    @PatchMapping("/{id}")
    public ResponseEntity<ApiResponseWrapper<ProductResponseDto>> updateProduct(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateProductRequestDto request) {
        
        UUID actorId = CurrentActor.actorId();
        
        var dto = new UpdateProductUseCase.UpdateProductDto(
                id,
                request.name(),
                request.description(),
                request.sku(),
                request.categoryId(),
                request.price(),
                request.buyPrice(),
                request.transportCost(),
                request.stockQuantity(),
                actorId,
                CurrentActor.role(),  // v1s-12-10: real role → Story 2.4 draft guard (FORBIDDEN → 403)
                request.trackStock(), // Story 17.12 — null → unchanged; a change is OWNER-only
                request.barcode()     // Story 20.1 — null → unchanged; blank → cleared
        );
        
        // Domain errors (404 PRODUCT_NOT_FOUND, 422 VALIDATION_ERROR) go through the global
        // handler: catching IllegalArgumentException here labelled every validation error
        // « Produit introuvable ».
        Product product = updateProductUseCase.execute(dto);
        return ResponseEntity.ok(ApiResponseWrapper.ok(respond(product)));
    }

    /**
     * Archive product (soft delete)
     * PATCH /api/v1/products/{id}/archive
     */
    @RequiresEntitlement("catalog")
    @PatchMapping("/{id}/archive")
    public ResponseEntity<ApiResponseWrapper<ProductResponseDto>> archiveProduct(@PathVariable UUID id) {
        UUID actorId = CurrentActor.actorId();
        
        var dto = new ArchiveProductUseCase.ArchiveProductDto(id, actorId);
        archiveProductUseCase.execute(dto);
        // Return the archived product so the caller sees archived=true
        return productRepository.findById(id)
                .map(product -> ResponseEntity.ok(ApiResponseWrapper.ok(respond(product))))
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponseWrapper.error("Produit introuvable", "NOT_FOUND", "PRODUCT_NOT_FOUND", null)));
    }

    /**
     * Get supplier linked to a product (AC5 — Story 2.5)
     * GET /api/v1/products/{productId}/supplier
     *
     * <p>Returns the supplier that supplies this product (from {@code product_suppliers}).
     * Returns 404 if no supplier is linked.
     */
    @RequiresEntitlement(value = "catalog", access = RequiresEntitlement.Access.READ)
    @GetMapping("/{productId}/supplier")
    public ResponseEntity<ApiResponseWrapper<ProductSupplierResponseDto>> getProductSupplier(
            @PathVariable UUID productId) {
        return supplierQueryPort.findByProductId(TenantContext.getCurrentTenant(), productId)
                .map(supplier -> ResponseEntity.ok(
                        ApiResponseWrapper.ok(ProductSupplierResponseDto.from(supplier))))
                .orElse(ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(ApiResponseWrapper.error(
                                "Aucun fournisseur lié à ce produit",
                                "NOT_FOUND", "SUPPLIER_NOT_FOUND", null)));
    }

    /**
     * Get product pricing / margin calculation
     * GET /api/v1/products/{id}/pricing
     *
     * <p>Returns real-time margin calculation without modifying the product.
     * Used by the frontend for live margin display in the product form.
     */
    @RequiresEntitlement(value = "catalog", access = RequiresEntitlement.Access.READ)
    @GetMapping("/{id}/pricing")
    public ResponseEntity<ApiResponseWrapper<GetProductPricingUseCase.ProductPricingDto>> getProductPricing(
            @PathVariable UUID id) {
        try {
            var pricing = getProductPricingUseCase.execute(id);
            if (!purchasePrices.currentActorCanView()) {
                pricing = pricing.withoutCosts(); // Story 16.13 (reprise, D2): no cost nor margin
            }
            return ResponseEntity.ok(ApiResponseWrapper.ok(pricing));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponseWrapper.error("Produit introuvable", "NOT_FOUND", "PRODUCT_NOT_FOUND", null));
        }
    }

    // ── Story 16.13 (reprise, D2) — purchase prices only for PURCHASE_PRICE_VIEW holders ──────────────

    private ProductResponseDto respond(Product product) {
        return respond(product, null);
    }

    private ProductResponseDto respond(Product product, Boolean restored) {
        return ProductResponseDto.fromDomain(product, restored).forReader(purchasePrices.currentActorCanView())
                .withHasPhoto(productRepository.findPhotoUrl(product.getId()).isPresent()); // Story 22.19 (D20)
    }

    // ── Story 14.10 helpers ─────────────────────────────────────────────

    /** Story 22.19 (D11) — a store member's initial stock goes to his own store; the owner's to the one he asked. */
    private static UUID initialStockStore(UUID requested) {
        if (CurrentActor.authentication() != null
                && CurrentActor.authentication().getDetails() instanceof AuthDetails ad && ad.storeId() != null) {
            return ad.storeId();
        }
        return requested;
    }

    /** Resolve employee's assigned store name, or null for OWNER. */
    private String resolveEmployeeStoreName() {
        if (CurrentActor.authentication() != null
                && CurrentActor.authentication().getDetails() instanceof AuthDetails ad && ad.storeId() != null) {
            return storeQuery.findById(TenantContext.getCurrentTenant(), ad.storeId())
                    .map(s -> s.name())
                    .orElse(null);
        }
        return null;
    }
}