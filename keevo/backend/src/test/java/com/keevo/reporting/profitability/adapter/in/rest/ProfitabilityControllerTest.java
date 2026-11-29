package com.keevo.reporting.profitability.adapter.in.rest;

import com.keevo.reporting.profitability.domain.model.*;
import com.keevo.reporting.profitability.domain.port.in.GetProductProfitabilityUseCase;
import com.keevo.reporting.profitability.domain.port.in.GetProductProfitabilityUseCase.ProfitabilityQuery;
import com.keevo.reporting.profitability.domain.port.in.GetStorePerformanceUseCase;
import com.keevo.shared.domain.exception.DomainException;
import com.keevo.shared.infrastructure.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Task 3.1 — TDD RED: ProfitabilityController tests.
 * Story 7.4.
 */
@ExtendWith(MockitoExtension.class)
class ProfitabilityControllerTest {

    @Mock
    private GetProductProfitabilityUseCase profitabilityUseCase;

    @Mock
    private GetStorePerformanceUseCase storePerformanceUseCase;

    @Mock
    private com.keevo.reporting.profitability.domain.port.in.GetProfitabilitySummaryUseCase summaryUseCase;

    /** 20.9: the summary's default window comes from this clock (Saturday 2026-11-07 WAT). */
    private static final java.time.Clock CLOCK =
            java.time.Clock.fixed(java.time.Instant.parse("2026-11-07T10:00:00Z"), java.time.ZoneOffset.UTC);

    private ProfitabilityController controller;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        controller = new ProfitabilityController(profitabilityUseCase, storePerformanceUseCase, summaryUseCase, CLOCK);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private ProductProfitabilityEntry sampleEntry() {
        return new ProductProfitabilityEntry(
                UUID.randomUUID(), "Produit Test", "Catégorie", 5,
                15000L, 4500L, 10500L, 233.3, false, null
        );
    }

    private ProductProfitabilityDetail sampleDetail() {
        return new ProductProfitabilityDetail(
                UUID.randomUUID(), "Produit Test", "Cat", 5,
                15000L, 4500L, 10500L, 233.3, false, null,
                5000, 1000, 500, 1000, 5000, 2500.0,
                List.of(new ProductProfitabilityDetail.DailyMarginEntry("2026-01-01", 1500)),
                UUID.randomUUID(), "Store A", 3
        );
    }

    private StorePerformanceEntry sampleStoreEntry() {
        return new StorePerformanceEntry(1, UUID.randomUUID(), "Store A", 90000L, 10, 9000L, "Top Product", 12.5);
    }

    // ── GET /products ─────────────────────────────────────────────────────────

    @Test
    void GET_products_shouldReturn200_withListOfEntries() throws Exception {
        when(profitabilityUseCase.getEntries(any())).thenReturn(List.of(sampleEntry()));

        mockMvc.perform(get("/api/v1/reporting/profitability/products"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data[0].productName").value("Produit Test"))
                .andExpect(jsonPath("$.data[0].unitsSold").value(5))
                .andExpect(jsonPath("$.data[0].totalRevenue").value(15000))
                .andExpect(jsonPath("$.data[0].marginPercent").value(233.3))
                .andExpect(jsonPath("$.data[0].buyPriceMissing").value(false)) // P05 (K11): additive
                .andExpect(jsonPath("$.data[0].isLoss").value(false));
    }

    @Test
    void GET_products_withSortParam_shouldReturn200() throws Exception {
        when(profitabilityUseCase.getEntries(any())).thenReturn(List.of(sampleEntry()));

        mockMvc.perform(get("/api/v1/reporting/profitability/products")
                        .param("sort", "CA_DESC"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());
    }

    @Test
    void GET_products_withDateRange_shouldReturn200() throws Exception {
        when(profitabilityUseCase.getEntries(any())).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/reporting/profitability/products")
                        .param("from", "2026-01-01")
                        .param("to", "2026-01-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());
    }

    @Test
    void GET_products_emptyPeriod_shouldReturn200_withEmptyList() throws Exception {
        when(profitabilityUseCase.getEntries(any())).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/reporting/profitability/products")
                        .param("from", "2020-01-01")
                        .param("to", "2020-01-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    // ── GET /products/{productId} ─────────────────────────────────────────────

    @Test
    void GET_productDetail_shouldReturn200_withDetailFields() throws Exception {
        when(profitabilityUseCase.getDetail(any(), any())).thenReturn(sampleDetail());
        UUID productId = UUID.randomUUID();

        mockMvc.perform(get("/api/v1/reporting/profitability/products/" + productId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.productName").value("Produit Test"))
                .andExpect(jsonPath("$.data.currentCataloguePrice").value(5000))
                .andExpect(jsonPath("$.data.minAppliedPrice").value(1000))
                .andExpect(jsonPath("$.data.dailyMarginLast7").isArray())
                .andExpect(jsonPath("$.data.topStoreName").value("Store A"))
                .andExpect(jsonPath("$.data.buyPriceMissing").value(false)); // P05 review (K11): additive (buy price 1 000)
    }

    // The detail must be scoped to the store selected on the list, like the list itself.
    @Test
    void GET_productDetail_withStoreId_scopesTheQueryToThatStore() throws Exception {
        when(profitabilityUseCase.getDetail(any(), any())).thenReturn(sampleDetail());
        UUID productId = UUID.randomUUID();
        UUID storeId = UUID.randomUUID();

        mockMvc.perform(get("/api/v1/reporting/profitability/products/" + productId)
                        .param("storeId", storeId.toString()))
                .andExpect(status().isOk());

        var captor = org.mockito.ArgumentCaptor.forClass(ProfitabilityQuery.class);
        org.mockito.Mockito.verify(profitabilityUseCase).getDetail(captor.capture(), org.mockito.ArgumentMatchers.eq(productId));
        org.assertj.core.api.Assertions.assertThat(captor.getValue().storeId()).isEqualTo(storeId);
    }

    @Test
    void GET_productDetail_withoutStoreId_coversAllStores() throws Exception {
        when(profitabilityUseCase.getDetail(any(), any())).thenReturn(sampleDetail());

        mockMvc.perform(get("/api/v1/reporting/profitability/products/" + UUID.randomUUID()))
                .andExpect(status().isOk());

        var captor = org.mockito.ArgumentCaptor.forClass(ProfitabilityQuery.class);
        org.mockito.Mockito.verify(profitabilityUseCase).getDetail(captor.capture(), any());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().storeId()).isNull();
    }

    @Test
    void GET_productDetail_unknownId_shouldReturn404() throws Exception {
        when(profitabilityUseCase.getDetail(any(), any()))
                .thenThrow(new DomainException("PRODUCT_NOT_FOUND"));

        mockMvc.perform(get("/api/v1/reporting/profitability/products/" + UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.domainCode").value("PRODUCT_NOT_FOUND"));
    }

    // ── GET /stores ───────────────────────────────────────────────────────────

    @Test
    void GET_stores_shouldReturn200_withRankedList() throws Exception {
        when(storePerformanceUseCase.getRanking(any())).thenReturn(List.of(sampleStoreEntry()));

        mockMvc.perform(get("/api/v1/reporting/profitability/stores"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data[0].rank").value(1))
                .andExpect(jsonPath("$.data[0].storeName").value("Store A"))
                .andExpect(jsonPath("$.data[0].totalRevenue").value(90000))
                .andExpect(jsonPath("$.data[0].deltaPercent").value(12.5));
    }

    @Test
    void GET_stores_withMetricParam_shouldReturn200() throws Exception {
        when(storePerformanceUseCase.getRanking(any())).thenReturn(List.of(sampleStoreEntry()));

        mockMvc.perform(get("/api/v1/reporting/profitability/stores")
                        .param("metric", "SALES_COUNT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isArray());
    }

    // ── GET /summary (20.9) ───────────────────────────────────────────────────

    @Test
    void GET_summary_shouldReturnRevenueAndUnknownMargin() throws Exception {
        when(summaryUseCase.getSummary(any())).thenReturn(
                com.keevo.reporting.profitability.domain.model.ProfitabilitySummary.of(20_000, 12_000, 10_000, 8_000, 1));

        mockMvc.perform(get("/api/v1/reporting/profitability/summary").param("from", "2026-11-01").param("to", "2026-11-07"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalRevenue").value(20000))
                .andExpect(jsonPath("$.data.revenueWithKnownMargin").value(12000))
                .andExpect(jsonPath("$.data.costOfKnownMargin").value(10000))
                .andExpect(jsonPath("$.data.grossMarginXaf").value(2000))
                .andExpect(jsonPath("$.data.marginPercent").value(20.0))
                .andExpect(jsonPath("$.data.revenueWithUnknownMargin").value(8000))
                .andExpect(jsonPath("$.data.unknownMarginLines").value(1));
    }

    @Test
    void GET_summary_passesStoreAndDefaultWindowFromTheClock() throws Exception {
        when(summaryUseCase.getSummary(any())).thenReturn(
                com.keevo.reporting.profitability.domain.model.ProfitabilitySummary.of(0, 0, 0, 0, 0));
        UUID store = UUID.randomUUID();

        mockMvc.perform(get("/api/v1/reporting/profitability/summary").param("storeId", store.toString()))
                .andExpect(status().isOk());

        var captor = org.mockito.ArgumentCaptor.forClass(ProfitabilityQuery.class);
        org.mockito.Mockito.verify(summaryUseCase).getSummary(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().storeId()).isEqualTo(store);
        org.assertj.core.api.Assertions.assertThat(captor.getValue().to()).isEqualTo(java.time.LocalDate.of(2026, 11, 7));
        org.assertj.core.api.Assertions.assertThat(captor.getValue().from()).isEqualTo(java.time.LocalDate.of(2026, 10, 9));
    }

    @Test
    void GET_summary_fromAfterTo_is400ValidationError() throws Exception {
        mockMvc.perform(get("/api/v1/reporting/profitability/summary").param("from", "2026-11-07").param("to", "2026-11-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.domainCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error").value("La date de début doit précéder la date de fin."));
        org.mockito.Mockito.verifyNoInteractions(summaryUseCase);
    }

    @Test
    void GET_summary_unparseableDate_is400() throws Exception {
        mockMvc.perform(get("/api/v1/reporting/profitability/summary").param("from", "07/11/2026"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.domainCode").value("VALIDATION_ERROR"));
        org.mockito.Mockito.verifyNoInteractions(summaryUseCase);
    }
}
