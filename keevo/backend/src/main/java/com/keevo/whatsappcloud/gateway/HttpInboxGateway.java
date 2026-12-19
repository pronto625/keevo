package com.keevo.whatsappcloud.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.keevo.shared.domain.exception.DomainException;
import com.keevo.shared.domain.exception.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Appels HTTP vers Bref Inbox. La clé n'est ni journalisée ni renvoyée ; un échec ne montre jamais le corps reçu. */
public class HttpInboxGateway implements InboxGateway {

    private static final Logger log = LoggerFactory.getLogger(HttpInboxGateway.class);

    private final RestClient http;
    private final boolean enabled;

    public HttpInboxGateway(InboxSettings settings) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout(20_000);
        this.enabled = settings.enabled();
        this.http = RestClient.builder().baseUrl(settings.apiUrl()).requestFactory(factory)
                .defaultHeader("Authorization", "Bearer " + settings.apiKey()).build();
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public String createBusiness(String name, String externalRef) {
        JsonNode r = call("POST", "/connected-businesses", Map.of("name", name, "externalRef", externalRef));
        return text(r, "id");
    }

    @Override
    public Session createSignupSession(String businessId, String returnUrl, String mode, String locale) {
        Map<String, Object> body = mode == null
                ? Map.of("returnUrl", returnUrl, "locale", locale)
                : Map.of("returnUrl", returnUrl, "locale", locale, "mode", mode);
        JsonNode r = call("POST", "/connected-businesses/" + seg(businessId) + "/signup-sessions", body);
        String expires = r.path("expiresAt").asText(null);
        return new Session(text(r, "id"), text(r, "url"), expires == null ? null : Instant.parse(expires));
    }

    @Override
    public SessionState signupSession(String businessId, String sessionId) {
        JsonNode r = call("GET", "/connected-businesses/" + seg(businessId) + "/signup-sessions/" + seg(sessionId), null);
        return new SessionState(text(r, "status"), r.path("phoneNumberId").asText(null), r.path("lastError").asText(null));
    }

    @Override
    public List<WabaConnection> connections(String businessId) {
        JsonNode r = call("GET", "/connected-businesses/" + seg(businessId) + "/phone-numbers", null);
        List<WabaConnection> out = new ArrayList<>();
        for (JsonNode c : r) {
            List<Phone> phones = new ArrayList<>();
            for (JsonNode p : c.path("phoneNumbers")) {
                phones.add(new Phone(text(p, "id"), p.path("phoneNumberId").asText(null),
                        p.path("displayNumber").asText(null), p.path("verifiedName").asText(null),
                        p.path("qualityRating").asText(null)));
            }
            out.add(new WabaConnection(text(c, "id"), c.path("wabaId").asText(null), c.path("status").asText(null),
                    phones));
        }
        return out;
    }

    @Override
    public void disconnect(String businessId, String wabaConnectionId) {
        call("POST", "/connected-businesses/" + seg(businessId) + "/waba-connections/" + seg(wabaConnectionId)
                + "/disconnect", Map.of());
    }

    private JsonNode call(String method, String path, Object body) {
        if (!enabled) {
            throw new DomainException(ErrorCode.WHATSAPP_CLOUD_UNAVAILABLE, "Bref Inbox not configured");
        }
        try {
            RestClient.RequestBodySpec spec = http.method(org.springframework.http.HttpMethod.valueOf(method))
                    .uri(path).accept(MediaType.APPLICATION_JSON);
            if (body != null) {
                spec = spec.contentType(MediaType.APPLICATION_JSON).body(body);
            }
            JsonNode node = spec.retrieve()
                    .onStatus(HttpStatusCode::isError, (req, res) -> {
                        throw new InboxHttpException(res.getStatusCode().value());
                    })
                    .body(JsonNode.class);
            return node == null ? com.fasterxml.jackson.databind.node.MissingNode.getInstance() : node;
        } catch (InboxHttpException e) {
            log.warn("[WhatsApp Inbox] {} {} refused ({})", method, path.replaceAll("/[0-9a-f-]{20,}", "/…"), e.status);
            throw new DomainException(ErrorCode.WHATSAPP_CLOUD_META_ERROR, "Bref Inbox answered " + e.status);
        } catch (RestClientException e) {
            log.warn("[WhatsApp Inbox] {} unreachable ({})", method, e.getClass().getSimpleName());
            throw new DomainException(ErrorCode.WHATSAPP_CLOUD_META_ERROR, "Bref Inbox unreachable");
        }
    }

    private static String text(JsonNode n, String field) {
        String v = n.path(field).asText(null);
        if (v == null || v.isBlank()) {
            throw new DomainException(ErrorCode.WHATSAPP_CLOUD_META_ERROR, "Bref Inbox answer without " + field);
        }
        return v;
    }

    /** Un identifiant d'Inbox n'entre dans un chemin qu'après contrôle (pas de « ../ »). */
    private static String seg(String id) {
        if (id == null || !id.matches("^[A-Za-z0-9_-]{1,64}$")) {
            throw new IllegalArgumentException("invalid Inbox id");
        }
        return id;
    }

    private static final class InboxHttpException extends RuntimeException {
        final int status;

        InboxHttpException(int status) {
            super("HTTP " + status, null, false, false);
            this.status = status;
        }
    }
}
