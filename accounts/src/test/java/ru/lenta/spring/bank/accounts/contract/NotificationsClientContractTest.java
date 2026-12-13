package ru.lenta.spring.bank.accounts.contract;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.contract.wiremock.AutoConfigureWireMock;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import ru.lenta.spring.bank.accounts.outbox.NotificationsClient;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "spring.config.name=accounts-api-test", "spring.cloud.consul.enabled=false",
        "spring.datasource.url=jdbc:tc:postgresql:16-alpine:///accounts", "spring.jpa.hibernate.ddl-auto=validate",
        "spring.cloud.discovery.client.simple.instances.notifications[0].uri=http://localhost:${wiremock.server.port}",
        "spring.security.oauth2.client.provider.keycloak.token-uri=http://localhost:${wiremock.server.port}/token"
})
@AutoConfigureWireMock(port = 0, stubs = "classpath*:/META-INF/ru.lenta.spring/notifications/*/mappings/**/*.json")
class NotificationsClientContractTest {

    @Autowired
    private NotificationsClient notifications;

    @Autowired
    private WireMockServer server;

    @MockitoBean
    private JwtDecoder decoder;

    @BeforeEach
    void configureTokenEndpoint() {
        server.resetRequests();
        server.stubFor(post(urlEqualTo("/token")).willReturn(okJson("""
                {"access_token":"accounts-token","token_type":"Bearer","expires_in":3600}
                """)));
    }

    @Test
    void sendsProfileNotification() {
        notifications.send("andrey", "Данные профиля обновлены");
        server.verify(1, postRequestedFor(urlEqualTo("/internal/notifications"))
                .withHeader("Authorization", equalTo("Bearer accounts-token"))
                .withRequestBody(equalToJson("""
                        {"login":"andrey","message":"Данные профиля обновлены"}
                        """)));
        assertThat(server.findAllUnmatchedRequests()).isEmpty();
    }
}
