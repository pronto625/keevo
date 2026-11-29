package com.keevo.commerce.sale.adapter.out.persistence.impl;

import com.keevo.commerce.sale.adapter.out.persistence.entity.SaleItemJpaEntity;
import com.keevo.commerce.sale.adapter.out.persistence.entity.SaleJpaEntity;
import com.keevo.commerce.sale.adapter.out.persistence.jpa.SaleSpringRepository;
import com.keevo.commerce.sale.domain.model.*;
import com.keevo.shared.event.catalog.sale.*;
import com.keevo.commerce.api.*;
import com.keevo.commerce.sale.domain.port.out.SaleRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Component
public class SaleRepositoryAdapter implements SaleRepository {

    private final SaleSpringRepository springRepository;

    public SaleRepositoryAdapter(SaleSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public void save(Sale sale) {
        SaleJpaEntity entity = toJpaEntity(sale);
        // Story v1s-13-10: flush now so a stale version fails inside the calling service
        // (ObjectOptimisticLockingFailureException → 409) rather than at commit.
        springRepository.saveAndFlush(entity);
    }

    @Override
    public boolean existsById(UUID saleId) {
        return springRepository.existsById(saleId);
    }

    @Override
    public Optional<Sale> findById(UUID saleId) {
        return springRepository.findByIdWithItems(saleId).map(this::toDomain);
    }

    // ── Mapping ───────────────────────────────────────────────

    private SaleJpaEntity toJpaEntity(Sale sale) {
        var entity = new SaleJpaEntity();
        entity.setId(sale.getId());
        entity.setStoreId(sale.getStoreId());
        entity.setEmployeeId(sale.getEmployeeId());
        entity.setClientId(sale.getClientId());
        entity.setTotalAmount(sale.getTotalAmount());
        entity.setDiscountAmount(sale.getDiscountAmount());
        entity.setPaymentMode(sale.getPaymentMode().name());
        entity.setMobileMoneyRef(sale.getMobileMoneyRef());
        entity.setStatus(sale.getStatus().name());
        entity.setOccurredAt(sale.getOccurredAt());
        entity.setCreatedAt(sale.getCreatedAt());
        entity.setUpdatedAt(Instant.now());
        entity.setVersion(sale.getVersion());

        var itemEntities = sale.getItems().stream()
                .map(item -> toItemJpaEntity(item, entity))
                .toList();
        entity.setItems(new java.util.ArrayList<>(itemEntities));
        return entity;
    }

    private SaleItemJpaEntity toItemJpaEntity(SaleItem item, SaleJpaEntity saleEntity) {
        var entity = new SaleItemJpaEntity();
        entity.setId(item.getId());
        entity.setSale(saleEntity);
        entity.setProductId(item.getProductId());
        entity.setVariantId(item.getVariantId());
        entity.setProductName(item.getProductName());
        entity.setCatalogueUnitPrice(item.getCatalogueUnitPrice());
        entity.setAppliedUnitPrice(item.getAppliedUnitPrice());
        entity.setQuantity(item.getQuantity());
        entity.setSubtotal(item.getSubtotal());
        entity.setCreatedAt(saleEntity.getCreatedAt());
        return entity;
    }

    private Sale toDomain(SaleJpaEntity entity) {
        var items = entity.getItems().stream()
                .map(this::toItemDomain)
                .toList();
        return new Sale(
                entity.getId(),
                entity.getStoreId(),
                entity.getEmployeeId(),
                entity.getClientId(),
                PaymentMode.valueOf(entity.getPaymentMode()),
                entity.getTotalAmount(),
                entity.getDiscountAmount(),
                SaleStatus.valueOf(entity.getStatus()),
                entity.getOccurredAt(),
                entity.getCreatedAt(),
                items,
                entity.getVersion(),
                entity.getMobileMoneyRef()
        );
    }

    private SaleItem toItemDomain(SaleItemJpaEntity entity) {
        return new SaleItem(
                entity.getId(),
                entity.getSale().getId(),
                entity.getProductId(),
                entity.getVariantId(),
                entity.getProductName(),
                entity.getCatalogueUnitPrice(),
                entity.getAppliedUnitPrice(),
                entity.getQuantity()
        );
    }

    @Override
    public List<Sale> findPendingByProductId(UUID productId) {
        return springRepository.findPendingByProductId(productId).stream()
                .map(this::toDomain)
                .toList();
    }

    @Override
    public List<Sale> findByStatus(SaleStatus status) {
        return springRepository.findByStatus(status.name()).stream()
                .map(this::toDomain)
                .toList();
    }

        @Override
        public List<Sale> findByStoreIdAndStatus(UUID storeId, SaleStatus status) {
            return springRepository.findByStoreIdAndStatus(storeId, status.name()).stream()
                    .map(this::toDomain)
                    .toList();
        }

    @Override
    public void updateStatus(UUID saleId, SaleStatus newStatus) {
        springRepository.findById(saleId).ifPresent(entity -> {
            entity.setStatus(newStatus.name());
            entity.setUpdatedAt(Instant.now());
            springRepository.save(entity);
        });
    }

    @Override
    public boolean updateStatusIfCurrent(UUID saleId, SaleStatus expected, SaleStatus newStatus) {
        return springRepository.updateStatusIfCurrent(
                saleId, expected.name(), newStatus.name(), Instant.now()) == 1;
    }

    @Override
    public boolean updateStatusIfCurrent(UUID saleId, SaleStatus expected, long expectedVersion,
                                         SaleStatus newStatus) {
        return springRepository.updateStatusIfCurrentAndVersion(
                saleId, expected.name(), expectedVersion, newStatus.name(), Instant.now()) == 1;
    }

    @Override
    public void remapItemProductIds(UUID saleId, Map<UUID, UUID> remappings) {
        springRepository.findById(saleId).ifPresent(entity -> {
            for (SaleItemJpaEntity item : entity.getItems()) {
                UUID newId = remappings.get(item.getProductId());
                if (newId != null) {
                    item.setProductId(newId);
                }
            }
            entity.setUpdatedAt(Instant.now());
            springRepository.save(entity);
        });
    }

    // ── Story 4.4 — Sales History queries ─────────────────────────────────────

    @Override
    public Page<Sale> findByStoreIdAndEmployeeIdAndDateRange(UUID storeId, UUID employeeId,
                                                              Instant from, Instant to, Pageable pageable) {
        return springRepository.findByStoreIdAndEmployeeIdAndOccurredAtBetween(
                storeId, employeeId, from, to, pageable
        ).map(this::toDomain);
    }

    @Override
    public Page<Sale> findByStoreIdAndDateRange(UUID storeId, Instant from, Instant to, Pageable pageable) {
        return springRepository.findByStoreIdAndOccurredAtBetween(storeId, from, to, pageable)
                .map(this::toDomain);
    }

    @Override
    public List<Sale> findForClosure(UUID storeId, ClosureWindow window) {
        return springRepository.findForClosure(storeId, window.start(), window.end(),
                        window.lateFrom(), window.receivedUntil())
                .stream().map(this::toDomain).toList();
    }

    @Override
    public java.util.Optional<Instant> findEarliestCountedForClosure(UUID storeId, ClosureWindow window) {
        // two bounded index ranges (window on occurred_at, late sales on created_at) instead of one OR that cannot bound
        // the scan; the least of both
        Instant inWindow = springRepository.findEarliestInWindowForClosure(storeId, window.start(), window.end(),
                window.receivedUntil());
        Instant late = window.lateFrom().equals(ClosureWindow.NEVER) ? null
                : springRepository.findEarliestLateForClosure(storeId, window.end(), window.lateFrom(),
                        window.receivedUntil());
        if (inWindow == null) return java.util.Optional.ofNullable(late);
        if (late == null) return java.util.Optional.of(inWindow);
        return java.util.Optional.of(late.isBefore(inWindow) ? late : inWindow);
    }

    @Override
    public List<ClosureTopProduct> findTopProductsForClosure(UUID storeId, ClosureWindow window, int limit) {
        return springRepository.findTopProductsForClosure(storeId, window.start(), window.end(), window.lateFrom(),
                        window.receivedUntil(), limit).stream()
                .map(r -> new ClosureTopProduct((String) r[0], ((Number) r[1]).intValue(), ((Number) r[2]).longValue()))
                .toList();
    }

    @Override
    public Page<Sale> findByStoreIdAndDateRangeAndStatus(UUID storeId, Instant from, Instant to,
                                                          SaleStatus status, Pageable pageable) {
        return springRepository.findByStoreIdAndOccurredAtBetweenAndStatus(
                storeId, from, to, status.name(), pageable
        ).map(this::toDomain);
    }

    @Override
    public boolean existsByStoreIdAndDateRangeAndStatus(UUID storeId, Instant from, Instant to,
                                                         SaleStatus status) {
        return springRepository.existsByStoreIdAndOccurredAtBetweenAndStatus(
                storeId, from, to, status.name()
        );
    }
}
