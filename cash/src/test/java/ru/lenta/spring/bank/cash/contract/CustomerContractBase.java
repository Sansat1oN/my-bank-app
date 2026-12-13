package ru.lenta.spring.bank.cash.contract;

import io.restassured.module.mockmvc.RestAssuredMockMvc;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;
import ru.lenta.spring.bank.cash.config.SecurityConfig;
import ru.lenta.spring.bank.cash.controller.CashController;
import ru.lenta.spring.bank.cash.dto.BalanceResponse;
import ru.lenta.spring.bank.cash.dto.CashRequest;
import ru.lenta.spring.bank.cash.service.CashService;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.when;

@WebMvcTest(controllers = CashController.class,
        properties = {"spring.config.name=cash-test", "spring.cloud.consul.enabled=false"})
@Import(SecurityConfig.class)
public abstract class CustomerContractBase {

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private JwtDecoder decoder;
    @MockitoBean
    private CashService service;

    @BeforeEach
    void configureProvider() {
        RestAssuredMockMvc.mockMvc(mvc);
        var jwt = Jwt.withTokenValue("front-ui-token").header("alg", "RS256").subject("andrey")
                .claim("azp", "front-ui").claim("preferred_username", "andrey")
                .claim("resource_access", Map.of("cash", Map.of("roles", List.of("operate")))).build();
        when(decoder.decode("front-ui-token")).thenReturn(jwt);
        var amount = new BigDecimal("12.34");
        when(service.apply("andrey", new CashRequest(CashRequest.Action.DEPOSIT, amount)))
                .thenReturn(new BalanceResponse(new BigDecimal("112.34")));
        when(service.apply("andrey", new CashRequest(CashRequest.Action.WITHDRAW, amount)))
                .thenReturn(new BalanceResponse(new BigDecimal("87.66")));
        when(service.apply("andrey", new CashRequest(CashRequest.Action.WITHDRAW, new BigDecimal("100.01"))))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT));
    }
}
