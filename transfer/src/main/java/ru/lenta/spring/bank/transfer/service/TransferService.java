package ru.lenta.spring.bank.transfer.service;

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
import ru.lenta.spring.bank.transfer.dto.BalanceResponse;
import ru.lenta.spring.bank.transfer.dto.TransferRequest;

import java.util.Map;

@Service
public class TransferService {

    private static final Logger log = LoggerFactory.getLogger(TransferService.class);
    private final RestClient rest;
    private final CircuitBreaker accounts;
    private final CircuitBreaker notifications;

    public TransferService(@LoadBalanced RestClient.Builder builder, CircuitBreakerRegistry breakers) {
        this.rest = builder.build();
        this.accounts = breakers.circuitBreaker("accounts");
        this.notifications = breakers.circuitBreaker("notifications");
    }

    public BalanceResponse transfer(String sender, TransferRequest request) {
        if (sender.equals(request.recipient())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Получатель должен отличаться от отправителя");
        }
        BalanceResponse result = executeTransfer(sender, request);
        String message = "Перевод пользователю %s: %s".formatted(request.recipient(), request.amount().toPlainString());
        try {
            notifications.executeRunnable(() -> rest.post().uri("http://notifications/internal/notifications")
                    .body(Map.of("login", sender, "message", message))
                    .retrieve().toBodilessEntity());
        } catch (RestClientException | OAuth2AuthorizationException | IllegalStateException | CallNotPermittedException ex) {
            log.warn("Денежная операция выполнена, доставка уведомления не подтверждена ({})",
                    ex.getClass().getSimpleName());
        }
        return result;
    }

    private BalanceResponse executeTransfer(String sender, TransferRequest request) {
        try {
            return accounts.executeSupplier(() -> requestBalance(sender, request));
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

    private BalanceResponse requestBalance(String sender, TransferRequest request) {
        BalanceResponse result = rest.post().uri("http://accounts/internal/accounts/transfers")
                .body(Map.of("sender", sender, "recipient", request.recipient(), "amount", request.amount()))
                .retrieve().body(BalanceResponse.class);
        if (result == null || result.balance() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "Accounts не вернул остаток");
        }
        return result;
    }
}
