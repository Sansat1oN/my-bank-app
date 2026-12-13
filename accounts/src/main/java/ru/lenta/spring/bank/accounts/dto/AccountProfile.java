package ru.lenta.spring.bank.accounts.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record AccountProfile(String login, String firstName, String lastName, LocalDate birthDate, BigDecimal balance) {
}
