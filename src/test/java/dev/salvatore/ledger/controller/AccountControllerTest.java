package dev.salvatore.ledger.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.salvatore.ledger.domain.account.Account;
import dev.salvatore.ledger.domain.account.AccountType;
import dev.salvatore.ledger.domain.exception.AccountNotFoundException;
import dev.salvatore.ledger.service.AccountService;
import java.time.Instant;
import java.util.Currency;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import dev.salvatore.ledger.service.AccessPolicy;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(AccountController.class)
@AuthenticatedAsUser
class AccountControllerTest {

    private static final Currency EUR = Currency.getInstance("EUR");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccessPolicy accessPolicy;

    @MockitoBean
    private AccountService accountService;

    private static Account account(UUID id, String name, AccountType type, long balance) {
        Account account = mock(Account.class);
        when(account.getId()).thenReturn(id);
        when(account.getName()).thenReturn(name);
        when(account.getType()).thenReturn(type);
        when(account.getCurrency()).thenReturn(EUR);
        when(account.getBalance()).thenReturn(balance);
        when(account.getCreatedAt()).thenReturn(Instant.parse("2026-11-28T10:00:00Z"));
        return account;
    }

    @Test
    void createReturns201WithLocationAndBody() throws Exception {
        UUID id = UUID.randomUUID();
        when(accountService.open("Alice", AccountType.CUSTOMER, EUR, UUID.fromString(TestUsers.USER_ID)))
                .thenAnswer(inv -> account(id, "Alice", AccountType.CUSTOMER, 0));

        mockMvc.perform(post("/api/v1/accounts").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Alice","type":"CUSTOMER","currency":"EUR"}"""))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/v1/accounts/" + id)))
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.name").value("Alice"))
                .andExpect(jsonPath("$.type").value("CUSTOMER"))
                .andExpect(jsonPath("$.currency").value("EUR"))
                .andExpect(jsonPath("$.balanceMinor").value(0));
    }

    @Test
    void createRejectsBlankName() throws Exception {
        mockMvc.perform(post("/api/v1/accounts").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"  ","type":"CUSTOMER","currency":"EUR"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:ledger-api:problem:validation-failed"))
                .andExpect(jsonPath("$.errors[0].field").value("name"));

        verifyNoInteractions(accountService);
    }

    @Test
    void createRejectsSystemAccountTypes() throws Exception {
        mockMvc.perform(post("/api/v1/accounts").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Escrow","type":"TRANSIT","currency":"EUR"}"""))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(accountService);
    }

    @Test
    void createRejectsMalformedCurrency() throws Exception {
        mockMvc.perform(post("/api/v1/accounts").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Alice","type":"CUSTOMER","currency":"eur"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("currency"));

        verifyNoInteractions(accountService);
    }

    @Test
    void createRejectsUnknownCurrencyCode() throws Exception {
        mockMvc.perform(post("/api/v1/accounts").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Alice","type":"CUSTOMER","currency":"ZZZ"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("urn:ledger-api:problem:invalid-request"));

        verifyNoInteractions(accountService);
    }

    @Test
    void createRejectsMalformedJson() throws Exception {
        mockMvc.perform(post("/api/v1/accounts").contentType(MediaType.APPLICATION_JSON)
                        .content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON));

        verifyNoInteractions(accountService);
    }

    @Test
    void getReturnsTheAccount() throws Exception {
        UUID id = UUID.randomUUID();
        when(accountService.get(id)).thenAnswer(inv -> account(id, "Bob", AccountType.MERCHANT, 2_500));

        mockMvc.perform(get("/api/v1/accounts/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.type").value("MERCHANT"))
                .andExpect(jsonPath("$.balanceMinor").value(2_500));

        verify(accountService).get(id);
    }

    @Test
    void getReturns404ProblemDetailWhenMissing() throws Exception {
        UUID id = UUID.randomUUID();
        when(accountService.get(id)).thenThrow(new AccountNotFoundException(id));

        mockMvc.perform(get("/api/v1/accounts/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:ledger-api:problem:account-not-found"))
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void getRejectsMalformedId() throws Exception {
        mockMvc.perform(get("/api/v1/accounts/not-a-uuid"))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(accountService);
    }

    @Test
    void unexpectedErrorsReturnGeneric500WithoutLeakingDetails() throws Exception {
        UUID id = UUID.randomUUID();
        when(accountService.get(id)).thenThrow(new IllegalStateException("secret internal detail"));

        mockMvc.perform(get("/api/v1/accounts/{id}", id))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.type").value("urn:ledger-api:problem:internal-error"))
                .andExpect(content().string(not(containsString("secret internal detail"))));
    }
}