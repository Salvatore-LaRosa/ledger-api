package dev.salvatore.ledger.service;

import dev.salvatore.ledger.domain.account.Account;
import dev.salvatore.ledger.domain.account.AccountType;
import dev.salvatore.ledger.domain.exception.AccountNotFoundException;
import dev.salvatore.ledger.repository.AccountRepository;
import java.util.Currency;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private final AccountRepository accountRepository;

    public AccountService(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    /** Opens a new account owned by the given user, with a zero balance. Which types may be opened is decided at the API boundary. */
    @Transactional
    public Account open(String name, AccountType type, Currency currency, UUID ownerId) {
        return accountRepository.save(Account.open(name, type, currency, ownerId));
    }

    @Transactional(readOnly = true)
    public Account get(UUID accountId) {
        return accountRepository.findById(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId));
    }
}