package com.keevo.sync.sync.application.service;

import com.keevo.shared.application.port.sync.SyncOperationResult;
import com.keevo.shared.application.port.sync.SyncOperationStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** P07 (E1) — every /sync/push rejection carries a French conflictData.message; reason unchanged for V1. */
class SyncRejectionMessagesTest {

    private static SyncOperationResult rejected(String reason, Map<String, Object> data) {
        return new SyncOperationResult("op-1", SyncOperationStatus.REJECTED, null, reason, data);
    }

    @Test
    @DisplayName("a code → its French catalogue text, reason kept")
    void code() {
        SyncOperationResult r = SyncRejectionMessages.withFrenchMessage(rejected("DAY_ALREADY_CLOSED", null));
        assertThat(r.reason()).isEqualTo("DAY_ALREADY_CLOSED");
        assertThat((String) r.conflictData().get("message")).isNotBlank().doesNotContain("_")
                .isEqualTo(com.keevo.shared.infrastructure.web.ErrorMessages.of("DAY_ALREADY_CLOSED"));
    }

    @Test
    @DisplayName("an English IllegalArgumentException text → « Données invalides »; an unknown code → default text")
    void englishAndUnknown() {
        assertThat(SyncRejectionMessages.withFrenchMessage(rejected("Invalid field: name", null)).conflictData())
                .containsEntry("message", "Données invalides");
        assertThat(SyncRejectionMessages.messageOf("SOMETHING_NEW")).isEqualTo(SyncRejectionMessages.DEFAULT);
        assertThat(SyncRejectionMessages.messageOf("Boutique désactivée")).isEqualTo("Boutique désactivée");
    }

    @Test
    @DisplayName("a handler's message and the plan-limit details are kept; APPLIED untouched")
    void kept() {
        var withMessage = rejected("VALIDATION_ERROR", Map.of("message", "Cette référence est déjà utilisée par Savon"));
        assertThat(SyncRejectionMessages.withFrenchMessage(withMessage)).isSameAs(withMessage);
        var limit = SyncRejectionMessages.withFrenchMessage(rejected("PLAN_LIMIT_EXCEEDED", Map.of("limit", 1)));
        assertThat(limit.conflictData()).containsEntry("limit", 1).containsKey("message");
        var applied = new SyncOperationResult("op", SyncOperationStatus.APPLIED, null, null, null);
        assertThat(SyncRejectionMessages.withFrenchMessage(applied)).isSameAs(applied);
    }
}
