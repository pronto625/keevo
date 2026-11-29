package com.keevo.commerce.sale.adapter.out.persistence.jpa;

import com.keevo.commerce.sale.adapter.out.persistence.entity.SaleJpaEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SaleSpringRepository extends JpaRepository<SaleJpaEntity, UUID> {

    /**
     * Loads a sale with its items in a single JOIN FETCH query.
     * Use this instead of findById() whenever items need to be mapped to the domain model.
     */
        /**
         * AC4 fix: DISTINCT prevents IncorrectResultSizeDataAccessException when a sale has
         * multiple items (JOIN FETCH creates N rows, DISTINCT collapses them to 1 entity).
         */
        @Query("SELECT DISTINCT s FROM SaleJpaEntity s LEFT JOIN FETCH s.items WHERE s.id = :id")
        Optional<SaleJpaEntity> findByIdWithItems(@Param("id") UUID id);

        @Query("SELECT DISTINCT s FROM SaleJpaEntity s JOIN s.items i WHERE s.status = 'PENDING_VALIDATION' AND i.productId = :productId")
    List<SaleJpaEntity> findPendingByProductId(@Param("productId") UUID productId);

    List<SaleJpaEntity> findByStatus(String status);

        /**
         * AC5: EMPLOYEE-scoped pending sales — filter by store and status.
         * Story 11.5: items fetched in the same statement (no lazy N+1); DISTINCT collapses the
         * per-item fan-out to one entity per sale, like {@link #findByIdWithItems}. Oldest sale first.
         */
        @Query("SELECT DISTINCT s FROM SaleJpaEntity s LEFT JOIN FETCH s.items "
                + "WHERE s.storeId = :storeId AND s.status = :status ORDER BY s.occurredAt, s.id")
        List<SaleJpaEntity> findByStoreIdAndStatus(@Param("storeId") UUID storeId, @Param("status") String status);

    // ── Story 4.4 — Sales History queries ─────────────────────────────────────

    /**
     * Find sales for a store and employee within a date range.
     * Uses occurredAt (business date) for filtering.
     */
    Page<SaleJpaEntity> findByStoreIdAndEmployeeIdAndOccurredAtBetween(
            UUID storeId, UUID employeeId, Instant from, Instant to, Pageable pageable);

    /**
     * Find all sales for a store within a date range.
     */
    Page<SaleJpaEntity> findByStoreIdAndOccurredAtBetween(
            UUID storeId, Instant from, Instant to, Pageable pageable);

    /**
     * Sales covered by a day closure — see {@link com.keevo.commerce.api.ClosureWindow}.
     */
    @Query("SELECT s FROM SaleJpaEntity s WHERE s.storeId = :storeId " +
           "AND s.occurredAt <= :end AND s.createdAt <= :receivedUntil " +
           "AND (s.occurredAt >= :start OR s.createdAt > :lateFrom)")
    List<SaleJpaEntity> findForClosure(@Param("storeId") UUID storeId,
                                       @Param("start") Instant start,
                                       @Param("end") Instant end,
                                       @Param("lateFrom") Instant lateFrom,
                                       @Param("receivedUntil") Instant receivedUntil);

    /**
     * P07 (C-10 / PIL-07) — best sellers of a closure made before P07 (newer ones store theirs): its COMPLETED sales
     * (same window as {@link #findForClosure}, as the UNION of its two bounded arms — window on occurred_at, late
     * sales on created_at — instead of an OR that cannot bound the scan), items with a product aggregated per product
     * (units, revenue), most units first. Name = the catalogue name, else the latest line name.
     */
    @Query(value = "WITH covered AS ("
            + "SELECT s.id FROM sales s WHERE s.store_id = :storeId AND s.status = 'COMPLETED' "
            + "AND s.occurred_at >= :start AND s.occurred_at <= :end AND s.created_at <= :receivedUntil "
            + "UNION SELECT s.id FROM sales s WHERE s.store_id = :storeId AND s.status = 'COMPLETED' "
            + "AND s.created_at > :lateFrom AND s.created_at <= :receivedUntil AND s.occurred_at <= :end) "
            + "SELECT COALESCE(MAX(p.name), (ARRAY_AGG(si.product_name ORDER BY si.created_at DESC))[1]) AS name, "
            + "CAST(SUM(si.quantity) AS integer) AS units, CAST(SUM(si.subtotal) AS bigint) AS revenue "
            + "FROM covered c JOIN sale_items si ON si.sale_id = c.id LEFT JOIN products p ON p.id = si.product_id "
            + "WHERE si.product_id IS NOT NULL "
            + "GROUP BY si.product_id ORDER BY units DESC, revenue DESC, si.product_id LIMIT :limit",
            nativeQuery = true)
    List<Object[]> findTopProductsForClosure(@Param("storeId") UUID storeId,
                                             @Param("start") Instant start,
                                             @Param("end") Instant end,
                                             @Param("lateFrom") Instant lateFrom,
                                             @Param("receivedUntil") Instant receivedUntil,
                                             @Param("limit") int limit);


    /**
     * P05 (K18) — earliest sale time a day closure counts, window branch: a range on {@code (store_id, occurred_at)}
     * (not cancelled). The late branch is {@link #findEarliestLateForClosure}; the closure takes the least of both.
     */
    @Query("SELECT MIN(s.occurredAt) FROM SaleJpaEntity s WHERE s.storeId = :storeId " +
           "AND s.status <> 'CANCELLED' " +
           "AND s.occurredAt >= :start AND s.occurredAt <= :end AND s.createdAt <= :receivedUntil")
    Instant findEarliestInWindowForClosure(@Param("storeId") UUID storeId,
                                           @Param("start") Instant start,
                                           @Param("end") Instant end,
                                           @Param("receivedUntil") Instant receivedUntil);

    /** P05 (K18) — late branch: sales received after {@code lateFrom}, a range on {@code (store_id, created_at)}. */
    @Query("SELECT MIN(s.occurredAt) FROM SaleJpaEntity s WHERE s.storeId = :storeId " +
           "AND s.status <> 'CANCELLED' " +
           "AND s.createdAt > :lateFrom AND s.createdAt <= :receivedUntil AND s.occurredAt <= :end")
    Instant findEarliestLateForClosure(@Param("storeId") UUID storeId,
                                       @Param("end") Instant end,
                                       @Param("lateFrom") Instant lateFrom,
                                       @Param("receivedUntil") Instant receivedUntil);

    /**
     * Find sales for a store within a date range with a specific status.
     */
    Page<SaleJpaEntity> findByStoreIdAndOccurredAtBetweenAndStatus(
            UUID storeId, Instant from, Instant to, String status, Pageable pageable);

    /**
     * Check if sales exist for a store within a date range with given status.
     */
    boolean existsByStoreIdAndOccurredAtBetweenAndStatus(
            UUID storeId, Instant from, Instant to, String status);

    /**
     * Find all sales for a store within a date range (List version for closure summary).
     */
    List<SaleJpaEntity> findAllByStoreIdAndOccurredAtBetween(UUID storeId, Instant from, Instant to);

    /**
     * Compare-and-set status change in one statement: of two concurrent callers expecting the
     * same status, exactly one gets 1. Bumps updated_at so the delta pull carries the change, and
     * the optimistic-lock version (bulk JPQL bypasses Hibernate versioning — Story v1s-13-10) so a
     * concurrent save of a stale copy fails.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE SaleJpaEntity s SET s.status = :newStatus, s.updatedAt = :now, " +
           "s.version = s.version + 1 " +
           "WHERE s.id = :id AND s.status = :expected")
    int updateStatusIfCurrent(@Param("id") UUID id,
                              @Param("expected") String expected,
                              @Param("newStatus") String newStatus,
                              @Param("now") Instant now);

    /**
     * Story v1s-13-10 — same compare-and-set, also guarded by the optimistic-lock version the
     * caller read: a concurrent correction (status unchanged, version bumped) makes it update 0 rows.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE SaleJpaEntity s SET s.status = :newStatus, s.updatedAt = :now, " +
           "s.version = s.version + 1 " +
           "WHERE s.id = :id AND s.status = :expected AND s.version = :expectedVersion")
    int updateStatusIfCurrentAndVersion(@Param("id") UUID id,
                                        @Param("expected") String expected,
                                        @Param("expectedVersion") long expectedVersion,
                                        @Param("newStatus") String newStatus,
                                        @Param("now") Instant now);
}
