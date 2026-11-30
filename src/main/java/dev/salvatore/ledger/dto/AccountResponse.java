package dev.salvatore.ledger.dto;

import dev.salvatore.ledger.domain.account.Account;
import dev.salvatore.ledger.domain.account.AccountType;
import java.time.Instant;
import java.util.UUID;

/** Amounts are expressed in minor units (e.g. cents). */
public record AccountResponse(
        UUID id,
        String name,
        AccountType type,
        String currency,
        long balanceMinor,
        UUID ownerId,
        Instant createdAt) {

    public static AccountResponse from(Account account) {
        return new AccountResponse(
                account.getId(),
                account.getName(),
                account.getType(),
                account.getCurrency().getCurrencyCode(),
                account.getBalance(),
                account.getOwnerId(),
                account.getCreatedAt());
    }
}