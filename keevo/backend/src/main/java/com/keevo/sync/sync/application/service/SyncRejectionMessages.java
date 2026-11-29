package com.keevo.sync.sync.application.service;

import com.keevo.shared.application.port.sync.SyncOperationResult;
import com.keevo.shared.application.port.sync.SyncOperationStatus;
import com.keevo.shared.infrastructure.web.ErrorMessages;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * P07 (E1) — every {@code REJECTED} result of {@code /sync/push} carries a French {@code conflictData.message}, the
 * text the app shows as « Motif : … »:
 * <ul>
 *   <li>a message already set by the handler (Product, CancelSale…) is kept;</li>
 *   <li>a code reason ({@code DAY_ALREADY_CLOSED}…) → its {@link ErrorMessages} text, else {@value #DEFAULT};</li>
 *   <li>a free-text reason (the message of an {@code IllegalArgumentException}, e.g. « Invalid field: name ») →
 *       {@value #INVALID_DATA}, unless it is already French (accented), then kept.</li>
 * </ul>
 * {@code reason} itself is never changed (V1 2.0.1 maps it; V1 only reads {@code conflictData} on APPLIED). The
 * existing {@code conflictData} keys (plan limit / quota details) are kept. Pure, O(1) per result.
 */
final class SyncRejectionMessages {

    static final String DEFAULT = "L'opération a été refusée par le serveur.";
    static final String INVALID_DATA = "Données invalides";
    static final String MESSAGE = "message";

    private static final Pattern CODE = Pattern.compile("^[A-Z][A-Z0-9_]*$");
    private static final Pattern FRENCH = Pattern.compile("[éèêëàâîïôûùçœÉÈÀÇ]");

    private SyncRejectionMessages() {
    }

    static SyncOperationResult withFrenchMessage(SyncOperationResult result) {
        if (result == null || result.status() != SyncOperationStatus.REJECTED) {
            return result;
        }
        Map<String, Object> data = result.conflictData();
        if (data != null && data.get(MESSAGE) instanceof String m && !m.isBlank()) {
            return result;
        }
        Map<String, Object> enriched = data == null ? new LinkedHashMap<>() : new LinkedHashMap<>(data);
        enriched.put(MESSAGE, messageOf(result.reason()));
        return new SyncOperationResult(result.operationId(), result.status(), result.serverEntityId(), result.reason(),
                enriched);
    }

    static String messageOf(String reason) {
        if (reason == null || reason.isBlank()) {
            return DEFAULT;
        }
        String r = reason.strip();
        if (CODE.matcher(r).matches()) {
            return ErrorMessages.of(r, DEFAULT);
        }
        return FRENCH.matcher(r).find() ? r : INVALID_DATA;
    }
}
