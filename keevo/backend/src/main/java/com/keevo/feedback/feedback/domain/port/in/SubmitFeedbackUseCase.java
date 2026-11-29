package com.keevo.feedback.feedback.domain.port.in;

import com.keevo.feedback.feedback.domain.model.Feedback;

import java.util.UUID;

/**
 * SubmitFeedbackUseCase — Inbound port for user feedback submission (Story 14.5, FR92).
 */
public interface SubmitFeedbackUseCase {

    Feedback submit(SubmitFeedbackCommand command);

    record SubmitFeedbackCommand(
            String type,
            String description,
            String appVersion,
            String platform,
            String screenContext,
            String tenantId,
            UUID userId,
            String screenshotBase64 // P07 (E9): optional, ≤ 700 KB decoded, JPEG / PNG / WebP
    ) {
        public SubmitFeedbackCommand(String type, String description, String appVersion, String platform,
                                     String screenContext, String tenantId, UUID userId) {
            this(type, description, appVersion, platform, screenContext, tenantId, userId, null);
        }
    }
}
