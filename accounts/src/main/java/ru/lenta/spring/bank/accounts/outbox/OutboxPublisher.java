package ru.lenta.spring.bank.accounts.outbox;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;

@Component
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);
    private final NotificationOutbox outbox;
    private final NotificationsClient notifications;
    private final CircuitBreaker notificationsCircuit;

    public OutboxPublisher(NotificationOutbox outbox, NotificationsClient notifications, CircuitBreakerRegistry breakers) {
        this.outbox = outbox;
        this.notifications = notifications;
        this.notificationsCircuit = breakers.circuitBreaker("notifications");
    }

    @Scheduled(cron = "${accounts.outbox.cron:*/1 * * * * *}")
    @Transactional
    public void publishNext() {
        outbox.lockNext().ifPresent(event -> {
            try {
                notificationsCircuit.executeRunnable(() -> notifications.send(event.login(), event.message()));
            } catch (RestClientException | OAuth2AuthorizationException | IllegalStateException | CallNotPermittedException ex) {
                outbox.retryLater(event.id());
                log.warn("Доставка уведомления {} отложена ({})", event.id(), ex.getClass().getSimpleName());
                return;
            }
            outbox.markDelivered(event.id());
        });
    }
}
