package com.keevo.whatsappcloud.gateway;

import com.keevo.whatsappcloud.graph.domain.model.MetaGraphException;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HttpInboxGatewayAdoptTest {

    private HttpServer server;
    private String list;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/v1/connected-businesses", ex -> {
            boolean post = "POST".equals(ex.getRequestMethod());
            byte[] body = (post ? "{}" : list).getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(post ? 409 : 200, body.length);
            ex.getResponseBody().write(body);
            ex.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private HttpInboxGateway gateway() {
        return new HttpInboxGateway(new InboxSettings(
                "http://127.0.0.1:" + server.getAddress().getPort() + "/api/v1", "pk_live_test", "", ""));
    }

    @Test
    void on409TheExistingBusinessIsAdopted() {
        list = "[{\"id\":\"b-1\",\"externalRef\":\"other\"},{\"id\":\"b-2\",\"externalRef\":\"tenant-1\"}]";
        assertThat(gateway().createBusiness("Acme", "tenant-1")).isEqualTo("b-2");
    }

    @Test
    void on409WithoutMatchTheRefusalIsKept() {
        list = "[{\"id\":\"b-1\",\"externalRef\":\"other\"}]";
        assertThatThrownBy(() -> gateway().createBusiness("Acme", "tenant-1"))
                .isInstanceOf(MetaGraphException.class);
    }
}
