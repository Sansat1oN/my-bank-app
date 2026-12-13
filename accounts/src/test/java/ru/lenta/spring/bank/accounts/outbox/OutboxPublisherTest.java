package ru.lenta.spring.bank.accounts.outbox;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.ResourceAccessException;
import ru.lenta.spring.bank.accounts.dto.ProfileUpdate;
import ru.lenta.spring.bank.accounts.service.AccountService;

import java.time.LocalDate;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@SpringBootTest(properties = {
        "resilience4j.circuitbreaker.configs.default.sliding-window-size=2",
        "resilience4j.circuitbreaker.configs.default.minimum-number-of-calls=2",
        "resilience4j.circuitbreaker.configs.default.permitted-number-of-calls-in-half-open-state=1",
        "spring.config.name=accounts-api-test", "spring.cloud.consul.enabled=false",
        "spring.datasource.url=jdbc:tc:postgresql:16-alpine:///accounts",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@Sql(statements = "INSERT INTO accounts VALUES ('outbox-test', 'До', 'Тест', DATE '1990-01-01', 100.00)")
@Sql(statements = {
        "DELETE FROM notification_outbox WHERE login = 'outbox-test'",
        "DELETE FROM accounts WHERE login = 'outbox-test'"
}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class OutboxPublisherTest {

    private static final String LOGIN = "outbox-test";
    private static final String MESSAGE = "Данные профиля обновлены";
    private static final ProfileUpdate UPDATE = new ProfileUpdate("После", "Тест", LocalDate.of(1990, 1, 1));

    @Autowired
    private AccountService accounts;
    @Autowired
    private OutboxPublisher publisher;
    @Autowired
    private CircuitBreakerRegistry breakers;
    @Autowired
    private TransactionTemplate transactions;
    @Autowired
    private JdbcTemplate jdbc;
    @MockitoBean
    private NotificationsClient notifications;
    @MockitoBean
    private JwtDecoder decoder;

    @BeforeEach
    void resetCircuit() {
        breakers.circuitBreaker("notifications").reset();
    }

    @Test
    void commitsOnlyOneEventForIdenticalUpdates() {
        accounts.updateProfile(LOGIN, UPDATE);
        accounts.updateProfile(LOGIN, UPDATE);

        assertThat(accounts.getProfile(LOGIN).firstName()).isEqualTo("После");
        assertThat(pending()).isEqualTo(1);
        publisher.publishNext();
        publisher.publishNext();
        verify(notifications).send(LOGIN, MESSAGE);
        assertThat(pending()).isZero();
    }

    @Test
    void rollsBackProfileAndEventTogether() {
        transactions.executeWithoutResult(status -> {
            accounts.updateProfile(LOGIN, UPDATE);
            assertThat(pending()).isEqualTo(1);
            status.setRollbackOnly();
        });

        assertThat(accounts.getProfile(LOGIN).firstName()).isEqualTo("До");
        assertThat(pending()).isZero();
    }

    @Test
    void retriesAfterNotificationsRecovers() {
        doThrow(new ResourceAccessException("offline")).doNothing().when(notifications).send(LOGIN, MESSAGE);
        accounts.updateProfile(LOGIN, UPDATE);
        publisher.publishNext();

        assertThat(accounts.getProfile(LOGIN).firstName()).isEqualTo("После");
        assertThat(jdbc.queryForObject("""
                SELECT available_at > CURRENT_TIMESTAMP FROM notification_outbox WHERE login = ?
                """, Boolean.class, LOGIN)).isTrue();
        publisher.publishNext();
        verify(notifications).send(LOGIN, MESSAGE);
        jdbc.update("UPDATE notification_outbox SET available_at = CURRENT_TIMESTAMP WHERE login = ?", LOGIN);
        publisher.publishNext();

        verify(notifications, times(2)).send(LOGIN, MESSAGE);
        assertThat(pending()).isZero();
    }

    @Test
    void secondPublisherSkipsEventDuringDelivery() throws Exception {
        var sending = new CountDownLatch(1);
        var finish = new CountDownLatch(1);
        doAnswer(call -> {
            sending.countDown();
            assertThat(finish.await(10, TimeUnit.SECONDS)).isTrue();
            return null;
        }).when(notifications).send(LOGIN, MESSAGE);

        accounts.updateProfile(LOGIN, UPDATE);
        try (var pool = Executors.newSingleThreadExecutor()) {
            var delivery = pool.submit(publisher::publishNext);
            try {
                assertThat(sending.await(5, TimeUnit.SECONDS)).isTrue();
                publisher.publishNext();
            } finally {
                finish.countDown();
            }
            delivery.get(5, TimeUnit.SECONDS);
        }
        verify(notifications).send(LOGIN, MESSAGE);
        assertThat(pending()).isZero();
    }

    @Test
    void retainsEventWhileCircuitIsOpenAndDeliversOnRecovery() {
        var circuit = breakers.circuitBreaker("notifications");
        doThrow(new ResourceAccessException("offline")).doThrow(new ResourceAccessException("offline"))
                .doNothing().when(notifications).send(LOGIN, MESSAGE);
        accounts.updateProfile(LOGIN, UPDATE);
        for (int i = 0; i < 3; i++) {
            jdbc.update("UPDATE notification_outbox SET available_at = CURRENT_TIMESTAMP WHERE login = ?", LOGIN);
            publisher.publishNext();
        }
        assertThat(circuit.getState()).isEqualTo(CircuitBreaker.State.OPEN);
        assertThat(pending()).isOne();
        verify(notifications, times(2)).send(LOGIN, MESSAGE);

        circuit.transitionToHalfOpenState();
        jdbc.update("UPDATE notification_outbox SET available_at = CURRENT_TIMESTAMP WHERE login = ?", LOGIN);
        publisher.publishNext();
        assertThat(circuit.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
        assertThat(pending()).isZero();
        verify(notifications, times(3)).send(LOGIN, MESSAGE);
    }

    private int pending() {
        return jdbc.queryForObject("SELECT count(*) FROM notification_outbox WHERE login = ?", Integer.class, LOGIN);
    }
}
