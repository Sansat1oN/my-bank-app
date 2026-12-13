package ru.lenta.spring.bank.frontui.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record TransferForm(
        @JsonProperty("recipient")
        @NotBlank(message = "Выберите получателя")
        @Size(max = 255, message = "Проверьте логин получателя") String login,
        @JsonProperty("amount")
        @NotNull(message = "Введите сумму перевода")
        @Positive(message = "Сумма перевода должна быть больше нуля")
        @Digits(integer = 17, fraction = 2, message = "Допустимо до 17 цифр в рублях и до двух знаков в копейках")
        BigDecimal value) {
}
