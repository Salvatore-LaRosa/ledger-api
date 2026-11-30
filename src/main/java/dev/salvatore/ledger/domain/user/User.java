package dev.salvatore.ledger.domain.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/** An application user. The password is only ever stored as a hash. */
@Entity
@Table(name = "users")
public class User {

    private static final Pattern USERNAME_FORMAT = Pattern.compile("[a-z0-9._-]{3,50}");

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, length = 50, updatable = false)
    private String username;

    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Role role;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Required by JPA. */
    protected User() {
    }

    private User(String username, String passwordHash, Role role) {
        this.username = username;
        this.passwordHash = passwordHash;
        this.role = role;
        this.createdAt = Instant.now();
    }

    /** Usernames are case-insensitive: they are stripped and lower-cased before being stored or looked up. */
    public static String normalizeUsername(String raw) {
        Objects.requireNonNull(raw, "username must not be null");
        return raw.strip().toLowerCase(Locale.ROOT);
    }

    /**
     * @param passwordHash the already encoded password, never the plain one
     * @throws IllegalArgumentException if the username format or the hash is invalid
     * @throws NullPointerException     if an argument is null
     */
    public static User create(String username, String passwordHash, Role role) {
        String normalized = normalizeUsername(username);
        Objects.requireNonNull(passwordHash, "passwordHash must not be null");
        Objects.requireNonNull(role, "role must not be null");
        if (!USERNAME_FORMAT.matcher(normalized).matches()) {
            throw new IllegalArgumentException(
                    "username must be 3-50 characters among a-z, 0-9, '.', '_' and '-'");
        }
        if (passwordHash.isBlank()) {
            throw new IllegalArgumentException("passwordHash must not be blank");
        }
        return new User(normalized, passwordHash, role);
    }

    public UUID getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public Role getRole() {
        return role;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}