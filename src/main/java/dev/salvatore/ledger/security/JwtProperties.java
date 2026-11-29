package dev.salvatore.ledger.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * JWT settings. The secret comes from the JWT_SECRET environment variable and has no default:
 * the application refuses to start without a strong one.
 */
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(String secret, @DefaultValue("1h") Duration ttl) {

    /** HS256 needs a key of at least 256 bits. */
    static final int MIN_SECRET_BYTES = 32;

    public JwtProperties {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalArgumentException(
                    "app.jwt.secret (environment variable JWT_SECRET) must be at least "
                            + MIN_SECRET_BYTES + " bytes long");
        }
        if (ttl == null || ttl.isZero() || ttl.isNegative()) {
            throw new IllegalArgumentException("app.jwt.ttl must be a positive duration");
        }
    }

    @Override
    public String toString() {
        return "JwtProperties[secret=***, ttl=" + ttl + "]";
    }
}