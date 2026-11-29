package com.keevo.feedback.feedback.adapter.out.persistence.impl;

import com.keevo.feedback.feedback.domain.model.FeedbackScreenshot;
import com.keevo.feedback.feedback.domain.port.out.FeedbackScreenshotStore;
import jakarta.persistence.EntityManager;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * P07 (E9) — one schema-qualified UPDATE on the feedback row just saved (same transaction). The feedback entity has an
 * assigned id, so JPA defers its INSERT to the flush: the persistence context is flushed first, else the UPDATE would
 * find no row. Exactly one row must be updated.
 */
@Component
public class JdbcFeedbackScreenshotStore implements FeedbackScreenshotStore {

    static final String SQL = "UPDATE public.feedback SET screenshot = ?, screenshot_media_type = ? WHERE id = ?";

    private final JdbcTemplate jdbc;
    private final EntityManager entityManager;

    public JdbcFeedbackScreenshotStore(JdbcTemplate jdbc, EntityManager entityManager) {
        this.jdbc = jdbc;
        this.entityManager = entityManager;
    }

    @Override
    public void attach(UUID feedbackId, FeedbackScreenshot screenshot) {
        if (feedbackId == null || screenshot == null) {
            return;
        }
        entityManager.flush(); // the feedback INSERT is pending until the flush
        int updated = jdbc.update(SQL, screenshot.image(), screenshot.mediaType(), feedbackId);
        if (updated != 1) {
            throw new IllegalStateException("Feedback screenshot not stored: " + updated + " row(s) updated");
        }
    }
}
