package com.keevo.whatsappcloud.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;

class InboxReturnControllerTest {

    private final InboxReturnController web = new InboxReturnController(
            new InboxSettings("u", "k", "s", "r", "https://dash.example.com/whatsapp"));
    private final InboxReturnController noDashboard = new InboxReturnController(new InboxSettings("u", "k", "s", "r"));

    @Test
    void theAppTargetGoesToTheAppScheme() {
        var r = web.back("app", "success");
        assertThat(r.getStatusCode()).isEqualTo(HttpStatus.FOUND);
        assertThat(r.getHeaders().getLocation()).hasToString("bref-point://whatsapp/connected?status=success");
    }

    @Test
    void theWebTargetGoesToTheConfiguredDashboardPage() {
        assertThat(web.back("web", "cancelled").getHeaders().getLocation())
                .hasToString("https://dash.example.com/whatsapp?status=cancelled");
    }

    @Test
    void anUnknownStatusIsNeverForwardedAndTheDestinationIsNeverReadFromTheRequest() {
        assertThat(web.back("https://evil.example", "<script>").getHeaders().getLocation())
                .hasToString("bref-point://whatsapp/connected?status=error");
        assertThat(noDashboard.back("web", "success").getHeaders().getLocation())
                .hasToString("bref-point://whatsapp/connected?status=success");
    }

    @Test
    void theReturnAddressCarriesTheTarget() {
        var service = new InboxConnectionService(null, new InboxSettings("u", "k", "s", "https://x.test/return"), null, null);
        assertThat(service.returnUrl("web")).isEqualTo("https://x.test/return?target=web");
        assertThat(service.returnUrl(null)).isEqualTo("https://x.test/return?target=app");
        assertThat(service.returnUrl("../x")).isEqualTo("https://x.test/return?target=app");
    }
}
