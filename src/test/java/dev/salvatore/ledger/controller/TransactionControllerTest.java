package dev.salvatore.ledger.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.salvatore.ledger.domain.exception.InsufficientFundsException;
import dev.salvatore.ledger.domain.exception.ReversalNotAllowedException;
import dev.salvatore.ledger.domain.exception.TransactionNotFoundException;
import dev.salvatore.ledger.domain.ledger.LedgerTransaction;
import dev.salvatore.ledger.service.ReversalService;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(TransactionController.class)
@AuthenticatedAsAdmin
class TransactionControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private ReversalService reversalService;

    @Test
    void reversalReturns201WithTheNewTransaction() throws Exception {
        UUID original = UUID.randomUUID();
        UUID reversal = UUID.randomUUID();
        LedgerTransaction tx = mock(LedgerTransaction.class);
        when(tx.getId()).thenReturn(reversal);
        when(tx.getReference()).thenReturn("reversal:" + original);
        when(tx.getReversalOfId()).thenReturn(original);
        when(tx.getCreatedAt()).thenReturn(Instant.parse("2026-11-28T10:00:00Z"));
        when(reversalService.reverse(original)).thenReturn(tx);

        mockMvc.perform(post("/api/v1/transactions/{id}/reversal", original))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(reversal.toString()))
                .andExpect(jsonPath("$.reversalOfId").value(original.toString()))
                .andExpect(jsonPath("$.reference").value("reversal:" + original));
    }

    @Test
    void reversalOfUnknownTransactionReturns404() throws Exception {
        UUID id = UUID.randomUUID();
        when(reversalService.reverse(id)).thenThrow(new TransactionNotFoundException(id));

        mockMvc.perform(post("/api/v1/transactions/{id}/reversal", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("urn:ledger-api:problem:transaction-not-found"));
    }

    @Test
    void reversalNotAllowedReturns409() throws Exception {
        UUID id = UUID.randomUUID();
        when(reversalService.reverse(id)).thenThrow(new ReversalNotAllowedException(id, "already reversed"));

        mockMvc.perform(post("/api/v1/transactions/{id}/reversal", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("urn:ledger-api:problem:reversal-not-allowed"));
    }

    @Test
    void reversalWithSpentFundsReturns422() throws Exception {
        UUID id = UUID.randomUUID();
        when(reversalService.reverse(id)).thenThrow(new InsufficientFundsException(UUID.randomUUID(), 0, 500));

        mockMvc.perform(post("/api/v1/transactions/{id}/reversal", id))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.type").value("urn:ledger-api:problem:insufficient-funds"));
    }
}