package dev.salvatore.ledger.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import dev.salvatore.ledger.domain.exception.AccountNotFoundException;
import dev.salvatore.ledger.domain.exception.OrderNotFoundException;
import dev.salvatore.ledger.domain.order.Order;
import dev.salvatore.ledger.repository.AccountRepository;
import dev.salvatore.ledger.repository.OrderRepository;
import dev.salvatore.ledger.security.CurrentUser;
import java.util.Currency;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AccessPolicyTest {

    private static final UUID ORDER_ID = UUID.randomUUID();
    private static final UUID BUYER_ACCOUNT = UUID.randomUUID();
    private static final UUID MERCHANT_ACCOUNT = UUID.randomUUID();
    private static final UUID BUYER = UUID.randomUUID();
    private static final UUID MERCHANT = UUID.randomUUID();

    private static final CurrentUser BUYER_USER = new CurrentUser(BUYER, false);
    private static final CurrentUser MERCHANT_USER = new CurrentUser(MERCHANT, false);
    private static final CurrentUser STRANGER = new CurrentUser(UUID.randomUUID(), false);
    private static final CurrentUser ADMIN = new CurrentUser(UUID.randomUUID(), true);

    @Mock
    private AccountRepository accountRepository;
    @Mock
    private OrderRepository orderRepository;
    @InjectMocks
    private AccessPolicy policy;

    private void orderExists() {
        Order order = Order.create(BUYER_ACCOUNT, MERCHANT_ACCOUNT, 1_000, Currency.getInstance("EUR"));
        when(orderRepository.findById(ORDER_ID)).thenReturn(Optional.of(order));
    }

    private void accountOwnedBy(UUID account, UUID owner) {
        when(accountRepository.findOwnerIdById(account)).thenReturn(Optional.of(owner));
    }

    // requireAccountAccess

    @Test
    void ownerCanReadHisAccount() {
        accountOwnedBy(BUYER_ACCOUNT, BUYER);

        assertThatCode(() -> policy.requireAccountAccess(BUYER_ACCOUNT, BUYER_USER)).doesNotThrowAnyException();
    }

    @Test
    void anotherUserCannotReadTheAccountAndSeesNotFound() {
        accountOwnedBy(BUYER_ACCOUNT, BUYER);

        assertThatThrownBy(() -> policy.requireAccountAccess(BUYER_ACCOUNT, STRANGER))
                .isInstanceOf(AccountNotFoundException.class);
    }

    @Test
    void adminCanReadAnyAccountWithoutLookingItUp() {
        assertThatCode(() -> policy.requireAccountAccess(BUYER_ACCOUNT, ADMIN)).doesNotThrowAnyException();
    }

    @Test
    void anAccountWithoutOwnerIsHiddenFromPlainUsers() {
        when(accountRepository.findOwnerIdById(BUYER_ACCOUNT)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> policy.requireAccountAccess(BUYER_ACCOUNT, BUYER_USER))
                .isInstanceOf(AccountNotFoundException.class);
    }

    // requireOwnedAccount

    @Test
    void ownerCanActOnHisAccount() {
        accountOwnedBy(BUYER_ACCOUNT, BUYER);

        assertThatCode(() -> policy.requireOwnedAccount(BUYER_ACCOUNT, BUYER_USER)).doesNotThrowAnyException();
    }

    @Test
    void adminCannotActOnAnAccountThatIsNotHis() {
        accountOwnedBy(BUYER_ACCOUNT, BUYER);

        assertThatThrownBy(() -> policy.requireOwnedAccount(BUYER_ACCOUNT, ADMIN))
                .isInstanceOf(AccountNotFoundException.class);
    }

    // requireOrderAccess

    @Test
    void buyerCanReadTheOrder() {
        orderExists();
        accountOwnedBy(BUYER_ACCOUNT, BUYER);

        assertThatCode(() -> policy.requireOrderAccess(ORDER_ID, BUYER_USER)).doesNotThrowAnyException();
    }

    @Test
    void merchantCanReadTheOrder() {
        orderExists();
        accountOwnedBy(BUYER_ACCOUNT, BUYER);
        accountOwnedBy(MERCHANT_ACCOUNT, MERCHANT);

        assertThatCode(() -> policy.requireOrderAccess(ORDER_ID, MERCHANT_USER)).doesNotThrowAnyException();
    }

    @Test
    void aStrangerCannotReadTheOrder() {
        orderExists();
        accountOwnedBy(BUYER_ACCOUNT, BUYER);
        accountOwnedBy(MERCHANT_ACCOUNT, MERCHANT);

        assertThatThrownBy(() -> policy.requireOrderAccess(ORDER_ID, STRANGER))
                .isInstanceOf(OrderNotFoundException.class);
    }

    @Test
    void adminCanReadAnyOrder() {
        orderExists();

        assertThatCode(() -> policy.requireOrderAccess(ORDER_ID, ADMIN)).doesNotThrowAnyException();
    }

    // requireOrderBuyer / requireOrderMerchant

    @Test
    void buyerCanActOnTheOrderAsBuyer() {
        orderExists();
        accountOwnedBy(BUYER_ACCOUNT, BUYER);

        assertThatCode(() -> policy.requireOrderBuyer(ORDER_ID, BUYER_USER)).doesNotThrowAnyException();
    }

    @Test
    void merchantCannotActAsBuyer() {
        orderExists();
        accountOwnedBy(BUYER_ACCOUNT, BUYER);

        assertThatThrownBy(() -> policy.requireOrderBuyer(ORDER_ID, MERCHANT_USER))
                .isInstanceOf(OrderNotFoundException.class);
    }

    @Test
    void adminCannotActAsBuyer() {
        orderExists();
        accountOwnedBy(BUYER_ACCOUNT, BUYER);

        assertThatThrownBy(() -> policy.requireOrderBuyer(ORDER_ID, ADMIN))
                .isInstanceOf(OrderNotFoundException.class);
    }

    @Test
    void merchantCanActOnTheOrderAsMerchant() {
        orderExists();
        accountOwnedBy(MERCHANT_ACCOUNT, MERCHANT);

        assertThatCode(() -> policy.requireOrderMerchant(ORDER_ID, MERCHANT_USER)).doesNotThrowAnyException();
    }

    @Test
    void buyerCannotActAsMerchant() {
        orderExists();
        accountOwnedBy(MERCHANT_ACCOUNT, MERCHANT);

        assertThatThrownBy(() -> policy.requireOrderMerchant(ORDER_ID, BUYER_USER))
                .isInstanceOf(OrderNotFoundException.class);
    }

    @Test
    void aMissingOrderIsNotFound() {
        when(orderRepository.findById(ORDER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> policy.requireOrderBuyer(ORDER_ID, BUYER_USER))
                .isInstanceOf(OrderNotFoundException.class);
    }
}