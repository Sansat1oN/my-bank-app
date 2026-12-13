package ru.lenta.spring.bank.accounts.controller;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.config.name=accounts-api-test",
        "spring.cloud.consul.enabled=false",
        "spring.datasource.url=jdbc:tc:postgresql:16-alpine:///accounts",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureMockMvc
@Transactional
class AccountControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private JwtDecoder decoder;

    @ParameterizedTest
    @CsvSource({"andrey, diana, 123.45", "diana, andrey, 100.00"})
    @Sql(statements = "UPDATE accounts SET balance = 123.45 WHERE login = 'andrey'")
    void returnsBalanceOfTokenOwner(String login, String otherLogin, double expectedBalance) throws Exception {
        mvc.perform(get("/api/accounts/me").param("login", otherLogin)
                        .header(HttpHeaders.AUTHORIZATION, bearer(login, "front-ui", "profile")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.login").value(login))
                .andExpect(jsonPath("$.balance").value(expectedBalance));
    }

    @ParameterizedTest
    @CsvSource({"andrey, diana, Диана, Соколова", "diana, andrey, Андрей, Петров"})
    void returnsOnlyOtherRecipientsAndTheirNames(String login, String otherLogin, String firstName, String lastName)
            throws Exception {
        mvc.perform(get("/api/accounts/recipients")
                        .header(HttpHeaders.AUTHORIZATION, bearer(login, "front-ui", "profile")))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        [{"login":"%s","firstName":"%s","lastName":"%s"}]
                        """.formatted(otherLogin, firstName, lastName), JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/accounts/me", "/api/accounts/recipients"})
    void requiresBearerToken(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @CsvSource({"cash, profile", "front-ui, adjust-balance"})
    void requiresFrontClientAndProfileRole(String client, String role) throws Exception {
        mvc.perform(get("/api/accounts/me")
                        .header(HttpHeaders.AUTHORIZATION, bearer("andrey", client, role)))
                .andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/accounts/me", "/api/accounts/recipients"})
    void requiresExistingAccount(String path) throws Exception {
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer("unknown", "front-ui", "profile")))
                .andExpect(status().isNotFound());
    }

    private String bearer(String login, String client, String role) {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "RS256")
                .subject("subject-" + login)
                .claim("azp", client)
                .claim("preferred_username", login)
                .claim("resource_access", Map.of("accounts", Map.of("roles", List.of(role))))
                .build();
        when(decoder.decode(jwt.getTokenValue())).thenReturn(jwt);
        return "Bearer " + jwt.getTokenValue();
    }
}
