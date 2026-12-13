package ru.lenta.spring.bank.cash.dto;

import java.math.BigDecimal;

public record BalanceResponse(BigDecimal balance) {
}
