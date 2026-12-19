package com.keevo.whatsappcloud.gateway;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Port vers l'API de Bref Inbox (une seule clé serveur ; chaque entreprise Keevo est une « entreprise connectée »). */
public interface InboxGateway {

    boolean isEnabled();

    /** Crée l'entreprise connectée (externalRef = identifiant de l'entreprise Keevo) → son identifiant. */
    String createBusiness(String name, String externalRef);

    /** Session d'inscription hébergée : {@code url} n'est donnée qu'à la création et vaut 30 minutes. */
    Session createSignupSession(String businessId, String returnUrl, String mode, String locale);

    /** L'état d'une session, relu côté serveur (le paramètre {@code status} du retour ne prouve rien). */
    SessionState signupSession(String businessId, String sessionId);

    /** Comptes WhatsApp et numéros de l'entreprise. */
    List<WabaConnection> connections(String businessId);

    void disconnect(String businessId, String wabaConnectionId);

    /**
     * Envoie un message (text, template…) depuis un numéro d'Inbox ({@code phoneId} = son UUID) → l'identifiant du
     * message chez Inbox (état « queued » : l'envoi à Meta se fait ensuite ; statuts par webhook). {@code idempotencyKey}
     * peut être {@code null}.
     */
    String sendMessage(String phoneId, String to, String type, Map<String, Object> payload, String idempotencyKey);

    /** Téléverse un fichier dans la bibliothèque d'Inbox → son identifiant (utilisable en {@code assetId}). */
    String uploadMedia(byte[] content, String mimeType, String filename);

    TemplateInfo createTemplate(String wabaConnectionId, String name, String language, String category,
                                List<Map<String, Object>> components);

    List<TemplateInfo> templates(String wabaConnectionId);

    void deleteTemplate(String wabaConnectionId, String name);

    record TemplateInfo(String id, String name, String language, String category, String status,
                        String rejectionReason) {
    }

    record Session(String id, String url, Instant expiresAt) {
        @Override
        public String toString() {
            return "Session[id=" + id + "]"; // l'URL porte un jeton secret
        }
    }

    record SessionState(String status, String phoneNumberId, String lastError) {
    }

    record WabaConnection(String id, String wabaId, String status, List<Phone> phones) {
    }

    record Phone(String id, String metaPhoneNumberId, String displayNumber, String verifiedName, String quality) {
    }
}
