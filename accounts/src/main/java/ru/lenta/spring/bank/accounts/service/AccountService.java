package ru.lenta.spring.bank.accounts.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.lenta.spring.bank.accounts.dto.AccountProfile;
import ru.lenta.spring.bank.accounts.dto.ProfileUpdate;
import ru.lenta.spring.bank.accounts.dto.Recipient;
import ru.lenta.spring.bank.accounts.model.Account;
import ru.lenta.spring.bank.accounts.repository.AccountRepository;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class AccountService {

    private final AccountRepository accounts;

    public AccountService(AccountRepository accounts) {
        this.accounts = accounts;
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
        account.updateProfile(update.firstName().strip(), update.lastName().strip(), update.birthDate());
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
