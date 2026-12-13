package ru.lenta.spring.bank.frontui.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.config.name=front-test", "spring.cloud.consul.enabled=false",
        "spring.config.import=classpath:front-oauth.properties",
        "spring.security.oauth2.client.provider.keycloak.authorization-uri=http://localhost/authorize",
        "spring.security.oauth2.client.provider.keycloak.token-uri=http://localhost/token",
        "spring.security.oauth2.client.provider.keycloak.jwk-set-uri=http://localhost/keys"
})
@AutoConfigureMockMvc
class MainControllerTest {

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ClientRegistrationRepository registrations;
    @Autowired
    private OAuth2AuthorizedClientService clients;
    private static HttpServer gateway;
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final List<JsonNode> updates = new CopyOnWriteArrayList<>();
    private static final List<JsonNode> cashRequests = new CopyOnWriteArrayList<>();
    private static volatile int cashStatus;
    private static final List<JsonNode> transferRequests = new CopyOnWriteArrayList<>();
    private static volatile int transferStatus;

    @DynamicPropertySource
    static void registerGateway(DynamicPropertyRegistry registry) throws IOException {
        gateway = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        gateway.createContext("/api/accounts/me", exchange -> {
            if ("PUT".equals(exchange.getRequestMethod())) {
                if (!"Bearer andrey-token".equals(exchange.getRequestHeaders().getFirst(HttpHeaders.AUTHORIZATION))) {
                    respond(exchange, 403, "{}");
                    return;
                }
                var update = JSON.readTree(exchange.getRequestBody());
                updates.add(update);
                respond(exchange, update.path("lastName").asText().equals("Отклонено") ? 400 : 200, "{}");
                return;
            }
            switch (exchange.getRequestHeaders().getFirst(HttpHeaders.AUTHORIZATION)) {
                case "Bearer andrey-token" -> respond(exchange, 200, """
                        {"firstName":"Андрей","lastName":"Петров","birthDate":"2001-01-01","balance":9007199254740992.01}
                        """);
                case "Bearer diana-token" -> respond(exchange, 200, """
                        {"firstName":"Диана","lastName":"Соколова","birthDate":"2000-06-15","balance":0.50}
                        """);
                default -> respond(exchange, 403, "{}");
            }
        });
        gateway.createContext("/api/accounts/recipients", exchange -> {
            switch (exchange.getRequestHeaders().getFirst(HttpHeaders.AUTHORIZATION)) {
                case "Bearer andrey-token" -> respond(exchange, 200, """
                        [{"login":"diana","firstName":"Диана","lastName":"Соколова"}]
                        """);
                case "Bearer diana-token" -> respond(exchange, 200, "[]");
                default -> respond(exchange, 403, "{}");
            }
        });
        gateway.createContext("/api/cash", exchange -> {
            if (!"POST".equals(exchange.getRequestMethod())
                    || !"Bearer andrey-token".equals(exchange.getRequestHeaders().getFirst(HttpHeaders.AUTHORIZATION))) {
                respond(exchange, 403, "{}");
                return;
            }
            cashRequests.add(JSON.readTree(exchange.getRequestBody()));
            respond(exchange, cashStatus, cashStatus == 200 ? "{\"balance\":9007199254740992.01}" : "{}");
        });
        gateway.createContext("/api/transfers", exchange -> {
            if (!"POST".equals(exchange.getRequestMethod())
                    || !"Bearer andrey-token".equals(exchange.getRequestHeaders().getFirst(HttpHeaders.AUTHORIZATION))) {
                respond(exchange, 403, "{}");
                return;
            }
            transferRequests.add(JSON.readTree(exchange.getRequestBody()));
            respond(exchange, transferStatus, transferStatus == 200 ? "{\"balance\":9007199254740992.01}" : "{}");
        });
        gateway.start();
        registry.add("spring.cloud.discovery.client.simple.instances.gateway[0].uri",
                () -> "http://127.0.0.1:" + gateway.getAddress().getPort());
    }

    @AfterAll
    static void stopGateway() {
        gateway.stop(0);
    }

    @BeforeEach
    void resetUpdates() {
        updates.clear();
        cashRequests.clear();
        cashStatus = 200;
        transferRequests.clear();
        transferStatus = 200;
    }

    @Test
    void requiresLoginAndStartsAuthorizationCodeFlow() throws Exception {
        mvc.perform(get("/account")).andExpect(status().is3xxRedirection())
                .andExpect(header().string(HttpHeaders.LOCATION, endsWith("/oauth2/authorization/keycloak")));
        mvc.perform(get("/oauth2/authorization/keycloak")).andExpect(status().is3xxRedirection())
                .andExpect(header().string(HttpHeaders.LOCATION, containsString("response_type=code")))
                .andExpect(header().string(HttpHeaders.LOCATION, containsString("client_id=front-ui")));
    }

    @Test
    void redirectsAuthenticatedUserToAccountPage() throws Exception {
        mvc.perform(get("/").with(user("andrey"))).andExpect(redirectedUrl("/account"));
    }

    @Test
    void loadsProfileAndRecipientsWithCurrentUsersAccessToken() throws Exception {
        authorize("andrey");
        mvc.perform(get("/account").with(user("andrey"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"Петров\"")))
                .andExpect(content().string(containsString("value=\"Андрей\"")))
                .andExpect(content().string(containsString("2001-01-01")))
                .andExpect(content().string(containsString("9007199254740992.01")))
                .andExpect(content().string(containsString("value=\"diana\">Соколова Диана")))
                .andExpect(content().string(not(containsString("andrey-token"))));
        authorize("diana");
        mvc.perform(get("/account").with(user("diana"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("0.50")))
                .andExpect(content().string(containsString("Нет доступных получателей")))
                .andExpect(content().string(not(containsString("9007199254740992.01"))));
    }

    @Test
    void keepsGatewayDenialWhenProfileIsUnavailable() throws Exception {
        authorize("blocked");
        mvc.perform(get("/account").with(user("blocked"))).andExpect(status().isForbidden());
    }

    @Test
    void updatesOnlyProfileFieldsWithCurrentUsersToken() throws Exception {
        authorize("andrey");
        mvc.perform(post("/account").with(user("andrey")).with(csrf())
                        .param("lastName", "Де Вега").param("firstName", "Анна Мария").param("birthDate", "1998-06-02")
                        .param("login", "diana").param("balance", "999"))
                .andExpect(redirectedUrl("/account")).andExpect(flash().attribute("profileSaved", true));
        assertThat(updates).containsExactly(JSON.readTree("""
                {"lastName":"Де Вега","firstName":"Анна Мария","birthDate":"1998-06-02"}
                """));
    }

    @ParameterizedTest
    @CsvSource({"' ',Андрей,2001-02-01,Введите фамилию", "Петров,'',2001-02-01,Введите имя",
            "Петров,Андрей,'',Введите дату рождения", "Петров,Андрей,2001-02-31,Введите корректную дату рождения",
            "Петров,Андрей,2099-01-01,Возраст должен быть старше 18 лет"})
    void showsValidationInProfileWithoutWriting(String last, String first, String birth, String error) throws Exception {
        authorize("andrey");
        mvc.perform(post("/account").with(user("andrey")).with(csrf())
                        .param("lastName", last).param("firstName", first).param("birthDate", birth))
                .andExpect(status().isOk()).andExpect(content().string(containsString(error)))
                .andExpect(content().string(containsString("9007199254740992.01")))
                .andExpect(content().string(containsString("Соколова Диана")));
        assertThat(updates).isEmpty();
    }

    @Test
    void showsAccountsRejectionAndKeepsEnteredName() throws Exception {
        authorize("andrey");
        mvc.perform(post("/account").with(user("andrey")).with(csrf())
                        .param("lastName", "Отклонено").param("firstName", "Иван").param("birthDate", "1990-01-01"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Проверьте фамилию, имя и дату рождения")))
                .andExpect(content().string(containsString("value=\"Иван\"")));
        assertThat(updates).hasSize(1);
    }

    @Test
    void requiresCsrfForProfileChanges() throws Exception {
        authorize("andrey");
        mvc.perform(post("/account").with(user("andrey")).param("firstName", "Андрей")
                        .param("lastName", "Петров").param("birthDate", "2001-01-01"))
                .andExpect(status().isForbidden());
        assertThat(updates).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"PUT, DEPOSIT, Положено", "GET, WITHDRAW, Снято"})
    void submitsCashOnceAndRedirectsWithConfirmedBalance(String button, String action, String label) throws Exception {
        authorize("andrey");
        mvc.perform(post("/cash").with(user("andrey")).with(csrf())
                        .param("value", "12.34").param("action", button).param("login", "diana"))
                .andExpect(redirectedUrl("/account"))
                .andExpect(flash().attribute("cashInfo", label + " 12.34 руб. Остаток: 9007199254740992.01 руб."));
        assertThat(cashRequests).containsExactly(JSON.readTree("""
                {"amount":12.34,"action":"%s"}
                """.formatted(action)));
    }

    @ParameterizedTest
    @CsvSource({"GET, 409, Недостаточно средств на счёте", "PUT, 409, Превышен максимальный баланс счёта",
            "GET, 400, Проверьте сумму операции",
            "PUT, 503, Не удалось подтвердить операцию. Проверьте остаток на счёте."})
    void showsCashFailureWithoutRepeatingRequest(String action, int statusCode, String message) throws Exception {
        authorize("andrey");
        cashStatus = statusCode;
        var result = mvc.perform(post("/cash").with(user("andrey")).with(csrf()).param("action", action).param("value", "1.01"))
                .andExpect(redirectedUrl("/account")).andExpect(flash().attribute("cashError", message)).andReturn();
        mvc.perform(get("/account").with(user("andrey")).flashAttrs(result.getFlashMap()))
                .andExpect(status().isOk()).andExpect(content().string(containsString(message)));
        assertThat(cashRequests).hasSize(1);
    }

    @ParameterizedTest
    @CsvSource({"'',PUT,Введите сумму", "0,GET,Сумма должна быть больше нуля", "-1,PUT,Сумма должна быть больше нуля",
            "0.001,GET,Допустимо до 17 цифр", "100000000000000000,PUT,Допустимо до 17 цифр",
            "abc,GET,Введите корректную сумму", "1,OTHER,Выберите пополнение или снятие"})
    void rejectsInvalidCashFormWithoutCallingCash(String amount, String action, String message) throws Exception {
        authorize("andrey");
        mvc.perform(post("/cash").with(user("andrey")).with(csrf()).param("value", amount).param("action", action))
                .andExpect(status().isOk()).andExpect(content().string(containsString(message)));
        assertThat(cashRequests).isEmpty();
    }

    @Test
    void requiresCsrfForCash() throws Exception {
        authorize("andrey");
        mvc.perform(post("/cash").with(user("andrey")).param("action", "PUT").param("value", "0.01"))
                .andExpect(status().isForbidden());
        assertThat(cashRequests).isEmpty();
    }

    @Test
    void submitsRecipientAndAmountOnceWithCurrentUsersToken() throws Exception {
        authorize("andrey");
        var result = mvc.perform(post("/transfer").with(user("andrey")).with(csrf())
                        .param("value", "12.34").param("login", "diana").param("sender", "someone"))
                .andExpect(redirectedUrl("/account")).andReturn();
        mvc.perform(get("/account").with(user("andrey")).flashAttrs(result.getFlashMap()))
                .andExpect(status().isOk()).andExpect(content().string(containsString(
                        "Переведено 12.34 руб. Получатель: diana. Остаток: 9007199254740992.01 руб.")));
        assertThat(transferRequests).containsExactly(JSON.readTree("""
                {"amount":12.34,"recipient":"diana"}
                """));
    }

    @ParameterizedTest
    @CsvSource({"'',1,Выберите получателя", "diana,'',Введите сумму перевода", "diana,abc,Введите корректную сумму перевода",
            "diana,0,Сумма перевода должна быть больше нуля", "diana,-1,Сумма перевода должна быть больше нуля",
            "diana,0.001,Допустимо до 17 цифр", "diana,100000000000000000,Допустимо до 17 цифр"})
    void rejectsInvalidTransferBeforeSending(String login, String value, String error) throws Exception {
        authorize("andrey");
        mvc.perform(post("/transfer").with(user("andrey")).with(csrf()).param("login", login).param("value", value))
                .andExpect(status().isOk()).andExpect(content().string(containsString(error)));
        assertThat(transferRequests).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"400,Проверьте сумму и выберите другого получателя", "404,Счёт для перевода не найден",
            "409,Перевод отклонён: недостаточно средств или превышен лимит счёта получателя",
            "503,Не удалось подтвердить перевод. Проверьте остаток на счёте."})
    void displaysTransferFailureAfterRedirect(int statusCode, String error) throws Exception {
        authorize("andrey");
        transferStatus = statusCode;
        var result = mvc.perform(post("/transfer").with(user("andrey")).with(csrf()).param("login", "diana").param("value", "1.01"))
                .andExpect(redirectedUrl("/account")).andExpect(flash().attribute("transferError", error)).andReturn();
        mvc.perform(get("/account").with(user("andrey")).flashAttrs(result.getFlashMap()))
                .andExpect(status().isOk()).andExpect(content().string(containsString(error)));
        assertThat(transferRequests).hasSize(1);
    }

    @Test
    void requiresCsrfForTransfers() throws Exception {
        authorize("andrey");
        mvc.perform(post("/transfer").with(user("andrey")).param("login", "diana").param("value", "1"))
                .andExpect(status().isForbidden());
        assertThat(transferRequests).isEmpty();
    }

    private void authorize(String login) {
        var token = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, login + "-token",
                Instant.now(), Instant.now().plusSeconds(3600));
        var client = new OAuth2AuthorizedClient(registrations.findByRegistrationId("keycloak"), login, token);
        clients.saveAuthorizedClient(client, UsernamePasswordAuthenticationToken.unauthenticated(login, null));
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        try (exchange) {
            exchange.getResponseHeaders().set(HttpHeaders.CONTENT_TYPE, "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
        }
    }
}
