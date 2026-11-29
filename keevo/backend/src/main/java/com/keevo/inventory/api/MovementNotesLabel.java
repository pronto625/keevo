package com.keevo.inventory.api;

import com.keevo.shared.infrastructure.export.ExportValues;

import java.util.Locale;
import java.util.Map;

/**
 * P05 (K10) — the readable form of a stock movement note: the sale side writes notes such as « Validation manuelle
 * vente 2f040195-6db4-… », whose UUID must never reach a screen. The stored note is unchanged ({@code notes} keeps it
 * for V1 apps); {@code notesLabel} is the same text cleaned as in the exports ({@link ExportValues#notes}: no
 * identifier, « Ajustement d'inventaire » for an inventory note), with the sale notes worded in French.
 * Pure, O(length of the note), no read.
 */
public final class MovementNotesLabel {

    /** Sale notes (what is left once the sale id is removed) → their French wording. */
    private static final Map<String, String> SALE_NOTES = Map.of(
            "vente", "Vente",
            "validation manuelle vente", "Validation manuelle de la vente",
            "vente auto-validée", "Vente validée automatiquement",
            "annulation vente", "Annulation de la vente",
            "correction vente", "Correction de la vente");

    /** Trailing separators left by a removed identifier (« Vente #», « Transfert : »); compiled once. */
    private static final java.util.regex.Pattern TRAILING_SEPARATORS = java.util.regex.Pattern.compile("[\\s#:·,;-]+$");

    private MovementNotesLabel() {
    }

    /** The note without identifiers; {@code null} when nothing readable is left. */
    public static String of(String notes) {
        String cleaned = ExportValues.notes(notes);
        if (cleaned == null) {
            return null;
        }
        // trailing separators left by a removed identifier (« Vente #», « Transfert : »)
        cleaned = TRAILING_SEPARATORS.matcher(cleaned).replaceAll("").trim();
        if (cleaned.isEmpty()) {
            return null;
        }
        if (!cleaned.equals(notes)) {
            String known = SALE_NOTES.get(cleaned.toLowerCase(Locale.ROOT));
            if (known != null) {
                return known;
            }
        }
        return cleaned;
    }
}
