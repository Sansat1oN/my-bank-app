package ru.lenta.spring.bank.accounts.controller;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.lenta.spring.bank.accounts.dto.BalanceResponse;
import ru.lenta.spring.bank.accounts.dto.CashRequest;
import ru.lenta.spring.bank.accounts.dto.TransferRequest;
import ru.lenta.spring.bank.accounts.service.BalanceService;

@RestController
@RequestMapping("/internal/accounts")
public class BalanceController {

    private final BalanceService balances;

    public BalanceController(BalanceService balances) {
        this.balances = balances;
    }

    @PostMapping("/transfers")
    public BalanceResponse transfer(@Valid @RequestBody TransferRequest request) {
        return balances.transfer(request);
    }

    @PostMapping("/cash")
    public BalanceResponse applyCash(@Valid @RequestBody CashRequest request) {
        return balances.applyCash(request);
    }
}
