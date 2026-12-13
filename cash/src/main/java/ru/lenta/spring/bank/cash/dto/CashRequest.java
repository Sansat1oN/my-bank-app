package ru.lenta.spring.bank.cash.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record CashRequest(@NotNull Action action,
                          @NotNull @Positive @Digits(integer = 17, fraction = 2) BigDecimal amount) {
    public enum Action {
        DEPOSIT, WITHDRAW
    }
}
