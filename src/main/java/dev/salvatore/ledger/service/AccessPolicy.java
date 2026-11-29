package dev.salvatore.ledger.service;

import dev.salvatore.ledger.domain.exception.AccountNotFoundException;
import dev.salvatore.ledger.domain.exception.OrderNotFoundException;
import dev.salvatore.ledger.domain.order.Order;
import dev.salvatore.ledger.repository.AccountRepository;
import dev.salvatore.ledger.repository.OrderRepository;
import dev.salvatore.ledger.security.CurrentUser;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Who may touch which account or order. Every denial is reported as "not found", so a caller cannot
 * tell a resource that belongs to someone else from one that does not exist.
 * <p>
 * Ownership never changes (accounts.owner_id is not updatable, an order's accounts are fixed), so a check
 * done before the action cannot be invalidated by a concurrent request.
 */
@Component
public class AccessPolicy {

    private final AccountRepository accountRepository;
    private final OrderRepository orderRepository;

    public AccessPolicy(AccountRepository accountRepository, OrderRepository orderRepository) {
        this.accountRepository = accountRepository;
        this.orderRepository = orderRepository;
    }

    /** Reading an account: its owner or an admin. System accounts have no owner, so only admins see them. */
    public void requireAccountAccess(UUID accountId, CurrentUser user) {
        if (user.admin() || isOwner(accountId, user)) {
            return;
        }
        throw new AccountNotFoundException(accountId);
    }

    /** Acting on an account (spending from it, buying with it): only its owner, admins included. */
    public void requireOwnedAccount(UUID accountId, CurrentUser user) {
        if (!isOwner(accountId, user)) {
            throw new AccountNotFoundException(accountId);
        }
    }

    /** Reading an order: the owner of the buyer account, the owner of the merchant account, or an admin. */
    public void requireOrderAccess(UUID orderId, CurrentUser user) {
        Order order = load(orderId);
        if (user.admin() || isOwner(order.getBuyerAccountId(), user) || isOwner(order.getMerchantAccountId(), user)) {
            return;
        }
        throw new OrderNotFoundException(orderId);
    }

    /** Paying or cancelling an order: the owner of the buyer account. */
    public void requireOrderBuyer(UUID orderId, CurrentUser user) {
        Order order = load(orderId);
        if (!isOwner(order.getBuyerAccountId(), user)) {
            throw new OrderNotFoundException(orderId);
        }
    }

    /** Confirming an order: the owner of the merchant account. */
    public void requireOrderMerchant(UUID orderId, CurrentUser user) {
        Order order = load(orderId);
        if (!isOwner(order.getMerchantAccountId(), user)) {
            throw new OrderNotFoundException(orderId);
        }
    }

    private Order load(UUID orderId) {
        return orderRepository.findById(orderId).orElseThrow(() -> new OrderNotFoundException(orderId));
    }

    private boolean isOwner(UUID accountId, CurrentUser user) {
        return accountRepository.findOwnerIdById(accountId).filter(user.id()::equals).isPresent();
    }
}