package dev.salvatore.ledger.controller;

import dev.salvatore.ledger.domain.exception.InvalidRequestException;
import dev.salvatore.ledger.dto.PaymentRequest;
import dev.salvatore.ledger.dto.PaymentResponse;
import dev.salvatore.ledger.security.CurrentUser;
import dev.salvatore.ledger.service.AccessPolicy;
import dev.salvatore.ledger.service.PaymentCommand;
import dev.salvatore.ledger.service.PaymentResult;
import dev.salvatore.ledger.service.PaymentService;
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
    @PostMapping
    public ResponseEntity<PaymentResponse> pay(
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