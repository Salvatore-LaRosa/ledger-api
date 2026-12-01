package dev.salvatore.ledger.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.salvatore.ledger.TestcontainersConfiguration;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Verifies the demo seed (db/seed-dev) that only the "dev" profile loads.
 * The context starts its own PostgreSQL container, so the seed is checked on a clean database.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("dev")
@Import(TestcontainersConfiguration.class)
class DevSeedIntegrationTest {

    private static final UUID ALICE_WALLET = UUID.fromString("a0000000-0000-4000-8000-000000000001");
    private static final UUID BOB_SHOP = UUID.fromString("a0000000-0000-4000-8000-000000000002");
    private static final UUID FUNDING_SOURCE = UUID.fromString("a0000000-0000-4000-8000-000000000003");
    private static final String DEMO_PASSWORD = "demo-password";

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private MockMvc mockMvc;

    @Test
    void seedsAnAdminAndTwoUsers() {
        assertThat(roleOf("admin")).isEqualTo("ADMIN");
        assertThat(roleOf("alice")).isEqualTo("USER");
        assertThat(roleOf("bob")).isEqualTo("USER");
    }

    @Test
    void passwordHashesAreBcryptAndMatchTheDemoPassword() {
        PasswordEncoder encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
        String hash = jdbc.queryForObject(
                "SELECT password_hash FROM users WHERE username = 'alice'", String.class);

        assertThat(hash).startsWith("{bcrypt}");
        assertThat(encoder.matches(DEMO_PASSWORD, hash)).isTrue();
        assertThat(encoder.matches("not-the-password", hash)).isFalse();
    }

    @Test
    void demoAccountsAreOwnedAndFundedThroughTheLedger() {
        assertThat(ownedBy(ALICE_WALLET, "alice")).isEqualTo(1);
        assertThat(ownedBy(BOB_SHOP, "bob")).isEqualTo(1);

        assertThat(balanceOf(ALICE_WALLET)).isEqualTo(100_000L).isEqualTo(ledgerBalanceOf(ALICE_WALLET));
        assertThat(balanceOf(BOB_SHOP)).isZero().isEqualTo(ledgerBalanceOf(BOB_SHOP));
        assertThat(balanceOf(FUNDING_SOURCE)).isEqualTo(-100_000L).isEqualTo(ledgerBalanceOf(FUNDING_SOURCE));
    }

    @Test
    void seedKeepsTheWholeLedgerBalanced() {
        Long total = jdbc.queryForObject("""
                SELECT COALESCE(SUM(CASE direction WHEN 'CREDIT' THEN amount ELSE -amount END), 0)
                FROM ledger_entries
                """, Long.class);

        assertThat(total).isZero();
    }

    @Test
    void seededAdminCanLogInThroughTheRealApi() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"" + DEMO_PASSWORD + "\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void runningTheSeedAgainChangesNothing() throws Exception {
        String script = new ClassPathResource("db/seed-dev/R__seed_demo_data.sql")
                .getContentAsString(StandardCharsets.UTF_8);

        jdbc.execute(script);

        assertThat(count("SELECT count(*) FROM users WHERE username IN ('admin', 'alice', 'bob')")).isEqualTo(3);
        assertThat(count("SELECT count(*) FROM ledger_transactions WHERE reference LIKE 'seed:demo:%'")).isEqualTo(1);
        assertThat(count("""
                SELECT count(*) FROM ledger_entries e
                JOIN ledger_transactions t ON t.id = e.transaction_id
                WHERE t.reference LIKE 'seed:demo:%'
                """)).isEqualTo(2);
        assertThat(balanceOf(ALICE_WALLET)).isEqualTo(100_000L);
        assertThat(balanceOf(FUNDING_SOURCE)).isEqualTo(-100_000L);
    }

    private String roleOf(String username) {
        return jdbc.queryForObject("SELECT role FROM users WHERE username = ?", String.class, username);
    }

    private long balanceOf(UUID accountId) {
        return jdbc.queryForObject("SELECT balance FROM accounts WHERE id = ?", Long.class, accountId);
    }

    private long ledgerBalanceOf(UUID accountId) {
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(CASE direction WHEN 'CREDIT' THEN amount ELSE -amount END), 0)
                FROM ledger_entries WHERE account_id = ?
                """, Long.class, accountId);
    }

    private long ownedBy(UUID accountId, String username) {
        return jdbc.queryForObject("""
                SELECT count(*) FROM accounts a JOIN users u ON u.id = a.owner_id
                WHERE a.id = ? AND u.username = ?
                """, Long.class, accountId, username);
    }

    private long count(String sql) {
        return jdbc.queryForObject(sql, Long.class);
    }
}