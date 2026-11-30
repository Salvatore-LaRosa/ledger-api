package dev.salvatore.ledger.controller;

import dev.salvatore.ledger.controller.docs.BadRequestResponse;
import dev.salvatore.ledger.controller.docs.NotFoundResponse;
import dev.salvatore.ledger.controller.docs.UnprocessableResponse;
import dev.salvatore.ledger.domain.exception.InvalidRequestException;
import dev.salvatore.ledger.dto.PaymentRequest;
import dev.salvatore.ledger.dto.PaymentResponse;
import dev.salvatore.ledger.security.CurrentUser;
import dev.salvatore.ledger.service.AccessPolicy;
import dev.salvatore.ledger.service.PaymentCommand;
import dev.salvatore.ledger.service.PaymentResult;
import dev.salvatore.ledger.service.PaymentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/payments")
@Tag(name = "Payments", description = "Idempotent transfers between accounts")
public class PaymentController {

    static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    private static final int MAX_KEY_LENGTH = 64;

    private final PaymentService paymentService;
    private final AccessPolicy accessPolicy;

    public PaymentController(PaymentService paymentService, AccessPolicy accessPolicy) {
        this.paymentService = paymentService;
        this.accessPolicy = accessPolicy;
    }

    /** Money can only leave an account the caller owns; the destination can be anyone's. */
    @Operation(summary = "Make a payment",
            description = "Moves money from an account owned by the caller to any other account. The "
                    + "Idempotency-Key header makes retries safe: the same key with the same payload is "
                    + "answered with the original result and moves no money again; the same key with a "
                    + "different payload is rejected.")
    @ApiResponse(responseCode = "201", description = "Payment executed",
            content = @Content(schema = @Schema(implementation = PaymentResponse.class)))
    @ApiResponse(responseCode = "200", description = "Replay of an already executed payment (replayed = true)",
            content = @Content(schema = @Schema(implementation = PaymentResponse.class)))
    @BadRequestResponse
    @NotFoundResponse
    @UnprocessableResponse
    @PostMapping
    public ResponseEntity<PaymentResponse> pay(
            @Parameter(description = "Unique key chosen by the client, at most 64 characters")
            @RequestHeader(IDEMPOTENCY_KEY_HEADER) String idempotencyKey,
            @Valid @RequestBody PaymentRequest request,
            Authentication authentication) {
        requireValidKey(idempotencyKey);
        accessPolicy.requireOwnedAccount(request.sourceAccountId(), CurrentUser.from(authentication));
        PaymentResult result = paymentService.pay(idempotencyKey, new PaymentCommand(
                request.sourceAccountId(), request.destinationAccountId(), request.amountMinor()));
        PaymentResponse body = new PaymentResponse(
                idempotencyKey, request.sourceAccountId(), request.destinationAccountId(),
                request.amountMinor(), result.replayed());
        // 201 on first execution, 200 when the same request is replayed
        return ResponseEntity.status(result.replayed() ? HttpStatus.OK : HttpStatus.CREATED).body(body);
    }

    private static void requireValidKey(String key) {
        if (key.isBlank() || key.length() > MAX_KEY_LENGTH) {
            throw new InvalidRequestException(
                    IDEMPOTENCY_KEY_HEADER + " must be non-blank and at most " + MAX_KEY_LENGTH + " characters");
        }
    }
}