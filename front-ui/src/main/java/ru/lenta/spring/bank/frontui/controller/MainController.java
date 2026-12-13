package ru.lenta.spring.bank.frontui.controller;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.annotation.RegisteredOAuth2AuthorizedClient;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ru.lenta.spring.bank.frontui.client.AccountsClient;
import ru.lenta.spring.bank.frontui.dto.ProfileForm;

import java.io.IOException;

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
        return accountPage(client.getAccessToken().getTokenValue(), model);
    }

    @PostMapping("/account")
    public String updateAccount(@RegisteredOAuth2AuthorizedClient("keycloak") OAuth2AuthorizedClient client,
                                @Valid @ModelAttribute("profileForm") ProfileForm form, BindingResult errors,
                                Model model, RedirectAttributes redirect) {
        String token = client.getAccessToken().getTokenValue();
        if (errors.hasErrors()) {
            return accountPage(token, model);
        }
        try {
            accounts.updateProfile(token, form);
        } catch (HttpClientErrorException.BadRequest ex) {
            errors.reject("profile.rejected", "Проверьте фамилию, имя и дату рождения");
            return accountPage(token, model);
        }
        redirect.addFlashAttribute("profileSaved", true);
        return "redirect:/account";
    }

    private String accountPage(String token, Model model) {
        var profile = accounts.getProfile(token);
        if (!model.containsAttribute("profileForm")) {
            model.addAttribute("profileForm", new ProfileForm(profile.lastName(), profile.firstName(), profile.birthDate()));
        }
        model.addAttribute("sum", profile.balance().toPlainString());
        model.addAttribute("accounts", accounts.getRecipients(token));
        return "main";
    }

    @ExceptionHandler(RestClientResponseException.class)
    public void gatewayResponse(RestClientResponseException ex, HttpServletResponse response) throws IOException {
        response.sendError(ex.getStatusCode().value());
    }

    @ExceptionHandler({RestClientException.class, IllegalStateException.class})
    public void gatewayUnavailable(HttpServletResponse response) throws IOException {
        response.sendError(HttpStatus.SERVICE_UNAVAILABLE.value());
    }
}
