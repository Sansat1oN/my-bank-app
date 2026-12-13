package ru.lenta.spring.bank.cash.controller;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import ru.lenta.spring.bank.cash.dto.BalanceResponse;
import ru.lenta.spring.bank.cash.dto.CashRequest;
import ru.lenta.spring.bank.cash.service.CashService;

@RestController
public class CashController {

    private final CashService cash;

    public CashController(CashService cash) {
        this.cash = cash;
    }

    @PostMapping("/api/cash")
    public BalanceResponse apply(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CashRequest request) {
        return cash.apply(jwt.getClaimAsString("preferred_username"), request);
    }
}
