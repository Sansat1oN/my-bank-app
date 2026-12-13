package ru.lenta.spring.bank.transfer.dto;

import java.math.BigDecimal;

public record BalanceResponse(BigDecimal balance) {
}
