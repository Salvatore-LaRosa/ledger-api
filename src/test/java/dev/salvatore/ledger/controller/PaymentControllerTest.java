package dev.salvatore.ledger.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.salvatore.ledger.domain.exception.AccountNotFoundException;
import dev.salvatore.ledger.domain.exception.IdempotencyKeyReusedException;
import dev.salvatore.ledger.domain.exception.InsufficientFundsException;
import dev.salvatore.ledger.domain.payment.Payment;
import dev.salvatore.ledger.service.PaymentCommand;
import dev.salvatore.ledger.service.PaymentResult;
import dev.salvatore.ledger.service.PaymentService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import dev.salvatore.ledger.service.AccessPolicy;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@WebMvcTest(PaymentController.class)
@AuthenticatedAsUser
class PaymentControllerTest {

    private static final UUID SOURCE = UUID.randomUUID();
    private static final UUID DESTINATION = UUID.randomUUID();
    private static final String KEY = "pay-0001";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccessPolicy accessPolicy;

    @MockitoBean
    private PaymentService paymentService;

    private static String body(UUID source, UUID destination, long amount) {
        return """
                {"sourceAccountId":"%s","destinationAccountId":"%s","amountMinor":%d}"""
                .formatted(source, destination, amount);
    }

    private static MockHttpServletRequestBuilder request(String content) {
        return post("/api/v1/payments").contentType(MediaType.APPLICATION_JSON).content(content);
    }

    private static PaymentResult result(boolean replayed) {
        return new PaymentResult(mock(Payment.class), replayed);
    }

    @Test
    void firstExecutionReturns201() throws Exception {
        when(paymentService.pay(KEY, new PaymentCommand(SOURCE, DESTINATION, 2_500))).thenReturn(result(false));

        mockMvc.perform(request(body(SOURCE, DESTINATION, 2_500)).header("Idempotency-Key", KEY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.idempotencyKey").value(KEY))
                .andExpect(jsonPath("$.amountMinor").value(2_500))
                .andExpect(jsonPath("$.replayed").value(false));
    }

    @Test
    void replayReturns200() throws Exception {
        when(paymentService.pay(KEY, new PaymentCommand(SOURCE, DESTINATION, 2_500))).thenReturn(result(true));

        mockMvc.perform(request(body(SOURCE, DESTINATION, 2_500)).header("Idempotency-Key", KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.replayed").value(true));
    }

    @Test
    void missingIdempotencyKeyHeaderReturns400() throws Exception {
        mockMvc.perform(request(body(SOURCE, DESTINATION, 2_500)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(paymentService);
    }

    @Test
    void blankIdempotencyKeyReturns400() throws Exception {
        mockMvc.perform(request(body(SOURCE, DESTINATION, 2_500)).header("Idempotency-Key", "   "))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(paymentService);
    }

    @Test
    void tooLongIdempotencyKeyReturns400() throws Exception {
        mockMvc.perform(request(body(SOURCE, DESTINATION, 2_500)).header("Idempotency-Key", "k".repeat(65)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.type").value("urn:ledger-api:problem:invalid-request"));

        verifyNoInteractions(paymentService);
    }

    @Test
    void nonPositiveAmountReturns400() throws Exception {
        mockMvc.perform(request(body(SOURCE, DESTINATION, 0)).header("Idempotency-Key", KEY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("amountMinor"));

        verifyNoInteractions(paymentService);
    }

    @Test
    void sameSourceAndDestinationReturns400() throws Exception {
        mockMvc.perform(request(body(SOURCE, SOURCE, 2_500)).header("Idempotency-Key", KEY))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("distinctAccounts"));

        verifyNoInteractions(paymentService);
    }

    @Test
    void reusedKeyWithDifferentPayloadReturns422() throws Exception {
        when(paymentService.pay(KEY, new PaymentCommand(SOURCE, DESTINATION, 2_500)))
                .thenThrow(new IdempotencyKeyReusedException(KEY));

        mockMvc.perform(request(body(SOURCE, DESTINATION, 2_500)).header("Idempotency-Key", KEY))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.type").value("urn:ledger-api:problem:idempotency-key-reused"));
    }

    @Test
    void insufficientFundsReturns422() throws Exception {
        when(paymentService.pay(KEY, new PaymentCommand(SOURCE, DESTINATION, 2_500)))
                .thenThrow(new InsufficientFundsException(SOURCE, 100, 2_500));

        mockMvc.perform(request(body(SOURCE, DESTINATION, 2_500)).header("Idempotency-Key", KEY))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.type").value("urn:ledger-api:problem:insufficient-funds"));
    }

    @Test
    void unknownAccountReturns404AndThePayloadReachesTheService() throws Exception {
        PaymentCommand command = new PaymentCommand(SOURCE, DESTINATION, 2_500);
        when(paymentService.pay(KEY, command)).thenThrow(new AccountNotFoundException(DESTINATION));

        mockMvc.perform(request(body(SOURCE, DESTINATION, 2_500)).header("Idempotency-Key", KEY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("urn:ledger-api:problem:account-not-found"));

        verify(paymentService).pay(KEY, command);
    }
}