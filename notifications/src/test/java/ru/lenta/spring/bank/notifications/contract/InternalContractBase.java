package ru.lenta.spring.bank.notifications.contract;

import io.restassured.module.mockmvc.RestAssuredMockMvc;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.when;

@SpringBootTest(properties = {"spring.config.name=notifications-test", "spring.cloud.consul.enabled=false"})
@AutoConfigureMockMvc
public abstract class InternalContractBase {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private JwtDecoder decoder;

    @BeforeEach
    void configureProvider() {
        RestAssuredMockMvc.mockMvc(mvc);
        var jwt = Jwt.withTokenValue("accounts-token").header("alg", "RS256").subject("accounts")
                .claim("azp", "accounts").claim("resource_access", Map.of("notifications", Map.of("roles", List.of("send"))))
                .build();
        when(decoder.decode("accounts-token")).thenReturn(jwt);
    }
}
