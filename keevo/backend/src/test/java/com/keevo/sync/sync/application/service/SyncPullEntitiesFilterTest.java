package com.keevo.sync.sync.application.service;

import com.keevo.shared.application.port.sync.DeltaEntityProvider;
import com.keevo.shared.application.port.sync.PullScope;
import com.keevo.sync.sync.adapter.in.rest.SyncControllerEntityKeysAccess;
import com.keevo.sync.sync.application.strategy.ConflictStrategyRegistry;
import com.keevo.sync.sync.domain.port.in.SyncUseCase;
import com.keevo.sync.sync.domain.port.out.SyncConflictsLogRepository;
import com.keevo.sync.sync.domain.port.out.SyncErrorLogRepository;
import com.keevo.sync.sync.domain.port.out.SyncOperationsLogRepository;
import com.keevo.sync.sync.domain.port.out.UserSyncStateRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/** Story P04 (parité V1) — {@code GET /sync/pull?entities=sales}: only the asked providers run; absent = all. */
@ExtendWith(MockitoExtension.class)
@DisplayName("P04 — partial pull (?entities=)")
class SyncPullEntitiesFilterTest {

    @Mock private SyncOperationHandlerRegistry handlerRegistry;
    @Mock private SyncOperationsLogRepository logRepository;
    @Mock private ConflictStrategyRegistry conflictStrategyRegistry;
    @Mock private SyncConflictsLogRepository conflictsLogRepository;
    @Mock private SyncErrorLogRepository syncErrorLogRepository;
    @Mock private com.keevo.shared.module.ModuleRegistry moduleRegistry;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private PlatformTransactionManager transactionManager;
    @Mock private DeltaEntityProvider salesProvider;
    @Mock private DeltaEntityProvider productProvider;
    @Mock private UserSyncStateRepository syncState;

    private SyncPushService service;
    private static final UUID ACTOR = UUID.randomUUID();
    private static final Instant SINCE = Instant.parse("2026-11-01T10:00:00Z");

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        lenient().when(salesProvider.entityKey()).thenReturn("sales");
        lenient().when(productProvider.entityKey()).thenReturn("products");
        lenient().when(salesProvider.queryDeltaPage(any(), any(), anyInt(), any()))
                .thenReturn(new DeltaEntityProvider.Page(List.of(Map.of("id", "s1")), null));
        lenient().when(productProvider.queryDeltaPage(any(), any(), anyInt(), any()))
                .thenReturn(new DeltaEntityProvider.Page(List.of(Map.of("id", "p1")), null));
        service = new SyncPushService(handlerRegistry, logRepository, eventPublisher, transactionManager,
                List.of(productProvider, salesProvider), conflictStrategyRegistry, conflictsLogRepository,
                syncErrorLogRepository, moduleRegistry, syncState);
    }

    @Test
    @DisplayName("entities=sales: the sales provider alone runs; products neither queried nor sent")
    void salesOnly() {
        var result = service.pull(new SyncUseCase.PullCommand(ACTOR, "kv_abc123", SINCE, null, true,
                PullScope.unrestricted(ACTOR), null, Set.of("sales")));

        assertThat(result.entities()).containsOnlyKeys("sales");
        assertThat(result.entities().get("sales")).hasSize(1);
        assertThat(result.hasMore()).isFalse();
        verify(productProvider, never()).queryDeltaPage(any(), any(), anyInt(), any());
    }

    @Test
    @DisplayName("no entities (null / empty set): every provider runs, as before")
    void allByDefault() {
        var result = service.pull(new SyncUseCase.PullCommand(ACTOR, "kv_abc123", SINCE, null, true,
                PullScope.unrestricted(ACTOR), null, Set.of()));
        assertThat(result.entities()).containsOnlyKeys("products", "sales");
        var legacy = service.pull(new SyncUseCase.PullCommand(ACTOR, "kv_abc123", SINCE, null, true,
                PullScope.unrestricted(ACTOR), null));
        assertThat(legacy.entities()).containsOnlyKeys("products", "sales");
    }

    @Test
    @DisplayName("query parameter parsing: trimmed comma list, blanks ignored, blank → all")
    void parsing() {
        assertThat(SyncControllerEntityKeysAccess.parse("sales")).containsExactly("sales");
        assertThat(SyncControllerEntityKeysAccess.parse(" sales , products ,,"))
                .containsExactlyInAnyOrder("sales", "products");
        assertThat(SyncControllerEntityKeysAccess.parse("  ")).isNull();
        assertThat(SyncControllerEntityKeysAccess.parse(",")).isNull();
        assertThat(SyncControllerEntityKeysAccess.parse(null)).isNull();
    }

    @Test
    @DisplayName("review — partial pull with a device: no reseed decision (since kept), scope never remembered; full pull remembers it")
    void partialPullNeverRemembersScope() {
        // the device's stored state belongs to another scope (store-restricted): a full pull would re-seed
        lenient().when(syncState.findByDeviceId("device-1")).thenReturn(java.util.Optional.of(
                new com.keevo.sync.sync.domain.model.UserSyncState("device-1", ACTOR, "kv_abc123",
                        SINCE, SINCE, SINCE)));

        var partial = service.pull(new SyncUseCase.PullCommand(ACTOR, "kv_abc123", SINCE, null, true,
                PullScope.unrestricted(ACTOR), "device-1", Set.of("sales")));
        assertThat(partial.hasMore()).isFalse();
        verify(salesProvider).queryDeltaPage(org.mockito.ArgumentMatchers.eq(SINCE), any(), anyInt(), any());
        verify(syncState, never()).findByDeviceId(any());
        verify(syncState, never()).rememberPullScope(any(), any(), org.mockito.ArgumentMatchers.anyBoolean(), any());
        verify(syncState, never()).rememberPullScope(any(), any(), org.mockito.ArgumentMatchers.anyBoolean(), any(),
                any());

        service.pull(new SyncUseCase.PullCommand(ACTOR, "kv_abc123", SINCE, null, true,
                PullScope.unrestricted(ACTOR), "device-1"));
        verify(syncState).rememberPullScope(org.mockito.ArgumentMatchers.eq("device-1"),
                org.mockito.ArgumentMatchers.eq(ACTOR), org.mockito.ArgumentMatchers.eq(false), any());
    }

    @Test
    @DisplayName("review — the valid partial-pull keys are the registered providers' keys")
    void validKeys() {
        assertThat(service.pullEntityKeys()).containsExactly("products", "sales");
    }
}
