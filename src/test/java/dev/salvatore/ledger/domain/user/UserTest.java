package dev.salvatore.ledger.domain.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class UserTest {

    @Test
    void createNormalizesTheUsername() {
        User user = User.create("  Alice.Smith ", "{bcrypt}hash", Role.USER);

        assertThat(user.getUsername()).isEqualTo("alice.smith");
        assertThat(user.getRole()).isEqualTo(Role.USER);
        assertThat(user.getPasswordHash()).isEqualTo("{bcrypt}hash");
    }

    @Test
    void createRejectsInvalidUsernames() {
        assertThatThrownBy(() -> User.create("ab", "{bcrypt}hash", Role.USER))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> User.create("bad name!", "{bcrypt}hash", Role.USER))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void createRejectsABlankPasswordHash() {
        assertThatThrownBy(() -> User.create("alice", "  ", Role.USER))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void createRejectsNullArguments() {
        assertThatThrownBy(() -> User.create(null, "{bcrypt}hash", Role.USER))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> User.create("alice", null, Role.USER))
                .isInstanceOf(NullPointerException.class);
        assertThatThrownBy(() -> User.create("alice", "{bcrypt}hash", null))
                .isInstanceOf(NullPointerException.class);
    }
}