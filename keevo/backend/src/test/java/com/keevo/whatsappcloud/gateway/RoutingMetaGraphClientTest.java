package com.keevo.whatsappcloud.gateway;

import com.keevo.whatsappcloud.graph.adapter.out.FakeMetaGraphClient;
import com.keevo.whatsappcloud.graph.domain.model.MetaGraphException;
import com.keevo.whatsappcloud.graph.domain.model.TemplateDraft;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RoutingMetaGraphClientTest {

    /** Inbox in memory: records what it is asked to send. */
    static final class RecordingInbox implements InboxGateway {
        final List<String> calls = new ArrayList<>();

        public boolean isEnabled() { return true; }
        public String createBusiness(String name, String externalRef) { return "b1"; }
        public Session createSignupSession(String b, String r, String m, String l) { return new Session("s1", "u", Instant.EPOCH); }
        public SessionState signupSession(String b, String s) { return new SessionState("pending", null, null); }
        public List<WabaConnection> connections(String b) { return List.of(); }
        public void disconnect(String b, String w) { calls.add("disconnect " + w); }

        public String sendMessage(String phoneId, String to, String type, Map<String, Object> payload, String key) {
            calls.add("send " + phoneId + " " + to + " " + type + " " + payload.keySet());
            return "inbox-msg-1";
        }

        public TemplateInfo createTemplate(String waba, String name, String lang, String cat, List<Map<String, Object>> c) {
            calls.add("create " + waba + " " + name + " " + c.size());
            return new TemplateInfo("t1", name, lang, cat, "pending", null);
        }

        public List<TemplateInfo> templates(String waba) {
            return List.of(new TemplateInfo("t1", "promo", "fr", "MARKETING", "approved", null));
        }

        public void deleteTemplate(String waba, String name) { calls.add("delete " + waba + " " + name); }
    }

    private final RecordingInbox inbox = new RecordingInbox();
    private final FakeMetaGraphClient direct = new FakeMetaGraphClient();
    private final RoutingMetaGraphClient client = new RoutingMetaGraphClient(direct, new InboxGraphClient(inbox));

    @Test
    void anInboxTokenSendsThroughInboxWithAPlusPrefixedNumber() {
        String id = client.sendText("phone-uuid", InboxGraphClient.token("waba-uuid"), "237690000000", "Bonjour");
        assertThat(id).isEqualTo("inbox-msg-1");
        assertThat(inbox.calls).containsExactly("send phone-uuid +237690000000 text [text]");
    }

    @Test
    void aTemplateIsSentWithItsComponentsAsGiven() {
        client.sendTemplate("phone-uuid", InboxGraphClient.token("w"), "237690000000", "bref_facture", "fr", List.of());
        assertThat(inbox.calls).containsExactly("send phone-uuid +237690000000 template [template]");
    }

    @Test
    void aMetaTokenNeverReachesInbox() {
        try {
            client.sendText("123", "EAAB-meta-token", "237690000000", "Bonjour");
        } catch (RuntimeException ignored) {
            // the fake may or may not accept it: only the routing matters here
        }
        assertThat(inbox.calls).isEmpty();
    }

    @Test
    void templatesUseTheConnectionCarriedByTheTokenAndKeepMetaStatusWords() {
        var created = client.createTemplate("ignored", InboxGraphClient.token("waba-uuid"),
                new TemplateDraft("promo", "MARKETING", "fr", "NONE", null, null, "Bonjour {{1}}", List.of("Awa"), null));
        assertThat(created.status()).isEqualTo("PENDING");
        assertThat(inbox.calls).containsExactly("create waba-uuid promo 1");
        assertThat(client.listTemplates("x", InboxGraphClient.token("waba-uuid")).get(0).status()).isEqualTo("APPROVED");
        client.deleteTemplate("x", InboxGraphClient.token("waba-uuid"), "promo");
        assertThat(inbox.calls).contains("delete waba-uuid promo");
    }

    @Test
    void mediaUploadsAreRefusedExplicitlyThroughInbox() {
        assertThatThrownBy(() -> client.uploadMedia("p", InboxGraphClient.token("w"), new byte[1], "application/pdf", "f.pdf"))
                .isInstanceOf(MetaGraphException.class)
                .extracting(e -> ((MetaGraphException) e).kind()).isEqualTo(MetaGraphException.Kind.REFUSED);
    }

    @Test
    void isEnabledWhenEitherSideIs() {
        assertThat(client.isEnabled()).isTrue();
    }
}
