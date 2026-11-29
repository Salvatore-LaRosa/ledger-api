package dev.salvatore.ledger.dto;

import java.util.UUID;

/**
 * Echo of the accepted payment. {@code replayed} is true when the same Idempotency-Key and payload had
 * already been processed: no money moved on this call.
 */
public record PaymentResponse(
        String idempotencyKey,
        UUID sourceAccountId,
        UUID destinationAccountId,
        long amountMinor,
        boolean replayed) {
}