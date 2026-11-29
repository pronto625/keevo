package com.keevo.commerce.sale.application;

import com.keevo.inventory.api.StockMovementKind;
import com.keevo.inventory.api.StockQueryPort;
import com.keevo.inventory.api.StockCommandPort;
import com.keevo.commerce.sale.application.service.SaleValidationCascadeService;
import com.keevo.commerce.sale.domain.model.*;
import com.keevo.shared.event.catalog.sale.*;
import com.keevo.commerce.api.*;
import com.keevo.commerce.sale.domain.port.out.ProductStatusPort;
import com.keevo.commerce.sale.domain.port.out.SaleRepository;
import com.keevo.shared.infrastructure.persistence.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SaleValidationCascadeServiceTest {

    @Mock private SaleRepository saleRepository;
    @Mock private ProductStatusPort productStatusPort;
    @Mock private StockQueryPort stockQuery;
    @Mock private StockCommandPort stockCommand;
    @Mock private ApplicationEventPublisher eventPublisher;

    private SaleValidationCascadeService service;

    private static final UUID SALE_ID = UUID.randomUUID();
    private static final UUID STORE_ID = UUID.randomUUID();
    private static final UUID ACTOR_ID = UUID.randomUUID();
    private static final UUID PRODUCT_A = UUID.randomUUID();
    private static final UUID PRODUCT_B = UUID.randomUUID();
    private static final UUID CLIENT_ID = UUID.randomUUID();
    private static final Instant NOW = Instant.now();

    @BeforeEach
    void setUp() {
        TenantContext.setCurrentTenant("kv_test");
        service = new SaleValidationCascadeService(
                saleRepository, productStatusPort, stockQuery,
                stockCommand, eventPublisher, new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules());
        // Story v1s-13-10: the cascade claims PENDING_VALIDATION→COMPLETED atomically; default = won.
        lenient().when(saleRepository.updateStatusIfCurrent(
                any(), eq(SaleStatus.PENDING_VALIDATION), eq(SaleStatus.COMPLETED))).thenReturn(true);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    private Sale pendingSaleWith(UUID... productIds) {
        List<SaleItem> items = java.util.Arrays.stream(productIds)
                .map(pid -> new SaleItem(UUID.randomUUID(), SALE_ID, pid, null,
                        "Prod-" + pid.toString().substring(0, 4), 3000, 3000, 1))
                .toList();
        int total = items.stream().mapToInt(SaleItem::getSubtotal).sum();
        return new Sale(SALE_ID, STORE_ID, ACTOR_ID, CLIENT_ID,
                PaymentMode.CASH, total, 0, SaleStatus.PENDING_VALIDATION, NOW, NOW, items);
    }


    @Test
    void onProductActivated_allProductsActive_withStock_validatesSale() {
        Sale pending = pendingSaleWith(PRODUCT_A, PRODUCT_B);
        when(saleRepository.findPendingByProductId(PRODUCT_A)).thenReturn(List.of(pending));
        when(productStatusPort.getProductStatus(PRODUCT_A)).thenReturn("ACTIVE");
        when(productStatusPort.getProductStatus(PRODUCT_B)).thenReturn("ACTIVE");
        when(stockQuery.availableQuantity(TenantContext.getCurrentTenant(), PRODUCT_A, null, STORE_ID)).thenReturn(10);
        when(stockQuery.availableQuantity(TenantContext.getCurrentTenant(), PRODUCT_B, null, STORE_ID)).thenReturn(5);

        service.onProductActivated(PRODUCT_A, ACTOR_ID);

        verify(saleRepository).updateStatusIfCurrent(SALE_ID, SaleStatus.PENDING_VALIDATION, SaleStatus.COMPLETED);
        verify(stockCommand, times(2)).recordMovement(any(), argThat(m -> java.util.Objects.equals(m.storeId(), STORE_ID)
                && java.util.Objects.equals(m.actorId(), ACTOR_ID)
                && m.allowNegative()));

        var eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher, atLeastOnce()).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getAllValues()).anyMatch(e -> e instanceof SaleAutoValidatedEvent);
        assertThat(eventCaptor.getAllValues()).anyMatch(e -> e instanceof SaleCompletedEvent);
        // v1s-18-6: the audit snapshot carries the real items, not a hard-coded "[]"
        SaleCompletedEvent completed = eventCaptor.getAllValues().stream()
                .filter(SaleCompletedEvent.class::isInstance).map(SaleCompletedEvent.class::cast)
                .findFirst().orElseThrow();
        assertThat(completed.getItemsSnapshot())
                .contains(PRODUCT_A.toString())
                .contains(PRODUCT_B.toString());
        // Story 14.4 — the invoice data of the auto-validated sale
        assertThat(completed.getPaymentMode()).isEqualTo("CASH");
        assertThat(completed.getClientId()).isEqualTo(CLIENT_ID);
        assertThat(completed.getLines()).hasSize(2)
                .allSatisfy(l -> assertThat(l.unitPrice()).isEqualTo(3000));
    }

    // Story 17.12 — an untracked item never blocks the cascade (no stock to wait for, none read)
    @Test
    void onProductActivated_untrackedItemWithNoStock_validatesSale() {
        Sale pending = pendingSaleWith(PRODUCT_A, PRODUCT_B);
        when(saleRepository.findPendingByProductId(PRODUCT_A)).thenReturn(List.of(pending));
        when(productStatusPort.getProductStatus(PRODUCT_A)).thenReturn("ACTIVE");
        when(productStatusPort.getProductStatus(PRODUCT_B)).thenReturn("ACTIVE");
        when(stockQuery.availableQuantity(TenantContext.getCurrentTenant(), PRODUCT_A, null, STORE_ID)).thenReturn(4);
        lenient().when(stockQuery.isUntracked(TenantContext.getCurrentTenant(), PRODUCT_B)).thenReturn(true);

        service.onProductActivated(PRODUCT_A, ACTOR_ID);

        verify(saleRepository).updateStatusIfCurrent(SALE_ID, SaleStatus.PENDING_VALIDATION, SaleStatus.COMPLETED);
        verify(stockQuery, never()).availableQuantity(any(), eq(PRODUCT_B), any(), any());
    }

    // 12.2c: the cascade checks the level it decrements — the item's variant — as RecordSaleService.
    private Sale pendingVariantSale(UUID variantId, UUID itemId) {
        var items = List.of(new SaleItem(itemId, SALE_ID, PRODUCT_A, variantId, "Produit A — Rouge", 3000, 3000, 1));
        return new Sale(SALE_ID, STORE_ID, ACTOR_ID, null,
                PaymentMode.CASH, 3000, 0, SaleStatus.PENDING_VALIDATION, NOW, NOW, items);
    }

    @Test
    void onProductActivated_variantItem_withVariantStock_validatesOnTheVariantLevel() {
        UUID variantId = UUID.randomUUID();
        UUID itemId = UUID.randomUUID();
        when(saleRepository.findPendingByProductId(PRODUCT_A)).thenReturn(List.of(pendingVariantSale(variantId, itemId)));
        when(productStatusPort.getProductStatus(PRODUCT_A)).thenReturn("ACTIVE");
        when(stockQuery.availableQuantity(TenantContext.getCurrentTenant(), PRODUCT_A, variantId, STORE_ID)).thenReturn(1);
        lenient().when(stockQuery.availableQuantity(TenantContext.getCurrentTenant(), PRODUCT_A, null, STORE_ID)).thenReturn(0);

        service.onProductActivated(PRODUCT_A, ACTOR_ID);

        verify(stockQuery, never()).availableQuantity(TenantContext.getCurrentTenant(), PRODUCT_A, null, STORE_ID);
        verify(saleRepository).updateStatusIfCurrent(SALE_ID, SaleStatus.PENDING_VALIDATION, SaleStatus.COMPLETED);
        verify(stockCommand).recordMovement(any(), argThat(m -> m.kind() == StockMovementKind.SALE
                && variantId.equals(m.variantId()) && m.quantityChange() == -1 && itemId.equals(m.movementId())));
    }

    @Test
    void onProductActivated_variantItem_withoutVariantStock_saleStaysPending() {
        UUID variantId = UUID.randomUUID();
        when(saleRepository.findPendingByProductId(PRODUCT_A))
                .thenReturn(List.of(pendingVariantSale(variantId, UUID.randomUUID())));
        when(productStatusPort.getProductStatus(PRODUCT_A)).thenReturn("ACTIVE");
        when(stockQuery.availableQuantity(TenantContext.getCurrentTenant(), PRODUCT_A, variantId, STORE_ID)).thenReturn(0);
        lenient().when(stockQuery.availableQuantity(TenantContext.getCurrentTenant(), PRODUCT_A, null, STORE_ID)).thenReturn(5);

        service.onProductActivated(PRODUCT_A, ACTOR_ID);

        verify(saleRepository, never()).updateStatusIfCurrent(any(), any(), any());
        verifyNoInteractions(stockCommand);
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void onProductActivated_someProductsStillDraft_saleStaysPending() {
        Sale pending = pendingSaleWith(PRODUCT_A, PRODUCT_B);
        when(saleRepository.findPendingByProductId(PRODUCT_A)).thenReturn(List.of(pending));
        when(productStatusPort.getProductStatus(PRODUCT_A)).thenReturn("ACTIVE");
        when(productStatusPort.getProductStatus(PRODUCT_B)).thenReturn("DRAFT");

        service.onProductActivated(PRODUCT_A, ACTOR_ID);

        verify(saleRepository, never()).updateStatusIfCurrent(any(), any(), any());
        verifyNoInteractions(stockCommand);
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void onProductActivated_allProductsActive_zeroStock_saleStaysPending() {
        Sale pending = pendingSaleWith(PRODUCT_A);
        when(saleRepository.findPendingByProductId(PRODUCT_A)).thenReturn(List.of(pending));
        when(productStatusPort.getProductStatus(PRODUCT_A)).thenReturn("ACTIVE");
        when(stockQuery.availableQuantity(TenantContext.getCurrentTenant(), PRODUCT_A, null, STORE_ID)).thenReturn(0);

        service.onProductActivated(PRODUCT_A, ACTOR_ID);

        verify(saleRepository, never()).updateStatusIfCurrent(any(), any(), any());
        verifyNoInteractions(stockCommand);
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void onProductActivated_multipleAffectedSales_validatesAll() {
        UUID saleId2 = UUID.randomUUID();
        Sale pending1 = pendingSaleWith(PRODUCT_A);
        Sale pending2 = new Sale(saleId2, STORE_ID, ACTOR_ID, null,
                PaymentMode.CASH, 3000, 0, SaleStatus.PENDING_VALIDATION, NOW, NOW,
                List.of(new SaleItem(UUID.randomUUID(), saleId2, PRODUCT_A, null,
                        "Prod-A", 3000, 3000, 1)));

        when(saleRepository.findPendingByProductId(PRODUCT_A)).thenReturn(List.of(pending1, pending2));
        when(productStatusPort.getProductStatus(PRODUCT_A)).thenReturn("ACTIVE");
        when(stockQuery.availableQuantity(TenantContext.getCurrentTenant(), PRODUCT_A, null, STORE_ID)).thenReturn(20);

        service.onProductActivated(PRODUCT_A, ACTOR_ID);

        verify(saleRepository).updateStatusIfCurrent(SALE_ID, SaleStatus.PENDING_VALIDATION, SaleStatus.COMPLETED);
        verify(saleRepository).updateStatusIfCurrent(saleId2, SaleStatus.PENDING_VALIDATION, SaleStatus.COMPLETED);
    }

    @Test
    void onProductActivated_noAffectedSales_noOp() {
        when(saleRepository.findPendingByProductId(PRODUCT_A)).thenReturn(List.of());

        service.onProductActivated(PRODUCT_A, ACTOR_ID);

        verify(saleRepository, never()).updateStatusIfCurrent(any(), any(), any());
        verify(eventPublisher, never()).publishEvent(any());
    }

    @Test
    void onStockEntry_triggersRecheck_validatesSale() {
        Sale pending = pendingSaleWith(PRODUCT_A);
        when(saleRepository.findPendingByProductId(PRODUCT_A)).thenReturn(List.of(pending));
        when(productStatusPort.getProductStatus(PRODUCT_A)).thenReturn("ACTIVE");
        when(stockQuery.availableQuantity(TenantContext.getCurrentTenant(), PRODUCT_A, null, STORE_ID)).thenReturn(5);

        service.onStockChanged(PRODUCT_A, STORE_ID, ACTOR_ID);

        verify(saleRepository).updateStatusIfCurrent(SALE_ID, SaleStatus.PENDING_VALIDATION, SaleStatus.COMPLETED);
    }

    // ── Story v1s-13-10 ─────────────────────────────────────────────────────

    @Test
    void cascade_saleMovementIdsAreSaleItemIds() {
        Sale pending = pendingSaleWith(PRODUCT_A, PRODUCT_B);
        when(saleRepository.findPendingByProductId(PRODUCT_A)).thenReturn(List.of(pending));
        when(productStatusPort.getProductStatus(any())).thenReturn("ACTIVE");
        when(stockQuery.availableQuantity(any(), any(), isNull(), eq(STORE_ID))).thenReturn(10);

        service.onProductActivated(PRODUCT_A, ACTOR_ID);

        for (SaleItem item : pending.getItems()) {
            verify(stockCommand).recordMovement(any(), argThat(m -> java.util.Objects.equals(m.productId(), item.getProductId())
                && java.util.Objects.equals(m.storeId(), STORE_ID)
                && java.util.Objects.equals(m.kind(), StockMovementKind.SALE)
                && m.quantityChange() == -item.getQuantity()
                && java.util.Objects.equals(m.actorId(), ACTOR_ID)
                && java.util.Objects.equals(m.movementId(), item.getId())
                && m.allowNegative()));
        }
    }

    // Another actor settled the sale between the cascade's read and its claim: skip it —
    // no stock movement, no event, and the activation itself does not fail.
    @Test
    void cascade_lostClaim_skipsSale_noStockNoEvent() {
        Sale pending = pendingSaleWith(PRODUCT_A);
        when(saleRepository.findPendingByProductId(PRODUCT_A)).thenReturn(List.of(pending));
        when(productStatusPort.getProductStatus(PRODUCT_A)).thenReturn("ACTIVE");
        when(stockQuery.availableQuantity(TenantContext.getCurrentTenant(), PRODUCT_A, null, STORE_ID)).thenReturn(10);
        when(saleRepository.updateStatusIfCurrent(SALE_ID, SaleStatus.PENDING_VALIDATION, SaleStatus.COMPLETED))
                .thenReturn(false);

        service.onProductActivated(PRODUCT_A, ACTOR_ID);

        verifyNoInteractions(stockCommand);
        verify(eventPublisher, never()).publishEvent(any());
    }

    // P05 (K10): a partial stock (0 < available < quantity) keeps the sale pending instead of throwing
    // INSUFFICIENT_STOCK inside the product activation (which rolled the promotion back)
    @Test
    void p05_onProductActivated_partialStock_saleStaysPending_noThrow() {
        var items = List.of(new SaleItem(UUID.randomUUID(), SALE_ID, PRODUCT_A, null, "Biscuit", 500, 500, 3));
        Sale pending = new Sale(SALE_ID, STORE_ID, ACTOR_ID, null,
                PaymentMode.CASH, 1500, 0, SaleStatus.PENDING_VALIDATION, NOW, NOW, items);
        when(saleRepository.findPendingByProductId(PRODUCT_A)).thenReturn(List.of(pending));
        when(productStatusPort.getProductStatus(PRODUCT_A)).thenReturn("ACTIVE");
        when(stockQuery.availableQuantity(TenantContext.getCurrentTenant(), PRODUCT_A, null, STORE_ID)).thenReturn(2);

        service.onProductActivated(PRODUCT_A, ACTOR_ID);

        verify(saleRepository, never()).updateStatusIfCurrent(any(), any(), any());
        verifyNoInteractions(stockCommand);
        verify(eventPublisher, never()).publishEvent(any());
    }

    // P05 review: two lines of the same product need their sum — 2 available for 1 + 2 keeps the sale pending
    @Test
    void p05_twoLinesOfTheSameProduct_needTheirSum() {
        var items = List.of(new SaleItem(UUID.randomUUID(), SALE_ID, PRODUCT_A, null, "Biscuit", 500, 500, 1),
                new SaleItem(UUID.randomUUID(), SALE_ID, PRODUCT_A, null, "Biscuit", 450, 450, 2));
        Sale pending = new Sale(SALE_ID, STORE_ID, ACTOR_ID, null,
                PaymentMode.CASH, 1400, 0, SaleStatus.PENDING_VALIDATION, NOW, NOW, items);
        when(saleRepository.findPendingByProductId(PRODUCT_A)).thenReturn(List.of(pending));
        when(productStatusPort.getProductStatus(PRODUCT_A)).thenReturn("ACTIVE");
        when(stockQuery.availableQuantity(TenantContext.getCurrentTenant(), PRODUCT_A, null, STORE_ID)).thenReturn(2);

        service.onProductActivated(PRODUCT_A, ACTOR_ID);

        verify(saleRepository, never()).updateStatusIfCurrent(any(), any(), any());
        verifyNoInteractions(stockCommand);
        // one read for the level, not one per line
        verify(stockQuery, times(1)).availableQuantity(TenantContext.getCurrentTenant(), PRODUCT_A, null, STORE_ID);
    }

    @Test
    void p05_twoLinesOfTheSameProduct_coveredBySum_validates() {
        var items = List.of(new SaleItem(UUID.randomUUID(), SALE_ID, PRODUCT_A, null, "Biscuit", 500, 500, 1),
                new SaleItem(UUID.randomUUID(), SALE_ID, PRODUCT_A, null, "Biscuit", 450, 450, 2));
        Sale pending = new Sale(SALE_ID, STORE_ID, ACTOR_ID, null,
                PaymentMode.CASH, 1400, 0, SaleStatus.PENDING_VALIDATION, NOW, NOW, items);
        when(saleRepository.findPendingByProductId(PRODUCT_A)).thenReturn(List.of(pending));
        when(productStatusPort.getProductStatus(PRODUCT_A)).thenReturn("ACTIVE");
        when(stockQuery.availableQuantity(TenantContext.getCurrentTenant(), PRODUCT_A, null, STORE_ID)).thenReturn(3);

        service.onProductActivated(PRODUCT_A, ACTOR_ID);

        verify(saleRepository).updateStatusIfCurrent(SALE_ID, SaleStatus.PENDING_VALIDATION, SaleStatus.COMPLETED);
        verify(stockCommand, times(2)).recordMovement(any(), any());
    }
}
