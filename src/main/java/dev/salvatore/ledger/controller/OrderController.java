package dev.salvatore.ledger.controller;

import dev.salvatore.ledger.domain.order.Order;
import dev.salvatore.ledger.dto.CreateOrderRequest;
import dev.salvatore.ledger.dto.OrderResponse;
import dev.salvatore.ledger.security.CurrentUser;
import dev.salvatore.ledger.service.AccessPolicy;
import dev.salvatore.ledger.service.OrderQueryService;
import dev.salvatore.ledger.service.OrderService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/orders")
public class OrderController {

    private final OrderService orderService;
    private final OrderQueryService orderQueryService;
    private final AccessPolicy accessPolicy;

    public OrderController(OrderService orderService, OrderQueryService orderQueryService,
                           AccessPolicy accessPolicy) {
        this.orderService = orderService;
        this.orderQueryService = orderQueryService;
        this.accessPolicy = accessPolicy;
    }

    /** The buyer account must belong to the caller; the merchant account can be anyone's. */
    @PostMapping
    public ResponseEntity<OrderResponse> create(@Valid @RequestBody CreateOrderRequest request,
                                                Authentication authentication) {
        accessPolicy.requireOwnedAccount(request.buyerAccountId(), CurrentUser.from(authentication));
        Order order = orderService.create(
                request.buyerAccountId(), request.merchantAccountId(),
                request.amountMinor(), request.parsedCurrency());
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(order.getId()).toUri();
        return ResponseEntity.created(location).body(OrderResponse.from(order));
    }

    @GetMapping("/{orderId}")
    public OrderResponse get(@PathVariable UUID orderId, Authentication authentication) {
        accessPolicy.requireOrderAccess(orderId, CurrentUser.from(authentication));
        return OrderResponse.from(orderQueryService.get(orderId));
    }

    // State changes are actions, not a writable "status" field: the domain owns the transition rules.

    @PostMapping("/{orderId}/pay")
    public OrderResponse pay(@PathVariable UUID orderId, Authentication authentication) {
        accessPolicy.requireOrderBuyer(orderId, CurrentUser.from(authentication));
        return OrderResponse.from(orderService.pay(orderId));
    }

    @PostMapping("/{orderId}/confirm")
    public OrderResponse confirm(@PathVariable UUID orderId, Authentication authentication) {
        accessPolicy.requireOrderMerchant(orderId, CurrentUser.from(authentication));
        return OrderResponse.from(orderService.confirm(orderId));
    }

    /** Settlement is a platform operation: restricted to admins in SecurityConfig, no per-order check needed. */
    @PostMapping("/{orderId}/consolidate")
    public OrderResponse consolidate(@PathVariable UUID orderId) {
        return OrderResponse.from(orderService.consolidate(orderId));
    }

    @PostMapping("/{orderId}/cancel")
    public OrderResponse cancel(@PathVariable UUID orderId, Authentication authentication) {
        accessPolicy.requireOrderBuyer(orderId, CurrentUser.from(authentication));
        return OrderResponse.from(orderService.cancel(orderId));
    }
}