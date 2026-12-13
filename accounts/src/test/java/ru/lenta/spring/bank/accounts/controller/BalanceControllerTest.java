package ru.lenta.spring.bank.accounts.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

@SpringBootTest(properties = {
        "spring.config.name=accounts-api-test",
        "spring.cloud.consul.enabled=false",
        "spring.datasource.url=jdbc:tc:postgresql:16-alpine:///accounts",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureMockMvc
@Sql(statements = """
        INSERT INTO accounts VALUES ('alice', 'Alice', 'Test', DATE '1990-01-01', 100.00),
                                    ('bob', 'Bob', 'Test', DATE '1990-01-01', 100.00);
        """)
@Sql(statements = "DELETE FROM accounts WHERE login IN ('alice', 'bob')", executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class BalanceControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @MockitoBean
    private JwtDecoder decoder;

    @BeforeEach
    void configureTokens() {
        token("cash", "adjust-balance");
        token("front-ui", "profile");
        token("transfer", "transfer-balance");
    }

    @Test
    void depositsAndWithdrawsExactAmounts() throws Exception {
        assertThat(cash("DEPOSIT", "0.12")).isEqualTo(200);
        assertThat(balance("alice")).isEqualByComparingTo("100.12");
        assertThat(cash("WITHDRAW", "100.12")).isEqualTo(200);
        assertThat(balance("alice")).isEqualByComparingTo("0.00");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "0.001", "100000000000000000", "null"})
    void rejectsInvalidCashAmount(String amount) throws Exception {
        assertThat(cash("DEPOSIT", amount)).isEqualTo(400);
        assertThat(balance("alice")).isEqualByComparingTo("100.00");
    }

    @Test
    void allowsOnlyCashClientToAdjustBalance() throws Exception {
        for (String client : List.of("front-ui", "transfer")) {
            assertThat(send("/cash", client, cashBody("DEPOSIT", "1"))).isEqualTo(403);
        }
        assertThat(balance("alice")).isEqualByComparingTo("100.00");
    }

    @Test
    void simultaneousWithdrawalsCannotOverdraw() throws Exception {
        assertThat(concurrent(() -> cash("WITHDRAW", "70"), () -> cash("WITHDRAW", "70")))
                .containsExactlyInAnyOrder(200, 409);
        assertThat(balance("alice")).isEqualByComparingTo("30.00");
    }

    @Test
    void transfersBetweenAccountsAndPreservesTotal() throws Exception {
        assertThat(transfer("alice", "bob", "31.17")).isEqualTo(200);
        assertThat(balance("alice")).isEqualByComparingTo("68.83");
        assertThat(balance("bob")).isEqualByComparingTo("131.17");
    }

    @Test
    void oppositeTransfersCompleteWithoutLosingMoney() throws Exception {
        assertThat(concurrent(() -> transfer("alice", "bob", "30.15"), () -> transfer("bob", "alice", "10.10")))
                .containsExactly(200, 200);
        assertThat(balance("alice")).isEqualByComparingTo("79.95");
        assertThat(balance("bob")).isEqualByComparingTo("120.05");
    }

    @Test
    void rollsBackWhenRecipientCannotBeCredited() throws Exception {
        jdbc.update("UPDATE accounts SET balance = 99999999999999999.99 WHERE login = 'bob'");
        assertThat(transfer("alice", "bob", "0.01")).isEqualTo(409);
        assertThat(balance("alice")).isEqualByComparingTo("100.00");
        assertThat(balance("bob")).isEqualByComparingTo("99999999999999999.99");
    }

    @ParameterizedTest
    @CsvSource({
            "alice, alice, 1, 400", "alice, absent, 1, 404", "absent, bob, 1, 404",
            "alice, bob, 100.01, 409", "alice, bob, 0, 400", "alice, bob, -1, 400", "alice, bob, 1.001, 400"
    })
    void rejectsTransferWithoutChangingEitherBalance(String sender, String recipient, String amount, int status)
            throws Exception {
        assertThat(transfer(sender, recipient, amount)).isEqualTo(status);
        assertThat(balance("alice")).isEqualByComparingTo("100.00");
        assertThat(balance("bob")).isEqualByComparingTo("100.00");
    }

    @ParameterizedTest
    @ValueSource(strings = {"cash", "front-ui"})
    void onlyTransferClientCanTransfer(String client) throws Exception {
        assertThat(send("/transfers", client, transferBody("alice", "bob", "1.00"))).isEqualTo(403);
        assertThat(balance("alice")).isEqualByComparingTo("100.00");
        assertThat(balance("bob")).isEqualByComparingTo("100.00");
    }

    private int transfer(String sender, String recipient, String amount) throws Exception {
        return send("/transfers", "transfer", transferBody(sender, recipient, amount));
    }

    private String transferBody(String sender, String recipient, String amount) {
        return """
                {"sender":"%s","recipient":"%s","amount":%s}
                """.formatted(sender, recipient, amount);
    }

    private int cash(String action, String amount) throws Exception {
        return send("/cash", "cash", cashBody(action, amount));
    }

    private String cashBody(String action, String amount) {
        return """
                {"login":"alice","action":"%s","amount":%s}
                """.formatted(action, amount);
    }

    private BigDecimal balance(String login) {
        return jdbc.queryForObject("SELECT balance FROM accounts WHERE login = ?", BigDecimal.class, login);
    }

    private int send(String path, String client, String body) throws Exception {
        return mvc.perform(post("/internal/accounts" + path)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + client)
                        .contentType("application/json").content(body))
                .andReturn().getResponse().getStatus();
    }

    private void token(String client, String role) {
        Jwt jwt = Jwt.withTokenValue(client).header("alg", "RS256").subject(client)
                .claim("azp", client).claim("resource_access", Map.of("accounts", Map.of("roles", List.of(role))))
                .build();
        when(decoder.decode(client)).thenReturn(jwt);
    }

    private List<Integer> concurrent(Callable<Integer> first, Callable<Integer> second) throws Exception {
        var ready = new CountDownLatch(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var results = List.of(first, second).stream().map(action -> pool.submit(() -> {
                ready.countDown();
                if (!ready.await(5, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("Concurrent request did not start");
                }
                return action.call();
            })).toList();
            return List.of(results.get(0).get(15, TimeUnit.SECONDS), results.get(1).get(15, TimeUnit.SECONDS));
        }
    }
}
