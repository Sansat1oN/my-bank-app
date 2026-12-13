package ru.lenta.spring.bank.frontui.client;

import org.springframework.cloud.client.loadbalancer.LoadBalanced;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import ru.lenta.spring.bank.frontui.dto.AccountDto;
import ru.lenta.spring.bank.frontui.dto.AccountProfile;
import ru.lenta.spring.bank.frontui.dto.ProfileForm;

import java.util.List;

@Component
public class AccountsClient {
    private final RestClient gateway;

    public AccountsClient(@LoadBalanced RestClient.Builder builder) {
        this.gateway = builder.baseUrl("http://gateway/api/accounts").build();
    }

    public AccountProfile getProfile(String token) {
        AccountProfile profile = gateway.get().uri("/me").headers(headers -> headers.setBearerAuth(token))
                .retrieve().body(AccountProfile.class);
        if (profile == null || profile.balance() == null || profile.birthDate() == null) {
            throw new RestClientException("Accounts не вернул профиль счёта");
        }
        return profile;
    }

    public void updateProfile(String token, ProfileForm profile) {
        gateway.put().uri("/me").headers(headers -> headers.setBearerAuth(token))
                .body(profile).retrieve().toBodilessEntity();
    }

    public List<AccountDto> getRecipients(String token) {
        List<AccountDto> recipients = gateway.get().uri("/recipients").headers(headers -> headers.setBearerAuth(token))
                .retrieve().body(new ParameterizedTypeReference<>() {});
        if (recipients == null) {
            throw new RestClientException("Accounts не вернул список получателей");
        }
        return recipients;
    }
}
