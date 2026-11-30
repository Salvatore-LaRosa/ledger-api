package dev.salvatore.ledger.domain.exception;

/** A request is well-formed JSON but violates a rule that bean validation cannot express. */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}