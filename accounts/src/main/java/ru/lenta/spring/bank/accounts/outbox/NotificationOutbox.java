package ru.lenta.spring.bank.accounts.outbox;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class NotificationOutbox {

    private final JdbcClient jdbc;

    public NotificationOutbox(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void addProfileUpdated(String login) {
        jdbc.sql("INSERT INTO notification_outbox (login, message) VALUES (?, ?)")
                .params(login, "Данные профиля обновлены")
                .update();
    }

    Optional<Event> lockNext() {
        return jdbc.sql("""
                        SELECT id, login, message FROM notification_outbox
                        WHERE available_at <= CURRENT_TIMESTAMP
                        ORDER BY available_at, id LIMIT 1 FOR UPDATE SKIP LOCKED
                        """)
                .query(Event.class).optional();
    }

    void markDelivered(long id) {
        jdbc.sql("DELETE FROM notification_outbox WHERE id = ?").param(id).update();
    }

    void retryLater(long id) {
        jdbc.sql("UPDATE notification_outbox SET available_at = CURRENT_TIMESTAMP + INTERVAL '10 seconds' WHERE id = ?")
                .param(id).update();
    }

    record Event(long id, String login, String message) {
    }
}
