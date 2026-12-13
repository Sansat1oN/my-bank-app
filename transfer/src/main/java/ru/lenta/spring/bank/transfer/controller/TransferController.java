package ru.lenta.spring.bank.transfer.controller;

import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import ru.lenta.spring.bank.transfer.dto.BalanceResponse;
import ru.lenta.spring.bank.transfer.dto.TransferRequest;
import ru.lenta.spring.bank.transfer.service.TransferService;

@RestController
public class TransferController {

    private final TransferService transfers;

    public TransferController(TransferService transfers) {
        this.transfers = transfers;
    }

    @PostMapping("/api/transfers")
    public BalanceResponse transfer(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody TransferRequest request) {
        return transfers.transfer(jwt.getClaimAsString("preferred_username"), request);
    }
}
