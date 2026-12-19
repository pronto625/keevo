package com.keevo.whatsappcloud.gateway;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

/**
 * Authentification des webhooks de Bref Inbox : en-tête {@code BrefPoint-Signature: t=<secondes>,v1=<hex>}, HMAC-SHA256
 * de {@code "<t>.<corps brut>"} avec le secret {@code whsec_…}. Un envoi de plus de 5 minutes est refusé (rejeu).
 * Comparaison en temps constant ; secret ou en-tête absent = jamais valide.
 */
public final class InboxWebhookSignature {

    public static final long TOLERANCE_SECONDS = 300;

    private InboxWebhookSignature() {
    }

    public static boolean isValid(String secret, byte[] rawBody, String header, long nowSeconds) {
        if (secret == null || secret.isBlank() || rawBody == null || header == null) {
            return false;
        }
        String t = null;
        String v1 = null;
        for (String part : header.split(",")) {
            int at = part.indexOf('=');
            if (at < 0) {
                continue;
            }
            String key = part.substring(0, at).strip();
            String value = part.substring(at + 1).strip();
            if (key.equals("t")) {
                t = value;
            } else if (key.equals("v1")) {
                v1 = value;
            }
        }
        if (t == null || v1 == null || v1.length() != 64) {
            return false;
        }
        long seconds;
        byte[] received;
        try {
            seconds = Long.parseLong(t);
            received = HexFormat.of().parseHex(v1.toLowerCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return false;
        }
        if (Math.abs(nowSeconds - seconds) > TOLERANCE_SECONDS) {
            return false;
        }
        return MessageDigest.isEqual(received, sign(secret, t, rawBody));
    }

    /** {@code t=…,v1=…} d'un corps (les tests signent ainsi). */
    public static String header(String secret, long seconds, byte[] rawBody) {
        return "t=" + seconds + ",v1=" + HexFormat.of().formatHex(sign(secret, Long.toString(seconds), rawBody));
    }

    private static byte[] sign(String secret, String t, byte[] rawBody) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update((t + ".").getBytes(StandardCharsets.UTF_8));
            return mac.doFinal(rawBody);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 unavailable");
        }
    }
}
