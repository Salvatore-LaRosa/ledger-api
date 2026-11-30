package dev.salvatore.ledger.domain.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Currency;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class AccountOwnershipTest {

    private static final Currency EUR = Currency.getInstance("EUR");

    @Test
    void customerAndMerchantAccountsKeepTheirOwner() {
        UUID owner = UUID.randomUUID();

        assertThat(Account.open("Alice", AccountType.CUSTOMER, EUR, owner).getOwnerId()).isEqualTo(owner);
        assertThat(Account.open("Shop", AccountType.MERCHANT, EUR, owner).getOwnerId()).isEqualTo(owner);
    }

    @Test
    void systemAccountsCannotHaveAnOwner() {
        UUID owner = UUID.randomUUID();

        assertThatThrownBy(() -> Account.open("Escrow", AccountType.TRANSIT, EUR, owner))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> Account.open("World", AccountType.EXTERNAL, EUR, owner))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void openWithoutOwnerLeavesItNull() {
        assertThat(Account.open("Alice", AccountType.CUSTOMER, EUR).getOwnerId()).isNull();
    }
}