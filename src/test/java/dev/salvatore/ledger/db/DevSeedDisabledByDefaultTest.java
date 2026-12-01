package dev.salvatore.ledger.db;

import static org.assertj.core.api.Assertions.assertThat;

import dev.salvatore.ledger.TestcontainersConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Guards the opposite case: without the "dev" profile no demo data may reach the database. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class DevSeedDisabledByDefaultTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void demoDataIsNotLoadedWithoutTheDevProfile() {
        Long seededMigrations = jdbc.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE script LIKE '%seed_demo%'", Long.class);
        Long seededAccounts = jdbc.queryForObject("""
                SELECT count(*) FROM accounts WHERE id IN (
                    'a0000000-0000-4000-8000-000000000001',
                    'a0000000-0000-4000-8000-000000000002',
                    'a0000000-0000-4000-8000-000000000003')
                """, Long.class);
        Long seededTransactions = jdbc.queryForObject(
                "SELECT count(*) FROM ledger_transactions WHERE reference LIKE 'seed:demo:%'", Long.class);

        assertThat(seededMigrations).isZero();
        assertThat(seededAccounts).isZero();
        assertThat(seededTransactions).isZero();
    }
}