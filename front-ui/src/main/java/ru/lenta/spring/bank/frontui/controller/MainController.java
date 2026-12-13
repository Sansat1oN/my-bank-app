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
import ru.lenta.spring.bank.frontui.client.PaymentsClient;
import ru.lenta.spring.bank.frontui.dto.CashForm;
import ru.lenta.spring.bank.frontui.dto.ProfileForm;
import ru.lenta.spring.bank.frontui.dto.TransferForm;

import java.io.IOException;

@Controller
public class MainController {
    private final AccountsClient accounts;
    private final PaymentsClient payments;

    public MainController(AccountsClient accounts, PaymentsClient payments) {
        this.accounts = accounts;
        this.payments = payments;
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

    @PostMapping("/cash")
    public String applyCash(@RegisteredOAuth2AuthorizedClient("keycloak") OAuth2AuthorizedClient client,
                            @Valid @ModelAttribute("cashForm") CashForm form, BindingResult errors,
                            Model model, RedirectAttributes redirect) {
        String token = client.getAccessToken().getTokenValue();
        if (errors.hasErrors()) {
            return accountPage(token, model);
        }
        try {
            var balance = payments.applyCash(token, form);
            String action = form.action() == CashForm.CashAction.PUT ? "Положено" : "Снято";
            redirect.addFlashAttribute("cashInfo", "%s %s руб. Остаток: %s руб.".formatted(
                    action, form.value().toPlainString(), balance.toPlainString()));
        } catch (HttpClientErrorException ex) {
            String message = switch (ex.getStatusCode().value()) {
                case 400 -> "Проверьте сумму операции";
                case 409 -> form.action() == CashForm.CashAction.GET
                        ? "Недостаточно средств на счёте" : "Превышен максимальный баланс счёта";
                default -> throw ex;
            };
            redirect.addFlashAttribute("cashError", message);
        } catch (RestClientException | IllegalStateException ex) {
            redirect.addFlashAttribute("cashError", "Не удалось подтвердить операцию. Проверьте остаток на счёте.");
        }
        return "redirect:/account";
    }

    @PostMapping("/transfer")
    public String transfer(@RegisteredOAuth2AuthorizedClient("keycloak") OAuth2AuthorizedClient client,
                           @Valid @ModelAttribute("transferForm") TransferForm form, BindingResult errors,
                           Model model, RedirectAttributes redirect) {
        String token = client.getAccessToken().getTokenValue();
        if (errors.hasErrors()) {
            return accountPage(token, model);
        }
        try {
            var balance = payments.transfer(token, form);
            redirect.addFlashAttribute("transferInfo", "Переведено %s руб. Получатель: %s. Остаток: %s руб."
                    .formatted(form.value().toPlainString(), form.login(), balance.toPlainString()));
        } catch (HttpClientErrorException ex) {
            String message = switch (ex.getStatusCode().value()) {
                case 400 -> "Проверьте сумму и выберите другого получателя";
                case 404 -> "Счёт для перевода не найден";
                case 409 -> "Перевод отклонён: недостаточно средств или превышен лимит счёта получателя";
                default -> throw ex;
            };
            redirect.addFlashAttribute("transferError", message);
        } catch (RestClientException | IllegalStateException ex) {
            redirect.addFlashAttribute("transferError", "Не удалось подтвердить перевод. Проверьте остаток на счёте.");
        }
        return "redirect:/account";
    }

    private String accountPage(String token, Model model) {
        var profile = accounts.getProfile(token);
        if (!model.containsAttribute("profileForm")) {
            model.addAttribute("profileForm", new ProfileForm(profile.lastName(), profile.firstName(), profile.birthDate()));
        }
        if (!model.containsAttribute("cashForm")) {
            model.addAttribute("cashForm", new CashForm(null, null));
        }
        model.addAttribute("sum", profile.balance().toPlainString());
        if (!model.containsAttribute("transferForm")) {
            model.addAttribute("transferForm", new TransferForm(null, null));
        }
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
