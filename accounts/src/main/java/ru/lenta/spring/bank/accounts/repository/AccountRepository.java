package ru.lenta.spring.bank.accounts.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import ru.lenta.spring.bank.accounts.model.Account;

public interface AccountRepository extends JpaRepository<Account, String> {
}
