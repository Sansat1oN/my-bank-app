package ru.lenta.spring.bank.notifications.controller;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import ru.lenta.spring.bank.notifications.dto.NotificationRequest;
import ru.lenta.spring.bank.notifications.service.NotificationService;

@RestController
public class NotificationController {

    private final NotificationService notifications;

    public NotificationController(NotificationService notifications) {
        this.notifications = notifications;
    }

    @PostMapping("/internal/notifications")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void send(@Valid @RequestBody NotificationRequest notification) {
        notifications.send(notification);
    }
}
