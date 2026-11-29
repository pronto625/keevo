package com.keevo.feedback.feedback.adapter.out.persistence.impl;

import com.keevo.feedback.feedback.domain.model.FeedbackScreenshot;
import com.keevo.feedback.feedback.domain.port.out.FeedbackScreenshotStore;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;

/** P07 (E9) — one schema-qualified UPDATE on the feedback row just saved (same transaction). */
@Component
public class JdbcFeedbackScreenshotStore implements FeedbackScreenshotStore {

    static final String SQL = "UPDATE public.feedback SET screenshot = ?, screenshot_media_type = ? WHERE id = ?";

    private final JdbcTemplate jdbc;

    public JdbcFeedbackScreenshotStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void attach(UUID feedbackId, FeedbackScreenshot screenshot) {
        if (feedbackId == null || screenshot == null) {
            return;
        }
        jdbc.update(SQL, screenshot.image(), screenshot.mediaType(), feedbackId);
    }
}
