# Design decisions

Short answers to the questions a reviewer is most likely to ask, with the reason and the cost
of each choice.

## Money and the ledger

**Why integers in minor units?** Floating point cannot represent most decimal amounts exactly.
Amounts are `long` in cents (`BIGINT` in the database) with a separate currency code, and
arithmetic uses `Math.addExact` and friends, so an overflow fails loudly instead of wrapping.

**How is double entry modelled?** A `ledger_transaction` has two or more `ledger_entries`, each
a DEBIT (money leaves the account) or a CREDIT (money enters it). The domain refuses a
transaction whose debits and credits differ or that mixes currencies.

**Why is the balance stored on the account?** Reading a balance would otherwise mean summing the
whole history. The balance is a denormalized value updated in the same database transaction as
the entries; the entries remain the source of truth, and the tests check that the two agree.
A `CHECK` constraint forbids negative balances, except for the `EXTERNAL` account that models
the outside world.

**Why are entries immutable, and how?** A ledger that can be edited is not an audit trail. The
entities are `@Immutable`, and `UPDATE`, `DELETE` and `TRUNCATE` on the ledger tables are
blocked by statement-level database triggers, because `@Immutable` does not stop native SQL.
A mistake is fixed with a **reversal**: a new transaction with the opposite entries. A
transaction can be reversed once (unique constraint on its reference) and a reversal cannot be
reversed.

## Concurrency

**Pessimistic or optimistic locking?** Both, where each one fits.
- *Accounts, pessimistic* (`SELECT ... FOR UPDATE`): many transfers touch the same few accounts,
  so conflicts are frequent. With optimistic locking the losers would retry again and again;
  with a short row lock they simply wait.
- *Orders, optimistic* (`@Version`): two requests changing the same order are rare. When it
  happens the loser gets a 409 and the client retries.

**How are deadlocks avoided?** Every code path locks the accounts it needs in the same order
(ascending UUID, in one place: `AccountLocker`). Opposite transfers A to B and B to A therefore
queue instead of waiting for each other. The order is computed in Java, not with `ORDER BY`, so
that all paths share one definition of the order.

**Why is the order's state changed before the money moves?** The state change is flushed first,
so the version check fires immediately and the loser of two concurrent requests fails before it
touches any account or ledger row. Both changes are in the same transaction, so a failure after
the money moved rolls the state back too. A test with a spy on the repository proves it.

**How are concurrency tests written?** With `ExecutorService` and latches so that all threads
start together, never `Thread.sleep`. A passing concurrency test does not prove there is no
race, so the tests assert exact, deterministic outcomes (for example 10 payments of 100 from an
account holding 500: exactly 5 succeed and 5 are rejected) and global invariants (the sum of all
entries per currency is zero; the escrow balance equals the open orders).

## Idempotency

**How are payments made idempotent?** The `payments` table has a `UNIQUE` constraint on the
client's `Idempotency-Key`, and the row is inserted with `INSERT ... ON CONFLICT DO NOTHING`.
The guarantee is the constraint, not an `if exists` check that two threads could pass at the
same time. If the insert did nothing, the existing row is read: same payload hash means a
replay (200, no money moves), a different hash means the key was reused with another body (422).

**Why `ON CONFLICT` and not catching the exception?** In PostgreSQL a constraint error aborts
the whole transaction, `DO NOTHING` does not. If the conflicting transaction is still open, the
second insert waits for it: after its commit the result is a replay, after its rollback the
insert succeeds. The key row and the transfer are in one transaction, so a failed attempt does
not consume the key.

**And order transitions?** Each transition posts its ledger transaction with a deterministic
reference (`order:{id}:paid`, `order:{id}:consolidated`), unique in the database. Retrying a
transition to the state the order is already in returns the same result without moving money;
any other illegal transition is a 409.

## Transactions

**Which `@Transactional` traps are covered?** Self-invocation (a method calling another method of
the same bean skips the proxy, so transactions live at service boundaries); rollback only on
unchecked exceptions by default (domain exceptions are unchecked); and a test that forces a
failure halfway through and checks that nothing was written.

## API and security

**Why RFC 7807 errors?** One predictable format (`application/problem+json`) with a stable
`type` per error, produced in one place (`GlobalExceptionHandler`). Unexpected errors answer a
generic 500 and the stack trace stays in the log. A 422 for insufficient funds does not reveal
the balance.

**Why 404 and not 403 for someone else's resource?** A 403 tells an attacker the resource
exists. Every denial answers exactly like a missing resource.

**How is JWT set up?** The app is an OAuth2 resource server (HS256). The secret comes from an
environment variable and the application refuses to start without at least 32 bytes. Passwords
are hashed with BCrypt through `DelegatingPasswordEncoder`. The ADMIN role cannot be created
through the API.

## Schema and tests

**Why Flyway only?** Hibernate only validates the schema (`ddl-auto=validate`), so the SQL files
are the single source of truth and a mismatch fails at startup. A migration that has been
applied is never edited; a change is a new migration.

**Why Testcontainers and not H2?** Locks, triggers and `ON CONFLICT` are PostgreSQL behaviour;
a test on another engine would prove nothing about them.

**How is the demo data loaded?** As a *repeatable* migration in its own location, enabled only by
the `dev` profile. A versioned seed (say `V1000`) would collide with future versioned
migrations; a repeatable one always runs after them and is idempotent.

## Deployment

The demo runs the same Docker image on Render (free web service) with the database on Neon.
Flyway connects through Neon's **direct** endpoint, not the pooled one, whose proxy can interfere
with migration locks. The JVM flags and the connection pool are tuned for 512 MB of RAM, and the
service only redeploys when CI passes.

## What I would do next

Per-user idempotency scope, refresh tokens and token revocation, rate limiting, a health
endpoint, partial reversals, more currencies, read endpoints with pagination, and separate
database roles for migrations and for the application.