package ru.lenta.spring.bank.cash.contract;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.contract.wiremock.AutoConfigureWireMock;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;
import ru.lenta.spring.bank.cash.dto.CashRequest;
import ru.lenta.spring.bank.cash.service.CashService;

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
        "spring.config.name=cash-test", "spring.cloud.consul.enabled=false",
        "spring.config.import=classpath:cash-oauth.properties",
        "resilience4j.circuitbreaker.configs.default.sliding-window-size=5",
        "spring.cloud.discovery.client.simple.instances.accounts[0].uri=http://localhost:${wiremock.server.port}",
        "spring.cloud.discovery.client.simple.instances.notifications[0].uri=http://localhost:${wiremock.server.port}",
        "spring.security.oauth2.client.provider.keycloak.token-uri=http://localhost:${wiremock.server.port}/token"
})
@AutoConfigureWireMock(port = 0, stubs = {
        "classpath*:/META-INF/ru.lenta.spring/accounts/*/mappings/**/*.json",
        "classpath*:/META-INF/ru.lenta.spring/notifications/*/mappings/**/*.json"
})
class CashClientContractTest {

    @Autowired
    private CashService service;

    @Autowired
    private WireMockServer server;

    @MockitoBean
    private JwtDecoder decoder;

    @BeforeEach
    void configureTokenEndpoint() {
        server.resetRequests();
        server.stubFor(post(urlEqualTo("/token")).willReturn(okJson("""
                {"access_token":"cash-token","token_type":"Bearer","expires_in":3600}
                """)));
    }

    @ParameterizedTest
    @CsvSource({"DEPOSIT,112.34,Пополнение счёта", "WITHDRAW,87.66,Снятие со счёта"})
    void appliesCashAndSendsNotification(CashRequest.Action action, String balance, String operation) {
        var result = service.apply("andrey", new CashRequest(action, new BigDecimal("12.34")));
        assertThat(result.balance()).isEqualByComparingTo(balance);
        server.verify(1, postRequestedFor(urlEqualTo("/internal/accounts/cash"))
                .withHeader("Authorization", equalTo("Bearer cash-token")));
        server.verify(1, postRequestedFor(urlEqualTo("/internal/notifications"))
                .withHeader("Authorization", equalTo("Bearer cash-token"))
                .withRequestBody(equalToJson("""
                        {"login":"andrey","message":"%s: 12.34"}
                        """.formatted(operation))));
        assertThat(server.findAllUnmatchedRequests()).isEmpty();
    }

    @Test
    void reportsInsufficientFundsWithoutSendingNotification() {
        var request = new CashRequest(CashRequest.Action.WITHDRAW, new BigDecimal("100.01"));
        assertThatThrownBy(() -> service.apply("andrey", request))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        ex -> assertThat(ex.getStatusCode().value()).isEqualTo(409));
        server.verify(1, postRequestedFor(urlEqualTo("/internal/accounts/cash"))
                .withHeader("Authorization", equalTo("Bearer cash-token")));
        server.verify(0, postRequestedFor(urlEqualTo("/internal/notifications")));
        assertThat(server.findAllUnmatchedRequests()).isEmpty();
    }
}
