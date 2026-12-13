package ru.lenta.spring.bank.transfer.contract;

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
import ru.lenta.spring.bank.transfer.config.SecurityConfig;
import ru.lenta.spring.bank.transfer.controller.TransferController;
import ru.lenta.spring.bank.transfer.dto.BalanceResponse;
import ru.lenta.spring.bank.transfer.dto.TransferRequest;
import ru.lenta.spring.bank.transfer.service.TransferService;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.when;

@WebMvcTest(controllers = TransferController.class,
        properties = {"spring.config.name=transfer-test", "spring.cloud.consul.enabled=false"})
@Import(SecurityConfig.class)
public abstract class CustomerContractBase {

    @Autowired
    private MockMvc mvc;
    @MockitoBean
    private JwtDecoder decoder;
    @MockitoBean
    private TransferService service;

    @BeforeEach
    void configureProvider() {
        RestAssuredMockMvc.mockMvc(mvc);
        var jwt = Jwt.withTokenValue("front-ui-token").header("alg", "RS256").subject("andrey")
                .claim("azp", "front-ui").claim("preferred_username", "andrey")
                .claim("resource_access", Map.of("transfer", Map.of("roles", List.of("initiate")))).build();
        when(decoder.decode("front-ui-token")).thenReturn(jwt);
        var amount = new BigDecimal("12.34");
        when(service.transfer("andrey", new TransferRequest("diana", amount)))
                .thenReturn(new BalanceResponse(new BigDecimal("87.66")));
        when(service.transfer("andrey", new TransferRequest("diana", new BigDecimal("100.01"))))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT));
        when(service.transfer("andrey", new TransferRequest("unknown", amount)))
                .thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
