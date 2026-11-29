package dev.salvatore.ledger.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import dev.salvatore.ledger.domain.exception.OrderNotFoundException;
import dev.salvatore.ledger.domain.order.Order;
import dev.salvatore.ledger.repository.OrderRepository;
import java.util.Currency;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OrderQueryServiceTest {

    @Mock
    private OrderRepository orderRepository;

    @InjectMocks
    private OrderQueryService orderQueryService;

    @Test
    void getReturnsTheOrderWhenItExists() {
        UUID id = UUID.randomUUID();
        Order order = Order.create(UUID.randomUUID(), UUID.randomUUID(), 1_000, Currency.getInstance("EUR"));
        when(orderRepository.findById(id)).thenReturn(Optional.of(order));

        assertThat(orderQueryService.get(id)).isSameAs(order);
    }

    @Test
    void getThrowsWhenTheOrderDoesNotExist() {
        UUID id = UUID.randomUUID();
        when(orderRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> orderQueryService.get(id)).isInstanceOf(OrderNotFoundException.class);
    }
}