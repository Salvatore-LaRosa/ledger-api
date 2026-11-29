package dev.salvatore.ledger.controller;

import dev.salvatore.ledger.domain.account.Account;
import dev.salvatore.ledger.dto.AccountResponse;
import dev.salvatore.ledger.dto.CreateAccountRequest;
import dev.salvatore.ledger.security.CurrentUser;
import dev.salvatore.ledger.service.AccessPolicy;
import dev.salvatore.ledger.service.AccountService;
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
@RequestMapping("/api/v1/accounts")
public class AccountController {

    private final AccountService accountService;
    private final AccessPolicy accessPolicy;

    public AccountController(AccountService accountService, AccessPolicy accessPolicy) {
        this.accountService = accountService;
        this.accessPolicy = accessPolicy;
    }

    /** The new account is owned by the authenticated user: the token subject is the user id. */
    @PostMapping
    public ResponseEntity<AccountResponse> create(@Valid @RequestBody CreateAccountRequest request,
                                                  Authentication authentication) {
        UUID ownerId = CurrentUser.from(authentication).id();
        Account account = accountService.open(
                request.name(), request.type().toAccountType(), request.parsedCurrency(), ownerId);
        var location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(account.getId()).toUri();
        return ResponseEntity.created(location).body(AccountResponse.from(account));
    }

    @GetMapping("/{accountId}")
    public AccountResponse get(@PathVariable UUID accountId, Authentication authentication) {
        accessPolicy.requireAccountAccess(accountId, CurrentUser.from(authentication));
        return AccountResponse.from(accountService.get(accountId));
    }
}