package dev.salvatore.ledger.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

class CurrentUserTest {

    private static UsernamePasswordAuthenticationToken authentication(UUID id, String... authorities) {
        return new UsernamePasswordAuthenticationToken(id.toString(), "n/a",
                List.of(authorities).stream().map(SimpleGrantedAuthority::new).toList());
    }

    @Test
    void takesTheIdFromTheTokenSubjectAndDetectsAPlainUser() {
        UUID id = UUID.randomUUID();

        CurrentUser user = CurrentUser.from(authentication(id, "ROLE_USER"));

        assertThat(user).isEqualTo(new CurrentUser(id, false));
    }

    @Test
    void detectsAnAdmin() {
        UUID id = UUID.randomUUID();

        CurrentUser user = CurrentUser.from(authentication(id, "ROLE_ADMIN"));

        assertThat(user).isEqualTo(new CurrentUser(id, true));
    }
}