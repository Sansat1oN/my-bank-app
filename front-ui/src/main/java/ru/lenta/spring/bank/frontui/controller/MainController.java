package ru.lenta.spring.bank.frontui.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.annotation.RegisteredOAuth2AuthorizedClient;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import ru.lenta.spring.bank.frontui.client.AccountsClient;

@Controller
public class MainController {
    private final AccountsClient accounts;

    public MainController(AccountsClient accounts) {
        this.accounts = accounts;
    }

    @GetMapping("/")
    public String index() {
        return "redirect:/account";
    }

    @GetMapping("/account")
    public String account(@RegisteredOAuth2AuthorizedClient("keycloak") OAuth2AuthorizedClient client, Model model) {
        String token = client.getAccessToken().getTokenValue();
        try {
            var profile = accounts.getProfile(token);
            model.addAttribute("name", profile.lastName() + " " + profile.firstName());
            model.addAttribute("birthdate", profile.birthDate());
            model.addAttribute("sum", profile.balance().toPlainString());
            model.addAttribute("accounts", accounts.getRecipients(token));
            return "main";
        } catch (RestClientResponseException ex) {
            throw new ResponseStatusException(ex.getStatusCode(), "Не удалось загрузить данные счёта", ex);
        } catch (RestClientException | IllegalStateException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Gateway недоступен", ex);
        }
    }
}
