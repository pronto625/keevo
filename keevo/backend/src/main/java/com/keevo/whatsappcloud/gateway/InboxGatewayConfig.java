package com.keevo.whatsappcloud.gateway;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

/** {@code keevo.whatsapp-cloud.inbox.*} : désactivé tant que l'URL et la clé de l'API d'Inbox ne sont pas données. */
@Configuration
public class InboxGatewayConfig {

    @Bean
    public InboxSettings inboxSettings(Environment env) {
        return new InboxSettings(env.getProperty("keevo.whatsapp-cloud.inbox.api-url", ""),
                env.getProperty("keevo.whatsapp-cloud.inbox.api-key", ""),
                env.getProperty("keevo.whatsapp-cloud.inbox.webhook-secret", ""),
                env.getProperty("keevo.whatsapp-cloud.inbox.return-url", ""),
                env.getProperty("keevo.whatsapp-cloud.inbox.dashboard-url", ""));
    }

    @Bean
    public InboxGateway inboxGateway(InboxSettings settings) {
        return new HttpInboxGateway(settings);
    }
}
