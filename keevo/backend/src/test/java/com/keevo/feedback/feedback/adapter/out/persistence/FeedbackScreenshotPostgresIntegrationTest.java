package com.keevo.feedback.feedback.adapter.out.persistence;

import com.keevo.feedback.feedback.adapter.out.persistence.impl.FeedbackRepositoryAdapter;
import com.keevo.feedback.feedback.adapter.out.persistence.impl.JdbcFeedbackScreenshotStore;
import com.keevo.feedback.feedback.application.service.SubmitFeedbackService;
import com.keevo.feedback.feedback.domain.model.Feedback;
import com.keevo.feedback.feedback.domain.port.in.SubmitFeedbackUseCase.SubmitFeedbackCommand;
import com.keevo.shared.infrastructure.persistence.PostgresIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** P07 (E9) — the feedback and its screenshot land in public.feedback (the deferred INSERT is flushed first). */
@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=validate")
@Import({FeedbackRepositoryAdapter.class, JdbcFeedbackScreenshotStore.class, SubmitFeedbackService.class})
@DisplayName("Feedback screenshot on PostgreSQL")
class FeedbackScreenshotPostgresIntegrationTest extends PostgresIntegrationTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 1, 2, 3};

    @Autowired SubmitFeedbackService service;
    @Autowired JdbcTemplate jdbc;

    @Test
    @DisplayName("the screenshot bytes and media type are read back from public.feedback")
    void screenshotStored() {
        Feedback saved = service.submit(new SubmitFeedbackCommand("BUG", "La caisse se bloque souvent", "2.0.1",
                "android", "pos", "kv_test", UUID.randomUUID(), Base64.getMimeEncoder().encodeToString(PNG)));

        Map<String, Object> row = jdbc.queryForMap(
                "SELECT screenshot, screenshot_media_type FROM public.feedback WHERE id = ?", saved.getId());
        assertThat((byte[]) row.get("screenshot")).isEqualTo(PNG);
        assertThat(row.get("screenshot_media_type")).isEqualTo("image/png");
    }
}
