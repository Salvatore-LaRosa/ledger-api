package dev.salvatore.ledger.security;

import static org.assertj.core.api.Assertions.assertThat;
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
 * Real registration, real BCrypt, real signed tokens and the real filter chain on PostgreSQL.
 * Not @Transactional: data is committed, so every test uses a unique username.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
class AuthFlowIntegrationTest {

    private static final String PASSWORD = "s3cretpass";

    @Autowired
    private MockMvc mockMvc;

    private static String uniqueUsername() {
        return "it-" + UUID.randomUUID().toString().substring(0, 8);
    }

    private static String credentials(String username, String password) {
        return """
                {"username":"%s","password":"%s"}""".formatted(username, password);
    }

    private String register(String username) throws Exception {
        String body = mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(username, PASSWORD)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private String login(String username) throws Exception {
        String body = mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(username, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.accessToken");
    }

    @Test
    void registerLoginThenCreateAndReadAnOwnedAccount() throws Exception {
        String username = uniqueUsername();
        String userId = register(username);
        String token = login(username);

        String created = mockMvc.perform(post("/api/v1/accounts").contentType(MediaType.APPLICATION_JSON)
                        .header("Authorization", "Bearer " + token)
                        .content("""
                                {"name":"Main","type":"CUSTOMER","currency":"EUR"}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ownerId").value(userId))
                .andReturn().getResponse().getContentAsString();
        String accountId = JsonPath.read(created, "$.id");

        mockMvc.perform(get("/api/v1/accounts/{id}", accountId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerId").value(userId))
                .andExpect(jsonPath("$.balanceMinor").value(0));
    }

    @Test
    void requestWithoutATokenIsRejected() throws Exception {
        mockMvc.perform(get("/api/v1/accounts/{id}", UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tamperedTokenIsRejected() throws Exception {
        String username = uniqueUsername();
        register(username);
        String[] parts = login(username).split("\\.");
        char original = parts[1].charAt(5);
        parts[1] = parts[1].substring(0, 5) + (original == 'A' ? 'B' : 'A') + parts[1].substring(6);
        String tampered = String.join(".", parts);

        assertThat(tampered).isNotEqualTo(String.join(".", login(username).split("\\.")));
        mockMvc.perform(get("/api/v1/accounts/{id}", UUID.randomUUID()).header("Authorization", "Bearer " + tampered))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void aUserTokenCannotReverseTransactions() throws Exception {
        String username = uniqueUsername();
        register(username);
        String token = login(username);

        mockMvc.perform(post("/api/v1/transactions/{id}/reversal", UUID.randomUUID())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void wrongPasswordGets401WithAProblemDetail() throws Exception {
        String username = uniqueUsername();
        register(username);

        mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(username, "wrong-password")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.type").value("urn:ledger-api:problem:invalid-credentials"));
    }

    @Test
    void registeringTheSameUsernameTwiceGets409EvenWithDifferentCase() throws Exception {
        String username = uniqueUsername();
        register(username);

        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(credentials(username.toUpperCase(), PASSWORD)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("urn:ledger-api:problem:username-already-taken"));
    }
}