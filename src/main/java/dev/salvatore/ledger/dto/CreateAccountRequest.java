package dev.salvatore.ledger.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Currency;

public record CreateAccountRequest(
        @NotBlank @Size(max = 100) String name,
        @NotNull OpenableAccountType type,
        @NotBlank @Pattern(regexp = "[A-Z]{3}", message = "must be a 3-letter uppercase ISO 4217 code") String currency) {

    public Currency parsedCurrency() {
        return CurrencyCodes.parse(currency);
    }
}