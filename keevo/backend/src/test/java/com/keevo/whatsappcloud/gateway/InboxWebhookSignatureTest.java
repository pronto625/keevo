package com.keevo.whatsappcloud.gateway;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class InboxWebhookSignatureTest {

    private static final String SECRET = "whsec_test";
    private static final byte[] BODY = "{\"id\":\"e1\",\"type\":\"message.sent\"}".getBytes(StandardCharsets.UTF_8);
    private static final long NOW = 1_800_000_000L;

    @Test
    void acceptsAFreshSignedBody() {
        assertThat(InboxWebhookSignature.isValid(SECRET, BODY, InboxWebhookSignature.header(SECRET, NOW, BODY), NOW))
                .isTrue();
    }

    @Test
    void refusesATamperedBodyAWrongSecretAndAMissingHeader() {
        String header = InboxWebhookSignature.header(SECRET, NOW, BODY);
        assertThat(InboxWebhookSignature.isValid(SECRET, "{}".getBytes(StandardCharsets.UTF_8), header, NOW)).isFalse();
        assertThat(InboxWebhookSignature.isValid("whsec_other", BODY, header, NOW)).isFalse();
        assertThat(InboxWebhookSignature.isValid(SECRET, BODY, null, NOW)).isFalse();
        assertThat(InboxWebhookSignature.isValid(SECRET, BODY, "garbage", NOW)).isFalse();
        assertThat(InboxWebhookSignature.isValid("", BODY, header, NOW)).isFalse();
    }

    @Test
    void refusesAReplayOlderThanFiveMinutes() {
        String header = InboxWebhookSignature.header(SECRET, NOW - 301, BODY);
        assertThat(InboxWebhookSignature.isValid(SECRET, BODY, header, NOW)).isFalse();
        assertThat(InboxWebhookSignature.isValid(SECRET, BODY, InboxWebhookSignature.header(SECRET, NOW - 299, BODY), NOW))
                .isTrue();
    }
}
