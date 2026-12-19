package com.keevo.whatsappcloud.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.keevo.whatsappcloud.graph.domain.model.MetaGraphException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.ResourceAccessException;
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
        try {
            JsonNode r = call("POST", "/connected-businesses", Map.of("name", name, "externalRef", externalRef));
            return text(r, "id");
        } catch (MetaGraphException e) {
            // 409 : Inbox connaît déjà cette entreprise (créée depuis un autre backend, ou lien perdu) → on la reprend
            if (e.kind() == MetaGraphException.Kind.REFUSED && e.metaCode() == 409) {
                return findBusinessByExternalRef(externalRef).orElseThrow(() -> e);
            }
            throw e;
        }
    }

    private java.util.Optional<String> findBusinessByExternalRef(String externalRef) {
        JsonNode list = call("GET", "/connected-businesses?limit=200", null);
        for (JsonNode b : list.isArray() ? list : list.path("data")) {
            if (externalRef.equals(b.path("externalRef").asText(null))) {
                String id = b.path("id").asText(null);
                if (id != null && !id.isBlank()) {
                    log.info("[WhatsApp Inbox] existing connected business adopted for this company");
                    return java.util.Optional.of(id);
                }
            }
        }
        return java.util.Optional.empty();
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

    @Override
    public String sendMessage(String phoneId, String to, String type, Map<String, Object> payload, String idempotencyKey) {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("phoneNumberId", phoneId);
        body.put("to", to);
        body.put("type", type);
        body.putAll(payload);
        JsonNode r = call("POST", "/messages", body, idempotencyKey);
        String id = r.path("id").asText("");
        if (id.isBlank()) {
            // accepté sans identifiant : le message a peut-être été pris, jamais renvoyé
            throw MetaGraphException.unknown("send: no message id in Inbox's answer");
        }
        return id;
    }

    @Override
    public String uploadMedia(byte[] content, String mimeType, String filename) {
        if (!enabled) {
            throw MetaGraphException.unavailable("Bref Inbox not configured");
        }
        org.springframework.util.LinkedMultiValueMap<String, Object> form = new org.springframework.util.LinkedMultiValueMap<>();
        org.springframework.core.io.ByteArrayResource file = new org.springframework.core.io.ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return filename;
            }
        };
        org.springframework.http.HttpHeaders part = new org.springframework.http.HttpHeaders();
        part.setContentType(MediaType.parseMediaType(mimeType));
        form.add("file", new org.springframework.http.HttpEntity<>(file, part));
        try {
            JsonNode r = http.post().uri("/media").contentType(MediaType.MULTIPART_FORM_DATA).body(form)
                    .accept(MediaType.APPLICATION_JSON).retrieve()
                    .onStatus(HttpStatusCode::isError, (req, res) -> {
                        throw new InboxHttpException(res.getStatusCode().value());
                    }).body(JsonNode.class);
            return text(r == null ? com.fasterxml.jackson.databind.node.MissingNode.getInstance() : r, "id");
        } catch (InboxHttpException e) {
            log.warn("[WhatsApp Inbox] media upload refused ({})", e.status);
            throw e.status >= 500 ? MetaGraphException.unknown("Bref Inbox answered " + e.status)
                    : MetaGraphException.refused("Bref Inbox answered " + e.status, null, e.status);
        } catch (RestClientException e) {
            log.warn("[WhatsApp Inbox] media upload failed ({}: {})", e.getClass().getSimpleName(), e.getMessage());
            throw MetaGraphException.unavailable("Bref Inbox unreachable");
        }
    }

    @Override
    public TemplateInfo createTemplate(String wabaConnectionId, String name, String language, String category,
                                       List<Map<String, Object>> components) {
        JsonNode r = call("POST", "/waba-connections/" + seg(wabaConnectionId) + "/templates",
                Map.of("name", name, "language", language, "category", category, "components", components));
        return template(r);
    }

    @Override
    public List<TemplateInfo> templates(String wabaConnectionId) {
        JsonNode r = call("GET", "/waba-connections/" + seg(wabaConnectionId) + "/templates", null);
        List<TemplateInfo> out = new ArrayList<>();
        for (JsonNode t : r) {
            out.add(template(t));
        }
        return out;
    }

    @Override
    public void deleteTemplate(String wabaConnectionId, String name) {
        call("DELETE", "/waba-connections/" + seg(wabaConnectionId) + "/templates/" + seg(name), null);
    }

    private static TemplateInfo template(JsonNode t) {
        return new TemplateInfo(text(t, "id"), text(t, "name"), text(t, "language"), t.path("category").asText(null),
                t.path("status").asText("pending"), t.path("rejectionReason").asText(null));
    }

    private JsonNode call(String method, String path, Object body) {
        return call(method, path, body, null);
    }

    private JsonNode call(String method, String path, Object body, String idempotencyKey) {
        if (!enabled) {
            throw MetaGraphException.unavailable("Bref Inbox not configured");
        }
        try {
            RestClient.RequestBodySpec spec = http.method(org.springframework.http.HttpMethod.valueOf(method))
                    .uri(path).accept(MediaType.APPLICATION_JSON);
            if (idempotencyKey != null) {
                spec = spec.header("Idempotency-Key", idempotencyKey);
            }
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
            if (e.status >= 500) {
                // Inbox a échoué après avoir reçu la requête : elle a peut-être été prise
                throw MetaGraphException.unknown("Bref Inbox answered " + e.status);
            }
            throw MetaGraphException.refused("Bref Inbox answered " + e.status, null, e.status);
        } catch (ResourceAccessException e) {
            boolean timeout = e.getCause() instanceof java.net.SocketTimeoutException;
            log.warn("[WhatsApp Inbox] {} {} ({})", method, timeout ? "timed out" : "unreachable",
                    e.getCause() == null ? "I/O" : e.getCause().getClass().getSimpleName());
            throw timeout ? MetaGraphException.unknown("Bref Inbox read timeout")
                    : MetaGraphException.unavailable("Bref Inbox unreachable");
        } catch (RestClientException e) {
            log.warn("[WhatsApp Inbox] {} unreadable answer", method);
            throw MetaGraphException.unknown("Bref Inbox unreadable answer");
        }
    }

    private static String text(JsonNode n, String field) {
        String v = n.path(field).asText(null);
        if (v == null || v.isBlank()) {
            throw MetaGraphException.unknown("Bref Inbox answer without " + field);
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
