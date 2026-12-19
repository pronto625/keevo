package com.keevo.whatsappcloud.gateway;

import com.keevo.whatsappcloud.graph.adapter.out.HttpMetaGraphClient;
import com.keevo.whatsappcloud.graph.domain.model.MetaGraphException;
import com.keevo.whatsappcloud.graph.domain.model.MetaTemplate;
import com.keevo.whatsappcloud.graph.domain.model.PhoneNumberInfo;
import com.keevo.whatsappcloud.graph.domain.model.TemplateDraft;
import com.keevo.whatsappcloud.graph.domain.port.out.MetaGraphClient;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link MetaGraphClient} sur Bref Inbox, pour une entreprise dont le numéro est connecté par Inbox. Les identifiants
 * circulent dans les arguments existants du port, sans changer les appelants :
 * <ul>
 *   <li>{@code phoneNumberId} = l'UUID du numéro chez Inbox ;</li>
 *   <li>{@code token} = {@value #TOKEN_PREFIX} + l'UUID de la connexion WhatsApp chez Inbox (jamais un jeton Meta ;
 *       la clé d'Inbox reste dans {@link InboxSettings}) ; {@code wabaId} = le même UUID.</li>
 * </ul>
 * Un envoi est « queued » chez Inbox : l'identifiant renvoyé est celui d'Inbox, repris par ses webhooks pour les statuts.
 * Un fichier (facture PDF, exemple d'en-tête d'un modèle) est téléversé dans la bibliothèque d'Inbox ; l'identifiant
 * renvoyé est {@value #ASSET_PREFIX} + l'id d'Inbox, que cette classe convertit en {@code assetId} (envoi d'un modèle) ou
 * {@code example.asset_id} (création d'un modèle). La connexion se fait par {@link InboxConnectionService}.
 */
public class InboxGraphClient implements MetaGraphClient {

    public static final String TOKEN_PREFIX = "inbox:";
    static final String ASSET_PREFIX = "asset:";

    private final InboxGateway inbox;

    public InboxGraphClient(InboxGateway inbox) {
        this.inbox = inbox;
    }

    /** Le « jeton » d'une entreprise connectée par Inbox. */
    public static String token(String wabaConnectionId) {
        return TOKEN_PREFIX + wabaConnectionId;
    }

    public static boolean owns(String token) {
        return token != null && token.startsWith(TOKEN_PREFIX);
    }

    @Override
    public boolean isEnabled() {
        return inbox.isEnabled();
    }

    @Override
    public String exchangeCode(String code) {
        throw unsupported("exchange-code");
    }

    @Override
    public PhoneNumberInfo phoneNumber(String wabaId, String phoneNumberId, String token) {
        throw unsupported("phone-number");
    }

    @Override
    public void subscribeApp(String wabaId, String token) {
        throw unsupported("subscribe-app");
    }

    @Override
    public String sendText(String phoneNumberId, String token, String to, String body) {
        Map<String, Object> text = new LinkedHashMap<>();
        text.put("body", body);
        return inbox.sendMessage(phoneNumberId, plus(to), "text", Map.of("text", text), null);
    }

    @Override
    public String sendTemplate(String phoneNumberId, String token, String to, String name, String language,
                               List<Map<String, Object>> components) {
        Map<String, Object> template = new LinkedHashMap<>();
        template.put("name", name);
        template.put("language", language);
        template.put("components", withAssetIds(components));
        return inbox.sendMessage(phoneNumberId, plus(to), "template", Map.of("template", template), null);
    }

    @Override
    public String uploadMedia(String phoneNumberId, String token, byte[] content, String mimeType, String filename) {
        return ASSET_PREFIX + inbox.uploadMedia(content, mimeType, filename);
    }

    @Override
    public String uploadHeaderSample(String token, byte[] content, String mimeType, String filename) {
        return ASSET_PREFIX + inbox.uploadMedia(content, mimeType, filename);
    }

    @Override
    public MetaTemplate createTemplate(String wabaId, String token, TemplateDraft draft) {
        InboxGateway.TemplateInfo t = inbox.createTemplate(connection(token), draft.name(), draft.language(),
                draft.category(), withAssetExample(HttpMetaGraphClient.components(draft)));
        return new MetaTemplate(t.id(), t.name(), t.language(), meta(t.status()), t.rejectionReason());
    }

    @Override
    public List<MetaTemplate> listTemplates(String wabaId, String token) {
        return inbox.templates(connection(token)).stream()
                .map(t -> new MetaTemplate(t.id(), t.name(), t.language(), meta(t.status()), t.rejectionReason(),
                        t.category(), null, null))
                .toList();
    }

    @Override
    public void deleteTemplate(String wabaId, String token, String name) {
        inbox.deleteTemplate(connection(token), name);
    }

    /**
     * Modèle à envoyer : un média d'en-tête {@code {document: {id: "asset:<uuid>", filename}}} devient
     * {@code {document: {assetId: <uuid>, filename}}} (Inbox le téléverse chez Meta à l'envoi). Le reste est transmis tel quel.
     */
    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> withAssetIds(List<Map<String, Object>> components) {
        return components.stream().map(component -> {
            if (!"header".equals(component.get("type")) || !(component.get("parameters") instanceof List<?> parameters)) {
                return component;
            }
            List<Object> converted = parameters.stream().map(p -> {
                if (!(p instanceof Map<?, ?> param)) {
                    return p;
                }
                Object kind = param.get("type");
                Object media = kind == null ? null : param.get(kind);
                if (!(media instanceof Map<?, ?> m) || !(m.get("id") instanceof String id) || !id.startsWith(ASSET_PREFIX)) {
                    return p;
                }
                Map<String, Object> fixed = new LinkedHashMap<>((Map<String, Object>) m);
                fixed.remove("id");
                fixed.put("assetId", id.substring(ASSET_PREFIX.length()));
                Map<String, Object> out = new LinkedHashMap<>((Map<String, Object>) param);
                out.put((String) kind, fixed);
                return (Object) out;
            }).toList();
            Map<String, Object> out = new LinkedHashMap<>(component);
            out.put("parameters", converted);
            return out;
        }).toList();
    }

    /** Modèle à créer : l'exemple d'en-tête média {@code header_handle: ["asset:<uuid>"]} devient {@code asset_id}. */
    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> withAssetExample(List<Map<String, Object>> components) {
        return components.stream().map(component -> {
            if (!(component.get("example") instanceof Map<?, ?> example)
                    || !(example.get("header_handle") instanceof List<?> handles) || handles.isEmpty()
                    || !(handles.get(0) instanceof String handle) || !handle.startsWith(ASSET_PREFIX)) {
                return component;
            }
            Map<String, Object> out = new LinkedHashMap<>(component);
            out.put("example", Map.of("asset_id", handle.substring(ASSET_PREFIX.length())));
            return out;
        }).toList();
    }

    /** L'UUID de la connexion porté par le « jeton ». */
    static String connection(String token) {
        if (!owns(token) || token.length() == TOKEN_PREFIX.length()) {
            throw MetaGraphException.refused("not an Inbox connection", null, -1);
        }
        return token.substring(TOKEN_PREFIX.length());
    }

    /** Inbox écrit « approved », Keevo et Meta « APPROVED ». */
    static String meta(String status) {
        return status == null ? "PENDING" : status.toUpperCase(java.util.Locale.ROOT);
    }

    private static String plus(String digits) {
        return digits.startsWith("+") ? digits : "+" + digits;
    }

    private static MetaGraphException unsupported(String operation) {
        return MetaGraphException.refused(operation + ": not available through Bref Inbox yet", null, -1);
    }
}
