package ru.lenta.spring.bank.frontui.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record CashForm(
        @JsonProperty("amount")
        @NotNull(message = "Введите сумму")
        @Positive(message = "Сумма должна быть больше нуля")
        @Digits(integer = 17, fraction = 2, message = "Допустимо до 17 цифр в рублях и до двух знаков в копейках")
        BigDecimal value,
        @NotNull(message = "Выберите пополнение или снятие") CashAction action) {

    public enum CashAction {
        @JsonProperty("DEPOSIT") PUT,
        @JsonProperty("WITHDRAW") GET
    }
}
