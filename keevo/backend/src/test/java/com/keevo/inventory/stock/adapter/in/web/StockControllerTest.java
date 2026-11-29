package com.keevo.inventory.stock.adapter.in.web;

import com.keevo.catalog.product.adapter.in.api.CatalogProductApiTestSupport;
import com.keevo.catalog.product.domain.entity.Product;
import com.keevo.catalog.product.domain.entity.ProductStatus;
import com.keevo.inventory.stock.application.usecase.*;
import com.keevo.inventory.stock.domain.entity.MovementType;
import com.keevo.inventory.stock.domain.entity.StockLevel;
import com.keevo.inventory.stock.domain.entity.StockMovement;
import com.keevo.shared.infrastructure.web.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * StockControllerTest — unit tests for StockController REST endpoints.
 * Uses standaloneSetup (no Spring context).
 * Story 2.3.
 */
@ExtendWith(MockitoExtension.class)
class StockControllerTest {

    // 12.2e: the catalog / crm / inventory / commerce API adapters require an explicit, current tenant schema
    @org.junit.jupiter.api.BeforeEach
    void bindTenantContext12e() {
        com.keevo.shared.infrastructure.persistence.TenantContext.setCurrentTenant("kv_test01");
    }

    @org.junit.jupiter.api.AfterEach
    void clearTenantContext12e() {
        com.keevo.shared.infrastructure.persistence.TenantContext.clear();
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Mock private GetCurrentStockUseCase getCurrentStockUseCase;
    @Mock private RecordStockEntryUseCase recordStockEntryUseCase;
    @Mock private AdjustStockUseCase adjustStockUseCase;
    @Mock private SetStockThresholdUseCase setStockThresholdUseCase;
    @Mock private GetStockMovementHistoryUseCase getStockMovementHistoryUseCase;

    @Mock private com.keevo.shared.infrastructure.security.PurchasePriceVisibility purchasePrices; // 16.13 reprise

    @InjectMocks private StockController stockController;

    private MockMvc mockMvc;
    private UUID productId;
    private UUID storeId;
    private UUID actorId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(stockController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();

        productId = UUID.randomUUID();
        storeId   = UUID.randomUUID();
        actorId   = UUID.randomUUID();

        // Wire SecurityContext so actorIdFromContext() works
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(actorId, null, List.of(new SimpleGrantedAuthority("ROLE_OWNER"))));
        org.mockito.Mockito.lenient().when(purchasePrices.currentActorCanView()).thenReturn(true);
    }

    private void authenticateAsEmployee(UUID storeId) {
        var auth = new UsernamePasswordAuthenticationToken(
                actorId, null,
                List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE")));
        auth.setDetails(new com.keevo.shared.infrastructure.security.AuthDetails("Loïc", storeId));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    // ── helpers ──────────────────────────────────────────────────────

    private Product sampleProduct() {
        return new Product(
            productId, "Test Product", null, "KEV-TST001",
            UUID.randomUUID(), 1000, 500, 0, null,
            false, ProductStatus.ACTIVE, 5,
            Instant.now(), Instant.now());
    }

    private StockLevel sampleLevel() {
        return new StockLevel(UUID.randomUUID(), productId, null, storeId, 10, Instant.now());
    }

    private StockMovement sampleMovement(MovementType type) {
        return new StockMovement(
            UUID.randomUUID(), productId, null, storeId,
            type, 0, 10, 10, actorId, null, Instant.now());
    }

    // ── GET /stock ────────────────────────────────────────────────────

    @Test
    void get_current_stock_should_return_200() throws Exception {
        var snapshot = new GetCurrentStockUseCase.StockSnapshot(
            CatalogProductApiTestSupport.view(sampleProduct()), List.of(sampleLevel()));
        when(getCurrentStockUseCase.execute(eq(productId), any())).thenReturn(snapshot);

        mockMvc.perform(get("/api/v1/products/{id}/stock", productId))
            .andExpect(status().isOk());
    }

    // ── POST /stock/entry ─────────────────────────────────────────────

    @Test
    void record_stock_entry_should_return_201() throws Exception {
        when(recordStockEntryUseCase.execute(any(), any(), any(), anyInt(), any(), any()))
            .thenReturn(sampleMovement(MovementType.STOCK_ENTRY));

        String body = """
            {
                "storeId": "%s",
                "quantity": 10,
                "notes": "reception"
            }""".formatted(storeId);

        mockMvc.perform(post("/api/v1/products/{id}/stock/entry", productId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isCreated());
    }

    // ── POST /stock/adjust ────────────────────────────────────────────

    @Test
    void adjust_stock_should_return_201() throws Exception {
        when(adjustStockUseCase.execute(any(), any(), any(), anyInt(), any(), any()))
            .thenReturn(sampleMovement(MovementType.ADJUSTMENT));

        String body = """
            {
                "storeId": "%s",
                "newQuantity": 15,
                "notes": "inventaire"
            }""".formatted(storeId);

        mockMvc.perform(post("/api/v1/products/{id}/stock/adjust", productId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isCreated());
    }

    // ── PATCH /threshold ──────────────────────────────────────────────

    @Test
    void set_threshold_should_return_200() throws Exception {
        when(setStockThresholdUseCase.execute(eq(productId), anyInt(), any()))
            .thenReturn(CatalogProductApiTestSupport.view(sampleProduct()));

        String body = """
            { "minimumThreshold": 5 }""";

        mockMvc.perform(patch("/api/v1/products/{id}/threshold", productId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isOk());
    }

    // ── GET /stock/history ────────────────────────────────────────────

    @Test
    void get_history_should_return_200() throws Exception {
        var page = new PageImpl<>(List.of(sampleMovement(MovementType.STOCK_ENTRY)), PageRequest.of(0, 20), 1);
        when(getStockMovementHistoryUseCase.execute(any(), any(), any(), any(), any(), anyInt(), anyInt()))
            .thenReturn(page);

        mockMvc.perform(get("/api/v1/products/{id}/stock/history", productId))
            .andExpect(status().isOk());
    }

    @Test
    void p07_history_carriesTheCounterpartStoreName() throws Exception {
        UUID dest = UUID.randomUUID();
        var transfer = new StockMovement(UUID.randomUUID(), productId, null, storeId, MovementType.TRANSFER_OUT,
                10, -3, 7, actorId, null, java.time.Instant.now(), dest);
        when(getStockMovementHistoryUseCase.execute(any(), any(), any(), any(), any(), anyInt(), anyInt()))
            .thenReturn(new PageImpl<>(List.of(transfer), PageRequest.of(0, 20), 1));
        var names = new com.keevo.inventory.stock.domain.port.out.InventoryNamesPort() {
            @Override
            public java.util.Map<UUID, String> productNames(java.util.Collection<UUID> ids) {
                return java.util.Map.of();
            }

            @Override
            public java.util.Map<UUID, String> storeNames(java.util.Collection<UUID> ids) {
                return java.util.Map.of(dest, "Boutique Akwa");
            }
        };
        var controller = new StockController(getCurrentStockUseCase, recordStockEntryUseCase, adjustStockUseCase,
                setStockThresholdUseCase, getStockMovementHistoryUseCase, null, purchasePrices, names);
        var mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(new GlobalExceptionHandler()).build();

        mvc.perform(get("/api/v1/products/{id}/stock/history", productId))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].counterpartStoreId").value(dest.toString()))
            .andExpect(jsonPath("$.data.content[0].counterpartStoreName").value("Boutique Akwa"));
    }

    @Test
    void get_history_with_all_filters_should_return_200() throws Exception {
        var page = new PageImpl<>(List.of(sampleMovement(MovementType.ADJUSTMENT)), PageRequest.of(0, 10), 1);
        when(getStockMovementHistoryUseCase.execute(any(), any(), any(), any(), any(), anyInt(), anyInt()))
            .thenReturn(page);

        mockMvc.perform(get("/api/v1/products/{id}/stock/history", productId)
                .param("type", "ADJUSTMENT")
                .param("from", "2026-01-01T00:00:00Z")
                .param("to",   "2026-03-01T00:00:00Z")
                .param("storeId", storeId.toString())
                .param("page", "0")
                .param("size", "10"))
            .andExpect(status().isOk());
    }

    // ── Story 12.6 — EMPLOYEE store scope (FR36) ──────────────────────

    @Test
    void record_stock_entry_employeeOwnStore_returns201() throws Exception {
        authenticateAsEmployee(storeId);
        when(recordStockEntryUseCase.execute(any(), any(), any(), anyInt(), any(), any()))
            .thenReturn(sampleMovement(MovementType.STOCK_ENTRY));

        String body = """
            {
                "storeId": "%s",
                "quantity": 10,
                "notes": "reception"
            }""".formatted(storeId);

        mockMvc.perform(post("/api/v1/products/{id}/stock/entry", productId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isCreated());
    }

    @Test
    void record_stock_entry_employeeOtherStore_returns403() throws Exception {
        UUID otherStoreId = UUID.randomUUID();
        authenticateAsEmployee(storeId);

        String body = """
            {
                "storeId": "%s",
                "quantity": 10,
                "notes": "reception"
            }""".formatted(otherStoreId);

        mockMvc.perform(post("/api/v1/products/{id}/stock/entry", productId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isForbidden());

        verify(recordStockEntryUseCase, never()).execute(any(), any(), any(), anyInt(), any(), any());
    }

    @Test
    void adjust_stock_employeeOwnStore_returns201() throws Exception {
        authenticateAsEmployee(storeId);
        when(adjustStockUseCase.execute(any(), any(), any(), anyInt(), any(), any()))
            .thenReturn(sampleMovement(MovementType.ADJUSTMENT));

        String body = """
            {
                "storeId": "%s",
                "newQuantity": 15,
                "notes": "inventaire"
            }""".formatted(storeId);

        mockMvc.perform(post("/api/v1/products/{id}/stock/adjust", productId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isCreated());
    }

    @Test
    void adjust_stock_employeeOtherStore_returns403() throws Exception {
        UUID otherStoreId = UUID.randomUUID();
        authenticateAsEmployee(storeId);

        String body = """
            {
                "storeId": "%s",
                "newQuantity": 15,
                "notes": "inventaire"
            }""".formatted(otherStoreId);

        mockMvc.perform(post("/api/v1/products/{id}/stock/adjust", productId)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isForbidden());

        verify(adjustStockUseCase, never()).execute(any(), any(), any(), anyInt(), any(), any());
    }

    // ── Story 16.13 (reprise 10/11/2026) — store scope of the reads, masked purchase price ──────────────

    @Test
    void get_current_stock_member_passesOwnStoreScope() throws Exception {
        authenticateAsEmployee(storeId);
        var snapshot = new GetCurrentStockUseCase.StockSnapshot(
            CatalogProductApiTestSupport.view(sampleProduct()), List.of(sampleLevel()));
        when(getCurrentStockUseCase.execute(productId,
                com.keevo.inventory.stock.domain.model.StockReadScope.store(storeId))).thenReturn(snapshot);

        mockMvc.perform(get("/api/v1/products/{id}/stock", productId)).andExpect(status().isOk());
    }

    @Test
    void get_history_member_otherStore_403_ownStoreByDefault() throws Exception {
        authenticateAsEmployee(storeId);
        mockMvc.perform(get("/api/v1/products/{id}/stock/history", productId)
                .param("storeId", UUID.randomUUID().toString()))
            .andExpect(status().isForbidden());

        var page = new PageImpl<>(List.of(sampleMovement(MovementType.STOCK_ENTRY)), PageRequest.of(0, 20), 1);
        when(getStockMovementHistoryUseCase.execute(any(), any(), any(), any(), eq(storeId), anyInt(), anyInt()))
            .thenReturn(page);
        mockMvc.perform(get("/api/v1/products/{id}/stock/history", productId)).andExpect(status().isOk());
    }

    @Test
    void set_threshold_withoutPermission_masksPurchasePrice() throws Exception {
        when(purchasePrices.currentActorCanView()).thenReturn(false);
        when(setStockThresholdUseCase.execute(eq(productId), anyInt(), any()))
            .thenReturn(CatalogProductApiTestSupport.view(sampleProduct()));

        mockMvc.perform(patch("/api/v1/products/{id}/threshold", productId)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{ \"minimumThreshold\": 5 }"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.buyPrice").value(org.hamcrest.Matchers.nullValue()))
            .andExpect(jsonPath("$.data.price").value(1000));
    }
}
