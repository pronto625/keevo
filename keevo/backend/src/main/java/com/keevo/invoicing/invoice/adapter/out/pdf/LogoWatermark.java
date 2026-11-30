package com.keevo.invoicing.invoice.adapter.out.pdf;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.keevo.shared.capability.business.CompanyIdentity.Logo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;

/**
 * P10 — the company logo as a pale watermark of the A4 documents. OpenHTMLtoPDF 1.1.22 has no CSS {@code opacity},
 * so the image itself is faded: decoded once, shrunk so its longest side is at most {@link #MAX_SIDE_PX}, every
 * pixel's alpha multiplied by {@link #OPACITY}, re-encoded as a PNG (PDFBox keeps the alpha as a soft mask: the logo
 * is truly transparent over coloured areas).
 *
 * <p>Pure transformer with a content-addressed memo (Caffeine, atomic load per key): the key is the SHA-256 of the logo
 * bytes, so a new logo is a new key (no invalidation needed); the memo is bounded by the size of the kept data URIs
 * ({@link #CACHE_MAX_WEIGHT} characters). An undecodable logo → {@code null} (the PDF is printed without watermark) and a
 * warning {@code INVOICE_PDF_WATERMARK_UNREADABLE}; only « not an image » is remembered (logged once per logo), never
 * an unexpected error (retried at the next PDF).
 */
public final class LogoWatermark {

    private static final Logger log = LoggerFactory.getLogger(LogoWatermark.class);

    /** Template variable: the faded logo's {@code data:} URI, {@code null} = no watermark. */
    public static final String VARIABLE = "watermark";
    /** About 8 % opacity: visible on screen and on paper, never in the way of the text. */
    static final float OPACITY = 0.08f;
    /** Longest side of the faded image (company logos are normalized to 600 px at most upstream). */
    static final int MAX_SIDE_PX = 600;
    /** Total length of the kept data URIs (≈ 8 MB). */
    static final long CACHE_MAX_WEIGHT = 8L * 1024 * 1024;

    /** Marker of an undecodable logo in the memo. */
    private static final String UNREADABLE = "";

    private static final Cache<String, String> CACHE = Caffeine.newBuilder()
            .maximumWeight(CACHE_MAX_WEIGHT)
            .weigher((String key, String uri) -> Math.max(1, uri.length()))
            .build();

    private LogoWatermark() {
    }

    /** The faded logo as a PNG {@code data:} URI; {@code null} without logo or when it cannot be decoded. */
    public static String dataUri(Logo logo) {
        if (logo == null || logo.content() == null || logo.content().length == 0) {
            return null;
        }
        byte[] content = logo.content();
        String cached = CACHE.get(sha256(content), k -> fade(content));
        return cached == null || cached.isEmpty() ? null : cached;
    }

    /**
     * Decode, shrink, fade, encode. {@link #UNREADABLE} when the bytes are not an image ImageIO reads (remembered);
     * {@code null} on an unexpected error (not remembered).
     */
    static String fade(byte[] content) {
        try {
            BufferedImage source = ImageIO.read(new ByteArrayInputStream(content));
            if (source == null || source.getWidth() <= 0 || source.getHeight() <= 0) {
                log.warn("INVOICE_PDF_WATERMARK_UNREADABLE reason=undecodable");
                return UNREADABLE;
            }
            BufferedImage faded = faded(source);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!ImageIO.write(faded, "png", out)) {
                log.warn("INVOICE_PDF_WATERMARK_UNREADABLE reason=no-png-writer");
                return null;
            }
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (IOException | RuntimeException e) {
            log.warn("INVOICE_PDF_WATERMARK_UNREADABLE error={}", e.getClass().getSimpleName());
            return null;
        }
    }

    /** ARGB copy, longest side ≤ {@link #MAX_SIDE_PX} (aspect kept), alpha × {@link #OPACITY}. */
    static BufferedImage faded(BufferedImage source) {
        int w = source.getWidth();
        int h = source.getHeight();
        double scale = Math.min(1d, (double) MAX_SIDE_PX / Math.max(w, h));
        int tw = Math.max(1, (int) Math.round(w * scale));
        int th = Math.max(1, (int) Math.round(h * scale));
        BufferedImage target = new BufferedImage(tw, th, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = target.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(source, 0, 0, tw, th, null);
        } finally {
            g.dispose();
        }
        int[] pixels = target.getRGB(0, 0, tw, th, null, 0, tw);
        for (int i = 0; i < pixels.length; i++) {
            int alpha = pixels[i] >>> 24;
            int faded = Math.round(alpha * OPACITY);
            pixels[i] = (faded << 24) | (pixels[i] & 0x00FFFFFF);
        }
        target.setRGB(0, 0, tw, th, pixels, 0, tw);
        return target;
    }

    static long cacheSize() {
        CACHE.cleanUp();
        return CACHE.estimatedSize();
    }

    static long cacheWeight() {
        CACHE.cleanUp();
        return CACHE.asMap().values().stream().mapToLong(v -> Math.max(1, v.length())).sum();
    }

    static void clearCache() {
        CACHE.invalidateAll();
        CACHE.cleanUp();
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
