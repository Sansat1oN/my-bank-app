package ru.lenta.spring.bank.accounts.dto;

import java.math.BigDecimal;

public record BalanceResponse(BigDecimal balance) {
}
