package com.keevo.messaging.notification.adapter.in.rest;

import com.keevo.messaging.notification.application.service.NotificationInboxService;
import com.keevo.messaging.notification.domain.port.out.NotificationInboxRepository;
import com.keevo.shared.domain.exception.DomainException;
import com.keevo.shared.domain.exception.ErrorCode;
import com.keevo.shared.infrastructure.persistence.TenantContext;
import com.keevo.shared.infrastructure.web.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Story P04 (parité V1) — DELETE /api/v1/notifications/{id}: own row only (204), another's / unknown → 404. */
@DisplayName("P04 — notification delete")
class NotificationDeleteTest {

    private static final UUID ME = UUID.randomUUID();
    private final NotificationInboxRepository repo = mock(NotificationInboxRepository.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        TenantContext.setCurrentTenant("kv_test01");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(ME, null, List.of()));
        mvc = MockMvcBuilders.standaloneSetup(new NotificationController(new NotificationInboxService(repo)))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("own notification → 204, deleted with the current user as owner predicate")
    void ownRow() throws Exception {
        UUID id = UUID.randomUUID();
        when(repo.delete("kv_test01", id, ME)).thenReturn(1);
        mvc.perform(delete("/api/v1/notifications/" + id)).andExpect(status().isNoContent());
        verify(repo).delete("kv_test01", id, ME);
    }

    @Test
    @DisplayName("another user's or unknown notification → 404 NOTIFICATION_NOT_FOUND")
    void othersRow() throws Exception {
        when(repo.delete(eq("kv_test01"), any(), eq(ME))).thenReturn(0);
        mvc.perform(delete("/api/v1/notifications/" + UUID.randomUUID())).andExpect(status().isNotFound());
        assertThatThrownBy(() -> new NotificationInboxService(repo).delete("kv_test01", ME, UUID.randomUUID()))
                .isInstanceOf(DomainException.class)
                .satisfies(e -> org.assertj.core.api.Assertions.assertThat(((DomainException) e).getErrorCode())
                        .isEqualTo(ErrorCode.NOTIFICATION_NOT_FOUND));
    }
}
