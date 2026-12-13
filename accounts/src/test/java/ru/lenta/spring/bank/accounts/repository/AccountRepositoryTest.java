package ru.lenta.spring.bank.accounts.repository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import ru.lenta.spring.bank.accounts.model.Account;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest(properties = {
        "spring.config.name=accounts-repository-test",
        "spring.cloud.consul.enabled=false",
        "spring.datasource.url=jdbc:tc:postgresql:16-alpine:///accounts",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class AccountRepositoryTest {

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private JdbcTemplate jdbc;

    @ParameterizedTest
    @CsvSource({
            "andrey, Андрей, Петров, 2001-01-01",
            "diana, Диана, Соколова, 2000-06-15"
    })
    void loadsSeededAccount(String login, String firstName, String lastName, LocalDate birthDate) {
        Account account = accounts.findById(login).orElseThrow();

        assertThat(account.getFirstName()).isEqualTo(firstName);
        assertThat(account.getLastName()).isEqualTo(lastName);
        assertThat(account.getBirthDate()).isEqualTo(birthDate);
        assertThat(account.getBalance()).isEqualByComparingTo("100.00");
    }

    @Test
    void preservesExactBalance() {
        BigDecimal balance = new BigDecimal("9007199254740992.01");
        jdbc.update("UPDATE accounts SET balance = ? WHERE login = ?", balance, "andrey");

        assertThat(accounts.findById("andrey").orElseThrow().getBalance()).isEqualTo(balance);
    }

    @Test
    void rejectsNegativeBalance() {
        assertThatThrownBy(() -> jdbc.update("UPDATE accounts SET balance = -0.01 WHERE login = 'andrey'"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
