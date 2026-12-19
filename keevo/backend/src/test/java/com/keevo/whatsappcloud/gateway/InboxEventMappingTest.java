package com.keevo.whatsappcloud.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.keevo.whatsappcloud.webhook.application.WhatsAppWebhookService;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class InboxEventMappingTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Instant NOW = Instant.parse("2026-12-19T10:00:00Z");

    @Test
    void aReceivedTextBecomesAnInboundDeliveryKeyedByInboxsMessageId() throws Exception {
        var data = JSON.readTree("""
                {"messageId":"7a6d4b4c-1","phoneNumberId":"p","from":"237690000000","type":"text",
                 "content":{"text":{"body":"Bonjour"}},"contactName":"Awa","occurredAt":"2026-12-19T09:59:00Z"}""");
        var m = WhatsAppWebhookService.inboundOf(data, NOW);
        assertThat(m.id()).isEqualTo("7a6d4b4c-1");
        assertThat(m.from()).isEqualTo("237690000000");
        assertThat(m.type()).isEqualTo("text");
        assertThat(m.body()).isEqualTo("Bonjour");
        assertThat(m.contactName()).isEqualTo("Awa");
    }

    @Test
    void aTemplateButtonAnswerReadsAsText() throws Exception {
        var data = JSON.readTree("""
                {"messageId":"m2","from":"237690000000","type":"button","content":{"button":{"text":"STOP"}}}""");
        var m = WhatsAppWebhookService.inboundOf(data, NOW);
        assertThat(m.type()).isEqualTo("text");
        assertThat(m.body()).isEqualTo("STOP");
    }

    @Test
    void aMessageWithoutSenderOrIdIsDropped() throws Exception {
        assertThat(WhatsAppWebhookService.inboundOf(JSON.readTree("{\"messageId\":\"m\"}"), NOW)).isNull();
        assertThat(WhatsAppWebhookService.inboundOf(JSON.readTree("{\"from\":\"237690000000\"}"), NOW)).isNull();
    }
}
