package com.keevo.whatsappcloud.gateway.adapter.out.persistence;

import com.keevo.whatsappcloud.gateway.InboxLinkRepository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

/** JDBC de {@code public.whatsapp_inbox_links} et {@code whatsapp_inbox_events} (V99). Requêtes indexées, sans jointure large. */
@Repository
public class JdbcInboxLinkRepository implements InboxLinkRepository {

    private static final String COLUMNS = "tenant_id, business_id, session_id, waba_connection_id, inbox_phone_id, "
            + "meta_phone_number_id, display_phone_number, status";

    private final JdbcTemplate jdbc;

    public JdbcInboxLinkRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<Link> find(UUID tenantId) {
        return jdbc.query("SELECT " + COLUMNS + " FROM public.whatsapp_inbox_links WHERE tenant_id = ?",
                (rs, i) -> map(rs), tenantId).stream().findFirst();
    }

    @Override
    public Optional<String> tenantSchema(UUID tenantId) {
        return jdbc.query("SELECT schema_name FROM public.tenants WHERE id = ? AND status <> 'DELETED'",
                (rs, i) -> rs.getString(1), tenantId).stream().findFirst();
    }

    @Override
    public Optional<Link> findByInboxPhone(String inboxPhoneId) {
        return jdbc.query("SELECT " + COLUMNS + " FROM public.whatsapp_inbox_links WHERE inbox_phone_id = ?",
                (rs, i) -> map(rs), inboxPhoneId).stream().findFirst();
    }

    @Override
    public Optional<Link> findByWabaConnection(String wabaConnectionId) {
        return jdbc.query("SELECT " + COLUMNS + " FROM public.whatsapp_inbox_links WHERE waba_connection_id = ?",
                (rs, i) -> map(rs), wabaConnectionId).stream().findFirst();
    }

    /** Crée la ligne de l'entreprise, ou met à jour sa session (nouvelle tentative de connexion). */
    @Override
    public void startSession(UUID tenantId, String businessId, String sessionId) {
        jdbc.update("INSERT INTO public.whatsapp_inbox_links (tenant_id, business_id, session_id, status) "
                + "VALUES (?, ?, ?, 'PENDING') ON CONFLICT (tenant_id) DO UPDATE SET session_id = EXCLUDED.session_id, "
                + "status = CASE WHEN whatsapp_inbox_links.status = 'CONNECTED' THEN 'CONNECTED' ELSE 'PENDING' END, "
                + "updated_at = now()", tenantId, businessId, sessionId);
    }

    @Override
    public void markConnected(UUID tenantId, String wabaConnectionId, String inboxPhoneId, String metaPhoneNumberId,
                              String displayPhoneNumber) {
        jdbc.update("UPDATE public.whatsapp_inbox_links SET status = 'CONNECTED', waba_connection_id = ?, "
                        + "inbox_phone_id = ?, meta_phone_number_id = ?, display_phone_number = ?, "
                        + "connected_at = now(), updated_at = now() WHERE tenant_id = ?",
                wabaConnectionId, inboxPhoneId, metaPhoneNumberId, displayPhoneNumber, tenantId);
    }

    @Override
    public void markDisconnected(UUID tenantId) {
        jdbc.update("UPDATE public.whatsapp_inbox_links SET status = 'DISCONNECTED', waba_connection_id = NULL, "
                + "inbox_phone_id = NULL, meta_phone_number_id = NULL, session_id = NULL, updated_at = now() "
                + "WHERE tenant_id = ?", tenantId);
    }

    /** Vrai la première fois qu'un événement est vu ; faux pour une livraison répétée. */
    @Override
    public boolean firstTime(String eventId, String type) {
        return jdbc.update("INSERT INTO public.whatsapp_inbox_events (event_id, type) VALUES (?, ?) "
                + "ON CONFLICT (event_id) DO NOTHING", eventId, type) == 1;
    }

    /** Oublie un événement dont le traitement a échoué : Inbox le renverra et il sera retraité. */
    @Override
    public void forget(String eventId) {
        jdbc.update("DELETE FROM public.whatsapp_inbox_events WHERE event_id = ?", eventId);
    }

    @Override
    public int purgeEventsOlderThanDays(int days) {
        return jdbc.update("DELETE FROM public.whatsapp_inbox_events WHERE received_at < now() - make_interval(days => ?)",
                days);
    }

    private static Link map(java.sql.ResultSet rs) throws java.sql.SQLException {
        return new Link(rs.getObject("tenant_id", UUID.class), rs.getString("business_id"), rs.getString("session_id"),
                rs.getString("waba_connection_id"), rs.getString("inbox_phone_id"), rs.getString("meta_phone_number_id"),
                rs.getString("display_phone_number"), rs.getString("status"));
    }
}
