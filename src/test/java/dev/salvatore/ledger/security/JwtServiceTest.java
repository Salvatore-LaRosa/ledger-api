package dev.salvatore.ledger.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import dev.salvatore.ledger.domain.user.Role;
import dev.salvatore.ledger.domain.user.User;
import dev.salvatore.ledger.service.JwtService;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.util.ReflectionTestUtils;

class JwtServiceTest {

    private static final UUID USER_ID = UUID.randomUUID();
    private static final JwtProperties PROPERTIES = new JwtProperties(
            "unit-test-secret-with-at-least-32-bytes!!", Duration.ofMinutes(30));

    private final JwtConfig config = new JwtConfig();

    private JwtService service(Clock clock) {
        return new JwtService(config.jwtEncoder(PROPERTIES), PROPERTIES, clock);
    }

    private static User user(Role role) {
        User user = User.create("alice", "{bcrypt}irrelevant", role);
        ReflectionTestUtils.setField(user, "id", USER_ID);
        return user;
    }

    @Test
    void issuedTokenCarriesSubjectRoleIssuerAndLifetime() {
        JwtService.AccessToken token = service(Clock.systemUTC()).issueToken(user(Role.ADMIN));

        Jwt jwt = config.jwtDecoder(PROPERTIES).decode(token.value());

        assertThat(jwt.getSubject()).isEqualTo(USER_ID.toString());
        assertThat(jwt.getClaimAsString("role")).isEqualTo("ADMIN");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo(JwtConfig.ISSUER);
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofMinutes(30));
        assertThat(token.expiresInSeconds()).isEqualTo(1800);
    }

    @Test
    void roleClaimFollowsTheUser() {
        JwtService.AccessToken token = service(Clock.systemUTC()).issueToken(user(Role.USER));

        Jwt jwt = config.jwtDecoder(PROPERTIES).decode(token.value());

        assertThat(jwt.getClaimAsString("role")).isEqualTo("USER");
    }

    @Test
    void expiredTokenIsRejected() {
        Clock past = Clock.fixed(Instant.parse("2020-01-01T00:00:00Z"), ZoneOffset.UTC);
        JwtService.AccessToken token = service(past).issueToken(user(Role.USER));

        assertThrows(JwtException.class, () -> config.jwtDecoder(PROPERTIES).decode(token.value()));
    }

    @Test
    void tokenSignedWithAnotherSecretIsRejected() {
        JwtProperties other = new JwtProperties("another-secret-with-at-least-32-bytes!!", Duration.ofHours(1));
        JwtService.AccessToken token = service(Clock.systemUTC()).issueToken(user(Role.USER));

        assertThrows(JwtException.class, () -> config.jwtDecoder(other).decode(token.value()));
    }
}