package ru.lenta.spring.bank.frontui.client;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import ru.lenta.spring.bank.frontui.dto.CashForm;
import ru.lenta.spring.bank.frontui.dto.TransferForm;

import java.math.BigDecimal;

@Component
public class PaymentsClient {
    private final RestClient gateway;

    public PaymentsClient(@LoadBalanced RestClient.Builder builder) {
        this.gateway = builder.clone().baseUrl("http://gateway").build();
    }

    public BigDecimal applyCash(String token, CashForm form) {
        return post("/api/cash", token, form);
    }

    public BigDecimal transfer(String token, TransferForm form) {
        return post("/api/transfers", token, form);
    }

    private BigDecimal post(String path, String token, Object form) {
        var result = gateway.post().uri(path).headers(headers -> headers.setBearerAuth(token))
                .body(form).retrieve().body(BalanceResponse.class);
        if (result == null || result.balance() == null) {
            throw new RestClientException("Сервис не вернул остаток");
        }
        return result.balance();
    }

    private record BalanceResponse(BigDecimal balance) {
    }
}
