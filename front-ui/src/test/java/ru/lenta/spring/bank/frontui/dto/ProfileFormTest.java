package ru.lenta.spring.bank.frontui.dto;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class ProfileFormTest {

    @ParameterizedTest
    @CsvSource({"-1, true", "0, false", "1, false"})
    void requiresAgeStrictlyOverEighteen(int offsetDays, boolean valid) {
        LocalDate birthDate = LocalDate.now().minusYears(18).plusDays(offsetDays);
        assertThat(new ProfileForm("Петров", "Андрей", birthDate).isOldEnough()).isEqualTo(valid);
    }
}
