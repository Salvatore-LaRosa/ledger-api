package dev.salvatore.ledger.security;

import org.springframework.security.core.Authentication;

import java.util.UUID;

/** The authenticated caller as the services see it, without any dependency on Spring Security types. */
public record CurrentUser(UUID id, boolean admin) {

    private static final String ADMIN_AUTHORITY = "ROLE_ADMIN";

    /** The token subject is the user id, and the "role" claim has been mapped to ROLE_USER / ROLE_ADMIN. */
    public static CurrentUser from(Authentication authentication) {
        boolean admin = authentication.getAuthorities().stream()
                .anyMatch(authority -> ADMIN_AUTHORITY.equals(authority.getAuthority()));
        return new CurrentUser(UUID.fromString(authentication.getName()), admin);
    }
}