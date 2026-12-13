package ru.lenta.spring.bank.frontui.dto;

public record AccountDto(String login, String firstName, String lastName) {
    public String name() {
        return lastName + " " + firstName;
    }
}
