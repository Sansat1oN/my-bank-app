package ru.lenta.spring.bank.notifications.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"spring.config.name=notifications-test", "spring.cloud.consul.enabled=false"})
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class NotificationControllerTest {

    private static final String BODY = """
            {"login":"andrey","message":"Выполнена операция"}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private JwtDecoder decoder;

    @ParameterizedTest
    @ValueSource(strings = {"accounts", "cash", "transfer"})
    void logsMessageForRecipient(String client, CapturedOutput output) throws Exception {
        mvc.perform(post("/internal/notifications").contentType("application/json").content(BODY)
                        .header(HttpHeaders.AUTHORIZATION, bearer(client, "send")))
                .andExpect(status().isNoContent());
        assertThat(output).contains("Уведомление для andrey: Выполнена операция");
    }

    @ParameterizedTest
    @CsvSource({"front-ui, send", "cash, profile"})
    void rejectsCallerWithoutRequiredClientAndRole(String client, String role, CapturedOutput output) throws Exception {
        mvc.perform(post("/internal/notifications").contentType("application/json").content(BODY)
                        .header(HttpHeaders.AUTHORIZATION, bearer(client, role)))
                .andExpect(status().isForbidden());
        assertThat(output).doesNotContain("Уведомление для andrey");
    }

    @Test
    void requiresToken() throws Exception {
        mvc.perform(post("/internal/notifications").contentType("application/json").content(BODY))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"login\":\"andrey\",\"message\":\" \"}", "{\"login\":\"\",\"message\":\"Test\"}"})
    void requiresLoginAndMessage(String body) throws Exception {
        mvc.perform(post("/internal/notifications").contentType("application/json").content(body)
                        .header(HttpHeaders.AUTHORIZATION, bearer("cash", "send")))
                .andExpect(status().isBadRequest());
    }

    private String bearer(String client, String role) {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "RS256").subject(client)
                .claim("azp", client).claim("resource_access", Map.of("notifications", Map.of("roles", List.of(role))))
                .build();
        when(decoder.decode("test-token")).thenReturn(jwt);
        return "Bearer test-token";
    }
}
