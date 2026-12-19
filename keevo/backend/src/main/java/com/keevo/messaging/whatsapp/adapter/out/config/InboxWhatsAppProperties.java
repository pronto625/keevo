package com.keevo.messaging.whatsapp.adapter.out.config;

/**
 * {@code keevo.whatsapp.inbox.*} : le numéro WhatsApp de la plateforme (Bref Point) <em>par Bref Inbox</em> : {@code apiUrl}
 * (se termine par {@code /api/v1}), {@code apiKey} (clé serveur d'Inbox) et {@code phoneNumberId} (l'UUID du numéro chez
 * Inbox, pas l'identifiant de Meta). Jamais journalisé.
 */
public record InboxWhatsAppProperties(String apiUrl, String apiKey, String phoneNumberId, String otpTemplate) {

    public InboxWhatsAppProperties {
        apiUrl = apiUrl == null ? "" : apiUrl.strip().replaceAll("/+$", "");
        apiKey = apiKey == null ? "" : apiKey.strip();
        phoneNumberId = phoneNumberId == null ? "" : phoneNumberId.strip();
        otpTemplate = otpTemplate == null || otpTemplate.isBlank() ? MetaWhatsAppProperties.DEFAULT_OTP_TEMPLATE
                : otpTemplate.strip();
    }

    public boolean isConfigured() {
        return !apiUrl.isEmpty() && !apiKey.isEmpty() && !phoneNumberId.isEmpty();
    }

    @Override
    public String toString() {
        return "InboxWhatsAppProperties[configured=" + isConfigured() + "]";
    }
}
