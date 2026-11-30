package dev.salvatore.ledger.controller;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.salvatore.ledger.domain.exception.TransactionNotFoundException;
import dev.salvatore.ledger.security.SecurityConfig;
import dev.salvatore.ledger.service.AccountService;
import dev.salvatore.ledger.service.ReversalService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import dev.salvatore.ledger.service.AccessPolicy;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {AccountController.class, TransactionController.class})
@Import({SecurityConfig.class, NoopJwtDecoderConfig.class})
class SecurityRulesTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccessPolicy accessPolicy;

    @MockitoBean
    private AccountService accountService;

    @MockitoBean
    private ReversalService reversalService;

    @Test
    void requestWithoutATokenGets401() throws Exception {
        mockMvc.perform(get("/api/v1/accounts/{id}", UUID.randomUUID()))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(accountService);
    }

    @Test
    void malformedBearerTokenGets401() throws Exception {
        mockMvc.perform(get("/api/v1/accounts/{id}", UUID.randomUUID())
                        .header("Authorization", "Bearer not-a-real-token"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(accountService);
    }

    @Test
    void aPlainUserCannotReverseTransactions() throws Exception {
        mockMvc.perform(post("/api/v1/transactions/{id}/reversal", UUID.randomUUID())
                        .with(user("someone").roles("USER")))
                .andExpect(status().isForbidden());

        verifyNoInteractions(reversalService);
    }

    @Test
    void anAdminPassesAuthorizationOnReversal() throws Exception {
        UUID id = UUID.randomUUID();
        // the transaction does not exist: reaching the service (404) proves authorization let the request through
        when(reversalService.reverse(id)).thenThrow(new TransactionNotFoundException(id));

        mockMvc.perform(post("/api/v1/transactions/{id}/reversal", id)
                        .with(user("boss").roles("ADMIN")))
                .andExpect(status().isNotFound());
    }
}