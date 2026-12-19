package com.keevo.messaging.whatsapp.adapter.out.external;

import com.keevo.messaging.channel.domain.model.SendOutcome;
import com.keevo.messaging.whatsapp.adapter.out.config.InboxWhatsAppProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.net.SocketTimeoutException;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InboxWhatsAppProviderTest {

    private static final String URL = "https://inbox.example/api/v1/messages";

    @Mock RestTemplate http;
    private InboxWhatsAppProvider provider;

    @BeforeEach
    void setUp() {
        provider = new InboxWhatsAppProvider(http,
                new InboxWhatsAppProperties("https://inbox.example/api/v1/", "pk_live_secret", "phone-uuid", null));
    }

    @SuppressWarnings("unchecked")
    @Test
    void sendsTheOtpTemplateWithAPlusNumberTheKeyAndAnIdempotencyKey() {
        when(http.exchange(eq(URL), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenReturn(ResponseEntity.status(HttpStatus.ACCEPTED).body("{}"));
        assertThat(provider.sendCode("+237699000080", "482913", "fr")).isEqualTo(SendOutcome.DELIVERED);
        ArgumentCaptor<HttpEntity<Map<String, Object>>> sent = ArgumentCaptor.forClass(HttpEntity.class);
        verify(http).exchange(eq(URL), eq(HttpMethod.POST), sent.capture(), eq(String.class));
        Map<String, Object> body = sent.getValue().getBody();
        assertThat(body).containsEntry("phoneNumberId", "phone-uuid").containsEntry("to", "+237699000080")
                .containsEntry("type", "template");
        Map<String, Object> template = (Map<String, Object>) body.get("template");
        assertThat(template).containsEntry("name", "bref_point_otp").containsEntry("language", "fr");
        assertThat((List<?>) template.get("components")).hasSize(2);
        assertThat(sent.getValue().getHeaders().getFirst("Authorization")).isEqualTo("Bearer pk_live_secret");
        assertThat(sent.getValue().getHeaders().getFirst("Idempotency-Key")).startsWith("keevo-");
    }

    @Test
    void aRefusedFrenchTemplateIsRetriedInEnglishThenFails() {
        when(http.exchange(eq(URL), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenThrow(HttpClientErrorException.create(HttpStatus.UNPROCESSABLE_ENTITY, "x", null, new byte[0], null));
        assertThat(provider.sendCode("+237699000080", "482913", "fr")).isEqualTo(SendOutcome.FAILED);
        verify(http, times(2)).exchange(eq(URL), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class));
    }

    @Test
    void aTimeoutOrAServerErrorIsUnknownSoNoSecondCodeGoesOut() {
        when(http.exchange(eq(URL), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenThrow(new ResourceAccessException("read", new SocketTimeoutException("Read timed out")));
        assertThat(provider.sendCode("+237699000080", "482913", "en")).isEqualTo(SendOutcome.UNKNOWN);
        when(http.exchange(eq(URL), eq(HttpMethod.POST), any(HttpEntity.class), eq(String.class)))
                .thenThrow(HttpServerErrorException.create(HttpStatus.BAD_GATEWAY, "x", null, new byte[0], null));
        assertThat(provider.sendTemplate("+237699000080", "bref_point_welcome", "fr", List.of("Awa")))
                .isEqualTo(SendOutcome.UNKNOWN);
    }

    @Test
    void isConfiguredOnlyWithUrlKeyAndPhone() {
        assertThat(provider.isConfigured()).isTrue();
        assertThat(new InboxWhatsAppProvider(http, new InboxWhatsAppProperties("u", "k", "", null)).isConfigured()).isFalse();
        assertThat(provider.supportsTemplates()).isTrue();
        assertThat(provider.sendText("+237699000080", "x")).isEqualTo(SendOutcome.FAILED);
    }
}
