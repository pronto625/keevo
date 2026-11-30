package com.keevo.sync.sync.domain.port.out;

import com.keevo.sync.sync.domain.model.UserSyncState;

import java.util.Optional;
import java.util.UUID;

/**
 * UserSyncStateRepository — port-out interface for per-device sync state persistence.
 *
 * <p>Implemented by {@code UserSyncStateRepositoryAdapter} which uses JdbcTemplate
 * against the PUBLIC schema. MUST NOT use EntityManager (which resolves via TenantContext
 * to the per-tenant schema).
 *
 * <p>Story 5.4 — AC8/AC9/AC10.
 */
public interface UserSyncStateRepository {

    /**
     * Returns the sync state for the given device, or empty if the device has never pushed.
     */
    Optional<UserSyncState> findByDeviceId(String deviceId);

    /**
     * Inserts or updates the device row.
     * On conflict (device_id PK), updates last_push_at and updated_at — only when the existing
     * row belongs to the same user (Story 12.12 guarded ON CONFLICT).
     *
     * @return {@code true} if a row was inserted/updated, {@code false} if the device is owned
     *         by another user (nothing written)
     */
    boolean upsert(UserSyncState state);

    /**
     * Inserts or updates the device row on pull.
     * On conflict (device_id PK), updates last_pull_at and updated_at (does not touch last_push_at)
     * — only when the existing row belongs to the same user (Story 12.12).
     *
     * @return {@code true} if a row was written, {@code false} if owned by another user
     */
    boolean upsertOnPull(UserSyncState state);

    /**
     * Story 16.13 — remembers the scope of the device's last completed pull ({@code restricted} = employee;
     * {@code storeId} null = unrestricted or employee without a store) and marks it known. Only on the device's own row
     * ({@code device_id} and {@code user_id} both match); nothing written otherwise.
     *
     * @return {@code true} if the row was updated
     */
    boolean rememberPullScope(String deviceId, UUID userId, boolean restricted, UUID storeId);

    /** Story 20.2 — same, with the fingerprint of the pull's client visible stores ({@code null} = none). */
    boolean rememberPullScope(String deviceId, UUID userId, boolean restricted, UUID storeId, String clientStores);

    /**
     * Story 16.13 (reprise) — remembers the visibility-rules marker of the device's last completed pull ({@code null}
     * for an unrestricted pull). Only on the device's own row.
     *
     * @return {@code true} if the row was updated
     */
    boolean rememberPullVisibility(String deviceId, UUID userId, String visibility);

    /**
     * Device sync states of the tenant seen (push, pull or update) at or after {@code since}.
     * Story 5.5 — AC4; J24: the active window is applied in SQL (no unbounded read).
     */
    java.util.List<UserSyncState> findActiveByTenantId(String tenantId, java.time.Instant since);

    /**
     * P09 — the active device sync states of one user in the tenant (a non-owner only sees its own devices).
     * One indexed query ({@code idx_user_sync_state_user}).
     */
    java.util.List<UserSyncState> findActiveByTenantIdAndUserId(String tenantId, UUID userId, java.time.Instant since);
}
