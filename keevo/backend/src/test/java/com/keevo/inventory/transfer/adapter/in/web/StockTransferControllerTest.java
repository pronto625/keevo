package com.keevo.inventory.transfer.adapter.in.web;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.keevo.inventory.transfer.application.usecase.CompleteTransferService;
import com.keevo.inventory.transfer.application.usecase.ExecuteTransferService;
import com.keevo.inventory.transfer.application.usecase.GetTransferHistoryService;
import com.keevo.inventory.transfer.domain.model.StockTransfer;
import com.keevo.inventory.transfer.domain.model.StockTransfer.TransferStatus;
import com.keevo.inventory.transfer.domain.port.in.CompleteTransferCommand;
import com.keevo.inventory.transfer.domain.port.in.GetTransferHistoryQuery;
import com.keevo.shared.domain.exception.DomainException;
import com.keevo.shared.domain.exception.ErrorCode;
import com.keevo.shared.infrastructure.security.AuthDetails;
import com.keevo.shared.infrastructure.web.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * StockTransferControllerTest — TDD RED phase first.
 * Task 9.3 — Story 3.3.
 */
@ExtendWith(MockitoExtension.class)
class StockTransferControllerTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Mock private ExecuteTransferService executeTransferService;
    @Mock private CompleteTransferService completeTransferService;
    @Mock private GetTransferHistoryService getTransferHistoryService;

    @InjectMocks private StockTransferController controller;

    private MockMvc mockMvc;
    private final ObjectMapper mapper = new ObjectMapper();
    private UUID srcId;
    private UUID destId;
    private UUID prodId;
    private UUID actorId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();
        srcId   = UUID.randomUUID();
        destId  = UUID.randomUUID();
        prodId  = UUID.randomUUID();
        actorId = UUID.randomUUID();
        authenticateAs("OWNER");
    }

    private void authenticateAs(String role) {
        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(actorId.toString(), null,
                    List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    private StockTransfer completedTransfer() {
        return new StockTransfer(UUID.randomUUID(), srcId, destId, prodId, null, 5,
            actorId, Instant.now(), TransferStatus.COMPLETED, null);
    }

    @Test
    void POST_stock_transfers_shouldReturn201_withValidBody() throws Exception {
        when(executeTransferService.execute(any())).thenReturn(completedTransfer());

        mockMvc.perform(post("/api/v1/stock/transfers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                    "sourceStoreId", srcId,
                    "destinationStoreId", destId,
                    "productId", prodId,
                    "quantity", 5
                ))))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.data.status").value("COMPLETED"));
    }

    @Test
    void POST_stock_transfers_shouldReturn422_whenQuantityZero() throws Exception {
        mockMvc.perform(post("/api/v1/stock/transfers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                    "sourceStoreId", srcId,
                    "destinationStoreId", destId,
                    "productId", prodId,
                    "quantity", 0
                ))))
            .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void POST_stock_transfers_shouldReturn422_whenSourceEqualsDestination() throws Exception {
        when(executeTransferService.execute(any()))
            .thenThrow(new DomainException(ErrorCode.SAME_SOURCE_DESTINATION, "must differ"));

        mockMvc.perform(post("/api/v1/stock/transfers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                    "sourceStoreId", srcId,
                    "destinationStoreId", srcId,
                    "productId", prodId,
                    "quantity", 1
                ))))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.domainCode").value("SAME_SOURCE_DESTINATION"));
    }

    @Test
    void POST_stock_transfers_shouldReturn422_whenInsufficientStock() throws Exception {
        when(executeTransferService.execute(any()))
            .thenThrow(new DomainException(ErrorCode.INSUFFICIENT_STOCK, "not enough",
                Map.of("available", 5, "requested", 10)));

        mockMvc.perform(post("/api/v1/stock/transfers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of(
                    "sourceStoreId", srcId,
                    "destinationStoreId", destId,
                    "productId", prodId,
                    "quantity", 10
                ))))
            .andExpect(status().isUnprocessableEntity())
            .andExpect(jsonPath("$.domainCode").value("INSUFFICIENT_STOCK"))
            .andExpect(jsonPath("$.details.available").value(5));
    }

    @Test
    void GET_stock_transfers_history_shouldReturn200_withPagedResults() throws Exception {
        when(getTransferHistoryService.execute(any()))
            .thenReturn(new PageImpl<>(List.of(completedTransfer())));

        mockMvc.perform(get("/api/v1/stock/transfers")
                .param("page", "0").param("size", "25"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1));
    }

    @Test
    void p07_history_carriesProductAndStoreNames_oneCallPerKind() throws Exception {
        java.util.concurrent.atomic.AtomicInteger calls = new java.util.concurrent.atomic.AtomicInteger();
        var names = new com.keevo.inventory.stock.domain.port.out.InventoryNamesPort() {
            @Override
            public java.util.Map<UUID, String> productNames(java.util.Collection<UUID> ids) {
                calls.incrementAndGet();
                return java.util.Map.of(prodId, "Riz 5 kg");
            }

            @Override
            public java.util.Map<UUID, String> storeNames(java.util.Collection<UUID> ids) {
                calls.incrementAndGet();
                return java.util.Map.of(srcId, "Boutique A", destId, "Boutique B");
            }
        };
        var named = new StockTransferController(executeTransferService, completeTransferService,
                getTransferHistoryService, names);
        var mvc = MockMvcBuilders.standaloneSetup(named).setControllerAdvice(new GlobalExceptionHandler()).build();
        when(getTransferHistoryService.execute(any()))
            .thenReturn(new PageImpl<>(List.of(completedTransfer(), completedTransfer())));

        mvc.perform(get("/api/v1/stock/transfers").param("page", "0").param("size", "25"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content[0].productName").value("Riz 5 kg"))
            .andExpect(jsonPath("$.data.content[0].sourceStoreName").value("Boutique A"))
            .andExpect(jsonPath("$.data.content[1].destinationStoreName").value("Boutique B"));
        org.assertj.core.api.Assertions.assertThat(calls).hasValue(2);
    }

    @Test
    void GET_stock_transfers_history_shouldApply_sourceStoreFilter() throws Exception {
        when(getTransferHistoryService.execute(any()))
            .thenReturn(new PageImpl<>(List.of(completedTransfer())));

        mockMvc.perform(get("/api/v1/stock/transfers")
                .param("source", srcId.toString())
                .param("page", "0").param("size", "25"))
            .andExpect(status().isOk());
    }

    // ── v1s-16-23 — store (source OR destination) + status filters ─────────

    @Test
    void GET_history_forwardsStoreAndStatusFilters() throws Exception {
        when(getTransferHistoryService.execute(any()))
            .thenReturn(new PageImpl<>(List.of(completedTransfer())));

        mockMvc.perform(get("/api/v1/stock/transfers")
                .param("store", srcId.toString())
                .param("status", "COMPLETED")
                .param("page", "2").param("size", "20"))
            .andExpect(status().isOk());

        ArgumentCaptor<GetTransferHistoryQuery> captor = ArgumentCaptor.forClass(GetTransferHistoryQuery.class);
        verify(getTransferHistoryService).execute(captor.capture());
        var q = captor.getValue();
        org.assertj.core.api.Assertions.assertThat(q.storeId()).isEqualTo(srcId);
        org.assertj.core.api.Assertions.assertThat(q.status()).isEqualTo(TransferStatus.COMPLETED);
        org.assertj.core.api.Assertions.assertThat(q.page()).isEqualTo(2);
        org.assertj.core.api.Assertions.assertThat(q.size()).isEqualTo(20);
    }

    @Test
    void GET_history_withoutNewParams_leavesStoreAndStatusNull() throws Exception {
        // Old app versions never send store/status — response and query unchanged.
        when(getTransferHistoryService.execute(any()))
            .thenReturn(new PageImpl<>(List.of(completedTransfer())));

        mockMvc.perform(get("/api/v1/stock/transfers")
                .param("page", "0").param("size", "20"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.totalElements").value(1));

        ArgumentCaptor<GetTransferHistoryQuery> captor = ArgumentCaptor.forClass(GetTransferHistoryQuery.class);
        verify(getTransferHistoryService).execute(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().storeId()).isNull();
        org.assertj.core.api.Assertions.assertThat(captor.getValue().status()).isNull();
    }

    // ── Story v1s-12-11 — POST /transfers: EMPLOYEE scoped to own source store ──
    // PO decision 2026-10-11 (FR36): OWNER transfers from any store; EMPLOYEE only
    // when sourceStoreId equals their JWT-assigned store.

    private String transferBody(UUID source) throws Exception {
        return mapper.writeValueAsString(Map.of(
            "sourceStoreId", source,
            "destinationStoreId", destId,
            "productId", prodId,
            "quantity", 5
        ));
    }

    @Test
    void POST_stock_transfers_employeeOwnStore_shouldReturn201() throws Exception {
        authenticateAsEmployeeWithStore(srcId);
        when(executeTransferService.execute(any())).thenReturn(completedTransfer());

        mockMvc.perform(post("/api/v1/stock/transfers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(transferBody(srcId)))
            .andExpect(status().isCreated());

        verify(executeTransferService).execute(any());
    }

    @Test
    void POST_stock_transfers_employeeOtherStore_shouldReturn403() throws Exception {
        authenticateAsEmployeeWithStore(srcId);
        UUID otherStore = UUID.randomUUID();

        mockMvc.perform(post("/api/v1/stock/transfers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(transferBody(otherStore)))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.domainCode").value("FORBIDDEN"));

        verify(executeTransferService, never()).execute(any());
    }

    @Test
    void POST_stock_transfers_employeeWithoutStoreClaim_shouldReturn403() throws Exception {
        authenticateAs("EMPLOYEE"); // no AuthDetails → fails closed

        mockMvc.perform(post("/api/v1/stock/transfers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(transferBody(srcId)))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.domainCode").value("FORBIDDEN"));

        verify(executeTransferService, never()).execute(any());
    }

    @Test
    void POST_stock_transfers_employeeNullStoreId_shouldReturn403() throws Exception {
        authenticateAsEmployeeWithStore(null);

        mockMvc.perform(post("/api/v1/stock/transfers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(transferBody(srcId)))
            .andExpect(status().isForbidden());

        verify(executeTransferService, never()).execute(any());
    }

    @Test
    void POST_stock_transfers_ownerOtherStore_shouldReturn201() throws Exception {
        authenticateAs("OWNER");
        when(executeTransferService.execute(any())).thenReturn(completedTransfer());

        mockMvc.perform(post("/api/v1/stock/transfers")
                .contentType(MediaType.APPLICATION_JSON)
                .content(transferBody(UUID.randomUUID())))
            .andExpect(status().isCreated());

        verify(executeTransferService).execute(any());
    }

    @Test
    void POST_complete_employeeCanReceive_returns200() throws Exception {
        authenticateAsEmployeeWithStore(destId);
        UUID transferId = UUID.randomUUID();
        when(completeTransferService.execute(any())).thenReturn(completedTransfer());

        mockMvc.perform(post("/api/v1/stock/transfers/" + transferId + "/complete"))
            .andExpect(status().isOk());
    }

    @Test
    void GET_history_employeeCanView_returns200() throws Exception {
        authenticateAsEmployeeWithStore(srcId);
        when(getTransferHistoryService.execute(any()))
            .thenReturn(new PageImpl<>(List.of(completedTransfer())));

        mockMvc.perform(get("/api/v1/stock/transfers")
                .param("page", "0").param("size", "25"))
            .andExpect(status().isOk());
    }

    // ── Story 16.10 — EMPLOYEE store scope on history ──────────────────────

    @Test
    void GET_history_employee_forwardsAssignedStoreAsScope_alongsideFilters() throws Exception {
        authenticateAsEmployeeWithStore(srcId);
        when(getTransferHistoryService.execute(any())).thenReturn(new PageImpl<>(List.of()));

        mockMvc.perform(get("/api/v1/stock/transfers").param("store", destId.toString()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.data.content").isEmpty())
            .andExpect(jsonPath("$.data.totalElements").value(0));

        ArgumentCaptor<GetTransferHistoryQuery> captor = ArgumentCaptor.forClass(GetTransferHistoryQuery.class);
        verify(getTransferHistoryService).execute(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().scopeStoreId()).isEqualTo(srcId);
        org.assertj.core.api.Assertions.assertThat(captor.getValue().storeId()).isEqualTo(destId);
    }

    @Test
    void GET_history_owner_isNeverScoped() throws Exception {
        authenticateAs("OWNER");
        when(getTransferHistoryService.execute(any())).thenReturn(new PageImpl<>(List.of()));

        mockMvc.perform(get("/api/v1/stock/transfers")).andExpect(status().isOk());

        ArgumentCaptor<GetTransferHistoryQuery> captor = ArgumentCaptor.forClass(GetTransferHistoryQuery.class);
        verify(getTransferHistoryService).execute(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().scopeStoreId()).isNull();
    }

    @Test
    void GET_history_employeeWithoutStoreClaim_failsClosed403() throws Exception {
        authenticateAs("EMPLOYEE"); // no AuthDetails

        mockMvc.perform(get("/api/v1/stock/transfers"))
            .andExpect(status().isForbidden());

        verify(getTransferHistoryService, never()).execute(any());
    }

    // ── Story v1s-12-9 — EMPLOYEE store scope on complete ──────────────────

    private void authenticateAsEmployeeWithStore(UUID storeId) {
        var auth = new UsernamePasswordAuthenticationToken(actorId.toString(), null,
                List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE")));
        auth.setDetails(new AuthDetails("Loïc", storeId));
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @Test
    void POST_complete_employeePassesAssignedStoreIdToCommand() throws Exception {
        // v1s-12-9 review P1: ArgumentCaptor verifies the controller extracts
        // assignedStoreId from AuthDetails and forwards it to the command.
        authenticateAsEmployeeWithStore(destId);
        UUID transferId = UUID.randomUUID();
        when(completeTransferService.execute(any())).thenReturn(completedTransfer());

        mockMvc.perform(post("/api/v1/stock/transfers/" + transferId + "/complete"))
            .andExpect(status().isOk());

        ArgumentCaptor<CompleteTransferCommand> captor = ArgumentCaptor.forClass(CompleteTransferCommand.class);
        verify(completeTransferService).execute(captor.capture());
        CompleteTransferCommand cmd = captor.getValue();
        org.junit.jupiter.api.Assertions.assertEquals(transferId, cmd.transferId());
        org.junit.jupiter.api.Assertions.assertEquals(actorId, cmd.actorId());
        org.junit.jupiter.api.Assertions.assertEquals(destId, cmd.assignedStoreId());
    }

    @Test
    void POST_complete_employeeDifferentStore_returns403() throws Exception {
        authenticateAsEmployeeWithStore(UUID.randomUUID()); // different from destId
        UUID transferId = UUID.randomUUID();
        var forbidden = new DomainException(ErrorCode.FORBIDDEN,
                "EMPLOYEE cannot complete a transfer for another store");
        when(completeTransferService.execute(any())).thenThrow(forbidden);

        mockMvc.perform(post("/api/v1/stock/transfers/" + transferId + "/complete"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.domainCode").value("FORBIDDEN"));
    }

    @Test
    void POST_complete_ownerNeverScoped_returns200() throws Exception {
        authenticateAs("OWNER");  // no AuthDetails, assignedStoreId = null
        UUID transferId = UUID.randomUUID();
        when(completeTransferService.execute(any())).thenReturn(completedTransfer());

        mockMvc.perform(post("/api/v1/stock/transfers/" + transferId + "/complete"))
            .andExpect(status().isOk());
    }

    @Test
    void POST_complete_employeeWithNullStoreId_returns403() throws Exception {
        // v1s-12-9 review P2: EMPLOYEE with AuthDetails.storeId() == null → FORBIDDEN
        var auth = new UsernamePasswordAuthenticationToken(actorId.toString(), null,
                List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE")));
        auth.setDetails(new AuthDetails("Test", null));  // storeId = null
        SecurityContextHolder.getContext().setAuthentication(auth);
        UUID transferId = UUID.randomUUID();

        mockMvc.perform(post("/api/v1/stock/transfers/" + transferId + "/complete"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.domainCode").value("FORBIDDEN"));

        verify(completeTransferService, never()).execute(any());
    }

    @Test
    void POST_complete_employeeWithNoAuthDetails_returns403() throws Exception {
        // v1s-12-9 review P2: EMPLOYEE with details not instanceof AuthDetails → FORBIDDEN
        var auth = new UsernamePasswordAuthenticationToken(actorId.toString(), null,
                List.of(new SimpleGrantedAuthority("ROLE_EMPLOYEE")));
        auth.setDetails("not-AuthDetails");  // wrong type
        SecurityContextHolder.getContext().setAuthentication(auth);
        UUID transferId = UUID.randomUUID();

        mockMvc.perform(post("/api/v1/stock/transfers/" + transferId + "/complete"))
            .andExpect(status().isForbidden())
            .andExpect(jsonPath("$.domainCode").value("FORBIDDEN"));

        verify(completeTransferService, never()).execute(any());
    }
}
