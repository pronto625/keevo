package com.keevo.feedback.feedback.domain.port.out;

import com.keevo.feedback.feedback.domain.model.FeedbackScreenshot;

import java.util.UUID;

/** P07 (E9) — stores the screenshot of a saved feedback ({@code public.feedback.screenshot}, public V96). */
public interface FeedbackScreenshotStore {

    void attach(UUID feedbackId, FeedbackScreenshot screenshot);

    /** Nothing stored (unit tests). */
    FeedbackScreenshotStore NONE = (id, screenshot) -> { };
}
