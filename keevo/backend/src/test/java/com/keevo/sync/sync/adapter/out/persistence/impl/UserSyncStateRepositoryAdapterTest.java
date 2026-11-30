package com.keevo.sync.sync.adapter.out.persistence.impl;

import com.keevo.sync.sync.domain.model.UserSyncState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserSyncStateRepositoryAdapterTest {

    @Mock
    private JdbcTemplate jdbcTemplate;

    private UserSyncStateRepositoryAdapter adapter;

    private static final String DEVICE_ID = "device-abc123";
    private static final UUID USER_ID   = UUID.randomUUID();
    private static final String TENANT_ID = "kv_test";

    @BeforeEach
    void setUp() {
        adapter = new UserSyncStateRepositoryAdapter(jdbcTemplate);
    }

    // ── findByDeviceId ───────────────────────────────────────────────────────

    @Test
    void findByDeviceId_notFound_returnsEmpty() {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(DEVICE_ID)))
                .thenReturn(List.of());

        assertThat(adapter.findByDeviceId(DEVICE_ID)).isEmpty();
    }

    @Test
    void findByDeviceId_found_returnsDomainObject() {
        Instant lastPushAt = Instant.now().minusSeconds(3600);
        UserSyncState expected = new UserSyncState(
                DEVICE_ID, USER_ID, TENANT_ID, lastPushAt, null, Instant.now());

        when(jdbcTemplate.query(anyString(), any(RowMapper.class), eq(DEVICE_ID)))
                .thenReturn(List.of(expected));

        Optional<UserSyncState> result = adapter.findByDeviceId(DEVICE_ID);

        assertThat(result).isPresent();
        assertThat(result.get().deviceId()).isEqualTo(DEVICE_ID);
        assertThat(result.get().userId()).isEqualTo(USER_ID);
        assertThat(result.get().lastPushAt()).isEqualTo(lastPushAt);
    }

    // ── upsert ───────────────────────────────────────────────────────────────

    @Test
    void upsert_callsJdbcWithUpsertSql() {
        UserSyncState state = new UserSyncState(
                DEVICE_ID, USER_ID, TENANT_ID, Instant.now(), null, Instant.now());

        adapter.upsert(state);

        verify(jdbcTemplate).update(
                contains("INSERT INTO public.user_sync_state"),
                eq(state.deviceId()),
                eq(state.userId()),
                eq(state.tenantId()));
    }

    @Test
    void upsert_sqlContainsOnConflict() {
        UserSyncState state = new UserSyncState(
                DEVICE_ID, USER_ID, TENANT_ID, Instant.now(), null, Instant.now());

        adapter.upsert(state);

        verify(jdbcTemplate).update(contains("ON CONFLICT"), any(), any(), any());
    }

    // ── active devices (J24 window in SQL, P09 user filter) ─────────────────

    private static final Instant SINCE = Instant.parse("2026-11-01T00:00:00Z");

    @Test
    void findActiveByTenantId_appliesTheWindowInSql() {
        UserSyncState device1 = new UserSyncState(
                "device-1", USER_ID, TENANT_ID, Instant.now(), null, Instant.now());
        when(jdbcTemplate.query(contains("GREATEST(COALESCE(updated_at"), any(RowMapper.class), eq(TENANT_ID),
                eq(java.sql.Timestamp.from(SINCE)))).thenReturn(List.of(device1));

        List<UserSyncState> result = adapter.findActiveByTenantId(TENANT_ID, SINCE);

        assertThat(result).extracting(UserSyncState::deviceId).containsExactly("device-1");
        verify(jdbcTemplate).query(contains("COALESCE(last_pull_at, 'epoch'::timestamptz)) >= ?"), any(RowMapper.class),
                eq(TENANT_ID), eq(java.sql.Timestamp.from(SINCE)));
    }

    @Test
    void findActiveByTenantIdAndUserId_filtersInSqlByTenantUserAndWindow() {
        UserSyncState own = new UserSyncState("device-own", USER_ID, TENANT_ID, Instant.now(), null, Instant.now());
        when(jdbcTemplate.query(contains("WHERE tenant_id = ? AND user_id = ? AND GREATEST("), any(RowMapper.class),
                eq(TENANT_ID), eq(USER_ID), eq(java.sql.Timestamp.from(SINCE)))).thenReturn(List.of(own));

        List<UserSyncState> result = adapter.findActiveByTenantIdAndUserId(TENANT_ID, USER_ID, SINCE);

        assertThat(result).extracting(UserSyncState::deviceId).containsExactly("device-own");
    }
}
