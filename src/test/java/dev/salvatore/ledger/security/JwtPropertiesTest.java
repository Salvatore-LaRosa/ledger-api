package dev.salvatore.ledger.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;

class JwtPropertiesTest {

    private static final String STRONG_SECRET = "a-secret-that-is-at-least-32-bytes-long!";

    @Test
    void acceptsAStrongSecretAndAPositiveTtl() {
        JwtProperties properties = new JwtProperties(STRONG_SECRET, Duration.ofMinutes(5));

        assertThat(properties.ttl()).isEqualTo(Duration.ofMinutes(5));
    }

    @Test
    void rejectsASecretShorterThan32Bytes() {
        assertThatThrownBy(() -> new JwtProperties("too-short", Duration.ofHours(1)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("JWT_SECRET");
    }

    @Test
    void rejectsAMissingSecret() {
        assertThatThrownBy(() -> new JwtProperties(null, Duration.ofHours(1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsANonPositiveTtl() {
        assertThatThrownBy(() -> new JwtProperties(STRONG_SECRET, Duration.ZERO))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void toStringNeverPrintsTheSecret() {
        JwtProperties properties = new JwtProperties(STRONG_SECRET, Duration.ofHours(1));

        assertThat(properties.toString()).doesNotContain(STRONG_SECRET);
    }
}