package ru.lenta.spring.bank.accounts.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.lenta.spring.bank.accounts.dto.AccountProfile;
import ru.lenta.spring.bank.accounts.dto.ProfileUpdate;
import ru.lenta.spring.bank.accounts.dto.Recipient;
import ru.lenta.spring.bank.accounts.model.Account;
import ru.lenta.spring.bank.accounts.outbox.NotificationOutbox;
import ru.lenta.spring.bank.accounts.repository.AccountRepository;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class AccountService {

    private final AccountRepository accounts;

    private final NotificationOutbox outbox;

    public AccountService(AccountRepository accounts, NotificationOutbox outbox) {
        this.accounts = accounts;
        this.outbox = outbox;
    }

    public AccountProfile getProfile(String login) {
        Account account = accounts.findById(login)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return toProfile(account);
    }

    @Transactional
    public AccountProfile updateProfile(String login, ProfileUpdate update) {
        Account account = accounts.findForUpdate(login)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        String firstName = update.firstName().strip();
        String lastName = update.lastName().strip();
        if (!firstName.equals(account.getFirstName()) || !lastName.equals(account.getLastName())
                || !update.birthDate().equals(account.getBirthDate())) {
            account.updateProfile(firstName, lastName, update.birthDate());
            outbox.addProfileUpdated(login);
        }
        return toProfile(account);
    }

    private AccountProfile toProfile(Account account) {
        return new AccountProfile(account.getLogin(), account.getFirstName(), account.getLastName(),
                account.getBirthDate(), account.getBalance());
    }

    public List<Recipient> getRecipients(String login) {
        if (!accounts.existsById(login)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return accounts.findByLoginNotOrderByLogin(login);
    }
}
