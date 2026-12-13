package ru.lenta.spring.bank.accounts.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.lenta.spring.bank.accounts.dto.Recipient;
import ru.lenta.spring.bank.accounts.model.Account;

import java.util.List;

public interface AccountRepository extends JpaRepository<Account, String> {

    List<Recipient> findByLoginNotOrderByLogin(String login);
}
