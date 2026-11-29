package com.keevo.feedback.feedback.domain.model;

import com.keevo.feedback.feedback.application.service.SubmitFeedbackService;
import com.keevo.feedback.feedback.domain.port.in.SubmitFeedbackUseCase.SubmitFeedbackCommand;
import com.keevo.feedback.feedback.domain.port.out.FeedbackRepository;
import com.keevo.feedback.feedback.domain.port.out.FeedbackScreenshotStore;
import com.keevo.shared.domain.exception.DomainException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** P07 (E9) — the optional feedback screenshot: an image of at most 700 KB, else a French 422. */
class FeedbackScreenshotTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10};

    @Test
    @DisplayName("plain base64 and data URL are decoded, the type read from the bytes")
    void decodes() {
        assertThat(FeedbackScreenshot.decode(Base64.getEncoder().encodeToString(PNG)).mediaType())
                .isEqualTo("image/png");
        FeedbackScreenshot jpeg = FeedbackScreenshot.decode("data:image/jpeg;base64,"
                + Base64.getEncoder().encodeToString(JPEG));
        assertThat(jpeg.mediaType()).isEqualTo("image/jpeg");
        assertThat(jpeg.image()).isEqualTo(JPEG);
        assertThat(FeedbackScreenshot.decode(null)).isNull();
        assertThat(FeedbackScreenshot.decode(" ")).isNull();
    }

    @Test
    @DisplayName("oversize, not an image or not base64 → 422 in French")
    void refuses() {
        byte[] big = new byte[FeedbackScreenshot.MAX_BYTES + 1];
        System.arraycopy(JPEG, 0, big, 0, JPEG.length);
        for (String bad : new String[]{Base64.getEncoder().encodeToString(big),
                Base64.getEncoder().encodeToString("bonjour".getBytes()), "%%%pas du base64%%%"}) {
            assertThatThrownBy(() -> FeedbackScreenshot.decode(bad)).isInstanceOf(DomainException.class)
                    .satisfies(e -> assertThat(((DomainException) e).getUserMessage())
                            .isEqualTo(FeedbackScreenshot.INVALID));
        }
    }

    @Test
    @DisplayName("the service stores the screenshot with the feedback; a refused one saves nothing")
    void service() {
        FeedbackRepository repo = mock(FeedbackRepository.class);
        when(repo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        AtomicReference<FeedbackScreenshot> stored = new AtomicReference<>();
        FeedbackScreenshotStore store = (id, shot) -> stored.set(shot);
        SubmitFeedbackService service = new SubmitFeedbackService(repo, store);
        service.submit(new SubmitFeedbackCommand("BUG", "La caisse se bloque souvent", "2.0.1", "android", "pos",
                "kv_test", UUID.randomUUID(), Base64.getEncoder().encodeToString(PNG)));
        assertThat(stored.get().mediaType()).isEqualTo("image/png");

        FeedbackRepository untouched = mock(FeedbackRepository.class);
        assertThatThrownBy(() -> new SubmitFeedbackService(untouched, store).submit(new SubmitFeedbackCommand("BUG",
                "La caisse se bloque souvent", null, null, null, "kv_test", UUID.randomUUID(), "aGVsbG8=")))
                .isInstanceOf(DomainException.class);
        verify(untouched, never()).save(any());
    }

    @Test
    @DisplayName("review — MIME line breaks are ignored, a 4-byte PNG lookalike is refused, sync keeps the feedback")
    void review() {
        String wrapped = Base64.getMimeEncoder(4, "\r\n".getBytes()).encodeToString(PNG);
        assertThat(wrapped).contains("\r\n");
        assertThat(FeedbackScreenshot.decode(wrapped).mediaType()).isEqualTo("image/png");
        byte[] fake = {(byte) 0x89, 'P', 'N', 'G', 0, 0, 0, 0};
        assertThatThrownBy(() -> FeedbackScreenshot.decode(Base64.getEncoder().encodeToString(fake)))
                .isInstanceOf(DomainException.class);
        assertThat(FeedbackScreenshot.acceptableOrNull("aGVsbG8=")).isNull();
        String ok = Base64.getEncoder().encodeToString(PNG);
        assertThat(FeedbackScreenshot.acceptableOrNull(ok)).isEqualTo(ok);
    }
}
