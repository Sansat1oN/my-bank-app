package ru.lenta.spring.bank.transfer.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "resilience4j.circuitbreaker.configs.default.sliding-window-size=2",
        "resilience4j.circuitbreaker.configs.default.minimum-number-of-calls=2",
        "resilience4j.circuitbreaker.configs.default.wait-duration-in-open-state=2s",
        "resilience4j.circuitbreaker.configs.default.permitted-number-of-calls-in-half-open-state=1",
        "spring.config.name=transfer-test", "spring.config.import=classpath:transfer-oauth.properties",
        "spring.cloud.consul.enabled=false", "spring.security.oauth2.client.registration.transfer.client-secret=test-secret"
})
@AutoConfigureMockMvc
class TransferControllerTest {

    private static final String TRANSFER = """
            {"recipient":"diana","amount":7.01}
            """;
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final List<Call> calls = new CopyOnWriteArrayList<>();
    private static HttpServer server;
    private static volatile int accountsStatus;
    private static volatile int notificationsStatus;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private CircuitBreakerRegistry breakers;

    @MockitoBean
    private JwtDecoder decoder;

    @DynamicPropertySource
    static void downstreamServices(DynamicPropertyRegistry registry) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/token", exchange -> {
            String grant = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String credentials = Base64.getEncoder().encodeToString("transfer:test-secret".getBytes(StandardCharsets.UTF_8));
            boolean valid = "POST".equals(exchange.getRequestMethod())
                    && ("Basic " + credentials).equals(exchange.getRequestHeaders().getFirst("Authorization"))
                    && grant.equals("grant_type=client_credentials");
            respond(exchange, valid ? 200 : 401, valid
                    ? "{\"access_token\":\"transfer-service-token\",\"token_type\":\"Bearer\",\"expires_in\":3600}" : "{}");
        });
        server.createContext("/internal/accounts/transfers", exchange -> {
            recordCall(exchange);
            String body = switch (accountsStatus) {
                case 200 -> "{\"balance\":9007199254740992.01}";
                case 204 -> "";
                default -> "{}";
            };
            respond(exchange, accountsStatus, body);
        });
        server.createContext("/internal/notifications", exchange -> {
            recordCall(exchange);
            respond(exchange, notificationsStatus, "");
        });
        server.start();
        String uri = "http://127.0.0.1:" + server.getAddress().getPort();
        registry.add("spring.security.oauth2.client.provider.keycloak.token-uri", () -> uri + "/token");
        registry.add("spring.cloud.discovery.client.simple.instances.accounts[0].uri", () -> uri);
        registry.add("spring.cloud.discovery.client.simple.instances.notifications[0].uri", () -> uri);
    }

    @AfterAll
    static void stopServices() {
        server.stop(0);
    }

    @BeforeEach
    void resetServices() {
        breakers.getAllCircuitBreakers().forEach(CircuitBreaker::reset);
        calls.clear();
        accountsStatus = 200;
        notificationsStatus = 204;
        userToken("front-ui", "initiate", "andrey");
    }

    @Test
    void usesTokenSenderAndServiceCredentials() throws Exception {
        send("""
                {"recipient":"diana","amount":7.01,"sender":"diana"}
                """)
                .andExpect(status().isOk())
                .andExpect(content().string("{\"balance\":9007199254740992.01}"));

        assertThat(calls).extracting(Call::path).containsExactly("/internal/accounts/transfers", "/internal/notifications");
        assertThat(calls).extracting(Call::authorization).containsOnly("Bearer transfer-service-token");
        assertThat(calls.getFirst().body()).isEqualTo(JSON.readTree("""
                {"sender":"andrey","recipient":"diana","amount":7.01}
                """));
        assertThat(calls.getLast().body().get("login").asText()).isEqualTo("andrey");
        assertThat(calls.getLast().body().get("message").asText()).isEqualTo("Перевод пользователю diana: 7.01");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "0.001", "100000000000000000", "null"})
    void rejectsInvalidAmounts(String amount) throws Exception {
        send("{\"recipient\":\"diana\",\"amount\":" + amount + "}").andExpect(status().isBadRequest());
        assertThat(calls).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"amount\":1}", "{\"recipient\":\" \",\"amount\":1}",
            "{\"recipient\":\"andrey\",\"amount\":1}", "{\"recipient\":\"diana\"}"})
    void rejectsMissingFieldsAndSelfTransfer(String body) throws Exception {
        send(body).andExpect(status().isBadRequest());
        assertThat(calls).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"cash, initiate, andrey", "front-ui, profile, andrey", "front-ui, initiate, ''"})
    void requiresFrontClientRoleAndLogin(String client, String role, String login) throws Exception {
        userToken(client, role, login);
        send(TRANSFER).andExpect(status().isForbidden());
        assertThat(calls).isEmpty();
    }

    @Test
    void rejectsMissingToken() throws Exception {
        mvc.perform(post("/api/transfers").contentType("application/json").content(TRANSFER))
                .andExpect(status().isUnauthorized());
        assertThat(calls).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"409, 409", "404, 404", "400, 400", "503, 503", "401, 502", "204, 502"})
    void callsAccountsOnlyOnceAndSkipsNotificationOnFailure(int downstream, int expected) throws Exception {
        accountsStatus = downstream;
        send(TRANSFER).andExpect(status().is(expected));
        assertThat(calls).extracting(Call::path).containsExactly("/internal/accounts/transfers");
    }

    @Test
    void returnsConfirmedBalanceWhenNotificationFails() throws Exception {
        notificationsStatus = 503;
        send(TRANSFER).andExpect(status().isOk()).andExpect(content().string("{\"balance\":9007199254740992.01}"));
        assertThat(calls).extracting(Call::path).containsExactly("/internal/accounts/transfers", "/internal/notifications");
    }

    @Test
    void opensAfterAccountsFailuresAndRecoversOnSuccessfulProbe() throws Exception {
        accountsStatus = 503;
        send(TRANSFER).andExpect(status().isServiceUnavailable());
        send(TRANSFER).andExpect(status().isServiceUnavailable());
        accountsStatus = 200;
        send(TRANSFER).andExpect(status().isServiceUnavailable());
        assertThat(calls).extracting(Call::path).containsExactly("/internal/accounts/transfers", "/internal/accounts/transfers");

        await().atMost(Duration.ofSeconds(6)).untilAsserted(() -> send(TRANSFER).andExpect(status().isOk()));
        assertThat(calls).extracting(Call::path).containsExactly("/internal/accounts/transfers", "/internal/accounts/transfers",
                "/internal/accounts/transfers", "/internal/notifications");
        assertThat(breakers.circuitBreaker("accounts").getState()).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    @Test
    void keepsAcceptingOperationsAfterBusinessRejections() throws Exception {
        for (int statusCode : List.of(400, 404, 409)) {
            accountsStatus = statusCode;
            send(TRANSFER).andExpect(status().is(statusCode));
        }
        accountsStatus = 200;
        send(TRANSFER).andExpect(status().isOk());
        assertThat(calls).hasSize(5);
    }

    @Test
    void keepsConfirmedBalancesWhenNotificationsCircuitOpens() throws Exception {
        notificationsStatus = 503;
        for (int i = 0; i < 3; i++) {
            send(TRANSFER).andExpect(status().isOk()).andExpect(content().string("{\"balance\":9007199254740992.01}"));
        }
        assertThat(calls).extracting(Call::path).containsExactly("/internal/accounts/transfers", "/internal/notifications",
                "/internal/accounts/transfers", "/internal/notifications", "/internal/accounts/transfers");
    }

    private ResultActions send(String body) throws Exception {
        return mvc.perform(post("/api/transfers").header(HttpHeaders.AUTHORIZATION, "Bearer user-token")
                .contentType("application/json").content(body));
    }

    private void userToken(String client, String role, String login) {
        Jwt token = Jwt.withTokenValue("user-token").header("alg", "RS256").subject("subject")
                .claim("azp", client).claim("preferred_username", login)
                .claim("resource_access", Map.of("transfer", Map.of("roles", List.of(role))))
                .build();
        when(decoder.decode("user-token")).thenReturn(token);
    }

    private static void recordCall(HttpExchange exchange) throws IOException {
        calls.add(new Call(exchange.getRequestURI().getPath(), exchange.getRequestHeaders().getFirst("Authorization"),
                JSON.readTree(exchange.getRequestBody())));
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        try (exchange) {
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            if (bytes.length > 0) {
                exchange.getResponseBody().write(bytes);
            }
        }
    }

    private record Call(String path, String authorization, JsonNode body) {
    }
}
