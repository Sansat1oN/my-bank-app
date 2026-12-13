package ru.lenta.spring.bank.accounts.outbox;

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

    public OutboxPublisher(NotificationOutbox outbox, NotificationsClient notifications) {
        this.outbox = outbox;
        this.notifications = notifications;
    }

    @Scheduled(cron = "${accounts.outbox.cron:*/1 * * * * *}")
    @Transactional
    public void publishNext() {
        outbox.lockNext().ifPresent(event -> {
            try {
                notifications.send(event.login(), event.message());
            } catch (RestClientException | OAuth2AuthorizationException | IllegalStateException ex) {
                outbox.retryLater(event.id());
                log.warn("Доставка уведомления {} отложена ({})", event.id(), ex.getClass().getSimpleName());
                return;
            }
            outbox.markDelivered(event.id());
        });
    }
}
