package dev.salvatore.ledger.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import dev.salvatore.ledger.TestcontainersConfiguration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Ownership rules end to end: real registrations, real tokens, real database. Nothing is rolled back, so
 * every test registers its own uniquely named users.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class OwnershipIntegrationTest {

    private static final String PASSWORD = "s3cretpass";

    private record Person(String token) {
        String bearer() {
            return "Bearer " + token;
        }
    }

    @Autowired
    private MockMvc mockMvc;

    private Person newPerson() throws Exception {
        String username = "own-" + UUID.randomUUID().toString().substring(0, 8);
        String credentials = """
                {"username":"%s","password":"%s"}""".formatted(username, PASSWORD);
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(credentials))
                .andExpect(status().isCreated());
        String body = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return new Person(JsonPath.read(body, "$.accessToken"));
    }

    private String openAccount(Person owner, String type) throws Exception {
        String body = mockMvc.perform(post("/api/v1/accounts").contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", owner.bearer())
                        .content("""
                                {"name":"Account","type":"%s","currency":"EUR"}""".formatted(type)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private String createOrder(Person buyer, String buyerAccount, String merchantAccount) throws Exception {
        String body = mockMvc.perform(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", buyer.bearer())
                        .content("""
                                {"buyerAccountId":"%s","merchantAccountId":"%s","amountMinor":1000,"currency":"EUR"}"""
                                .formatted(buyerAccount, merchantAccount)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    @Test
    void anAccountIsVisibleToItsOwnerAndHiddenFromEveryoneElse() throws Exception {
        Person alice = newPerson();
        Person bob = newPerson();
        String aliceAccount = openAccount(alice, "CUSTOMER");

        mockMvc.perform(get("/api/v1/accounts/{id}", aliceAccount).header("Authorization", alice.bearer()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/accounts/{id}", aliceAccount).header("Authorization", bob.bearer()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("urn:ledger-api:problem:account-not-found"));
    }

    @Test
    void nobodyCanPayFromAnAccountThatIsNotTheirs() throws Exception {
        Person alice = newPerson();
        Person bob = newPerson();
        String aliceAccount = openAccount(alice, "CUSTOMER");
        String bobAccount = openAccount(bob, "CUSTOMER");

        mockMvc.perform(post("/api/v1/payments").header("Idempotency-Key", "own-" + UUID.randomUUID())
                        .header("Authorization", bob.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceAccountId":"%s","destinationAccountId":"%s","amountMinor":100}"""
                                .formatted(aliceAccount, bobAccount)))
                .andExpect(status().isNotFound());
    }

    @Test
    void nobodyCanOpenAnOrderFromSomeoneElsesAccount() throws Exception {
        Person alice = newPerson();
        Person bob = newPerson();
        String aliceAccount = openAccount(alice, "CUSTOMER");
        String shop = openAccount(bob, "MERCHANT");

        mockMvc.perform(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", bob.bearer())
                        .content("""
                                {"buyerAccountId":"%s","merchantAccountId":"%s","amountMinor":1000,"currency":"EUR"}"""
                                .formatted(aliceAccount, shop)))
                .andExpect(status().isNotFound());
    }

    @Test
    void anOrderIsVisibleOnlyToItsBuyerAndItsMerchant() throws Exception {
        Person alice = newPerson();
        Person bob = newPerson();
        Person carol = newPerson();
        String aliceAccount = openAccount(alice, "CUSTOMER");
        String bobShop = openAccount(bob, "MERCHANT");
        String orderId = createOrder(alice, aliceAccount, bobShop);

        mockMvc.perform(get("/api/v1/orders/{id}", orderId).header("Authorization", alice.bearer()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/orders/{id}", orderId).header("Authorization", bob.bearer()))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/orders/{id}", orderId).header("Authorization", carol.bearer()))
                .andExpect(status().isNotFound());
    }

    @Test
    void orderActionsAreReservedToTheRightPartyAndConsolidateToAdmins() throws Exception {
        Person alice = newPerson();
        Person bob = newPerson();
        String aliceAccount = openAccount(alice, "CUSTOMER");
        String bobShop = openAccount(bob, "MERCHANT");
        String orderId = createOrder(alice, aliceAccount, bobShop);

        // the merchant cannot pay or cancel, the buyer cannot confirm
        mockMvc.perform(post("/api/v1/orders/{id}/pay", orderId).header("Authorization", bob.bearer()))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/orders/{id}/cancel", orderId).header("Authorization", bob.bearer()))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/orders/{id}/confirm", orderId).header("Authorization", alice.bearer()))
                .andExpect(status().isNotFound());
        // nobody who is not an admin can consolidate, not even the parties
        mockMvc.perform(post("/api/v1/orders/{id}/consolidate", orderId).header("Authorization", alice.bearer()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/orders/{id}/consolidate", orderId).header("Authorization", bob.bearer()))
                .andExpect(status().isForbidden());
    }
}