package com.keevo.feedback.feedback.application.service;

import com.keevo.feedback.feedback.domain.model.Feedback;
import com.keevo.feedback.feedback.domain.port.in.SubmitFeedbackUseCase;
import com.keevo.feedback.feedback.domain.port.out.FeedbackRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * SubmitFeedbackService — Application service for feedback submission (Story 14.5, FR92).
 *
 * <p>Determines priority automatically: HIGH if description contains any keyword,
 * NORMAL otherwise. Keywords are case-insensitive.
 */
@Service
@Transactional
public class SubmitFeedbackService implements SubmitFeedbackUseCase {

    private static final Set<String> HIGH_PRIORITY_KEYWORDS = Set.of(
            "bloqué", "erreur critique", "données perdues", "ne fonctionne pas"
    );

    private final FeedbackRepository feedbackRepository;
    private final com.keevo.feedback.feedback.domain.port.out.FeedbackScreenshotStore screenshots; // P07 (E9)

    public SubmitFeedbackService(FeedbackRepository feedbackRepository) {
        this(feedbackRepository, com.keevo.feedback.feedback.domain.port.out.FeedbackScreenshotStore.NONE);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public SubmitFeedbackService(FeedbackRepository feedbackRepository,
                                 com.keevo.feedback.feedback.domain.port.out.FeedbackScreenshotStore screenshots) {
        this.feedbackRepository = feedbackRepository;
        this.screenshots = screenshots;
    }

    @Override
    public Feedback submit(SubmitFeedbackCommand command) {
        // P07 (E9) — checked before anything is written: a refused screenshot refuses the feedback (422)
        var screenshot = com.keevo.feedback.feedback.domain.model.FeedbackScreenshot.decode(command.screenshotBase64());
        String priority = determinePriority(command.description());

        Feedback feedback = new Feedback(
                UUID.randomUUID(),
                command.type(),
                command.description(),
                command.tenantId(),
                command.userId(),
                command.appVersion(),
                command.platform(),
                command.screenContext(),
                Instant.now(),
                priority
        );

        Feedback saved = feedbackRepository.save(feedback);
        if (screenshot != null) {
            screenshots.attach(saved.getId(), screenshot);
        }
        return saved;
    }

    /**
     * Determines priority based on keyword matching.
     * Package-private for testing.
     */
    String determinePriority(String description) {
        if (description == null) return "NORMAL";
        String lower = description.toLowerCase(java.util.Locale.FRENCH);
        return HIGH_PRIORITY_KEYWORDS.stream()
                .anyMatch(lower::contains) ? "HIGH" : "NORMAL";
    }
}
