package com.keevo.whatsappcloud.gateway;

import com.keevo.shared.module.EntitlementExempt;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.Set;

/**
 * Page de retour de l'inscription hébergée de Bref Inbox (adresse HTTPS déclarée comme {@code returnUrl}), sans JWT : elle
 * ne fait que <b>rediriger</b> la personne vers l'app ({@code bref-point://whatsapp/connected}) ou vers le dashboard
 * ({@code keevo.whatsapp-cloud.inbox.dashboard-url}), avec le seul paramètre {@code status}. Les destinations sont fixes
 * (jamais lues de la requête : pas de redirection ouverte) et rien n'est modifié ici : l'état réel se relit par
 * {@code GET /api/v1/whatsapp/connection}, qui interroge Inbox. {@code Referrer-Policy: no-referrer}.
 */
@Hidden
@EntitlementExempt("retour de l'inscription Bref Inbox — redirection seule, aucune donnée, aucune écriture")
@RestController
@RequestMapping("/api/v1/whatsapp/connection/return")
public class InboxReturnController {

    static final String APP_URL = "bref-point://whatsapp/connected";
    private static final Set<String> STATUSES = Set.of("success", "error", "expired", "cancelled");

    private final InboxSettings settings;

    public InboxReturnController(InboxSettings settings) {
        this.settings = settings;
    }

    @GetMapping
    public ResponseEntity<Void> back(@RequestParam(name = "target", required = false) String target,
                                     @RequestParam(name = "status", required = false) String status) {
        String safeStatus = status != null && STATUSES.contains(status) ? status : "error";
        String base = "web".equals(target) && !settings.dashboardUrl().isEmpty() ? settings.dashboardUrl() : APP_URL;
        URI location = UriComponentsBuilder.fromUriString(base).queryParam("status", safeStatus).build().toUri();
        return ResponseEntity.status(HttpStatus.FOUND).location(location)
                .header(HttpHeaders.CACHE_CONTROL, "no-store").header("Referrer-Policy", "no-referrer").build();
    }
}
