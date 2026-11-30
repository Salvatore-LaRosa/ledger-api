package dev.salvatore.ledger.dto;

import dev.salvatore.ledger.domain.exception.InvalidRequestException;
import java.util.Currency;

final class CurrencyCodes {

    private CurrencyCodes() {
    }

    /** Parses an ISO 4217 code; the format is already checked by bean validation, the code itself is not. */
    static Currency parse(String code) {
        try {
            return Currency.getInstance(code);
        } catch (IllegalArgumentException e) {
            throw new InvalidRequestException("Unknown currency code: " + code);
        }
    }
}