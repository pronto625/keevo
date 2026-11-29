package com.keevo.feedback.feedback.domain.model;

import com.keevo.shared.domain.exception.DomainException;
import com.keevo.shared.domain.exception.ErrorCode;

import java.util.Base64;
import java.util.Map;

/**
 * P07 (E9) — the optional screenshot of a feedback, sent as {@code screenshotBase64} (plain base64 or a
 * {@code data:image/…;base64,} URL), as V1 sent it. Accepted: a JPEG, PNG or WebP image (recognised by its first bytes,
 * never by a declared type) of at most {@value #MAX_BYTES} bytes once decoded; anything else → 422 « {@value #INVALID} ».
 */
public record FeedbackScreenshot(byte[] image, String mediaType) {

    /** 700 KB decoded (the app compresses to ≤ 500 KB; margin for V1 devices). */
    public static final int MAX_BYTES = 700 * 1024;
    public static final String INVALID =
            "La capture d'écran doit être une image JPEG, PNG ou WebP de 700 Ko au plus.";

    /** @return null when no screenshot was sent (null or blank) */
    public static FeedbackScreenshot decode(String base64) {
        if (base64 == null || base64.isBlank()) {
            return null;
        }
        String data = base64.strip();
        int comma = data.indexOf(',');
        if (data.startsWith("data:") && comma > 0) {
            data = data.substring(comma + 1);
        }
        data = data.replaceAll("\\s", ""); // MIME line breaks / spaces do not count in the size
        // a base64 text longer than the encoded size of MAX_BYTES is refused before decoding it
        if (data.length() > (MAX_BYTES / 3 + 1) * 4 + 16) {
            throw refused();
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(data);
        } catch (IllegalArgumentException e) {
            throw refused();
        }
        if (bytes.length == 0 || bytes.length > MAX_BYTES) {
            throw refused();
        }
        String type = mediaTypeOf(bytes);
        if (type == null) {
            throw refused();
        }
        return new FeedbackScreenshot(bytes, type);
    }

    static String mediaTypeOf(byte[] b) {
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G'
                && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A) {
            return "image/png";
        }
        if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return "image/webp";
        }
        return null;
    }

    /**
     * P07 (E9) — the sync path (V1 2.0.1 devices): a screenshot that cannot be kept is dropped, the feedback itself is
     * never refused for it. Null when absent or not acceptable.
     */
    public static String acceptableOrNull(String base64) {
        try {
            return decode(base64) == null ? null : base64;
        } catch (DomainException e) {
            return null;
        }
    }

    private static DomainException refused() {
        return DomainException.userFacing(ErrorCode.VALIDATION_ERROR, INVALID,
                Map.of("field", "screenshotBase64", "reason", "FEEDBACK_SCREENSHOT_INVALID"));
    }
}
