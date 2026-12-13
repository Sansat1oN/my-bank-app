package ru.lenta.spring.bank.accounts.service;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.lenta.spring.bank.accounts.dto.BalanceResponse;
import ru.lenta.spring.bank.accounts.dto.CashRequest;
import ru.lenta.spring.bank.accounts.dto.TransferRequest;
import ru.lenta.spring.bank.accounts.model.Account;
import ru.lenta.spring.bank.accounts.repository.AccountRepository;

import java.math.BigDecimal;

@Service
public class BalanceService {

    private static final BigDecimal MAX_BALANCE = new BigDecimal("99999999999999999.99");
    private final AccountRepository accounts;

    public BalanceService(AccountRepository accounts) {
        this.accounts = accounts;
    }

    @Transactional
    public BalanceResponse applyCash(CashRequest request) {
        Account account = lockAccount(request.login());
        BigDecimal delta = switch (request.action()) {
            case DEPOSIT -> request.amount();
            case WITHDRAW -> request.amount().negate();
        };
        changeBalance(account, delta);
        return new BalanceResponse(account.getBalance());
    }

    @Transactional
    public BalanceResponse transfer(TransferRequest request) {
        int order = request.sender().compareTo(request.recipient());
        if (order == 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Получатель должен отличаться от отправителя");
        }
        Account sender;
        Account recipient;
        if (order < 0) {
            sender = lockAccount(request.sender());
            recipient = lockAccount(request.recipient());
        } else {
            recipient = lockAccount(request.recipient());
            sender = lockAccount(request.sender());
        }
        changeBalance(sender, request.amount().negate());
        changeBalance(recipient, request.amount());
        return new BalanceResponse(sender.getBalance());
    }

    private Account lockAccount(String login) {
        return accounts.findForUpdate(login)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Счёт не найден"));
    }

    private void changeBalance(Account account, BigDecimal delta) {
        BigDecimal balance = account.getBalance().add(delta);
        if (balance.signum() < 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Недостаточно средств");
        }
        if (balance.compareTo(MAX_BALANCE) > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Превышен максимальный баланс");
        }
        account.setBalance(balance);
    }
}
