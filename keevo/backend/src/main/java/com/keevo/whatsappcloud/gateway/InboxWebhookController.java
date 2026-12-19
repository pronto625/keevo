package com.keevo.whatsappcloud.gateway;

import com.keevo.shared.module.EntitlementExempt;
import io.swagger.v3.oas.annotations.Hidden;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;

/**
 * Webhook de Bref Inbox, sans JWT ({@code SecurityConfig.PUBLIC_PATHS}) : authentifié par {@code BrefPoint-Signature}.
 * Réponses : 200 traité ou ignoré, 403 signature invalide, 413 corps de plus de 1 Mo, 500 traitement à rejouer (Inbox
 * réessaie jusqu'à 8 fois).
 */
@Hidden
@EntitlementExempt("webhook de Bref Inbox — public, signature BrefPoint-Signature, routé vers l'entreprise par numéro")
@RestController
@RequestMapping("/api/v1/whatsapp/inbox-webhook")
public class InboxWebhookController {

    static final int MAX_BODY = 1024 * 1024;

    private final InboxWebhookService webhooks;

    public InboxWebhookController(InboxWebhookService webhooks) {
        this.webhooks = webhooks;
    }

    @PostMapping
    public ResponseEntity<String> receive(HttpServletRequest request,
                                          @RequestHeader(name = "BrefPoint-Signature", required = false) String signature) {
        byte[] body;
        try (InputStream in = request.getInputStream()) {
            body = in.readNBytes(MAX_BODY + 1);
        } catch (IOException e) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("{\"status\":\"invalid\"}");
        }
        if (body.length > MAX_BODY) {
            return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body("{\"status\":\"too_large\"}");
        }
        return switch (webhooks.handle(body, signature)) {
            case ACCEPTED -> ResponseEntity.ok("{\"status\":\"ok\"}");
            case IGNORED -> ResponseEntity.ok("{\"status\":\"ignored\"}");
            case REJECTED -> ResponseEntity.status(HttpStatus.FORBIDDEN).body("{\"status\":\"forbidden\"}");
            case RETRY -> ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("{\"status\":\"retry\"}");
        };
    }
}
