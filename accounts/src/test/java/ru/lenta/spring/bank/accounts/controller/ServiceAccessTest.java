package ru.lenta.spring.bank.accounts.controller;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.client.endpoint.OAuth2ClientCredentialsGrantRequest;
import org.springframework.security.oauth2.client.endpoint.RestClientClientCredentialsTokenResponseClient;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.MountableFile;

import java.math.BigDecimal;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.config.name=accounts-api-test", "spring.config.import=classpath:notifications-client.properties",
        "spring.cloud.consul.enabled=false",
        "spring.datasource.url=jdbc:tc:postgresql:16-alpine:///accounts", "accounts.outbox.cron=-"
})
@TestPropertySource("classpath:application.properties")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@Sql(statements = """
        INSERT INTO accounts (login, first_name, last_name, birth_date, balance) VALUES
            ('access-sender', 'Sender', 'Test', DATE '1990-01-01', 100.00),
            ('access-recipient', 'Recipient', 'Test', DATE '1990-01-01', 100.00);
        """)
@Sql(statements = "DELETE FROM accounts WHERE login IN ('access-sender','access-recipient')",
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class ServiceAccessTest {

    private static final String DEPOSIT = """
            {"login":"access-sender","action":"DEPOSIT","amount":7.01}
            """;
    private static final String TRANSFER = """
            {"sender":"access-sender","recipient":"access-recipient","amount":7.01}
            """;
    private static final GenericContainer<?> keycloak = new GenericContainer<>("quay.io/keycloak/keycloak:26.8.2")
            .withExposedPorts(8080)
            .withCommand("start-dev", "--import-realm")
            .withCopyFileToContainer(MountableFile.forClasspathResource("keycloak/bank-realm.json"),
                    "/opt/keycloak/data/import/bank-realm.json")
            .withEnv("ACCOUNTS_CLIENT_SECRET", "accounts-test-secret")
            .withEnv("CASH_CLIENT_SECRET", "cash-test-secret")
            .withEnv("TRANSFER_CLIENT_SECRET", "transfer-test-secret")
            .withEnv("FRONT_UI_CLIENT_SECRET", "front-test-secret")
            .withEnv("ANDREY_PASSWORD", "andrey-test-password")
            .withEnv("DIANA_PASSWORD", "diana-test-password")
            .waitingFor(Wait.forHttp("/realms/bank/.well-known/openid-configuration"))
            .withStartupTimeout(Duration.ofMinutes(3));

    @Autowired
    private MockMvc mvc;
    @Autowired
    private JdbcTemplate jdbc;

    @DynamicPropertySource
    static void identityProvider(DynamicPropertyRegistry registry) {
        keycloak.start();
        registry.add("KEYCLOAK_ISSUER_URI", ServiceAccessTest::issuer);
    }

    @AfterAll
    static void stopKeycloak() {
        keycloak.stop();
    }

    @Test
    void cashCanAdjustBalanceButCannotTransfer() throws Exception {
        String token = bearer("cash");
        submit(token, "cash", DEPOSIT).andExpect(status().isOk());
        submit(token, "transfers", TRANSFER).andExpect(status().isForbidden());
        assertBalances("107.01", "100.00");
    }

    @Test
    void transferCanMoveMoneyButCannotApplyCash() throws Exception {
        String token = bearer("transfer");
        submit(token, "transfers", TRANSFER).andExpect(status().isOk());
        submit(token, "cash", DEPOSIT).andExpect(status().isForbidden());
        assertBalances("92.99", "107.01");
    }

    @ParameterizedTest
    @ValueSource(strings = {"cash", "transfer"})
    void serviceRolesCannotReadUserProfiles(String client) throws Exception {
        String token = bearer(client);
        mvc.perform(get("/api/accounts/me").header(AUTHORIZATION, token)).andExpect(status().isForbidden());
        mvc.perform(get("/api/accounts/recipients").header(AUTHORIZATION, token)).andExpect(status().isForbidden());
    }

    @Test
    void rejectsAccountsServiceTokenIssuedForNotifications() throws Exception {
        String token = bearer("accounts");
        submit(token, "cash", DEPOSIT).andExpect(status().isUnauthorized());
        submit(token, "transfers", TRANSFER).andExpect(status().isUnauthorized());
        assertBalances("100.00", "100.00");
    }

    private static String issuer() {
        return "http://" + keycloak.getHost() + ":" + keycloak.getMappedPort(8080) + "/realms/bank";
    }

    private String bearer(String client) {
        var registration = ClientRegistration.withRegistrationId(client)
                .clientId(client).clientSecret(client + "-test-secret")
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .tokenUri(issuer() + "/protocol/openid-connect/token").build();
        var response = new RestClientClientCredentialsTokenResponseClient()
                .getTokenResponse(new OAuth2ClientCredentialsGrantRequest(registration));
        return "Bearer " + response.getAccessToken().getTokenValue();
    }

    private ResultActions submit(String token, String operation, String body) throws Exception {
        return mvc.perform(post("/internal/accounts/" + operation).header(AUTHORIZATION, token)
                .contentType("application/json").content(body));
    }

    private void assertBalances(String sender, String recipient) {
        assertThat(jdbc.queryForObject("SELECT balance FROM accounts WHERE login = 'access-sender'", BigDecimal.class))
                .isEqualByComparingTo(sender);
        assertThat(jdbc.queryForObject("SELECT balance FROM accounts WHERE login = 'access-recipient'", BigDecimal.class))
                .isEqualByComparingTo(recipient);
    }
}
