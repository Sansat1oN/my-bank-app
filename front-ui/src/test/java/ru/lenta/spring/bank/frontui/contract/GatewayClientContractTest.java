package ru.lenta.spring.bank.frontui.contract;

import com.github.tomakehurst.wiremock.WireMockServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.contract.wiremock.AutoConfigureWireMock;
import org.springframework.http.HttpHeaders;
import org.springframework.web.client.HttpClientErrorException;
import ru.lenta.spring.bank.frontui.client.AccountsClient;
import ru.lenta.spring.bank.frontui.client.PaymentsClient;
import ru.lenta.spring.bank.frontui.dto.AccountDto;
import ru.lenta.spring.bank.frontui.dto.CashForm;
import ru.lenta.spring.bank.frontui.dto.ProfileForm;
import ru.lenta.spring.bank.frontui.dto.TransferForm;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = {
        "spring.config.name=front-test", "spring.cloud.consul.enabled=false",
        "spring.config.import=classpath:front-oauth.properties",
        "spring.security.oauth2.client.provider.keycloak.authorization-uri=http://localhost/authorize",
        "spring.security.oauth2.client.provider.keycloak.token-uri=http://localhost/token",
        "spring.security.oauth2.client.provider.keycloak.jwk-set-uri=http://localhost/keys",
        "spring.cloud.discovery.client.simple.instances.gateway[0].uri=http://localhost:${wiremock.server.port}"
})
@AutoConfigureWireMock(port = 0, stubs = {
        "classpath*:/META-INF/ru.lenta.spring/accounts/*/mappings/customer/*.json",
        "classpath*:/META-INF/ru.lenta.spring/cash/*/mappings/customer/*.json",
        "classpath*:/META-INF/ru.lenta.spring/transfer/*/mappings/customer/*.json"
})
class GatewayClientContractTest {

    private static final String TOKEN = "user-access-token";
    @Autowired
    private AccountsClient accounts;
    @Autowired
    private PaymentsClient payments;
    @Autowired
    private WireMockServer gateway;

    @BeforeEach
    void resetRequests() {
        gateway.resetRequests();
    }

    @AfterEach
    void verifyUserTokenAndContract() {
        assertThat(gateway.getAllServeEvents()).isNotEmpty().allSatisfy(event -> {
            assertThat(event.getWasMatched()).isTrue();
            assertThat(event.getRequest().getHeader(HttpHeaders.AUTHORIZATION)).isEqualTo("Bearer " + TOKEN);
        });
    }

    @Test
    void readsProfileAndRecipients() {
        var profile = accounts.getProfile(TOKEN);
        assertThat(profile.firstName()).isEqualTo("Андрей");
        assertThat(profile.lastName()).isEqualTo("Петров");
        assertThat(profile.birthDate()).isEqualTo(LocalDate.of(2001, 1, 1));
        assertThat(profile.balance()).isEqualByComparingTo("100.00");
        assertThat(accounts.getRecipients(TOKEN)).containsExactly(new AccountDto("diana", "Диана", "Соколова"));
    }

    @Test
    void updatesProfile() {
        accounts.updateProfile(TOKEN, new ProfileForm("Де Вега", "Анна Мария", LocalDate.of(1997, 5, 2)));
    }

    @Test
    void propagatesInvalidProfile() {
        var invalid = new ProfileForm("", "Андрей", LocalDate.of(2001, 1, 1));
        assertThatThrownBy(() -> accounts.updateProfile(TOKEN, invalid)).isInstanceOf(HttpClientErrorException.BadRequest.class);
    }

    @ParameterizedTest
    @CsvSource({"PUT,112.34", "GET,87.66"})
    void readsConfirmedCashBalance(CashForm.CashAction action, String balance) {
        var form = new CashForm(new BigDecimal("12.34"), action);
        assertThat(payments.applyCash(TOKEN, form)).isEqualByComparingTo(balance);
    }

    @Test
    void propagatesWithdrawalConflict() {
        var form = new CashForm(new BigDecimal("100.01"), CashForm.CashAction.GET);
        assertThatThrownBy(() -> payments.applyCash(TOKEN, form)).isInstanceOf(HttpClientErrorException.Conflict.class);
    }

    @Test
    void readsConfirmedTransferBalance() {
        assertThat(payments.transfer(TOKEN, new TransferForm("diana", new BigDecimal("12.34"))))
                .isEqualByComparingTo("87.66");
    }

    @ParameterizedTest
    @CsvSource({"diana,100.01,409", "unknown,12.34,404"})
    void propagatesTransferRejection(String recipient, BigDecimal amount, int status) {
        assertThatThrownBy(() -> payments.transfer(TOKEN, new TransferForm(recipient, amount)))
                .isInstanceOfSatisfying(HttpClientErrorException.class, ex -> assertThat(ex.getStatusCode().value()).isEqualTo(status));
    }
}
