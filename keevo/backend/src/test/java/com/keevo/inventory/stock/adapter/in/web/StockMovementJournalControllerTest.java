package com.keevo.inventory.stock.adapter.in.web;

import com.keevo.inventory.stock.domain.port.out.StockMovementJournalPort;
import com.keevo.inventory.stock.domain.port.out.StockMovementJournalPort.Filter;
import com.keevo.inventory.stock.domain.port.out.StockMovementJournalPort.JournalRow;
import com.keevo.shared.infrastructure.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Story P04 — GET /api/v1/stock/movements: filters passed through, one extra row → hasMore, size bounds, owner only. */
@DisplayName("P04 — StockMovementJournalController")
class StockMovementJournalControllerTest {
    private static final UUID ACTOR_P07 = UUID.randomUUID();


    private final StockMovementJournalPort port = mock(StockMovementJournalPort.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(new StockMovementJournalController(port))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    private static JournalRow row(int i) {
        return new JournalRow(UUID.randomUUID(), UUID.randomUUID(), "Riz " + i, UUID.randomUUID(), "Akwa",
                "SALE", 10, -1, 9, UUID.randomUUID(), "Awa Ngono", null, Instant.parse("2026-11-20T08:00:00Z"));
    }

    @Test
    @DisplayName("filters reach the port; size + 1 rows read → hasMore and the extra row dropped")
    void filtersAndHasMore() throws Exception {
        UUID store = UUID.randomUUID();
        UUID product = UUID.randomUUID();
        List<JournalRow> rows = new ArrayList<>();
        for (int i = 0; i < 3; i++) rows.add(row(i));
        when(port.page(any(), any(), anyLong(), anyInt())).thenReturn(rows);

        mvc.perform(get("/api/v1/stock/movements").param("type", "TRANSFER_IN")
                        .param("from", "2026-11-01T00:00:00Z").param("to", "2026-11-28T00:00:00Z")
                        .param("storeId", store.toString()).param("productId", product.toString())
                        .param("page", "1").param("size", "2").param("actorId", ACTOR_P07.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.items[0].productName").value("Riz 0"))
                .andExpect(jsonPath("$.data.items[0].storeName").value("Akwa"))
                .andExpect(jsonPath("$.data.items[0].actorName").value("Awa Ngono"))
                .andExpect(jsonPath("$.data.nextCursor").value(StockMovementJournalController.encodeCursor(rows.get(1))))
                .andExpect(jsonPath("$.data.hasMore").value(true))
                .andExpect(jsonPath("$.data.page").value(1));

        ArgumentCaptor<Filter> filter = ArgumentCaptor.forClass(Filter.class);
        verify(port).page(filter.capture(), isNull(), eq(2L), eq(3));
        assertThat(filter.getValue()).isEqualTo(new Filter("TRANSFER_IN", Instant.parse("2026-11-01T00:00:00Z"),
                Instant.parse("2026-11-28T00:00:00Z"), store, product, ACTOR_P07)); // P07 (PIL-06)
    }

    @Test
    @DisplayName("last page → hasMore false; no filter → all null, default size 30")
    void lastPage() throws Exception {
        when(port.page(any(), any(), anyLong(), anyInt())).thenReturn(List.of(row(1)));
        mvc.perform(get("/api/v1/stock/movements"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasMore").value(false))
                .andExpect(jsonPath("$.data.size").value(30))
                .andExpect(jsonPath("$.data.nextCursor").doesNotExist());
        verify(port).page(new Filter(null, null, null, null, null), null, 0L, 31);
    }

    @Test
    @DisplayName("size above 100 or negative page → 400, nothing read")
    void bounds() throws Exception {
        mvc.perform(get("/api/v1/stock/movements").param("size", "101")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/stock/movements").param("page", "-1")).andExpect(status().isBadRequest());
        verifyNoInteractions(port);
    }

    @Test
    @DisplayName("owner only (class guard)")
    void ownerOnly() {
        assertThat(StockMovementJournalController.class.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasRole('OWNER')");
    }

    @Test
    @DisplayName("review — cursor: the next page follows the keyset position, page ignored (offset 0)")
    void cursorPaging() throws Exception {
        JournalRow last = row(7);
        when(port.page(any(), any(), anyLong(), anyInt())).thenReturn(List.of(row(8)));
        mvc.perform(get("/api/v1/stock/movements").param("cursor", StockMovementJournalController.encodeCursor(last))
                        .param("page", "5").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasMore").value(false));
        verify(port).page(new Filter(null, null, null, null, null),
                new StockMovementJournalPort.Position(last.occurredAt(), last.id()), 0L, 11);
    }

    @Test
    @DisplayName("review — bad cursor, unknown type, page beyond the offset cap (no int overflow) → French 400")
    void frenchBadRequests() throws Exception {
        mvc.perform(get("/api/v1/stock/movements").param("cursor", "pas-un-curseur"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.domainCode").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.error").value("Curseur de pagination invalide : rechargez le journal."));
        mvc.perform(get("/api/v1/stock/movements").param("type", "VOL"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Type de mouvement inconnu."));
        mvc.perform(get("/api/v1/stock/movements").param("page", "2147483647").param("size", "100"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Page trop lointaine : utilisez le curseur de la page précédente."));
        mvc.perform(get("/api/v1/stock/movements").param("page", "101").param("size", "100"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(port);
    }

    @Test
    @DisplayName("review — the deepest legacy page still answers (offset = cap)")
    void deepestLegacyPage() throws Exception {
        when(port.page(any(), any(), anyLong(), anyInt())).thenReturn(List.of());
        mvc.perform(get("/api/v1/stock/movements").param("page", "100").param("size", "100"))
                .andExpect(status().isOk());
        verify(port).page(new Filter(null, null, null, null, null), null, 10_000L, 101);
    }
}
