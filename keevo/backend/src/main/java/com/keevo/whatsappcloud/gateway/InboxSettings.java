package com.keevo.whatsappcloud.gateway;

/**
 * Réglages de Bref Inbox (moteur WhatsApp de Bref Point) : {@code apiUrl} (se termine par {@code /api/v1}),
 * {@code apiKey} (clé serveur {@code pk_live_…}, jamais envoyée au mobile ni au web), {@code webhookSecret}
 * ({@code whsec_…} de la destination déclarée chez Inbox) et {@code returnUrl} (page HTTPS où Inbox renvoie la personne
 * après l'inscription ; son domaine doit figurer dans les sites autorisés d'Inbox). Vide = Inbox désactivé.
 */
public record InboxSettings(String apiUrl, String apiKey, String webhookSecret, String returnUrl) {

    public InboxSettings {
        apiUrl = apiUrl == null ? "" : apiUrl.strip().replaceAll("/+$", "");
        apiKey = apiKey == null ? "" : apiKey.strip();
        webhookSecret = webhookSecret == null ? "" : webhookSecret.strip();
        returnUrl = returnUrl == null ? "" : returnUrl.strip();
    }

    public boolean enabled() {
        return !apiUrl.isEmpty() && !apiKey.isEmpty();
    }

    @Override
    public String toString() {
        return "InboxSettings[apiUrl=" + apiUrl + ", apiKey=" + (apiKey.isEmpty() ? "unset" : "set")
                + ", webhookSecret=" + (webhookSecret.isEmpty() ? "unset" : "set") + "]";
    }
}
