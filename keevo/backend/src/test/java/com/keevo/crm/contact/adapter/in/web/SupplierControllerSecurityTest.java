package com.keevo.crm.contact.adapter.in.web;

import com.keevo.crm.contact.application.usecase.ArchiveSupplierUseCase;
import com.keevo.crm.contact.application.usecase.CreateSupplierUseCase;
import com.keevo.crm.contact.application.usecase.GetSupplierProfileUseCase;
import com.keevo.crm.contact.application.usecase.GetSuppliersUseCase;
import com.keevo.crm.contact.application.usecase.UpdateSupplierUseCase;
import com.keevo.crm.contact.domain.entity.Supplier;
import com.keevo.shared.infrastructure.security.JwtAuthFilter;
import com.keevo.shared.infrastructure.security.SecurityConfig;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P09 — supplier writes (POST / PATCH / DELETE) for OWNER and MANAGER only; reads stay open to every member.
 * Mounts the real {@link SecurityConfig} so the method-level {@code @PreAuthorize} is evaluated.
 */
@WebMvcTest(SupplierController.class)
@Import(SecurityConfig.class)
@DisplayName("SupplierController — security slice (P09)")
class SupplierControllerSecurityTest {

    private static final UUID SUPPLIER_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final String BODY = "{\"name\":\"Grossiste\",\"phone\":\"+237690000099\"}";

    @Autowired MockMvc mockMvc;

    @MockitoBean CreateSupplierUseCase createSupplierUseCase;
    @MockitoBean GetSuppliersUseCase getSuppliersUseCase;
    @MockitoBean GetSupplierProfileUseCase getSupplierProfileUseCase;
    @MockitoBean UpdateSupplierUseCase updateSupplierUseCase;
    @MockitoBean ArchiveSupplierUseCase archiveSupplierUseCase;
    @MockitoBean JwtAuthFilter jwtAuthFilter;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ROLE_EMPLOYEE", "ROLE_VIEWER"})
    @DisplayName("store member without manager role: POST / PATCH / DELETE → 403, no use case called")
    void storeMember_writes_return403(String authority) throws Exception {
        filterAs(authority);

        mockMvc.perform(post("/api/v1/suppliers").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.domainCode").value("FORBIDDEN"));
        mockMvc.perform(patch("/api/v1/suppliers/{id}", SUPPLIER_ID)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/suppliers/{id}", SUPPLIER_ID))
                .andExpect(status().isForbidden());

        verifyNoInteractions(createSupplierUseCase, updateSupplierUseCase, archiveSupplierUseCase);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ROLE_EMPLOYEE", "ROLE_VIEWER"})
    @DisplayName("store member: GET /api/v1/suppliers stays 200")
    void storeMember_list_returns200(String authority) throws Exception {
        filterAs(authority);
        when(getSuppliersUseCase.execute(any())).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/suppliers")).andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ROLE_OWNER", "ROLE_MANAGER"})
    @DisplayName("OWNER / MANAGER: POST 201, DELETE 204")
    void ownerOrManager_writes_allowed(String authority) throws Exception {
        filterAs(authority);
        when(createSupplierUseCase.execute(any())).thenReturn(sample());

        mockMvc.perform(post("/api/v1/suppliers").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated());
        mockMvc.perform(delete("/api/v1/suppliers/{id}", SUPPLIER_ID))
                .andExpect(status().isNoContent());

        verify(archiveSupplierUseCase).execute(eq(SUPPLIER_ID), any(UUID.class), any());
    }

    @Test
    @DisplayName("MANAGER PATCH → 200")
    void manager_patch_returns200() throws Exception {
        filterAs("ROLE_MANAGER");
        when(updateSupplierUseCase.execute(any())).thenReturn(sample());
        when(getSupplierProfileUseCase.execute(SUPPLIER_ID))
                .thenReturn(new GetSupplierProfileUseCase.SupplierProfileResult(sample(), List.of()));

        mockMvc.perform(patch("/api/v1/suppliers/{id}", SUPPLIER_ID)
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk());
    }

    private static Supplier sample() {
        return new Supplier(SUPPLIER_ID, "Grossiste", "+237690000099", null, false, Instant.now(), Instant.now());
    }

    private void filterAs(String authority) throws Exception {
        doAnswer(inv -> {
            var auth = new UsernamePasswordAuthenticationToken(
                    UUID.randomUUID(), null, List.of(new SimpleGrantedAuthority(authority)));
            SecurityContextHolder.getContext().setAuthentication(auth);
            inv.getArgument(2, FilterChain.class).doFilter(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(jwtAuthFilter).doFilter(any(), any(), any());
    }
}
