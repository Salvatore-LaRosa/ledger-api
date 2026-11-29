package dev.salvatore.ledger.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.salvatore.ledger.TestcontainersConfiguration;
import dev.salvatore.ledger.domain.account.Account;
import dev.salvatore.ledger.domain.account.AccountType;
import dev.salvatore.ledger.domain.user.Role;
import dev.salvatore.ledger.domain.user.User;
import jakarta.persistence.EntityManager;
import java.util.Currency;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** Schema rules of V7. Each constraint test ends with exactly one failing statement (PostgreSQL aborts the transaction). */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Transactional
class UserSchemaTest {

    private static final Currency EUR = Currency.getInstance("EUR");
    private static final String INSERT_USER =
            "insert into users (id, username, password_hash, role) values (?, ?, ?, ?)";
    private static final String INSERT_ACCOUNT =
            "insert into accounts (id, name, type, currency, owner_id) values (?, ?, ?, ?, ?)";

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private EntityManager entityManager;

    private User saveUser(String username) {
        User user = userRepository.saveAndFlush(User.create(username, "{bcrypt}hash", Role.USER));
        entityManager.clear();
        return user;
    }

    @Test
    void persistsAUserAndFindsItByUsername() {
        User saved = saveUser("schema-alice");

        User found = userRepository.findByUsername("schema-alice").orElseThrow();

        assertThat(found.getId()).isEqualTo(saved.getId());
        assertThat(found.getRole()).isEqualTo(Role.USER);
        assertThat(userRepository.existsByUsername("schema-alice")).isTrue();
        assertThat(userRepository.existsByUsername("schema-nobody")).isFalse();
    }

    @Test
    void duplicateUsernameIsRejected() {
        saveUser("schema-dup");

        assertThatThrownBy(() -> jdbc.update(INSERT_USER, UUID.randomUUID(), "schema-dup", "{bcrypt}x", "USER"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void unknownRoleIsRejected() {
        assertThatThrownBy(() -> jdbc.update(INSERT_USER, UUID.randomUUID(), "schema-role", "{bcrypt}x", "SUPERUSER"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void upperCaseUsernameIsRejected() {
        assertThatThrownBy(() -> jdbc.update(INSERT_USER, UUID.randomUUID(), "Schema-Upper", "{bcrypt}x", "USER"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void accountOwnerIsPersistedAndReloaded() {
        User owner = saveUser("schema-owner");

        Account saved = accountRepository.saveAndFlush(
                Account.open("Owned", AccountType.CUSTOMER, EUR, owner.getId()));
        entityManager.clear();

        assertThat(accountRepository.findById(saved.getId()).orElseThrow().getOwnerId()).isEqualTo(owner.getId());
    }

    @Test
    void ownerMustReferenceAnExistingUser() {
        assertThatThrownBy(() -> jdbc.update(INSERT_ACCOUNT,
                UUID.randomUUID(), "Orphan", "CUSTOMER", "EUR", UUID.randomUUID()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void systemAccountCannotHaveAnOwner() {
        User owner = saveUser("schema-sys");

        // XTS: the EUR transit account already exists (V5) and there is at most one per currency
        assertThatThrownBy(() -> jdbc.update(INSERT_ACCOUNT,
                UUID.randomUUID(), "Escrow", "TRANSIT", "XTS", owner.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}