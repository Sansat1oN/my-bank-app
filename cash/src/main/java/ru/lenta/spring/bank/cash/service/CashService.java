package ru.lenta.spring.bank.cash.service;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;
import ru.lenta.spring.bank.cash.dto.BalanceResponse;
import ru.lenta.spring.bank.cash.dto.CashRequest;

import java.util.Map;

@Service
public class CashService {

    private static final Logger log = LoggerFactory.getLogger(CashService.class);
    private final RestClient rest;
    private final CircuitBreaker accounts;
    private final CircuitBreaker notifications;

    public CashService(@LoadBalanced RestClient.Builder builder, CircuitBreakerRegistry breakers) {
        this.rest = builder.build();
        this.accounts = breakers.circuitBreaker("accounts");
        this.notifications = breakers.circuitBreaker("notifications");
    }

    public BalanceResponse apply(String login, CashRequest request) {
        BalanceResponse result = changeBalance(login, request);
        String action = switch (request.action()) {
            case DEPOSIT -> "Пополнение счёта";
            case WITHDRAW -> "Снятие со счёта";
        };
        try {
            notifications.executeRunnable(() -> rest.post().uri("http://notifications/internal/notifications")
                    .body(Map.of("login", login, "message", action + ": " + request.amount().toPlainString()))
                    .retrieve().toBodilessEntity());
        } catch (RestClientException | OAuth2AuthorizationException | IllegalStateException | CallNotPermittedException ex) {
            log.warn("Денежная операция выполнена, доставка уведомления не подтверждена ({})",
                    ex.getClass().getSimpleName());
        }
        return result;
    }

    private BalanceResponse changeBalance(String login, CashRequest request) {
        try {
            return accounts.executeSupplier(() -> requestBalance(login, request));
        } catch (CallNotPermittedException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Accounts временно недоступен", ex);
        } catch (HttpClientErrorException ex) {
            var status = ex.getStatusCode();
            if (status.value() == 400 || status.value() == 404 || status.value() == 409) {
                throw new ResponseStatusException(status, "Accounts отклонил операцию", ex);
            }
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Ошибка доступа к Accounts", ex);
        } catch (RestClientException | OAuth2AuthorizationException | IllegalStateException ex) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Нет подтверждения операции от Accounts", ex);
        }
    }

    private BalanceResponse requestBalance(String login, CashRequest request) {
        BalanceResponse result = rest.post().uri("http://accounts/internal/accounts/cash")
                .body(Map.of("login", login, "action", request.action(), "amount", request.amount()))
                .retrieve().body(BalanceResponse.class);
        if (result == null || result.balance() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Accounts не вернул остаток");
        }
        return result;
    }
}
