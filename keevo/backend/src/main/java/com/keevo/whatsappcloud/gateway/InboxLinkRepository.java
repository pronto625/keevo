package com.keevo.whatsappcloud.gateway;

import java.util.Optional;
import java.util.UUID;

/** Port de {@code public.whatsapp_inbox_links} et {@code whatsapp_inbox_events} (V99). */
public interface InboxLinkRepository {

    record Link(UUID tenantId, String businessId, String sessionId, String wabaConnectionId, String inboxPhoneId,
                String metaPhoneNumberId, String displayPhoneNumber, String status) {
        public boolean connected() {
            return "CONNECTED".equals(status);
        }
    }

    Optional<Link> find(UUID tenantId);

    /** Le schéma de l'entreprise (vide si elle est supprimée). */
    Optional<String> tenantSchema(UUID tenantId);

    Optional<Link> findByInboxPhone(String inboxPhoneId);

    Optional<Link> findByWabaConnection(String wabaConnectionId);

    /** Crée la ligne de l'entreprise, ou met à jour sa session (nouvelle tentative de connexion). */
    void startSession(UUID tenantId, String businessId, String sessionId);

    void markConnected(UUID tenantId, String wabaConnectionId, String inboxPhoneId, String metaPhoneNumberId,
                       String displayPhoneNumber);

    void markDisconnected(UUID tenantId);

    /** Vrai la première fois qu'un événement est vu ; faux pour une livraison répétée. */
    boolean firstTime(String eventId, String type);

    /** Oublie un événement dont le traitement a échoué : Inbox le renverra et il sera retraité. */
    void forget(String eventId);

    int purgeEventsOlderThanDays(int days);
}
