package ru.lenta.spring.bank.accounts.outbox;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Map;

@Component
public class NotificationsClient {

    private final RestClient rest;
    private final OAuth2AuthorizedClientManager clients;

    public NotificationsClient(@LoadBalanced RestClient.Builder builder, OAuth2AuthorizedClientManager clients) {
        this.rest = builder.baseUrl("http://notifications").build();
        this.clients = clients;
    }

    public void send(String login, String message) {
        var client = clients.authorize(OAuth2AuthorizeRequest.withClientRegistrationId("accounts")
                .principal("accounts").build());
        if (client == null) {
            throw new IllegalStateException("Нет токена клиента Accounts");
        }
        rest.post().uri("/internal/notifications")
                .headers(headers -> headers.setBearerAuth(client.getAccessToken().getTokenValue()))
                .body(Map.of("login", login, "message", message))
                .retrieve()
                .onStatus(status -> !status.is2xxSuccessful(), (request, response) -> {
                    throw new RestClientException("Notifications вернул " + response.getStatusCode().value());
                })
                .toBodilessEntity();
    }
}
