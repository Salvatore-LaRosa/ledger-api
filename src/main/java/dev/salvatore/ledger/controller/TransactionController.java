package dev.salvatore.ledger.controller;

import dev.salvatore.ledger.controller.docs.ConflictResponse;
import dev.salvatore.ledger.controller.docs.ForbiddenResponse;
import dev.salvatore.ledger.controller.docs.NotFoundResponse;
import dev.salvatore.ledger.controller.docs.UnprocessableResponse;
import dev.salvatore.ledger.dto.TransactionResponse;
import dev.salvatore.ledger.service.ReversalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transactions")
@Tag(name = "Transactions", description = "Ledger transactions are immutable: corrections are made by reversal")
public class TransactionController {

    private final ReversalService reversalService;

    public TransactionController(ReversalService reversalService) {
        this.reversalService = reversalService;
    }

    /** Reverses a transaction by creating a new, opposite one: ledger rows are never modified. */
    @Operation(summary = "Reverse a transaction",
            description = "Admins only. Creates a new transaction that exactly mirrors the original; the "
                    + "original is never modified and can be reversed only once.")
    @ApiResponse(responseCode = "201", description = "Reversing transaction created",
            content = @Content(schema = @Schema(implementation = TransactionResponse.class)))
    @ForbiddenResponse
    @NotFoundResponse
    @ConflictResponse
    @UnprocessableResponse
    @PostMapping("/{transactionId}/reversal")
    public ResponseEntity<TransactionResponse> reverse(@PathVariable UUID transactionId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(TransactionResponse.from(reversalService.reverse(transactionId)));
    }
}