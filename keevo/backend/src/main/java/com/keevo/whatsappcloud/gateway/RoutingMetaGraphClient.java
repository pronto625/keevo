package com.keevo.whatsappcloud.gateway;

import com.keevo.whatsappcloud.graph.domain.model.MetaTemplate;
import com.keevo.whatsappcloud.graph.domain.model.PhoneNumberInfo;
import com.keevo.whatsappcloud.graph.domain.model.TemplateDraft;
import com.keevo.whatsappcloud.graph.domain.port.out.MetaGraphClient;

import java.util.List;
import java.util.Map;

/**
 * Le client Graph de l'application : un appel dont le « jeton » est celui d'une entreprise connectée par Bref Inbox
 * ({@link InboxGraphClient#owns}) part par Inbox, tout autre par Meta en direct. La bascule est donc par entreprise
 * (son lien Inbox), sans drapeau global, et réversible en retirant le lien.
 */
public class RoutingMetaGraphClient implements MetaGraphClient {

    private final MetaGraphClient direct;
    private final InboxGraphClient inbox;

    public RoutingMetaGraphClient(MetaGraphClient direct, InboxGraphClient inbox) {
        this.direct = direct;
        this.inbox = inbox;
    }

    /** Le client Meta en direct (tests : le faux client en mémoire). */
    public MetaGraphClient direct() {
        return direct;
    }

    private MetaGraphClient pick(String token) {
        return InboxGraphClient.owns(token) ? inbox : direct;
    }

    @Override
    public boolean isEnabled() {
        return direct.isEnabled() || inbox.isEnabled();
    }

    @Override
    public String exchangeCode(String code) {
        return direct.exchangeCode(code);
    }

    @Override
    public PhoneNumberInfo phoneNumber(String wabaId, String phoneNumberId, String token) {
        return pick(token).phoneNumber(wabaId, phoneNumberId, token);
    }

    @Override
    public void subscribeApp(String wabaId, String token) {
        pick(token).subscribeApp(wabaId, token);
    }

    @Override
    public String sendText(String phoneNumberId, String token, String to, String body) {
        return pick(token).sendText(phoneNumberId, token, to, body);
    }

    @Override
    public String sendTemplate(String phoneNumberId, String token, String to, String name, String language,
                               List<Map<String, Object>> components) {
        return pick(token).sendTemplate(phoneNumberId, token, to, name, language, components);
    }

    @Override
    public String uploadMedia(String phoneNumberId, String token, byte[] content, String mimeType, String filename) {
        return pick(token).uploadMedia(phoneNumberId, token, content, mimeType, filename);
    }

    @Override
    public String uploadHeaderSample(String token, byte[] content, String mimeType, String filename) {
        return pick(token).uploadHeaderSample(token, content, mimeType, filename);
    }

    @Override
    public MetaTemplate createTemplate(String wabaId, String token, TemplateDraft draft) {
        return pick(token).createTemplate(wabaId, token, draft);
    }

    @Override
    public List<MetaTemplate> listTemplates(String wabaId, String token) {
        return pick(token).listTemplates(wabaId, token);
    }

    @Override
    public void deleteTemplate(String wabaId, String token, String name) {
        pick(token).deleteTemplate(wabaId, token, name);
    }
}
