package dev.salvatore.ledger.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.UUID;

public record PaymentRequest(
        @NotNull UUID sourceAccountId,
        @NotNull UUID destinationAccountId,
        @Positive long amountMinor) {

    @AssertTrue(message = "source and destination accounts must differ")
    public boolean isDistinctAccounts() {
        return sourceAccountId == null || destinationAccountId == null
                || !sourceAccountId.equals(destinationAccountId);
    }
}