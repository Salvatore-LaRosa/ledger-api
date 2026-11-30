package dev.salvatore.ledger.controller;

/** Fixed identities for slice tests: the token subject is a user id, so the username must be a UUID. */
final class TestUsers {

    static final String USER_ID = "00000000-0000-0000-0000-000000000001";
    static final String ADMIN_ID = "00000000-0000-0000-0000-000000000002";

    private TestUsers() {
    }
}