package ru.lenta.spring.bank.frontui.client;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import ru.lenta.spring.bank.frontui.dto.CashForm;

import java.math.BigDecimal;

@Component
public class CashClient {
    private final RestClient gateway;

    public CashClient(@LoadBalanced RestClient.Builder builder) {
        this.gateway = builder.clone().baseUrl("http://gateway").build();
    }

    public BigDecimal apply(String token, CashForm form) {
        var result = gateway.post().uri("/api/cash").headers(headers -> headers.setBearerAuth(token))
                .body(form).retrieve().body(BalanceResponse.class);
        if (result == null || result.balance() == null) {
            throw new RestClientException("Cash не вернул остаток");
        }
        return result.balance();
    }

    private record BalanceResponse(BigDecimal balance) {
    }
}
