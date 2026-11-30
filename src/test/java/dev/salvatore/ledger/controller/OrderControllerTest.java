package dev.salvatore.ledger.controller;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.salvatore.ledger.domain.exception.CurrencyMismatchException;
import dev.salvatore.ledger.domain.exception.InsufficientFundsException;
import dev.salvatore.ledger.domain.exception.OrderNotFoundException;
import dev.salvatore.ledger.domain.exception.UnsupportedCurrencyException;
import dev.salvatore.ledger.domain.order.IllegalOrderTransitionException;
import dev.salvatore.ledger.domain.order.Order;
import dev.salvatore.ledger.domain.order.OrderStatus;
import dev.salvatore.ledger.service.OrderQueryService;
import dev.salvatore.ledger.service.OrderService;
import java.time.Instant;
import java.util.Currency;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import dev.salvatore.ledger.service.AccessPolicy;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(OrderController.class)
@AuthenticatedAsUser
class OrderControllerTest {

    private static final Currency EUR = Currency.getInstance("EUR");
    private static final UUID BUYER = UUID.randomUUID();
    private static final UUID MERCHANT = UUID.randomUUID();

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private AccessPolicy accessPolicy;

    @MockitoBean
    private OrderService orderService;

    @MockitoBean
    private OrderQueryService orderQueryService;

    private static Order order(UUID id, OrderStatus status) {
        Order order = mock(Order.class);
        when(order.getId()).thenReturn(id);
        when(order.getBuyerAccountId()).thenReturn(BUYER);
        when(order.getMerchantAccountId()).thenReturn(MERCHANT);
        when(order.getAmount()).thenReturn(5_000L);
        when(order.getCurrency()).thenReturn(EUR);
        when(order.getStatus()).thenReturn(status);
        when(order.getVersion()).thenReturn(1L);
        when(order.getCreatedAt()).thenReturn(Instant.parse("2026-11-28T10:00:00Z"));
        return order;
    }

    private static String createBody(UUID buyer, UUID merchant, long amount, String currency) {
        return """
                {"buyerAccountId":"%s","merchantAccountId":"%s","amountMinor":%d,"currency":"%s"}"""
                .formatted(buyer, merchant, amount, currency);
    }

    @Test
    void createReturns201WithLocationAndBody() throws Exception {
        UUID id = UUID.randomUUID();
        when(orderService.create(BUYER, MERCHANT, 5_000, EUR)).thenAnswer(inv -> order(id, OrderStatus.CREATED));

        mockMvc.perform(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(BUYER, MERCHANT, 5_000, "EUR")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", endsWith("/api/v1/orders/" + id)))
                .andExpect(jsonPath("$.id").value(id.toString()))
                .andExpect(jsonPath("$.status").value("CREATED"))
                .andExpect(jsonPath("$.amountMinor").value(5_000))
                .andExpect(jsonPath("$.currency").value("EUR"));
    }

    @Test
    void createRejectsSameBuyerAndMerchant() throws Exception {
        mockMvc.perform(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(BUYER, BUYER, 5_000, "EUR")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("distinctAccounts"));

        verifyNoInteractions(orderService);
    }

    @Test
    void createRejectsNonPositiveAmount() throws Exception {
        mockMvc.perform(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(BUYER, MERCHANT, 0, "EUR")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("amountMinor"));

        verifyNoInteractions(orderService);
    }

    @Test
    void createMapsCurrencyMismatchTo422() throws Exception {
        when(orderService.create(BUYER, MERCHANT, 5_000, EUR))
                .thenThrow(new CurrencyMismatchException(EUR, Currency.getInstance("USD")));

        mockMvc.perform(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(BUYER, MERCHANT, 5_000, "EUR")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.type").value("urn:ledger-api:problem:currency-mismatch"));
    }

    @Test
    void createMapsUnsupportedCurrencyTo422() throws Exception {
        when(orderService.create(BUYER, MERCHANT, 5_000, Currency.getInstance("USD")))
                .thenThrow(new UnsupportedCurrencyException(Currency.getInstance("USD")));

        mockMvc.perform(post("/api/v1/orders").contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(BUYER, MERCHANT, 5_000, "USD")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.type").value("urn:ledger-api:problem:unsupported-currency"));
    }

    @Test
    void getReturnsTheOrder() throws Exception {
        UUID id = UUID.randomUUID();
        when(orderQueryService.get(id)).thenAnswer(inv -> order(id, OrderStatus.PAID));

        mockMvc.perform(get("/api/v1/orders/{id}", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"))
                .andExpect(jsonPath("$.version").value(1));
    }

    @Test
    void getReturns404WhenMissing() throws Exception {
        UUID id = UUID.randomUUID();
        when(orderQueryService.get(id)).thenThrow(new OrderNotFoundException(id));

        mockMvc.perform(get("/api/v1/orders/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.type").value("urn:ledger-api:problem:order-not-found"));
    }

    @Test
    void payReturnsThePaidOrder() throws Exception {
        UUID id = UUID.randomUUID();
        when(orderService.pay(id)).thenAnswer(inv -> order(id, OrderStatus.PAID));

        mockMvc.perform(post("/api/v1/orders/{id}/pay", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAID"));
    }

    @Test
    void payMapsInsufficientFundsTo422WithoutDisclosingTheBalance() throws Exception {
        UUID id = UUID.randomUUID();
        when(orderService.pay(id)).thenThrow(new InsufficientFundsException(BUYER, 123_456, 5_000));

        mockMvc.perform(post("/api/v1/orders/{id}/pay", id))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.type").value("urn:ledger-api:problem:insufficient-funds"))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
                        .string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("123456"))));
    }

    @Test
    void payMapsIllegalTransitionTo409() throws Exception {
        UUID id = UUID.randomUUID();
        // Build a real illegal transition instead of guessing the exception constructor.
        Order paid = Order.create(BUYER, MERCHANT, 1_000, EUR);
        paid.markPaid();
        IllegalOrderTransitionException illegal =
                assertThrows(IllegalOrderTransitionException.class, paid::markPaid);
        when(orderService.pay(id)).thenThrow(illegal);

        mockMvc.perform(post("/api/v1/orders/{id}/pay", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("urn:ledger-api:problem:illegal-order-transition"));
    }

    @Test
    void confirmReturnsTheConfirmedOrder() throws Exception {
        UUID id = UUID.randomUUID();
        when(orderService.confirm(id)).thenAnswer(inv -> order(id, OrderStatus.CONFIRMED));

        mockMvc.perform(post("/api/v1/orders/{id}/confirm", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
    }

    @Test
    void consolidateReturnsTheConsolidatedOrder() throws Exception {
        UUID id = UUID.randomUUID();
        when(orderService.consolidate(id)).thenAnswer(inv -> order(id, OrderStatus.CONSOLIDATED));

        mockMvc.perform(post("/api/v1/orders/{id}/consolidate", id).with(user("boss").roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONSOLIDATED"));
    }

    @Test
    void cancelReturnsTheCancelledOrder() throws Exception {
        UUID id = UUID.randomUUID();
        when(orderService.cancel(id)).thenAnswer(inv -> order(id, OrderStatus.CANCELLED));

        mockMvc.perform(post("/api/v1/orders/{id}/cancel", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void optimisticLockConflictMapsTo409() throws Exception {
        UUID id = UUID.randomUUID();
        when(orderService.pay(id)).thenThrow(new ObjectOptimisticLockingFailureException(Order.class, id));

        mockMvc.perform(post("/api/v1/orders/{id}/pay", id))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.type").value("urn:ledger-api:problem:concurrent-modification"));
    }
}