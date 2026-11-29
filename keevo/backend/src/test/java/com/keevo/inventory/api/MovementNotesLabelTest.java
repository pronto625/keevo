package com.keevo.inventory.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.keevo.inventory.stock.adapter.in.web.dto.StockMovementResponseDto;
import com.keevo.inventory.stock.domain.port.out.StockMovementJournalPort.JournalRow;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** P05 (K10) — the movement note shown on screen never carries a UUID. */
class MovementNotesLabelTest {

    private static final String SALE_ID = "2f040195-6db4-4c1a-9a3e-0123456789ab";

    @Test
    void saleNotes_areWordedInFrench_withoutTheSaleId() {
        assertThat(MovementNotesLabel.of("Validation manuelle vente " + SALE_ID))
                .isEqualTo("Validation manuelle de la vente");
        assertThat(MovementNotesLabel.of("Vente " + SALE_ID)).isEqualTo("Vente");
        assertThat(MovementNotesLabel.of("Vente auto-validée " + SALE_ID)).isEqualTo("Vente validée automatiquement");
        assertThat(MovementNotesLabel.of("Annulation vente " + SALE_ID)).isEqualTo("Annulation de la vente");
        assertThat(MovementNotesLabel.of("Correction vente " + SALE_ID)).isEqualTo("Correction de la vente");
    }

    @Test
    void otherNotes_keepTheirText_withoutIdentifiers() {
        assertThat(MovementNotesLabel.of("Stock initial à la validation du brouillon"))
                .isEqualTo("Stock initial à la validation du brouillon");
        assertThat(MovementNotesLabel.of("Transfert " + SALE_ID + " : arrivage")).isEqualTo("Transfert : arrivage");
        assertThat(MovementNotesLabel.of("Réception #" + SALE_ID)).isEqualTo("Réception");
        // a user's own note that happens to read « Vente » stays as typed
        assertThat(MovementNotesLabel.of("vente")).isEqualTo("vente");
    }

    @Test
    void emptyOrOnlyAnId_givesNull() {
        assertThat(MovementNotesLabel.of(null)).isNull();
        assertThat(MovementNotesLabel.of("  ")).isNull();
        assertThat(MovementNotesLabel.of(SALE_ID)).isNull();
    }

    @Test
    void responses_carryNotesLabel_nextToTheUnchangedNotes() throws Exception {
        var mapper = new ObjectMapper().findAndRegisterModules();
        var dto = new StockMovementResponseDto(UUID.randomUUID(), UUID.randomUUID(), null, UUID.randomUUID(),
                "SALE", 5, -1, 4, UUID.randomUUID(), "Validation manuelle vente " + SALE_ID, Instant.now());
        var json = mapper.readTree(mapper.writeValueAsString(dto));
        assertThat(json.get("notes").asText()).contains(SALE_ID);
        assertThat(json.get("notesLabel").asText()).isEqualTo("Validation manuelle de la vente");

        var row = new JournalRow(UUID.randomUUID(), UUID.randomUUID(), "Biscuit", UUID.randomUUID(), "Boutique",
                "SALE", 5, -1, 4, UUID.randomUUID(), "Awa", "Vente " + SALE_ID, Instant.now());
        var rowJson = mapper.readTree(mapper.writeValueAsString(row));
        assertThat(rowJson.get("notesLabel").asText()).isEqualTo("Vente");
        assertThat(rowJson.get("notes").asText()).contains(SALE_ID);
    }
}
