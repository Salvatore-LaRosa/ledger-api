package dev.salvatore.ledger.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.UUID;

public record PaymentRequest(
        @NotNull UUID sourceAccountId,
        @NotNull UUID destinationAccountId,
        @Positive @Schema(description = "Amount in minor units (e.g. cents)", example = "2500") long amountMinor) {

    @Schema(hidden = true)
    @AssertTrue(message = "source and destination accounts must differ")
    public boolean isDistinctAccounts() {
        return sourceAccountId == null || destinationAccountId == null
                || !sourceAccountId.equals(destinationAccountId);
    }
}