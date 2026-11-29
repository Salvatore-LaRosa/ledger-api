package dev.salvatore.ledger.controller;

import dev.salvatore.ledger.dto.TransactionResponse;
import dev.salvatore.ledger.service.ReversalService;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionController {

    private final ReversalService reversalService;

    public TransactionController(ReversalService reversalService) {
        this.reversalService = reversalService;
    }

    /** Reverses a transaction by creating a new, opposite one: ledger rows are never modified. */
    @PostMapping("/{transactionId}/reversal")
    public ResponseEntity<TransactionResponse> reverse(@PathVariable UUID transactionId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(TransactionResponse.from(reversalService.reverse(transactionId)));
    }
}