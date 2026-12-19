package com.keevo.whatsappcloud.gateway;

import com.keevo.shared.infrastructure.persistence.TenantContext;
import com.keevo.shared.infrastructure.web.ApiResponseWrapper;
import com.keevo.shared.module.EntitlementExempt;
import com.keevo.shared.module.RequiresEntitlement;
import com.keevo.whatsappcloud.module.WhatsAppCloudModule;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/**
 * Connexion du WhatsApp de l'entreprise par Bref Inbox. {@code POST /session} (propriétaire) renvoie l'adresse de la page
 * d'inscription hébergée à ouvrir dans le navigateur ; {@code GET} (tout membre) donne l'état, et finalise la connexion
 * quand Inbox a terminé la session ; {@code DELETE} (propriétaire) déconnecte.
 */
@RestController
@RequestMapping("/api/v1/whatsapp/connection")
public class InboxConnectionController {

    /** {@code target} : {@code app} (défaut) ou {@code web}, pour savoir où renvoyer la personne à la fin. */
    public record SessionRequest(@Size(max = 16) String mode, @Size(max = 2) String locale,
                                 @Size(max = 8) String target) {
    }

    public record SessionView(String url, Instant expiresAt) {
    }

    public record StatusView(boolean provider, boolean connected, boolean pending, String displayPhoneNumber) {
    }

    private final InboxConnectionService connection;

    public InboxConnectionController(InboxConnectionService connection) {
        this.connection = connection;
    }

    @PreAuthorize("hasAnyRole('OWNER','MANAGER','EMPLOYEE','VIEWER')")
    @RequiresEntitlement(value = WhatsAppCloudModule.ID, access = RequiresEntitlement.Access.READ)
    @GetMapping
    public ResponseEntity<ApiResponseWrapper<StatusView>> status() {
        InboxConnectionService.Status s = connection.status(TenantContext.requireCurrent());
        return ResponseEntity.ok(ApiResponseWrapper.ok(
                new StatusView(s.provider(), s.connected(), s.pending(), s.displayPhoneNumber())));
    }

    @PreAuthorize("hasRole('OWNER')")
    @RequiresEntitlement(WhatsAppCloudModule.ID)
    @PostMapping("/session")
    public ResponseEntity<ApiResponseWrapper<SessionView>> session(@RequestBody(required = false) SessionRequest body) {
        InboxConnectionService.SessionStarted s = connection.startSession(TenantContext.requireCurrent(),
                body == null ? null : body.mode(), body == null ? null : body.locale(),
                body == null ? null : body.target());
        return ResponseEntity.ok(ApiResponseWrapper.ok(new SessionView(s.url(), s.expiresAt())));
    }

    @PreAuthorize("hasRole('OWNER')")
    @EntitlementExempt("déconnexion du WhatsApp Business — toujours possible pour le propriétaire, même sans le module")
    @DeleteMapping
    public ResponseEntity<Void> disconnect() {
        connection.disconnect(TenantContext.requireCurrent());
        return ResponseEntity.noContent().build();
    }
}
