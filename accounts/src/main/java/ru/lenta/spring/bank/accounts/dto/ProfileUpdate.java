package ru.lenta.spring.bank.accounts.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record ProfileUpdate(@NotBlank @Size(max = 255) String firstName,
                            @NotBlank @Size(max = 255) String lastName,
                            @NotNull LocalDate birthDate) {

    @AssertTrue(message = "Возраст должен быть старше 18 лет")
    public boolean isOldEnough() {
        return birthDate == null || birthDate.isBefore(LocalDate.now().minusYears(18));
    }
}
