package dev.salvatore.ledger.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.salvatore.ledger.domain.account.Account;
import dev.salvatore.ledger.domain.account.AccountType;
import dev.salvatore.ledger.domain.exception.AccountNotFoundException;
import dev.salvatore.ledger.repository.AccountRepository;
import java.util.Currency;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    private static final Currency EUR = Currency.getInstance("EUR");
    private static final UUID OWNER = UUID.randomUUID();

    @Mock
    private AccountRepository accountRepository;

    @InjectMocks
    private AccountService accountService;

    @Test
    void openSavesAZeroBalanceAccount() {
        when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

        accountService.open("Alice", AccountType.CUSTOMER, EUR, OWNER);

        ArgumentCaptor<Account> saved = ArgumentCaptor.forClass(Account.class);
        verify(accountRepository).save(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("Alice");
        assertThat(saved.getValue().getType()).isEqualTo(AccountType.CUSTOMER);
        assertThat(saved.getValue().getCurrency()).isEqualTo(EUR);
        assertThat(saved.getValue().getBalance()).isZero();
        assertThat(saved.getValue().getOwnerId()).isEqualTo(OWNER);
    }

    @Test
    void getReturnsTheAccountWhenItExists() {
        UUID id = UUID.randomUUID();
        Account account = Account.open("Bob", AccountType.MERCHANT, EUR);
        when(accountRepository.findById(id)).thenReturn(Optional.of(account));

        assertThat(accountService.get(id)).isSameAs(account);
    }

    @Test
    void getThrowsWhenTheAccountDoesNotExist() {
        UUID id = UUID.randomUUID();
        when(accountRepository.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accountService.get(id)).isInstanceOf(AccountNotFoundException.class);
    }
}