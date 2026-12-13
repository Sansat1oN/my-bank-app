package ru.lenta.spring.bank.frontui.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

public record ProfileForm(
        @NotBlank(message = "Введите фамилию")
        @Size(max = 255, message = "Фамилия должна содержать не более 255 символов") String lastName,
        @NotBlank(message = "Введите имя")
        @Size(max = 255, message = "Имя должно содержать не более 255 символов") String firstName,
        @NotNull(message = "Введите дату рождения")
        @JsonFormat(shape = JsonFormat.Shape.STRING)
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate birthDate) {

    @JsonIgnore
    @AssertTrue(message = "Возраст должен быть старше 18 лет")
    public boolean isOldEnough() {
        return birthDate == null || birthDate.isBefore(LocalDate.now().minusYears(18));
    }
}
