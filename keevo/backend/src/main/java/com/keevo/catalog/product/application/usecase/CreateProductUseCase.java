package com.keevo.catalog.product.application.usecase;

import com.keevo.catalog.product.domain.entity.Product;
import com.keevo.catalog.product.domain.entity.ProductStatus;
import com.keevo.catalog.product.domain.port.out.ProductRepository;
import com.keevo.catalog.product.domain.service.ProductKeys;
import com.keevo.shared.event.catalog.product.ProductCreatedEvent;
import com.keevo.shared.application.port.TransactionLockPort;
import com.keevo.shared.domain.exception.DomainException;
import com.keevo.shared.domain.exception.ErrorCode;
import com.keevo.shared.infrastructure.persistence.TenantContext;
import com.keevo.shared.capability.entitlement.PlanLimitCheck;
import com.keevo.subscription.api.ProductCountPort;
import com.keevo.shared.capability.entitlement.TenantPlanQuery;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * CreateProductUseCase — Business logic for creating products
 * 
 * Handles:
 * - Input validation
 * - Auto-SKU generation (KEV- + 6 random alphanumeric)
 * - SKU uniqueness validation
 * - Product creation with defaults
 * - Event publishing for audit trail
 */
@Service
public class CreateProductUseCase {

    private final ProductRepository productRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final ProductCountPort productCountPort;
    private final TenantPlanQuery tenantPlanQuery;
    private final PlanLimitCheck planLimit;
    private final TransactionLockPort transactionLock;

    public CreateProductUseCase(ProductRepository productRepository,
                               ApplicationEventPublisher eventPublisher,
                               ProductCountPort productCountPort,
                               TenantPlanQuery tenantPlanQuery,
                               PlanLimitCheck planLimit,
                               TransactionLockPort transactionLock) {
        this.productRepository = productRepository;
        this.eventPublisher = eventPublisher;
        this.productCountPort = productCountPort;
        this.tenantPlanQuery = tenantPlanQuery;
        this.planLimit = planLimit;
        this.transactionLock = transactionLock;
    }

    /**
     * DTO for create product request
     */
    public record CreateProductDto(
        String name,
        String description, 
        String sku,
        UUID categoryId,
        Integer price,
        Integer buyPrice,
        Integer transportCost,
        Integer stockQuantity,
        UUID actorId,  // Added for audit trail
        Integer minimumThreshold,  // Story 2.4: CSV import can set initial threshold
        String status,  // Story 4.3: POS draft creation — "DRAFT" or null (defaults to ACTIVE)
        String actorRole,  // Story 14.10: "OWNER" or "EMPLOYEE" — for notification dispatch
        String actorName,  // Story 14.10: display name for notifications
        String storeName,  // Story 14.10: employee's assigned store name (nullable for OWNER)
        UUID clientId,  // Offline-first fix: client-generated id (sync push) — null → server generates.
                       // Without this, a product created offline gets a DIFFERENT id on the server
                       // than the one kept on the device, so any operation created in the same
                       // offline session that references the product by its local id (stock entry,
                       // sale, inventory count) fails with PRODUCT_NOT_FOUND once pushed.
        Boolean trackStock,  // Story 17.12 — null (V1 clients, CSV without the column) → tracked
        String barcode       // Story 20.1 — free reference or barcode; null / blank → none, > 100 chars → 422
    ) {
        /** Without the barcode (Story 17.12 shape). */
        public CreateProductDto(
                String name, String description, String sku, UUID categoryId,
                Integer price, Integer buyPrice, Integer transportCost,
                Integer stockQuantity, UUID actorId, Integer minimumThreshold, String status,
                String actorRole, String actorName, String storeName, UUID clientId, Boolean trackStock) {
            this(name, description, sku, categoryId, price, buyPrice, transportCost,
                 stockQuantity, actorId, minimumThreshold, status, actorRole, actorName, storeName, clientId,
                 trackStock, null);
        }
        /** Without the stock-tracking setting (tracked). */
        public CreateProductDto(
                String name, String description, String sku, UUID categoryId,
                Integer price, Integer buyPrice, Integer transportCost,
                Integer stockQuantity, UUID actorId, Integer minimumThreshold, String status,
                String actorRole, String actorName, String storeName, UUID clientId) {
            this(name, description, sku, categoryId, price, buyPrice, transportCost,
                 stockQuantity, actorId, minimumThreshold, status, actorRole, actorName, storeName, clientId, null);
        }
        /** Backward-compatible constructor without minimumThreshold + status. */
        public CreateProductDto(
                String name, String description, String sku, UUID categoryId,
                Integer price, Integer buyPrice, Integer transportCost,
                Integer stockQuantity, UUID actorId) {
            this(name, description, sku, categoryId, price, buyPrice, transportCost,
                 stockQuantity, actorId, 0, null, null, null, null, null);
        }
        /** Backward-compatible constructor without status. */
        public CreateProductDto(
                String name, String description, String sku, UUID categoryId,
                Integer price, Integer buyPrice, Integer transportCost,
                Integer stockQuantity, UUID actorId, Integer minimumThreshold) {
            this(name, description, sku, categoryId, price, buyPrice, transportCost,
                 stockQuantity, actorId, minimumThreshold, null, null, null, null, null);
        }
    }

    /**
     * Execute product creation
     * 
     * @param dto product creation data
     * @return created product
     * @throws IllegalArgumentException if validation fails
     */
    @Transactional
    public Product execute(CreateProductDto dto) {
        // Story 13.9: per-tenant advisory lock, first, so the clientId idempotency lookup, the
        // name check and the plan-limit count → save cannot interleave with a concurrent create
        // (reads see committed rows; the winner commits before the lock is released).
        transactionLock.lock("product-limit:" + TenantContext.getCurrentTenant());

        // Idempotency: if the client-specified id already exists, return the existing
        // product instead of erroring or minting a duplicate (mirrors CreateDraftProductUseCase).
        // Also covers a sync retry replaying the same CREATE_PRODUCT operation.
        if (dto.clientId() != null) {
            var existing = productRepository.findById(dto.clientId());
            if (existing.isPresent()) {
                return existing.get();
            }
        }

        // Validate input
        validateInput(dto);
        String barcode = ProductKeys.cleanBarcode(dto.barcode()); // Story 20.1 — 422 over 100 characters

        // Story 17.12: creating a product without stock tracking is OWNER-only. The REST path passes the real role;
        // the sync handler checks the role itself (its input carries none) and the CSV import is OWNER-only.
        boolean tracked = dto.trackStock() == null || dto.trackStock();
        if (!tracked && dto.actorRole() != null && !"OWNER".equals(dto.actorRole())) {
            throw new DomainException(ErrorCode.FORBIDDEN,
                    "Seul le propriétaire peut créer un produit sans suivi de stock");
        }

        // Name uniqueness check (AC8 — Story 2.4)
        if (productRepository.existsByName(dto.name())) {
            throw new DomainException(ErrorCode.PRODUCT_NAME_ALREADY_EXISTS,
                    "Un produit avec le nom '" + dto.name() + "' existe déjà dans votre catalogue");
        }

        // Plan limit check — all roles — v1s-15-9: same position as
        // CreateDraftProductUseCase (after name uniqueness, before SKU generation/uniqueness)
        var plan = tenantPlanQuery.findCurrentPlan(TenantContext.getCurrentTenant())
                .orElseThrow(() -> new DomainException(ErrorCode.SUBSCRIPTION_NOT_FOUND,
                        "Aucun abonnement actif"));
        // 16.8: counted only for a finite limit; an unreadable count refuses the creation (fail closed)
        planLimit.checkProductLimit(plan,
                () -> productCountPort.countActiveProducts(TenantContext.getCurrentTenant()));

        // Generate or validate SKU
        // P05 review (K12): a reference the user typed is checked (French refusal naming the product using it); a
        // generated one is drawn again until unused — the user never sees « déjà utilisée » for a code he never typed
        String sku = Product.normalizeSku(dto.sku()); // P07 decision 3: free text, trimmed, upper-cased; blank = none
        if (sku != null) {
            validateSkuUniqueness(sku);
        } else {
            sku = unusedGeneratedSku();
        }

        // Create product with defaults
        var now = Instant.now();
        var product = new Product(
            dto.clientId() != null ? dto.clientId() : UUID.randomUUID(),
            dto.name().trim(),
            dto.description(),
            sku,
            dto.categoryId(),
            dto.price(),
            dto.buyPrice(),
            dto.transportCost() != null ? dto.transportCost() : 0,
            tracked ? dto.stockQuantity() : null, // 17.12: legacy stock column never set for an untracked product
            false, // archived = false (default)
            "DRAFT".equalsIgnoreCase(dto.status()) ? ProductStatus.DRAFT : ProductStatus.ACTIVE,
            dto.minimumThreshold() != null ? dto.minimumThreshold() : 0,
            tracked, // Story 17.12 — default tracked
            barcode, // Story 20.1 — the product key is derived from the name and this barcode
            dto.price() != null, // Story 20.1 — a price typed by a person (REST, sync, CSV)
            null, // not merged
            now, // createdAt
            now  // updatedAt
        );

        // Save product
        var saved = productRepository.save(product);

        // Publish domain event for audit trail
        String tenantId = TenantContext.getCurrentTenant();
        eventPublisher.publishEvent(new ProductCreatedEvent(
            saved.getId(),
            saved.getName(),
            saved.getSku(),
            tenantId,
            dto.actorId(),
            dto.actorRole(),
            dto.actorName(),
            dto.storeName(),
            Instant.now()
        ));
        
        return saved;
    }

    // ── Private helper methods ────────────────────────────────────────────

    private void validateInput(CreateProductDto dto) {
        if (dto.name() == null || dto.name().trim().isEmpty()) {
            throw new IllegalArgumentException("Product name cannot be null or empty");
        }
    }

    /** P05 (K12): malformed → French 422 (never a 500); used by another product → names that product. */
    private void validateSkuUniqueness(String sku) {
        ProductReferenceRules.requireValidFormat(sku);
        ProductReferenceRules.requireUnused(productRepository, sku, null);
    }

    /** A generated reference no product holds (36^6 codes: a draw collides only very rarely; bounded retries). */
    private String unusedGeneratedSku() {
        for (int attempt = 0; attempt < 10; attempt++) {
            String candidate = generateSku();
            if (productRepository.findBySku(candidate).isEmpty()) {
                return candidate;
            }
        }
        throw new DomainException(ErrorCode.INTERNAL_ERROR, "Impossible de générer une référence libre");
    }

    private String generateSku() {
        // Generate KEV- + 6 random alphanumeric characters (uppercase)
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        StringBuilder sb = new StringBuilder("KEV-");
        
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 6; i++) {
            sb.append(chars.charAt(random.nextInt(chars.length())));
        }
        
        return sb.toString();
    }
}