package ru.lenta.spring.bank.accounts.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.lenta.spring.bank.accounts.dto.AccountProfile;
import ru.lenta.spring.bank.accounts.dto.Recipient;
import ru.lenta.spring.bank.accounts.service.AccountService;

import java.util.List;

@RestController
@RequestMapping("/api/accounts")
public class AccountController {

    private final AccountService accounts;

    public AccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping("/me")
    public AccountProfile getProfile(@AuthenticationPrincipal Jwt jwt) {
        return accounts.getProfile(jwt.getClaimAsString("preferred_username"));
    }

    @GetMapping("/recipients")
    public List<Recipient> getRecipients(@AuthenticationPrincipal Jwt jwt) {
        return accounts.getRecipients(jwt.getClaimAsString("preferred_username"));
    }
}
