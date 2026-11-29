package dev.salvatore.ledger.controller;

import dev.salvatore.ledger.controller.docs.BadRequestResponse;
import dev.salvatore.ledger.controller.docs.ConflictResponse;
import dev.salvatore.ledger.controller.docs.ForbiddenResponse;
import dev.salvatore.ledger.controller.docs.NotFoundResponse;
import dev.salvatore.ledger.controller.docs.UnprocessableResponse;
import dev.salvatore.ledger.domain.order.Order;
import dev.salvatore.ledger.dto.CreateOrderRequest;
import dev.salvatore.ledger.dto.OrderResponse;
import dev.salvatore.ledger.security.CurrentUser;
import dev.salvatore.ledger.service.AccessPolicy;
import dev.salvatore.ledger.service.OrderQueryService;
import dev.salvatore.ledger.service.OrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "Orders", description = "Orders and their state machine: CREATED, PAID, CONFIRMED, CONSOLIDATED")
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
    @Operation(summary = "Create an order",
            description = "The buyer account must belong to the caller. The order starts in CREATED and no money moves yet.")
    @ApiResponse(responseCode = "201", description = "Order created",
            content = @Content(schema = @Schema(implementation = OrderResponse.class)))
    @BadRequestResponse
    @NotFoundResponse
    @UnprocessableResponse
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

    @Operation(summary = "Read an order",
            description = "Visible to the buyer, the merchant and admins; anyone else gets 404.")
    @NotFoundResponse
    @GetMapping("/{orderId}")
    public OrderResponse get(@PathVariable UUID orderId, Authentication authentication) {
        accessPolicy.requireOrderAccess(orderId, CurrentUser.from(authentication));
        return OrderResponse.from(orderQueryService.get(orderId));
    }

    // State changes are actions, not a writable "status" field: the domain owns the transition rules.

    @Operation(summary = "Pay an order",
            description = "Buyer only. Moves the amount from the buyer account to the currency's transit account "
                    + "(CREATED to PAID).")
    @NotFoundResponse
    @ConflictResponse
    @UnprocessableResponse
    @PostMapping("/{orderId}/pay")
    public OrderResponse pay(@PathVariable UUID orderId, Authentication authentication) {
        accessPolicy.requireOrderBuyer(orderId, CurrentUser.from(authentication));
        return OrderResponse.from(orderService.pay(orderId));
    }

    @Operation(summary = "Confirm an order", description = "Merchant only (PAID to CONFIRMED).")
    @NotFoundResponse
    @ConflictResponse
    @UnprocessableResponse
    @PostMapping("/{orderId}/confirm")
    public OrderResponse confirm(@PathVariable UUID orderId, Authentication authentication) {
        accessPolicy.requireOrderMerchant(orderId, CurrentUser.from(authentication));
        return OrderResponse.from(orderService.confirm(orderId));
    }

    /** Settlement is a platform operation: restricted to admins in SecurityConfig, no per-order check needed. */
    @Operation(summary = "Consolidate an order",
            description = "Admins only. Settles the transit amount to the merchant (CONFIRMED to CONSOLIDATED).")
    @ForbiddenResponse
    @NotFoundResponse
    @ConflictResponse
    @UnprocessableResponse
    @PostMapping("/{orderId}/consolidate")
    public OrderResponse consolidate(@PathVariable UUID orderId) {
        return OrderResponse.from(orderService.consolidate(orderId));
    }

    @Operation(summary = "Cancel an order",
            description = "Buyer only. A paid order is refunded through a reversal, never by editing ledger rows.")
    @NotFoundResponse
    @ConflictResponse
    @UnprocessableResponse
    @PostMapping("/{orderId}/cancel")
    public OrderResponse cancel(@PathVariable UUID orderId, Authentication authentication) {
        accessPolicy.requireOrderBuyer(orderId, CurrentUser.from(authentication));
        return OrderResponse.from(orderService.cancel(orderId));
    }
}