package ru.lenta.spring.bank.transfer.contract;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.contract.wiremock.AutoConfigureWireMock;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;
import ru.lenta.spring.bank.transfer.dto.TransferRequest;
import ru.lenta.spring.bank.transfer.service.TransferService;

import java.math.BigDecimal;

import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "spring.config.name=transfer-test", "spring.cloud.consul.enabled=false",
        "spring.config.import=classpath:transfer-oauth.properties",
        "resilience4j.circuitbreaker.configs.default.sliding-window-size=5",
        "spring.cloud.discovery.client.simple.instances.accounts[0].uri=http://localhost:${wiremock.server.port}",
        "spring.cloud.discovery.client.simple.instances.notifications[0].uri=http://localhost:${wiremock.server.port}",
        "spring.security.oauth2.client.provider.keycloak.token-uri=http://localhost:${wiremock.server.port}/token"
})
@AutoConfigureWireMock(port = 0, stubs = {
        "classpath*:/META-INF/ru.lenta.spring/accounts/*/mappings/**/*.json",
        "classpath*:/META-INF/ru.lenta.spring/notifications/*/mappings/**/*.json"
})
class TransferClientContractTest {

    @Autowired
    private TransferService service;

    @Autowired
    private WireMockServer server;

    @MockitoBean
    private JwtDecoder decoder;

    @BeforeEach
    void configureTokenEndpoint() {
        server.resetRequests();
        server.stubFor(post(urlEqualTo("/token")).willReturn(okJson("""
                {"access_token":"transfer-token","token_type":"Bearer","expires_in":3600}
                """)));
    }

    @Test
    void transfersMoneyAndSendsNotification() {
        var result = service.transfer("andrey", new TransferRequest("diana", new BigDecimal("12.34")));
        assertThat(result.balance()).isEqualByComparingTo("87.66");
        server.verify(1, postRequestedFor(urlEqualTo("/internal/accounts/transfers"))
                .withHeader("Authorization", equalTo("Bearer transfer-token")));
        server.verify(1, postRequestedFor(urlEqualTo("/internal/notifications"))
                .withHeader("Authorization", equalTo("Bearer transfer-token"))
                .withRequestBody(equalToJson("""
                        {"login":"andrey","message":"Перевод пользователю diana: 12.34"}
                        """)));
        assertThat(server.findAllUnmatchedRequests()).isEmpty();
    }

    @Test
    void reportsInsufficientFundsWithoutSendingNotification() {
        var request = new TransferRequest("diana", new BigDecimal("100.01"));
        assertThatThrownBy(() -> service.transfer("andrey", request))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        ex -> assertThat(ex.getStatusCode().value()).isEqualTo(409));
        server.verify(1, postRequestedFor(urlEqualTo("/internal/accounts/transfers"))
                .withHeader("Authorization", equalTo("Bearer transfer-token")));
        server.verify(0, postRequestedFor(urlEqualTo("/internal/notifications")));
        assertThat(server.findAllUnmatchedRequests()).isEmpty();
    }
}
