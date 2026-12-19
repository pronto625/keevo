package com.keevo.whatsappcloud.gateway;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.keevo.whatsappcloud.template.application.WhatsAppTemplateService;
import com.keevo.whatsappcloud.webhook.application.WhatsAppWebhookService;
import com.keevo.whatsappcloud.inbox.domain.port.out.WhatsAppInboxRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.Clock;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Webhook de Bref Inbox : signature {@code BrefPoint-Signature} vérifiée sur le corps brut, événement dédoublonné par son
 * {@code id} (livraison « au moins une fois », ordre non garanti), puis routé vers l'entreprise par le numéro ou la
 * connexion d'Inbox. Un événement d'une entreprise inconnue est ignoré (200 : Inbox ne doit pas le renvoyer).
 *
 * <p>Traité dans ce lot : {@code connection.disconnected}. Les messages et les statuts ({@code message.*}) et les
 * templates ({@code template.*}) sont acceptés et journalisés seulement : leur stockage vient avec l'étape « envoi et
 * réception par Inbox » du plan, pour ne jamais écrire deux fois un même message (Meta en direct + Inbox).
 */
@Service
public class InboxWebhookService {

    private static final Logger log = LoggerFactory.getLogger(InboxWebhookService.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    public enum Result { ACCEPTED, IGNORED, REJECTED, RETRY }

    private final InboxSettings settings;
    private final InboxLinkRepository links;
    private final WhatsAppWebhookService storage;
    private final Clock clock;
    /** L'UUID chez Inbox du numéro de la plateforme (Bref Point) : ses messages vont à l'inbox de la plateforme. */
    private final String platformPhoneId;

    public InboxWebhookService(InboxSettings settings, InboxLinkRepository links, WhatsAppWebhookService storage,
                               Clock clock, @Value("${keevo.whatsapp.inbox.phone-number-id:}") String platformPhoneId) {
        this.platformPhoneId = platformPhoneId == null ? "" : platformPhoneId.strip();
        this.settings = settings;
        this.links = links;
        this.storage = storage;
        this.clock = clock;
    }

    public Result handle(byte[] rawBody, String signature) {
        if (!InboxWebhookSignature.isValid(settings.webhookSecret(), rawBody, signature, clock.instant().getEpochSecond())) {
            return Result.REJECTED;
        }
        JsonNode event;
        try {
            event = JSON.readTree(rawBody);
        } catch (IOException e) {
            return Result.IGNORED;
        }
        String id = event.path("id").asText("");
        String type = event.path("type").asText("");
        if (id.isBlank() || id.length() > 64 || type.isBlank() || type.length() > 64) {
            return Result.IGNORED;
        }
        if (!links.firstTime(id, type)) {
            return Result.IGNORED; // livraison répétée
        }
        try {
            boolean failed = process(type, event.path("data"));
            if (failed) {
                links.forget(id); // Inbox renverra l'événement
                return Result.RETRY;
            }
            return Result.ACCEPTED;
        } catch (RuntimeException e) {
            links.forget(id);
            log.error("[WhatsApp Inbox] event {} failed: {}", type, e.getClass().getSimpleName());
            return Result.RETRY;
        }
    }

    /** @return {@code true} when the event must be delivered again */
    private boolean process(String type, JsonNode data) {
        switch (type) {
            case "connection.disconnected" -> {
                String waba = data.path("wabaConnectionId").asText("");
                links.findByWabaConnection(waba).ifPresentOrElse(l -> {
                    links.markDisconnected(l.tenantId());
                    log.info("[WhatsApp Inbox] tenant {} disconnected by Inbox ({})", l.tenantId(),
                            data.path("reason").asText("unknown"));
                }, () -> log.debug("[WhatsApp Inbox] disconnection of an unknown connection ignored"));
                return false;
            }
            case "message.received" -> {
                WhatsAppWebhookService.InboundDelivery m = WhatsAppWebhookService.inboundOf(data, clock.instant());
                if (m == null) {
                    return false;
                }
                return isPlatform(data) ? storage.ingest(WhatsAppInboxRepository.PLATFORM, List.of(m), List.of())
                        : withSchema(byPhone(data), schema -> storage.ingest(schema, List.of(m), List.of()));
            }
            case "message.sent", "message.delivered", "message.read", "message.failed" -> {
                // a message written from the WhatsApp Business app (source business_app) is not stored yet
                String id = data.path("messageId").asText("");
                String status = type.substring("message.".length());
                if (id.isEmpty() || data.hasNonNull("source")) {
                    return false;
                }
                var delivery = List.of(new WhatsAppWebhookService.StatusDelivery(id, status));
                return isPlatform(data) ? storage.ingest(WhatsAppInboxRepository.PLATFORM, List.of(), delivery)
                        : withSchema(byPhone(data), schema -> storage.ingest(schema, List.of(), delivery));
            }
            case "template.status_updated" -> {
                String status = data.path("status").asText("").toUpperCase(Locale.ROOT);
                if (!List.of("APPROVED", "REJECTED", "PAUSED", "DISABLED", "PENDING").contains(status)) {
                    return false; // « deleted », etc.
                }
                Optional<InboxLinkRepository.Link> link = links.findByWabaConnection(
                        data.path("wabaConnectionId").asText(""));
                String reason = data.path("reason").asText(null);
                return withSchema(link, schema -> storage.ingestReviews(schema, List.of(
                        WhatsAppTemplateService.review(data.path("templateId").asText(null),
                                data.path("name").asText(null), data.path("language").asText(null), status, reason))));
            }
            default -> {
                log.debug("[WhatsApp Inbox] event {} accepted, not used yet", type);
                return false;
            }
        }
    }

    private boolean isPlatform(JsonNode data) {
        return !platformPhoneId.isEmpty() && platformPhoneId.equals(data.path("phoneNumberId").asText(""));
    }

    private Optional<InboxLinkRepository.Link> byPhone(JsonNode data) {
        String phone = data.path("phoneNumberId").asText("");
        return phone.isEmpty() ? Optional.empty() : links.findByInboxPhone(phone);
    }

    /** Runs {@code action} for the company of a connected link; an unknown or disconnected one is ignored. */
    private boolean withSchema(Optional<InboxLinkRepository.Link> link,
                               java.util.function.Predicate<String> action) {
        if (link.isEmpty() || !link.get().connected()) {
            log.debug("[WhatsApp Inbox] event for a number no company has connected: ignored");
            return false;
        }
        Optional<String> schema = links.tenantSchema(link.get().tenantId());
        return schema.isPresent() && action.test(schema.get());
    }
}
