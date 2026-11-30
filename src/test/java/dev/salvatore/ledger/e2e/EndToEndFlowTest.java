package dev.salvatore.ledger.e2e;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import dev.salvatore.ledger.TestcontainersConfiguration;
import dev.salvatore.ledger.domain.account.Account;
import dev.salvatore.ledger.domain.account.AccountType;
import dev.salvatore.ledger.domain.user.Role;
import dev.salvatore.ledger.domain.user.User;
import dev.salvatore.ledger.repository.AccountRepository;
import dev.salvatore.ledger.repository.LedgerTransactionRepository;
import dev.salvatore.ledger.repository.UserRepository;
import dev.salvatore.ledger.service.PaymentCommand;
import dev.salvatore.ledger.service.PaymentService;
import java.util.ArrayList;
import java.util.Currency;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Business stories told through the public API only: real registrations, real tokens, the real filter chain,
 * real services and a real PostgreSQL. The one thing the API cannot do is fund an account (there is no deposit
 * endpoint), so tests give money to customers with a payment from an EXTERNAL account created here.
 * <p>
 * Nothing is rolled back: every test uses its own freshly registered users and accounts.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Timeout(120)
class EndToEndFlowTest {

    private static final Currency EUR = Currency.getInstance("EUR");
    private static final String PASSWORD = "s3cretpass";

    private record Person(String id, String token) {
        String bearer() {
            return "Bearer " + token;
        }
    }

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private AccountRepository accountRepository;
    @Autowired
    private LedgerTransactionRepository ledgerTransactionRepository;
    @Autowired
    private PaymentService paymentService;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private JdbcTemplate jdbc;

    // ---- stories ----

    @Test
    void anOrderGoesFromCreationToSettlementAndTheMoneyFollows() throws Exception {
        Person alice = newUser();
        Person bob = newUser();
        Person admin = newAdmin();
        UUID aliceAccount = fundedCustomerAccount(alice, 10_000);
        UUID shop = openAccount(bob, "MERCHANT");

        String orderId = createOrder(alice, aliceAccount, shop, 2_500);
        assertThat(orderAction(alice, orderId, "pay")).isEqualTo("PAID");
        assertThat(balance(alice, aliceAccount)).isEqualTo(7_500);
        assertThat(balance(bob, shop)).isZero(); // the money waits in the transit account

        assertThat(orderAction(bob, orderId, "confirm")).isEqualTo("CONFIRMED");
        assertThat(balance(bob, shop)).isZero();

        assertThat(orderAction(admin, orderId, "consolidate")).isEqualTo("CONSOLIDATED");
        assertThat(balance(bob, shop)).isEqualTo(2_500);
        assertThat(balance(alice, aliceAccount)).isEqualTo(7_500);

        assertLedgerMatchesBalance(aliceAccount);
        assertLedgerMatchesBalance(shop);
    }

    @Test
    void cancellingAPaidOrderGivesTheMoneyBack() throws Exception {
        Person alice = newUser();
        Person bob = newUser();
        UUID aliceAccount = fundedCustomerAccount(alice, 10_000);
        UUID shop = openAccount(bob, "MERCHANT");
        String orderId = createOrder(alice, aliceAccount, shop, 4_000);
        orderAction(alice, orderId, "pay");
        assertThat(balance(alice, aliceAccount)).isEqualTo(6_000);

        assertThat(orderAction(alice, orderId, "cancel")).isEqualTo("CANCELLED");

        assertThat(balance(alice, aliceAccount)).isEqualTo(10_000);
        assertThat(balance(bob, shop)).isZero();
        assertLedgerMatchesBalance(aliceAccount);
    }

    @Test
    void retryingAPaymentWithTheSameKeyMovesTheMoneyOnlyOnce() throws Exception {
        Person alice = newUser();
        Person bob = newUser();
        UUID aliceAccount = fundedCustomerAccount(alice, 10_000);
        UUID bobAccount = openAccount(bob, "CUSTOMER");
        String key = "e2e-idem-" + UUID.randomUUID();

        MockHttpServletResponse first = pay(alice, key, aliceAccount, bobAccount, 1_000);
        MockHttpServletResponse retry = pay(alice, key, aliceAccount, bobAccount, 1_000);
        MockHttpServletResponse different = pay(alice, key, aliceAccount, bobAccount, 2_000);

        assertThat(first.getStatus()).isEqualTo(201);
        assertThat((Boolean) JsonPath.read(first.getContentAsString(), "$.replayed")).isFalse();
        assertThat(retry.getStatus()).isEqualTo(200);
        assertThat((Boolean) JsonPath.read(retry.getContentAsString(), "$.replayed")).isTrue();
        assertThat(different.getStatus()).isEqualTo(422);
        assertThat((String) JsonPath.read(different.getContentAsString(), "$.type"))
                .isEqualTo("urn:ledger-api:problem:idempotency-key-reused");
        assertThat(balance(alice, aliceAccount)).isEqualTo(9_000);
        assertThat(balance(bob, bobAccount)).isEqualTo(1_000);
    }

    @Test
    void aPaymentBeyondTheBalanceIsRejectedAndChangesNothing() throws Exception {
        Person alice = newUser();
        Person bob = newUser();
        UUID aliceAccount = fundedCustomerAccount(alice, 5_000);
        UUID bobAccount = openAccount(bob, "CUSTOMER");

        MockHttpServletResponse response = pay(alice, "e2e-poor-" + UUID.randomUUID(), aliceAccount, bobAccount, 9_000);

        assertThat(response.getStatus()).isEqualTo(422);
        assertThat((String) JsonPath.read(response.getContentAsString(), "$.type"))
                .isEqualTo("urn:ledger-api:problem:insufficient-funds");
        assertThat(balance(alice, aliceAccount)).isEqualTo(5_000);
        assertThat(balance(bob, bobAccount)).isZero();
        assertLedgerMatchesBalance(aliceAccount);
    }

    @Test
    void concurrentPaymentsNeverSpendMoreThanTheBalance() throws Exception {
        Person alice = newUser();
        Person bob = newUser();
        UUID aliceAccount = fundedCustomerAccount(alice, 1_000);
        UUID bobAccount = openAccount(bob, "CUSTOMER");
        int attempts = 8; // stays within the default connection pool size

        ExecutorService pool = Executors.newFixedThreadPool(attempts);
        try {
            CountDownLatch ready = new CountDownLatch(attempts);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Integer>> statuses = new ArrayList<>();
            for (int i = 0; i < attempts; i++) {
                String key = "e2e-race-" + UUID.randomUUID();
                statuses.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return pay(alice, key, aliceAccount, bobAccount, 300).getStatus();
                }));
            }
            assertThat(ready.await(30, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            int created = 0;
            int rejected = 0;
            for (Future<Integer> future : statuses) {
                int status = future.get(60, TimeUnit.SECONDS);
                if (status == 201) {
                    created++;
                } else if (status == 422) {
                    rejected++;
                }
            }

            assertThat(created).isEqualTo(3);
            assertThat(rejected).isEqualTo(5);
        } finally {
            pool.shutdownNow();
        }
        assertThat(balance(alice, aliceAccount)).isEqualTo(100);
        assertThat(balance(bob, bobAccount)).isEqualTo(900);
        assertLedgerMatchesBalance(aliceAccount);
        assertLedgerMatchesBalance(bobAccount);
    }

    @Test
    void anAdminCanReverseAPaymentOnceAndOnlyAnAdmin() throws Exception {
        Person alice = newUser();
        Person bob = newUser();
        Person admin = newAdmin();
        UUID aliceAccount = fundedCustomerAccount(alice, 10_000);
        UUID bobAccount = openAccount(bob, "CUSTOMER");
        String key = "e2e-rev-" + UUID.randomUUID();
        assertThat(pay(alice, key, aliceAccount, bobAccount, 1_500).getStatus()).isEqualTo(201);
        UUID transactionId = ledgerTransactionRepository.findIdByReference("payment:" + key).orElseThrow();

        MockHttpServletResponse byUser = reverse(alice, transactionId);
        MockHttpServletResponse byAdmin = reverse(admin, transactionId);
        MockHttpServletResponse again = reverse(admin, transactionId);

        assertThat(byUser.getStatus()).isEqualTo(403);
        assertThat(byAdmin.getStatus()).isEqualTo(201);
        assertThat((String) JsonPath.read(byAdmin.getContentAsString(), "$.reversalOfId"))
                .isEqualTo(transactionId.toString());
        assertThat(again.getStatus()).isEqualTo(409);
        assertThat((String) JsonPath.read(again.getContentAsString(), "$.type"))
                .isEqualTo("urn:ledger-api:problem:reversal-not-allowed");
        assertThat(balance(alice, aliceAccount)).isEqualTo(10_000);
        assertThat(balance(bob, bobAccount)).isZero();
        assertLedgerMatchesBalance(aliceAccount);
        assertLedgerMatchesBalance(bobAccount);
    }

    // ---- helpers ----

    private static String shortId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    private static String credentials(String username) {
        return """
                {"username":"%s","password":"%s"}""".formatted(username, PASSWORD);
    }

    private Person newUser() throws Exception {
        String username = "e2e-" + shortId();
        String body = mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(username)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return new Person(JsonPath.read(body, "$.id"), login(username));
    }

    /** There is no way to create an admin through the API, so the user row is inserted directly. */
    private Person newAdmin() throws Exception {
        String username = "adm-" + shortId();
        User admin = userRepository.save(User.create(username, passwordEncoder.encode(PASSWORD), Role.ADMIN));
        return new Person(admin.getId().toString(), login(username));
    }

    private String login(String username) throws Exception {
        String body = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(username)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    private UUID openAccount(Person owner, String type) throws Exception {
        String body = mockMvc.perform(post("/api/v1/accounts").contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", owner.bearer())
                        .content("""
                                {"name":"e2e","type":"%s","currency":"EUR"}""".formatted(type)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.id"));
    }

    /** Opens a customer account and funds it with a payment from a fresh EXTERNAL account (the outside world). */
    private UUID fundedCustomerAccount(Person owner, long amount) throws Exception {
        UUID account = openAccount(owner, "CUSTOMER");
        UUID world = accountRepository
                .save(Account.open("e2e-world-" + shortId(), AccountType.EXTERNAL, EUR)).getId();
        paymentService.pay("e2e-fund-" + UUID.randomUUID(), new PaymentCommand(world, account, amount));
        return account;
    }

    private long balance(Person owner, UUID account) throws Exception {
        String body = mockMvc.perform(get("/api/v1/accounts/{id}", account).header("Authorization", owner.bearer()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.balanceMinor")).longValue();
    }

    private String createOrder(Person buyer, UUID buyerAccount, UUID merchantAccount, long amount) throws Exception {
        String body = mockMvc.perform(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", buyer.bearer())
                        .content("""
                                {"buyerAccountId":"%s","merchantAccountId":"%s","amountMinor":%d,"currency":"EUR"}"""
                                .formatted(buyerAccount, merchantAccount, amount)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    /** Runs an order action (pay, confirm, consolidate, cancel) and returns the resulting status. */
    private String orderAction(Person actor, String orderId, String action) throws Exception {
        String body = mockMvc.perform(post("/api/v1/orders/{id}/{action}", orderId, action)
                        .header("Authorization", actor.bearer()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.status");
    }

    private MockHttpServletResponse pay(Person payer, String key, UUID source, UUID destination, long amount)
            throws Exception {
        return mockMvc.perform(post("/api/v1/payments").contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", payer.bearer())
                        .header("Idempotency-Key", key)
                        .content("""
                                {"sourceAccountId":"%s","destinationAccountId":"%s","amountMinor":%d}"""
                                .formatted(source, destination, amount)))
                .andReturn().getResponse();
    }

    private MockHttpServletResponse reverse(Person actor, UUID transactionId) throws Exception {
        return mockMvc.perform(post("/api/v1/transactions/{id}/reversal", transactionId)
                        .header("Authorization", actor.bearer()))
                .andReturn().getResponse();
    }

    /** The balance is denormalized: it must equal the sum of the account's ledger entries (credits minus debits). */
    private void assertLedgerMatchesBalance(UUID accountId) {
        Long fromLedger = jdbc.queryForObject(
                "select coalesce(sum(case when direction = 'CREDIT' then amount else -amount end), 0) "
                        + "from ledger_entries where account_id = ?", Long.class, accountId);
        Long stored = jdbc.queryForObject("select balance from accounts where id = ?", Long.class, accountId);
        assertThat(fromLedger).isEqualTo(stored);
    }
}