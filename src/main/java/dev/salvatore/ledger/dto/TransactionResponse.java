package dev.salvatore.ledger.dto;

import dev.salvatore.ledger.domain.ledger.LedgerTransaction;
import java.time.Instant;
import java.util.UUID;

public record TransactionResponse(UUID id, String reference, UUID reversalOfId, Instant createdAt) {

    public static TransactionResponse from(LedgerTransaction transaction) {
        return new TransactionResponse(
                transaction.getId(),
                transaction.getReference(),
                transaction.getReversalOfId(),
                transaction.getCreatedAt());
    }
}