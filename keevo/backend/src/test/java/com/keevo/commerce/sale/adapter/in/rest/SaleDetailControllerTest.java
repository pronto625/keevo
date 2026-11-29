package com.keevo.commerce.sale.adapter.in.rest;

import com.keevo.commerce.sale.domain.model.PaymentMode;
import com.keevo.commerce.sale.domain.model.SaleStatus;
import com.keevo.commerce.sale.adapter.in.SalesReadScope;
import com.keevo.commerce.sale.domain.model.Sale;
import com.keevo.commerce.sale.domain.model.SaleItem;
import com.keevo.commerce.sale.domain.port.in.GetSalesHistoryUseCase;
import com.keevo.commerce.sale.domain.port.out.SaleExtrasPort;
import com.keevo.shared.infrastructure.security.ShippedActorPermissions;
import com.keevo.shared.infrastructure.web.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** P07 (AUD-3) — {@code GET /api/v1/sales/{id}}: one sale, in the history's read scope, else 404 in French. */
class SaleDetailControllerTest {

    private final GetSalesHistoryUseCase sales = mock(GetSalesHistoryUseCase.class);
    private final UUID store = UUID.randomUUID();
    private final UUID seller = UUID.randomUUID();
    private final Instant cancelledAt = Instant.parse("2026-11-28T15:30:00Z");
    private MockMvc mvc;
    private Sale sale;

    @BeforeEach
    void setUp() {
        UUID id = UUID.randomUUID();
        sale = new Sale(id, store, seller, UUID.randomUUID(), PaymentMode.CASH, 4500, 0, SaleStatus.CANCELLED,
                Instant.parse("2026-11-28T09:00:00Z"), Instant.parse("2026-11-28T09:00:00Z"),
                List.of(new SaleItem(UUID.randomUUID(), id, UUID.randomUUID(), null, "Huile Mayor 1L", 1500, 1500, 3)));
        when(sales.findSale(id)).thenReturn(Optional.of(sale));
        SaleExtrasPort extras = ids -> Map.of(id, new SaleExtrasPort.Extras("Marie Ngo", "+237699445577",
                cancelledAt, cancelledAt, "Erreur de saisie"));
        mvc = MockMvcBuilders.standaloneSetup(new SaleDetailController(sales,
                        new SalesReadScope(ShippedActorPermissions.get()), extras))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("owner → 200, the sale with its items, client and cancellation")
    void owner() throws Exception {
        ShippedActorPermissions.authenticate(UUID.randomUUID(), "OWNER", null);
        mvc.perform(get("/api/v1/sales/" + sale.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(sale.getId().toString()))
                .andExpect(jsonPath("$.data.items[0].productName").value("Huile Mayor 1L"))
                .andExpect(jsonPath("$.data.clientName").value("Marie Ngo"))
                .andExpect(jsonPath("$.data.clientPhone").value("+237699445577"))
                .andExpect(jsonPath("$.data.cancelledAt").exists())
                .andExpect(jsonPath("$.data.cancellationReason").value("Erreur de saisie"));
    }

    @Test
    @DisplayName("manager of the sale's store → 200")
    void managerOfTheStore() throws Exception {
        ShippedActorPermissions.authenticate(UUID.randomUUID(), "MANAGER", store);
        mvc.perform(get("/api/v1/sales/" + sale.getId())).andExpect(status().isOk());
    }

    @Test
    @DisplayName("member of another store → 404 « Vente introuvable »")
    void otherStore() throws Exception {
        ShippedActorPermissions.authenticate(UUID.randomUUID(), "MANAGER", UUID.randomUUID());
        mvc.perform(get("/api/v1/sales/" + sale.getId()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("Vente introuvable"));
    }

    @Test
    @DisplayName("employee: his own sale → 200, a colleague's sale → 404")
    void employee() throws Exception {
        ShippedActorPermissions.authenticate(seller, "EMPLOYEE", store);
        mvc.perform(get("/api/v1/sales/" + sale.getId())).andExpect(status().isOk());
        ShippedActorPermissions.authenticate(UUID.randomUUID(), "EMPLOYEE", store);
        mvc.perform(get("/api/v1/sales/" + sale.getId())).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("unknown sale → 404")
    void unknown() throws Exception {
        ShippedActorPermissions.authenticate(UUID.randomUUID(), "OWNER", null);
        mvc.perform(get("/api/v1/sales/" + UUID.randomUUID())).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("review — a sale without store: 404 for a member (manager, viewer), 200 for the owner")
    void saleWithoutStore() throws Exception {
        UUID id = UUID.randomUUID();
        Sale noStore = new Sale(id, null, seller, null, PaymentMode.CASH, 1000, 0, SaleStatus.COMPLETED,
                Instant.now(), Instant.now(), List.of());
        when(sales.findSale(id)).thenReturn(Optional.of(noStore));
        ShippedActorPermissions.authenticate(UUID.randomUUID(), "MANAGER", store);
        mvc.perform(get("/api/v1/sales/" + id)).andExpect(status().isNotFound());
        ShippedActorPermissions.authenticate(UUID.randomUUID(), "VIEWER", store);
        mvc.perform(get("/api/v1/sales/" + id)).andExpect(status().isNotFound());
        ShippedActorPermissions.authenticate(UUID.randomUUID(), "OWNER", null);
        mvc.perform(get("/api/v1/sales/" + id)).andExpect(status().isOk());
    }

    @Test
    @DisplayName("review — viewer of the sale's store → 200, of another store → 404")
    void viewer() throws Exception {
        ShippedActorPermissions.authenticate(UUID.randomUUID(), "VIEWER", store);
        mvc.perform(get("/api/v1/sales/" + sale.getId())).andExpect(status().isOk());
        ShippedActorPermissions.authenticate(UUID.randomUUID(), "VIEWER", UUID.randomUUID());
        mvc.perform(get("/api/v1/sales/" + sale.getId())).andExpect(status().isNotFound());
    }
}
