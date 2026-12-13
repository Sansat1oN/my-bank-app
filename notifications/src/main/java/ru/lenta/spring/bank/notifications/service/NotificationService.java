package ru.lenta.spring.bank.notifications.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import ru.lenta.spring.bank.notifications.dto.NotificationRequest;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    public void send(NotificationRequest notification) {
        log.info("Уведомление для {}: {}", notification.login(), notification.message());
    }
}
