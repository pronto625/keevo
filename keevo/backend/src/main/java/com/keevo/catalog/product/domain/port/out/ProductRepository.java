package com.keevo.catalog.product.domain.port.out;

import com.keevo.catalog.product.domain.entity.Product;

import java.util.UUID;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Product Repository Port (Hexagonal Architecture)
 * 
 * Defines contract for product persistence operations.
 * Implementation will handle tenant isolation via TenantContext.
 * 
 * Methods:
 * - save(Product) - persists new or updated product
 * - findById(UUID) - retrieves product by ID
 * - findAll() - retrieves all products (including archived) 
 * - findAllActive() - retrieves only non-archived products
 * - findBySku(String) - retrieves product by unique SKU
 * - archive(UUID) - soft delete (sets archived=true)
 */
public interface ProductRepository {
    
    /**
     * Saves a product (create or update)
     * 
     * @param product the product to save
     * @return the saved product with potentially updated fields
     */
    Product save(Product product);
    
    /**
     * Finds a product by its ID
     * 
     * @param id the product ID
     * @return Optional containing the product if found, empty otherwise
     */
    Optional<Product> findById(UUID id);
    
    /**
     * Finds all products (including archived ones)
     * 
     * @return list of all products in current tenant
     */
    List<Product> findAll();
    
    /**
     * Finds all active (non-archived) products
     * 
     * @return list of active products in current tenant
     */
    List<Product> findAllActive();

    /**
     * Story P04 (parité V1) — archived products that were not merged into another one (a merged product is
     * redirected, never restored), newest change first — P04 review: at most {@code limit} of them.
     */
    List<Product> findAllArchivedUnmerged(int limit);

    /** Story 21.8 — at most {@code limit} non-archived products matching {@code search} ({@code null} = all), by name. */
    List<Product> searchActive(String search, int limit);
    
    /**
     * Finds a product by its unique SKU
     * 
     * @param sku the product SKU
     * @return Optional containing the product if found, empty otherwise
     */
    Optional<Product> findBySku(String sku);

    /**
     * Returns true if a product with the given name exists for this tenant,
     * regardless of status (DRAFT or ACTIVE). Case-insensitive, trimmed.
     * Used to enforce the no-duplicate name invariant (AC8 — Story 2.4).
     */
    boolean existsByName(String name);

    /** Case-insensitive, trimmed lookup by name — same key as {@link #existsByName}. */
    Optional<Product> findByName(String name);

    /**
     * Archives a product (soft delete)
     * Sets archived=true without physically removing the data.
     *
     * @param id the product ID to archive
     */
    void archive(UUID id);

    /**
     * Unarchives a product (restores from soft delete)
     * Sets archived=false to restore the product.
     *
     * @param id the product ID to unarchive
     */
    void unarchive(UUID id);

    /**
     * Find products by a list of IDs (used by FullScopeResolver to enrich StockLevel data).
     * Story 6.2.
     */
    List<Product> findAllByIds(List<UUID> ids);

    /**
     * Find active products belonging to any of the given category IDs (PartialScopeResolver).
     * Story 6.2.
     */
    List<Product> findByCategoryIds(List<UUID> categoryIds);

    /**
     * Find photo URLs for products by IDs (inventory counting enrichment).
     * Story 6.2.
     */
    Map<UUID, String> findPhotoUrlsByIds(List<UUID> ids);

    /** Current photo URL of a product, empty when it has none (or does not exist). */
    Optional<String> findPhotoUrl(UUID id);

    /**
     * Sets ({@code photoUrl} non-null) or clears the product photo URL and bumps
     * {@code updatedAt} so the sync pull delivers it. Returns {@code false} when no such product.
     */
    boolean updatePhotoUrl(UUID id, String photoUrl, java.time.Instant updatedAt);

    /**
     * Story 17.12 — sets the stock tracking only if it differs (conditional update, safe under concurrency).
     *
     * @return {@code true} when this call changed it
     */
    boolean updateTrackStock(UUID id, boolean tracked, java.time.Instant updatedAt);

    // ── Story 20.1 — merge, redirection, barcode lookup ─────────────────────────────────────────

    /** The products of these ids, locked for update in id order (missing ids are absent). */
    List<Product> lockForMerge(java.util.Collection<UUID> ids);

    /** Archives the source and points it at the target ({@code updated_at} bumped). */
    void markMerged(UUID sourceId, UUID targetId, java.time.Instant now);

    /** Re-points every product merged into {@code fromId} to {@code toId}; returns how many moved. */
    int repointMerged(UUID fromId, UUID toId, java.time.Instant now);

    /** Sets the barcode (and its recomputed key) of a product. */
    void updateBarcode(UUID id, String barcode, String productKey, java.time.Instant now);

    /** merged id → target id, for the given ids that were merged (one query). */
    Map<UUID, UUID> findMergeTargets(java.util.Collection<UUID> ids);

    /** Products whose barcode is {@code code} or whose key is {@code key}, direct and visible ones first. */
    List<Product> findByBarcodeOrKey(String code, String key, int limit);

    /**
     * Story 22.19 (D11) — the legacy counter of a tracked product set to {@code total} when it differs
     * ({@code updated_at} is left alone: it drives the sync conflict rules); false when nothing changed.
     */
    boolean updateStockQuantity(UUID id, int total);
}
