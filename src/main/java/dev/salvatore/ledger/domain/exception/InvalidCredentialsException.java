package dev.salvatore.ledger.domain.exception;

/** Login failed. Deliberately says nothing about whether the username or the password was wrong. */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Invalid username or password");
    }
}