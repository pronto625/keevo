package com.keevo.sync.sync.adapter.in.rest;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.keevo.shared.infrastructure.security.JwtTokenProvider;
import com.keevo.shared.infrastructure.web.GlobalExceptionHandler;
import com.keevo.sync.sync.application.service.SyncGateCheckService;
import com.keevo.sync.sync.domain.model.UserSyncState;
import com.keevo.sync.sync.domain.port.in.SyncUseCase;
import com.keevo.sync.sync.domain.port.out.SyncConflictsLogRepository;
import com.keevo.sync.sync.domain.port.out.UserSyncStateRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class SyncControllerDevicesTest {

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Mock private SyncUseCase syncUseCase;
    @Mock private JwtTokenProvider jwtTokenProvider;
    @Mock private SyncConflictsLogRepository conflictsLogRepository;
    @Mock private SyncGateCheckService syncGateCheckService;
    @Mock private UserSyncStateRepository userSyncStateRepository;

    private MockMvc mockMvc;
    private UUID actorId;

    @BeforeEach
    void setUp() {
        var mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());

        var controller = new SyncController(syncUseCase, jwtTokenProvider, conflictsLogRepository,
                syncGateCheckService, userSyncStateRepository);
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .setMessageConverters(new MappingJackson2HttpMessageConverter(mapper))
                .build();
        actorId = UUID.randomUUID();
    }

    private void authenticateAs(String role) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        actorId, null,
                        List.of(new SimpleGrantedAuthority("ROLE_" + role))));
    }

    private void mockJwt(String role) {
        authenticateAs(role);
        Claims claims = Jwts.claims()
                .subject(actorId.toString())
                .add("role", role)
                .add("tenantId", "kv_abc123")
                .build();
        when(jwtTokenProvider.parseToken(anyString())).thenReturn(claims);
    }

    // J24 (device test): 18 « appareils actifs » for one phone — every account
    // switch renews the device id. Only devices seen within 30 days count: the window is applied in SQL.
    @Test
    void getDevices_asksTheRepositoryForTheLast30DaysOnly() throws Exception {
        mockJwt("OWNER");
        var current = new UserSyncState("device-now", actorId, "kv_abc123", null, null, Instant.now());
        var since = org.mockito.ArgumentCaptor.forClass(Instant.class);
        when(userSyncStateRepository.findActiveByTenantId(eq("kv_abc123"), since.capture()))
                .thenReturn(List.of(current));

        mockMvc.perform(get("/api/v1/sync/devices")
                        .header("Authorization", "Bearer fake-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].deviceId").value("device-now"));

        Instant expected = Instant.now().minus(java.time.Duration.ofDays(30));
        org.assertj.core.api.Assertions.assertThat(since.getValue())
                .isBetween(expected.minusSeconds(60), expected.plusSeconds(60));
    }

    @Test
    void getDevices_authenticated_returns200WithList() throws Exception {
        mockJwt("OWNER");
        var device = new UserSyncState(
                "device-abc", actorId, "kv_abc123",
                Instant.parse("2026-03-24T10:30:00Z"), null, Instant.now());
        when(userSyncStateRepository.findActiveByTenantId(eq("kv_abc123"), any(Instant.class)))
                .thenReturn(List.of(device));

        mockMvc.perform(get("/api/v1/sync/devices")
                        .header("Authorization", "Bearer fake-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].deviceId").value("device-abc"))
                .andExpect(jsonPath("$.data[0].userId").value(actorId.toString()))
                .andExpect(jsonPath("$.data[0].lastPushAt").exists());
    }

    @Test
    void getDevices_noSecurityContext_returns500_standaloneSetupLimitation() throws Exception {
        // standaloneSetup does not wire Spring Security filters, so missing
        // Authentication causes extractClaims() to throw IllegalArgumentException → 500.
        // In production, JwtAuthFilter returns 401 before the controller is reached.
        // This test validates the controller's guard logic, not the security filter.
        mockMvc.perform(get("/api/v1/sync/devices"))
                .andExpect(status().is5xxServerError());
    }

    // P09: a member only sees its own devices (SQL filter on user_id); the owner keeps the whole company.
    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"EMPLOYEE", "MANAGER", "VIEWER"})
    void getDevices_member_listsOnlyOwnDevices(String role) throws Exception {
        mockJwt(role);
        var own = new UserSyncState("device-own", actorId, "kv_abc123", null, null, Instant.now());
        when(userSyncStateRepository.findActiveByTenantIdAndUserId(eq("kv_abc123"), eq(actorId), any(Instant.class)))
                .thenReturn(List.of(own));

        mockMvc.perform(get("/api/v1/sync/devices")
                        .header("Authorization", "Bearer fake-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].deviceId").value("device-own"))
                .andExpect(jsonPath("$.data[0].userId").value(actorId.toString()));

        org.mockito.Mockito.verify(userSyncStateRepository, org.mockito.Mockito.never()).findActiveByTenantId(anyString(), any());
    }

    @Test
    void getDevices_owner_listsEveryDeviceOfTheCompany() throws Exception {
        mockJwt("OWNER");
        var mine = new UserSyncState("device-owner", actorId, "kv_abc123", null, null, Instant.now());
        var employee = new UserSyncState("device-emp", UUID.randomUUID(), "kv_abc123", null, null, Instant.now());
        when(userSyncStateRepository.findActiveByTenantId(eq("kv_abc123"), any(Instant.class))).thenReturn(List.of(mine, employee));

        mockMvc.perform(get("/api/v1/sync/devices")
                        .header("Authorization", "Bearer fake-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        org.mockito.Mockito.verify(userSyncStateRepository, org.mockito.Mockito.never())
                .findActiveByTenantIdAndUserId(anyString(), any(), any());
    }
}
