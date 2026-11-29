package dev.salvatore.ledger.dto;

import dev.salvatore.ledger.domain.account.AccountType;

/** Account types a client may open. System accounts (TRANSIT, EXTERNAL) are never created through the API. */
public enum OpenableAccountType {
    CUSTOMER,
    MERCHANT;

    public AccountType toAccountType() {
        return AccountType.valueOf(name());
    }
}