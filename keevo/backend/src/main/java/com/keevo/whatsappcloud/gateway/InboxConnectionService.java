package com.keevo.whatsappcloud.gateway;

import com.keevo.shared.domain.exception.DomainException;
import com.keevo.shared.domain.exception.ErrorCode;
import com.keevo.shared.infrastructure.persistence.TenantSchema;
import com.keevo.whatsappcloud.config.MetaErrors;
import com.keevo.whatsappcloud.graph.domain.model.MetaGraphException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/**
 * Connexion du numéro WhatsApp d'une entreprise <em>par Bref Inbox</em> (page d'inscription hébergée) :
 * <ol>
 *   <li>{@link #startSession} crée l'entreprise connectée chez Inbox si besoin (une fois), puis une session ; renvoie
 *       l'URL à ouvrir (vaut 30 minutes, jamais journalisée ni stockée) ;</li>
 *   <li>{@link #status} relit la session chez Inbox tant que la ligne est PENDING : si elle est terminée, le numéro est
 *       lu et la ligne passe CONNECTED. Le paramètre {@code status} de l'adresse de retour ne prouve rien : seul Inbox
 *       fait foi ;</li>
 *   <li>{@link #disconnect} déconnecte le compte chez Inbox et marque la ligne DISCONNECTED (idempotent).</li>
 * </ol>
 * Ne touche pas à {@code whatsapp_accounts} : l'envoi et la réception de cette entreprise restent sur Meta en direct
 * tant que les étapes suivantes du plan (envoi, webhook de messages) ne sont pas livrées.
 */
@Service
public class InboxConnectionService {

    private static final Logger log = LoggerFactory.getLogger(InboxConnectionService.class);

    /** Ce que l'app lit. {@code pending} : une session est ouverte et le numéro n'est pas encore connecté. */
    public record Status(boolean provider, boolean connected, boolean pending, String displayPhoneNumber,
                         String quality) {
        static final Status NONE = new Status(false, false, false, null, null);
    }

    public record SessionStarted(String url, Instant expiresAt) {
        @Override
        public String toString() {
            return "SessionStarted[expiresAt=" + expiresAt + "]";
        }
    }

    private final InboxGateway inbox;
    private final InboxSettings settings;
    private final InboxLinkRepository links;
    private final JdbcTemplate jdbc;

    public InboxConnectionService(InboxGateway inbox, InboxSettings settings, InboxLinkRepository links,
                                  JdbcTemplate jdbc) {
        this.inbox = inbox;
        this.settings = settings;
        this.links = links;
        this.jdbc = jdbc;
    }

    public SessionStarted startSession(String schema, String mode, String locale, String target) {
        try {
            return doStartSession(schema, mode, locale, target);
        } catch (MetaGraphException e) {
            throw MetaErrors.of(e, false);
        }
    }

    private SessionStarted doStartSession(String schema, String mode, String locale, String target) {
        requireEnabled();
        if (settings.returnUrl().isEmpty()) {
            throw new DomainException(ErrorCode.WHATSAPP_CLOUD_UNAVAILABLE, "Inbox return URL not configured");
        }
        UUID tenantId = tenantId(schema);
        String businessId = links.find(tenantId).map(InboxLinkRepository.Link::businessId)
                .orElseGet(() -> inbox.createBusiness(tenantName(tenantId), tenantId.toString()));
        InboxGateway.Session session = inbox.createSignupSession(businessId, returnUrl(target),
                "coexistence".equals(mode) || "cloud_api".equals(mode) ? mode : null,
                "en".equals(locale) ? "en" : "fr");
        links.startSession(tenantId, businessId, session.id());
        log.info("[WhatsApp Inbox] signup session opened for tenant {}", schema);
        return new SessionStarted(session.url(), session.expiresAt());
    }

    public Status status(String schema) {
        UUID tenantId = tenantId(schema);
        Optional<InboxLinkRepository.Link> link = links.find(tenantId);
        if (link.isEmpty()) {
            return Status.NONE;
        }
        InboxLinkRepository.Link l = link.get();
        if ("PENDING".equals(l.status()) && l.sessionId() != null && inbox.isEnabled()) {
            try {
                l = refresh(l);
            } catch (MetaGraphException e) {
                log.warn("[WhatsApp Inbox] session not read ({})", e.kind()); // l'état reste « en attente »
            }
        }
        return new Status(true, l.connected(), "PENDING".equals(l.status()), l.displayPhoneNumber(), null);
    }

    public void disconnect(String schema) {
        UUID tenantId = tenantId(schema);
        links.find(tenantId).ifPresent(l -> {
            if (l.wabaConnectionId() != null) {
                try {
                    inbox.disconnect(l.businessId(), l.wabaConnectionId());
                } catch (MetaGraphException e) {
                    throw MetaErrors.of(e, false);
                }
            }
            links.markDisconnected(tenantId);
            log.info("[WhatsApp Inbox] number disconnected for tenant {}", schema);
        });
    }

    private InboxLinkRepository.Link refresh(InboxLinkRepository.Link l) {
        InboxGateway.SessionState state = inbox.signupSession(l.businessId(), l.sessionId());
        if (!"completed".equals(state.status()) || state.phoneNumberId() == null) {
            return l;
        }
        for (InboxGateway.WabaConnection c : inbox.connections(l.businessId())) {
            for (InboxGateway.Phone p : c.phones()) {
                if (state.phoneNumberId().equals(p.id()) || state.phoneNumberId().equals(p.metaPhoneNumberId())) {
                    links.markConnected(l.tenantId(), c.id(), p.id(), p.metaPhoneNumberId(), p.displayNumber());
                    log.info("[WhatsApp Inbox] number connected for tenant {}", l.tenantId());
                    return links.find(l.tenantId()).orElse(l);
                }
            }
        }
        return l;
    }

    /** L'adresse de retour de Keevo, avec la destination finale : {@code app} (mobile) ou {@code web} (dashboard). */
    String returnUrl(String target) {
        String t = "web".equals(target) ? "web" : "app";
        return settings.returnUrl() + (settings.returnUrl().contains("?") ? "&" : "?") + "target=" + t;
    }

    private void requireEnabled() {
        if (!inbox.isEnabled()) {
            throw new DomainException(ErrorCode.WHATSAPP_CLOUD_UNAVAILABLE, "Bref Inbox not configured");
        }
    }

    private UUID tenantId(String schema) {
        TenantSchema.validate(schema);
        return jdbc.queryForObject("SELECT id FROM public.tenants WHERE schema_name = ?", UUID.class, schema);
    }

    private String tenantName(UUID tenantId) {
        String name = jdbc.queryForObject("SELECT name FROM public.tenants WHERE id = ?", String.class, tenantId);
        String n = name == null ? "" : name.strip();
        return n.length() < 2 ? "Entreprise " + n : n;
    }
}
