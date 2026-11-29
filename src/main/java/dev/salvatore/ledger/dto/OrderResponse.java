package dev.salvatore.ledger.dto;

import dev.salvatore.ledger.domain.order.Order;
import dev.salvatore.ledger.domain.order.OrderStatus;
import java.time.Instant;
import java.util.UUID;

public record OrderResponse(
        UUID id,
        UUID buyerAccountId,
        UUID merchantAccountId,
        long amountMinor,
        String currency,
        OrderStatus status,
        Long version,
        Instant createdAt) {

    public static OrderResponse from(Order order) {
        return new OrderResponse(
                order.getId(),
                order.getBuyerAccountId(),
                order.getMerchantAccountId(),
                order.getAmount(),
                order.getCurrency().getCurrencyCode(),
                order.getStatus(),
                order.getVersion(),
                order.getCreatedAt());
    }
}