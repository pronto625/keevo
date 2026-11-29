package com.keevo.catalog.product.adapter.in.web;

import com.keevo.catalog.api.DraftPendingSaleStores;
import com.keevo.catalog.api.DraftPendingSaleStores.PendingSaleStore;
import com.keevo.catalog.product.application.usecase.ArchiveProductUseCase;
import com.keevo.catalog.product.application.usecase.CreateOrRestoreProductUseCase;
import com.keevo.catalog.product.application.usecase.GetProductPricingUseCase;
import com.keevo.catalog.product.application.usecase.LookupProductByBarcodeUseCase;
import com.keevo.catalog.product.application.usecase.MergeProductsUseCase;
import com.keevo.catalog.product.application.usecase.UpdateProductUseCase;
import com.keevo.catalog.product.domain.entity.Product;
import com.keevo.catalog.product.domain.entity.ProductStatus;
import com.keevo.catalog.product.domain.port.out.ProductRepository;
import com.keevo.crm.api.SupplierQueryPort;
import com.keevo.shared.infrastructure.persistence.TenantContext;
import com.keevo.shared.infrastructure.web.GlobalExceptionHandler;
import com.keevo.store.api.StoreQueryPort;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P05 (K10a) — a draft's pending-sale store on the product answers, one grouped read per page. */
@DisplayName("ProductController — boutique de la vente en attente d'un brouillon (P05 K10a)")
class ProductControllerPendingSaleStoreTest {

    private final ProductRepository repository = mock(ProductRepository.class);
    private final DraftPendingSaleStores port = mock(DraftPendingSaleStores.class);
    private MockMvc mockMvc;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        TenantContext.setCurrentTenant("kv_test01");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(UUID.randomUUID(), null, List.of()));
        var controller = new ProductController(mock(CreateOrRestoreProductUseCase.class),
                mock(UpdateProductUseCase.class), mock(ArchiveProductUseCase.class),
                repository, mock(GetProductPricingUseCase.class), mock(SupplierQueryPort.class),
                mock(StoreQueryPort.class), mock(LookupProductByBarcodeUseCase.class), mock(MergeProductsUseCase.class),
                com.keevo.shared.infrastructure.security.PurchasePriceVisibility.withoutRoleMapping());
        ObjectProvider<DraftPendingSaleStores> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(port);
        controller.setPendingSaleStores(provider);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        when(repository.findPhotoUrlsByIds(any())).thenReturn(Map.of());
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    private static Product product(UUID id, String name, ProductStatus status) {
        return new Product(id, name, null, "KEV-" + name.substring(0, 6).toUpperCase(), null, 500, 0, 0, 0, false,
                status, 0, Instant.now(), Instant.now());
    }

    @Test
    void list_draftSoldInOneStore_carriesThatStore_activeProductsAreNotAsked() throws Exception {
        UUID draft = UUID.randomUUID();
        UUID active = UUID.randomUUID();
        UUID store = UUID.randomUUID();
        when(repository.findAllActive()).thenReturn(List.of(product(draft, "Biscuit", ProductStatus.DRAFT),
                product(active, "Gateau", ProductStatus.ACTIVE)));
        when(port.storesOfPendingSales(eq("kv_test01"), any()))
                .thenReturn(Map.of(draft, new PendingSaleStore(store, "boutique-on-3234")));

        mockMvc.perform(get("/api/v1/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].pendingSaleStoreId").value(store.toString()))
                .andExpect(jsonPath("$.data[0].pendingSaleStoreName").value("boutique-on-3234"))
                .andExpect(jsonPath("$.data[1].pendingSaleStoreId").doesNotExist())
                .andExpect(jsonPath("$.data[1].pendingSaleStoreName").doesNotExist());

        // one call for the page, drafts only (FUS-NFR11: never one read per row)
        verify(port, times(1)).storesOfPendingSales(eq("kv_test01"),
                argThat(ids -> ids.size() == 1 && ids.contains(draft)));
    }

    @Test
    void list_withoutDraft_doesNotQuery() throws Exception {
        when(repository.findAllActive()).thenReturn(List.of(product(UUID.randomUUID(), "Gateau", ProductStatus.ACTIVE)));

        mockMvc.perform(get("/api/v1/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].pendingSaleStoreId").doesNotExist());

        verifyNoInteractions(port);
    }

    @Test
    void get_draft_carriesThePendingSaleStore() throws Exception {
        UUID draft = UUID.randomUUID();
        UUID store = UUID.randomUUID();
        when(repository.findById(draft)).thenReturn(Optional.of(product(draft, "Biscuit", ProductStatus.DRAFT)));
        when(port.storesOfPendingSales(eq("kv_test01"), any()))
                .thenReturn(Map.of(draft, new PendingSaleStore(store, "boutique-on-3234")));

        mockMvc.perform(get("/api/v1/products/{id}", draft))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.pendingSaleStoreId").value(store.toString()))
                .andExpect(jsonPath("$.data.pendingSaleStoreName").value("boutique-on-3234"));
    }
}
