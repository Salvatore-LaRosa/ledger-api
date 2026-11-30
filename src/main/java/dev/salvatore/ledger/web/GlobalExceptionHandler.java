package dev.salvatore.ledger.web;

import dev.salvatore.ledger.domain.exception.AccountNotFoundException;
import dev.salvatore.ledger.domain.exception.CurrencyMismatchException;
import dev.salvatore.ledger.domain.exception.IdempotencyKeyReusedException;
import dev.salvatore.ledger.domain.exception.InsufficientFundsException;
import dev.salvatore.ledger.domain.exception.InvalidRequestException;
import dev.salvatore.ledger.domain.exception.OrderNotFoundException;
import dev.salvatore.ledger.domain.exception.ReversalNotAllowedException;
import dev.salvatore.ledger.domain.exception.TransactionNotFoundException;
import dev.salvatore.ledger.domain.exception.UnsupportedCurrencyException;
import dev.salvatore.ledger.domain.exception.InvalidCredentialsException;
import dev.salvatore.ledger.domain.exception.UsernameAlreadyTakenException;
import dev.salvatore.ledger.domain.order.IllegalOrderTransitionException;
import java.net.URI;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * Maps exceptions to RFC 7807 problem details. Spring MVC's own exceptions (malformed JSON, missing header,
 * bad path variable...) are handled by the parent class, which already produces ProblemDetail bodies.
 * The "type" property tells apart problems that share a status (e.g. the 422 cases).
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String TYPE_PREFIX = "urn:ledger-api:problem:";

    // 404

    @ExceptionHandler(AccountNotFoundException.class)
    public ProblemDetail accountNotFound(AccountNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "account-not-found", "Account not found",
                "Account " + ex.getAccountId() + " does not exist.");
    }

    @ExceptionHandler(OrderNotFoundException.class)
    public ProblemDetail orderNotFound(OrderNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "order-not-found", "Order not found",
                "Order " + ex.getOrderId() + " does not exist.");
    }

    @ExceptionHandler(TransactionNotFoundException.class)
    public ProblemDetail transactionNotFound(TransactionNotFoundException ex) {
        return problem(HttpStatus.NOT_FOUND, "transaction-not-found", "Transaction not found",
                "Transaction " + ex.getTransactionId() + " does not exist.");
    }

    // 409: the request is valid but conflicts with the current state

    @ExceptionHandler(IllegalOrderTransitionException.class)
    public ProblemDetail illegalOrderTransition(IllegalOrderTransitionException ex) {
        return problem(HttpStatus.CONFLICT, "illegal-order-transition", "Illegal order transition",
                ex.getMessage());
    }

    @ExceptionHandler(ReversalNotAllowedException.class)
    public ProblemDetail reversalNotAllowed(ReversalNotAllowedException ex) {
        return problem(HttpStatus.CONFLICT, "reversal-not-allowed", "Reversal not allowed",
                ex.getMessage());
    }

    /** Optimistic locking (@Version): the loser of a concurrent update. Safe to retry after re-reading. */
    @ExceptionHandler(OptimisticLockingFailureException.class)
    public ProblemDetail concurrentModification(OptimisticLockingFailureException ex) {
        return problem(HttpStatus.CONFLICT, "concurrent-modification", "Concurrent modification",
                "The resource was modified by another request. Re-read it and retry.");
    }

    // 422: well-formed request rejected by a business rule

    @ExceptionHandler(InsufficientFundsException.class)
    public ProblemDetail insufficientFunds(InsufficientFundsException ex) {
        // The balance is deliberately not disclosed: it is not the caller's business.
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, "insufficient-funds", "Insufficient funds",
                "Account " + ex.getAccountId() + " cannot cover " + ex.getRequested() + " minor units.");
    }

    @ExceptionHandler(CurrencyMismatchException.class)
    public ProblemDetail currencyMismatch(CurrencyMismatchException ex) {
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, "currency-mismatch", "Currency mismatch",
                "Currencies differ: " + ex.getSource() + " vs " + ex.getDestination() + ".");
    }

    @ExceptionHandler(UnsupportedCurrencyException.class)
    public ProblemDetail unsupportedCurrency(UnsupportedCurrencyException ex) {
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, "unsupported-currency", "Unsupported currency",
                "Currency " + ex.getCurrency() + " is not supported.");
    }

    @ExceptionHandler(IdempotencyKeyReusedException.class)
    public ProblemDetail idempotencyKeyReused(IdempotencyKeyReusedException ex) {
        return problem(HttpStatus.UNPROCESSABLE_CONTENT, "idempotency-key-reused", "Idempotency key reused",
                "This Idempotency-Key was already used with a different request payload.");
    }

    // 401: the only application-level 401 is a failed login; missing or bad tokens are answered by the security filter

    @ExceptionHandler(InvalidCredentialsException.class)
    public ProblemDetail invalidCredentials(InvalidCredentialsException ex) {
        return problem(HttpStatus.UNAUTHORIZED, "invalid-credentials", "Invalid credentials",
                "Username or password is incorrect.");
    }

    @ExceptionHandler(UsernameAlreadyTakenException.class)
    public ProblemDetail usernameAlreadyTaken(UsernameAlreadyTakenException ex) {
        return problem(HttpStatus.CONFLICT, "username-already-taken", "Username already taken",
                "This username is already registered.");
    }

    // 400

    @ExceptionHandler(InvalidRequestException.class)
    public ProblemDetail invalidRequest(InvalidRequestException ex) {
        return problem(HttpStatus.BAD_REQUEST, "invalid-request", "Invalid request", ex.getMessage());
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<Map<String, String>> errors = ex.getBindingResult().getFieldErrors().stream()
                .sorted(Comparator.comparing(fe -> fe.getField()))
                .map(fe -> Map.of("field", fe.getField(), "message", String.valueOf(fe.getDefaultMessage())))
                .toList();
        ProblemDetail problem = problem(HttpStatus.BAD_REQUEST, "validation-failed", "Validation failed",
                "The request body is not valid.");
        problem.setProperty("errors", errors);
        return handleExceptionInternal(ex, problem, headers, status, request);
    }

    // 500: never leak internals; the details go to the log only

    @ExceptionHandler(Exception.class)
    public ProblemDetail unexpected(Exception ex) {
        log.error("Unhandled exception", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "internal-error", "Internal error",
                "An unexpected error occurred.");
    }

    private static ProblemDetail problem(HttpStatus status, String type, String title, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create(TYPE_PREFIX + type));
        problem.setTitle(title);
        return problem;
    }
}