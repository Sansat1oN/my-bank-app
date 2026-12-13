package ru.lenta.spring.bank.accounts.contract;

import io.restassured.module.mockmvc.RestAssuredMockMvc;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "spring.config.name=accounts-api-test", "spring.cloud.consul.enabled=false",
        "spring.datasource.url=jdbc:tc:postgresql:16-alpine:///accounts", "spring.jpa.hibernate.ddl-auto=validate"
})
@Transactional
@AutoConfigureMockMvc
public abstract class AccountsContractBase {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private JwtDecoder decoder;

    @BeforeEach
    void configureProvider() {
        RestAssuredMockMvc.mockMvc(mvc);
        authorize("cash", "adjust-balance");
        authorize("transfer", "transfer-balance");
        authorize("front-ui", "profile");
    }

    private void authorize(String client, String role) {
        String token = client + "-token";
        var jwt = Jwt.withTokenValue(token).header("alg", "RS256").subject(client)
                .claim("preferred_username", "andrey")
                .claim("azp", client).claim("resource_access", Map.of("accounts", Map.of("roles", List.of(role))))
                .build();
        when(decoder.decode(token)).thenReturn(jwt);
    }
}
