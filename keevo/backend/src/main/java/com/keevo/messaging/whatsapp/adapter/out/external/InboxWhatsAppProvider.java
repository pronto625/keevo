package com.keevo.messaging.whatsapp.adapter.out.external;

import com.keevo.messaging.channel.adapter.out.external.ProviderHttp;
import com.keevo.messaging.channel.domain.model.Recipients;
import com.keevo.messaging.channel.domain.model.SendOutcome;
import com.keevo.messaging.whatsapp.adapter.out.config.InboxWhatsAppProperties;
import com.keevo.messaging.whatsapp.domain.port.out.WhatsAppProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Le numéro WhatsApp de la plateforme (codes de connexion, messages modèles) envoyé <b>par Bref Inbox</b> : {@code POST
 * {apiUrl}/messages}, clé d'API en Bearer, {@code to} au format {@code +…}, même modèle {@code bref_point_otp} que
 * {@link MetaWhatsAppProvider} (code en corps et en bouton URL 0). Inbox accepte le message (202, « queued ») et l'envoie
 * ensuite : un 2xx veut dire « pris en charge », la livraison se lit par son webhook. Une clé d'idempotence par envoi
 * protège d'un doublon si la réponse se perd. Modèles seulement (le texte libre reste aux autres fournisseurs).
 * Délai de lecture dépassé = {@link SendOutcome#UNKNOWN} (la chaîne n'envoie alors rien de plus : pas de second code).
 */
@Component
public class InboxWhatsAppProvider implements WhatsAppProvider {

    private static final Logger log = LoggerFactory.getLogger(InboxWhatsAppProvider.class);

    public static final String NAME = "inbox";

    private final RestTemplate http;
    private final InboxWhatsAppProperties properties;

    public InboxWhatsAppProvider(@Qualifier("channelRestTemplate") RestTemplate http,
                                 InboxWhatsAppProperties properties) {
        this.http = http;
        this.properties = properties;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean isConfigured() {
        return properties.isConfigured();
    }

    @Override
    public boolean supportsTemplates() {
        return true;
    }

    /** Jamais utilisé par la chaîne : le texte libre n'est possible que dans la fenêtre de 24 h. */
    @Override
    public SendOutcome sendText(String phone, String text) {
        return SendOutcome.FAILED;
    }

    @Override
    public SendOutcome sendCode(String phone, String code, String language) {
        List<String> languages = "fr".equals(language) ? List.of("fr", "en") : List.of("en");
        for (int i = 0; i < languages.size(); i++) {
            Attempt attempt = post(phone, otpTemplate(code, languages.get(i)));
            switch (attempt) {
                case SENT -> {
                    return SendOutcome.DELIVERED;
                }
                case UNKNOWN -> {
                    log.warn("[WhatsApp] inbox did not answer in time for {} — unknown outcome",
                            Recipients.maskPhone(phone));
                    return SendOutcome.UNKNOWN;
                }
                default -> {
                    // Inbox refuse (modèle absent dans cette langue, numéro…) : on tente l'anglais s'il reste
                    if (i == languages.size() - 1) {
                        return SendOutcome.FAILED;
                    }
                }
            }
        }
        return SendOutcome.FAILED;
    }

    @Override
    public SendOutcome sendTemplate(String phone, String template, String language, List<String> parameters) {
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("name", template);
        node.put("language", language);
        if (!parameters.isEmpty()) {
            node.put("components", List.of(Map.of("type", "body",
                    "parameters", parameters.stream().map(p -> Map.of("type", "text", "text", p)).toList())));
        }
        return switch (post(phone, node)) {
            case SENT -> SendOutcome.DELIVERED;
            case UNKNOWN -> {
                log.warn("[WhatsApp] inbox did not answer in time for template {} to {} — unknown outcome", template,
                        Recipients.maskPhone(phone));
                yield SendOutcome.UNKNOWN;
            }
            default -> {
                log.warn("[WhatsApp] inbox template {} not sent to {}", template, Recipients.maskPhone(phone));
                yield SendOutcome.FAILED;
            }
        };
    }

    /** {@code bref_point_otp} : le code en corps et en bouton URL d'index 0 (même mise en page que chez Meta). */
    Map<String, Object> otpTemplate(String code, String language) {
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("name", properties.otpTemplate());
        node.put("language", language);
        node.put("components", List.of(
                Map.of("type", "body", "parameters", List.of(Map.of("type", "text", "text", code))),
                new LinkedHashMap<>(Map.of("type", "button", "sub_type", "url", "index", "0",
                        "parameters", List.of(Map.of("type", "text", "text", code))))));
        return node;
    }

    enum Attempt { SENT, FAILED, UNKNOWN }

    private Attempt post(String phone, Map<String, Object> template) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("phoneNumberId", properties.phoneNumberId());
        body.put("to", "+" + (phone == null ? "" : phone.replaceAll("\\D", "")));
        body.put("type", "template");
        body.put("template", template);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
        headers.setBearerAuth(properties.apiKey());
        headers.set("Idempotency-Key", "keevo-" + UUID.randomUUID());
        try {
            ResponseEntity<String> response = http.exchange(properties.apiUrl() + "/messages", HttpMethod.POST,
                    new HttpEntity<>(body, headers), String.class);
            if (response.getStatusCode().is2xxSuccessful()) {
                return Attempt.SENT;
            }
            log.warn("[WhatsApp] inbox failed (HTTP {})", response.getStatusCode().value());
            return Attempt.FAILED;
        } catch (RestClientResponseException e) {
            log.warn("[WhatsApp] inbox failed (HTTP {})", e.getStatusCode().value());
            // 5xx : Inbox a pu prendre le message ; un second code ailleurs serait un doublon
            return e.getStatusCode().is5xxServerError() ? Attempt.UNKNOWN : Attempt.FAILED;
        } catch (ResourceAccessException e) {
            if (ProviderHttp.isReadTimeout(e)) {
                return Attempt.UNKNOWN;
            }
            log.warn("[WhatsApp] inbox failed (connection error)");
            return Attempt.FAILED;
        } catch (RuntimeException e) {
            log.warn("[WhatsApp] inbox failed ({})", e.getClass().getSimpleName());
            return Attempt.FAILED;
        }
    }
}
