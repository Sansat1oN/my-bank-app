package ru.lenta.spring.bank.notifications.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record NotificationRequest(
        @NotBlank @Size(max = 255) @Pattern(regexp = "[^\\p{Cntrl}\\p{Zl}\\p{Zp}]+") String login,
        @NotBlank @Size(max = 2000) @Pattern(regexp = "[^\\p{Cntrl}\\p{Zl}\\p{Zp}]+") String message) {
}
