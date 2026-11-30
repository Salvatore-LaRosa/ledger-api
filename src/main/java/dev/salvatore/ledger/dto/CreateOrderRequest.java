package dev.salvatore.ledger.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import java.util.Currency;
import java.util.UUID;

public record CreateOrderRequest(
        @NotNull UUID buyerAccountId,
        @NotNull UUID merchantAccountId,
        @Positive @Schema(description = "Amount in minor units (e.g. cents)", example = "2500") long amountMinor,
        @NotBlank @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter uppercase ISO 4217 code")
        @Schema(description = "ISO 4217 currency code", example = "EUR") String currency) {

    @Schema(hidden = true)
    @AssertTrue(message = "buyer and merchant accounts must differ")
    public boolean isDistinctAccounts() {
        return buyerAccountId == null || merchantAccountId == null || !buyerAccountId.equals(merchantAccountId);
    }

    public Currency parsedCurrency() {
        return CurrencyCodes.parse(currency);
    }
}