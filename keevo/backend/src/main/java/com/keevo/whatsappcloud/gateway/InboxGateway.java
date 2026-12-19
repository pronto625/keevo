package com.keevo.whatsappcloud.gateway;

import java.time.Instant;
import java.util.List;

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
