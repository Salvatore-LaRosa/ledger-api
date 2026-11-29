package dev.salvatore.ledger.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.salvatore.ledger.domain.account.Account;
import dev.salvatore.ledger.domain.account.AccountType;
import dev.salvatore.ledger.domain.exception.AccountNotFoundException;
import dev.salvatore.ledger.domain.exception.OrderNotFoundException;
import dev.salvatore.ledger.domain.order.Order;
import dev.salvatore.ledger.domain.order.OrderStatus;
import dev.salvatore.ledger.domain.payment.Payment;
import dev.salvatore.ledger.security.CurrentUser;
import dev.salvatore.ledger.service.AccessPolicy;
import dev.salvatore.ledger.service.AccountService;
import dev.salvatore.ledger.service.OrderQueryService;
import dev.salvatore.ledger.service.OrderService;
import dev.salvatore.ledger.service.PaymentCommand;
import dev.salvatore.ledger.service.PaymentResult;
import dev.salvatore.ledger.service.PaymentService;
import java.time.Instant;
import java.util.Currency;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Wiring of the ownership rules: the controllers must ask the policy first and must not reach the service
 * when it refuses. The rules themselves are covered by AccessPolicyTest. Every request runs as a plain USER.
 */
@WebMvcTest(controllers = {AccountController.class, OrderController.class, PaymentController.class})
@AuthenticatedAsUser
class AccessControlControllerTest {

    private static final Currency EUR = Currency.getInstance("EUR");
    private static final CurrentUser CALLER = new CurrentUser(UUID.fromString(TestUsers.USER_ID), false);

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccessPolicy accessPolicy;
    @MockitoBean
    private AccountService accountService;
    @MockitoBean
    private OrderService orderService;
    @MockitoBean
    private OrderQueryService orderQueryService;
    @MockitoBean
    private PaymentService paymentService;

    private static Order orderMock(UUID id, OrderStatus status) {
        Order order = mock(Order.class);
        when(order.getId()).thenReturn(id);
        when(order.getBuyerAccountId()).thenReturn(UUID.randomUUID());
        when(order.getMerchantAccountId()).thenReturn(UUID.randomUUID());
        when(order.getAmount()).thenReturn(5_000L);
        when(order.getCurrency()).thenReturn(EUR);
        when(order.getStatus()).thenReturn(status);
        when(order.getVersion()).thenReturn(1L);
        when(order.getCreatedAt()).thenReturn(Instant.parse("2026-11-29T10:00:00Z"));
        return order;
    }

    private static Account accountMock(UUID id) {
        Account account = mock(Account.class);
        when(account.getId()).thenReturn(id);
        when(account.getName()).thenReturn("Main");
        when(account.getType()).thenReturn(AccountType.CUSTOMER);
        when(account.getCurrency()).thenReturn(EUR);
        when(account.getBalance()).thenReturn(0L);
        when(account.getOwnerId()).thenReturn(CALLER.id());
        when(account.getCreatedAt()).thenReturn(Instant.parse("2026-11-29T10:00:00Z"));
        return account;
    }

    // accounts

    @Test
    void readingSomeoneElsesAccountIsNotFoundAndTheServiceIsNeverReached() throws Exception {
        UUID id = UUID.randomUUID();
        doThrow(new AccountNotFoundException(id)).when(accessPolicy).requireAccountAccess(eq(id), any());

        mockMvc.perform(get("/api/v1/accounts/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("urn:ledger-api:problem:account-not-found"));

        verifyNoInteractions(accountService);
    }

    @Test
    void readingAnAccountAsksThePolicyAboutTheAuthenticatedUser() throws Exception {
        UUID id = UUID.randomUUID();
        Account account = accountMock(id);
        when(accountService.get(id)).thenReturn(account);

        mockMvc.perform(get("/api/v1/accounts/{id}", id))
                .andExpect(status().isOk());

        verify(accessPolicy).requireAccountAccess(id, CALLER);
    }

    // orders

    @Test
    void readingSomeoneElsesOrderIsNotFound() throws Exception {
        UUID id = UUID.randomUUID();
        doThrow(new OrderNotFoundException(id)).when(accessPolicy).requireOrderAccess(eq(id), any());

        mockMvc.perform(get("/api/v1/orders/{id}", id))
                .andExpect(status().isNotFound());

        verifyNoInteractions(orderQueryService);
    }

    @Test
    void payingAnOrderThatIsNotYoursIsNotFound() throws Exception {
        UUID id = UUID.randomUUID();
        doThrow(new OrderNotFoundException(id)).when(accessPolicy).requireOrderBuyer(eq(id), any());

        mockMvc.perform(post("/api/v1/orders/{id}/pay", id))
                .andExpect(status().isNotFound());

        verifyNoInteractions(orderService);
    }

    @Test
    void cancellingAnOrderThatIsNotYoursIsNotFound() throws Exception {
        UUID id = UUID.randomUUID();
        doThrow(new OrderNotFoundException(id)).when(accessPolicy).requireOrderBuyer(eq(id), any());

        mockMvc.perform(post("/api/v1/orders/{id}/cancel", id))
                .andExpect(status().isNotFound());

        verifyNoInteractions(orderService);
    }

    @Test
    void confirmingAnOrderWhoseMerchantYouAreNotIsNotFound() throws Exception {
        UUID id = UUID.randomUUID();
        doThrow(new OrderNotFoundException(id)).when(accessPolicy).requireOrderMerchant(eq(id), any());

        mockMvc.perform(post("/api/v1/orders/{id}/confirm", id))
                .andExpect(status().isNotFound());

        verifyNoInteractions(orderService);
    }

    @Test
    void theMerchantReachesTheServiceWhenConfirming() throws Exception {
        UUID id = UUID.randomUUID();
        Order confirmed = orderMock(id, OrderStatus.CONFIRMED);
        when(orderService.confirm(id)).thenReturn(confirmed);

        mockMvc.perform(post("/api/v1/orders/{id}/confirm", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        verify(accessPolicy).requireOrderMerchant(id, CALLER);
    }

    @Test
    void creatingAnOrderFromSomeoneElsesAccountIsNotFound() throws Exception {
        UUID buyer = UUID.randomUUID();
        UUID merchant = UUID.randomUUID();
        doThrow(new AccountNotFoundException(buyer)).when(accessPolicy).requireOwnedAccount(eq(buyer), any());

        mockMvc.perform(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"buyerAccountId":"%s","merchantAccountId":"%s","amountMinor":5000,"currency":"EUR"}"""
                                .formatted(buyer, merchant)))
                .andExpect(status().isNotFound());

        verifyNoInteractions(orderService);
    }

    @Test
    void aPlainUserCannotConsolidateAnOrder() throws Exception {
        mockMvc.perform(post("/api/v1/orders/{id}/consolidate", UUID.randomUUID()))
                .andExpect(status().isForbidden());

        verifyNoInteractions(orderService);
    }

    @Test
    void anAdminCanConsolidateAnOrder() throws Exception {
        UUID id = UUID.randomUUID();
        Order consolidated = orderMock(id, OrderStatus.CONSOLIDATED);
        when(orderService.consolidate(id)).thenReturn(consolidated);

        mockMvc.perform(post("/api/v1/orders/{id}/consolidate", id).with(user("boss").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONSOLIDATED"));
    }

    // payments

    @Test
    void payingFromSomeoneElsesAccountIsNotFoundAndNoMoneyMoves() throws Exception {
        UUID source = UUID.randomUUID();
        UUID destination = UUID.randomUUID();
        doThrow(new AccountNotFoundException(source)).when(accessPolicy).requireOwnedAccount(eq(source), any());

        mockMvc.perform(post("/api/v1/payments").header("Idempotency-Key", "k-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceAccountId":"%s","destinationAccountId":"%s","amountMinor":2500}"""
                                .formatted(source, destination)))
                .andExpect(status().isNotFound())
                .andExpect(content().string(not(containsString(destination.toString()))));

        verifyNoInteractions(paymentService);
    }

    @Test
    void payingFromYourOwnAccountReachesTheService() throws Exception {
        UUID source = UUID.randomUUID();
        UUID destination = UUID.randomUUID();
        when(paymentService.pay("k-2", new PaymentCommand(source, destination, 2_500)))
                .thenReturn(new PaymentResult(mock(Payment.class), false));

        mockMvc.perform(post("/api/v1/payments").header("Idempotency-Key", "k-2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceAccountId":"%s","destinationAccountId":"%s","amountMinor":2500}"""
                                .formatted(source, destination)))
                .andExpect(status().isCreated());

        verify(accessPolicy).requireOwnedAccount(source, CALLER);
    }
}