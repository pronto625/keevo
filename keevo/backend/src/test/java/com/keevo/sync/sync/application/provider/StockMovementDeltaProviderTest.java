package com.keevo.sync.sync.application.provider;

import com.keevo.shared.application.port.sync.DeltaEntityProvider;

import com.keevo.shared.application.port.sync.PullScope;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StockMovementDeltaProviderTest {
    @Mock private EntityManager em;
    @Mock private Query query;
    private StockMovementDeltaProvider provider;

    @BeforeEach
    void setUp() { provider = new StockMovementDeltaProvider(em); }

    @Test
    void entityKey_returnsStockMovements() { assertThat(provider.entityKey()).isEqualTo("stockMovements"); }

    @Test
    void queryDelta_withSince_returnsOnlyRecentMovements() {
        var since = Instant.parse("2026-03-20T10:00:00Z");
        when(em.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter(eq("since"), any())).thenReturn(query);
        when(query.setMaxResults(anyInt())).thenReturn(query);
        var now = Timestamp.from(Instant.now());
        Object[] row = {UUID.randomUUID(), UUID.randomUUID(), null, UUID.randomUUID(),
                "SALE", 50, -2, 48, UUID.randomUUID(), "vente", now};
        when(query.getResultList()).thenReturn(Collections.singletonList(row));

        var result = provider.queryDeltaPage(since, null, DeltaEntityProvider.PAGE_SIZE, PullScope.UNRESTRICTED).rows();
        assertThat(result).hasSize(1);
        assertThat(result.get(0)).containsEntry("movementType", "SALE");
        assertThat(result.get(0)).containsEntry("quantityChange", -2);
    }

    @Test
    void queryDelta_firstTime_limitsTo30Days() {
        when(em.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter(eq("since"), any())).thenReturn(query);
        when(query.setMaxResults(anyInt())).thenReturn(query);
        when(query.getResultList()).thenReturn(List.of());

        provider.queryDeltaPage(Instant.EPOCH, null, DeltaEntityProvider.PAGE_SIZE, PullScope.UNRESTRICTED).rows();

        // Verify that since is NOT Instant.EPOCH (should be ~30 days ago)
        var captor = org.mockito.ArgumentCaptor.forClass(Timestamp.class);
        verify(query).setParameter(eq("since"), captor.capture());
        var effectiveSince = captor.getValue().toInstant();
        assertThat(effectiveSince).isAfter(Instant.EPOCH);
        assertThat(effectiveSince).isAfter(Instant.now().minusSeconds(31 * 86400));
    }

    @Test
    void queryDelta_mapsAllFieldsCorrectly() {
        when(em.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter(eq("since"), any())).thenReturn(query);
        when(query.setMaxResults(anyInt())).thenReturn(query);
        UUID id = UUID.randomUUID();
        var now = Timestamp.from(Instant.now());
        Object[] row = {id, UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "TRANSFER_IN", 100, 10, 110, UUID.randomUUID(), null, now};
        when(query.getResultList()).thenReturn(Collections.singletonList(row));

        var map = provider.queryDeltaPage(Instant.now().minusSeconds(60), null, DeltaEntityProvider.PAGE_SIZE, PullScope.UNRESTRICTED).rows().get(0);
        assertThat(map.get("id")).isEqualTo(id.toString());
        assertThat(map.get("quantityBefore")).isEqualTo(100);
        assertThat(map.get("quantityAfter")).isEqualTo(110);
    }

    // P05 (K10): the pulled movement carries notesLabel (no UUID) next to the unchanged notes
    @Test
    void queryDelta_addsNotesLabelWithoutTheSaleId() {
        when(em.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter(eq("since"), any())).thenReturn(query);
        when(query.setMaxResults(anyInt())).thenReturn(query);
        String saleId = UUID.randomUUID().toString();
        Object[] row = {UUID.randomUUID(), UUID.randomUUID(), null, UUID.randomUUID(),
                "SALE", 5, -1, 4, UUID.randomUUID(), "Validation manuelle vente " + saleId,
                Timestamp.from(Instant.now())};
        when(query.getResultList()).thenReturn(Collections.singletonList(row));

        var map = provider.queryDeltaPage(Instant.now().minusSeconds(60), null, DeltaEntityProvider.PAGE_SIZE, PullScope.UNRESTRICTED).rows().get(0);
        assertThat(map.get("notes")).isEqualTo("Validation manuelle vente " + saleId);
        assertThat(map.get("notesLabel")).isEqualTo("Validation manuelle de la vente");
    }
}
