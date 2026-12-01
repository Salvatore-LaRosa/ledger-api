# ledger-api

![CI](https://github.com/Salvatore-LaRosa/ledger-api/actions/workflows/ci.yml/badge.svg?branch=main)

A small REST API that models a **double-entry ledger**, **orders with a state machine** and
**idempotent payments**. Built with Java 25, Spring Boot 4 and PostgreSQL as a portfolio project:
the focus is on correctness under concurrency, not on the number of features.

- **Live demo:** https://ledger-api-n9xk.onrender.com/swagger-ui.html
- Money is always an integer number of minor units (cents), never a floating point number.
- Ledger entries are immutable (JPA and database triggers); a mistake is fixed with a reversal.
- 348 tests on a real PostgreSQL (Testcontainers), including multi-threaded concurrency tests.
  JaCoCo reports about 98% line and 94% branch coverage, and the build fails below 90% and 85%.

## Try it

### Live demo

The demo runs on free tiers (Render for the app, Neon for PostgreSQL), so keep in mind:

- **The first request after a period of inactivity can take about a minute.** Render stops the
  service after 15 minutes without traffic and the whole JVM restarts (observed: about 55 seconds
  on Render, about 4 seconds on a laptop). Please be patient or retry.
- It is a **public demo**: the users below have public passwords, the money is fake, and anyone
  can act as an admin. The database can be reset at any time. Do not enter personal data.

| User    | Role  | Password        | Account                                                       |
|---------|-------|-----------------|---------------------------------------------------------------|
| `alice` | USER  | `demo-password` | `a0000000-0000-4000-8000-000000000001` (starts with 1000 EUR) |
| `bob`   | USER  | `demo-password` | `a0000000-0000-4000-8000-000000000002` (merchant, starts at 0)|
| `admin` | ADMIN | `demo-password` | none                                                          |

Open Swagger UI, call `POST /api/v1/auth/login`, copy the `accessToken` and press **Authorize**.
The service root (`/`) answers 401 on purpose: everything except login, register and the API
documentation requires a token.

### Run it locally

You need Docker. The first build downloads the dependencies and takes 2-3 minutes.

```bash
git clone https://github.com/Salvatore-LaRosa/ledger-api.git
cd ledger-api
echo "JWT_SECRET=$(openssl rand -base64 48)" > .env
docker compose up --build
```

The API is on http://localhost:8080 (Swagger UI at `/swagger-ui.html`) and starts with the same
demo data as above. If port 5432 is taken on your machine, add `DB_PORT=5433` to `.env`.

### Example session

`docs/example-session.sh` logs in as the three demo users, runs an idempotent payment and a
complete order lifecycle, sends the money back so the demo balances stay unchanged, and prints
every response with its HTTP status. Against the live demo:

```bash
bash docs/example-session.sh
```

Against your local instance:

```bash
BASE=http://localhost:8080 bash docs/example-session.sh
```

If the demo is asleep, the script waits for it (up to about two minutes). To call the API by hand,
log in first and send the `accessToken` as `Authorization: Bearer <token>`:

```bash
curl -s -X POST https://ledger-api-n9xk.onrender.com/api/v1/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"alice","password":"demo-password"}'
```

Amounts are in minor units: `2500` means 25.00 EUR. Errors are returned as RFC 7807
`application/problem+json`. If a payment answers `insufficient-funds` on the public demo, other
visitors have spent Alice's money: run the project locally to start from a clean state.
## How an order moves money

| Transition                    | Who             | Ledger effect                                      |
|-------------------------------|-----------------|----------------------------------------------------|
| create                        | buyer           | none                                               |
| CREATED -> PAID               | buyer           | buyer account to the escrow (transit) account      |
| PAID -> CONFIRMED             | merchant        | none, state change only                            |
| CONFIRMED -> CONSOLIDATED     | admin           | escrow account to the merchant account             |
| cancel from CREATED           | buyer           | none                                               |
| cancel from PAID or CONFIRMED | buyer           | reversal of the payment movement                   |
| cancel from CONSOLIDATED      | -               | not allowed (see known limits)                     |

A resource that belongs to someone else answers 404, exactly like a resource that does not exist.

## Architecture

Layers: `controller` -> `service` -> `repository` -> `domain`. Controllers only use DTO records,
never entities. The schema is owned by Flyway (`ddl-auto=validate`) and applied migrations are
never edited. The design choices and the reasons behind them are in
[docs/design-decisions.md](docs/design-decisions.md).

Stack: Java 25, Spring Boot 4.2, Spring Web, Spring Data JPA (Hibernate), Spring Security as an
OAuth2 resource server (HS256 JWT), Bean Validation, PostgreSQL 17, Flyway, springdoc-openapi,
JUnit 5, Mockito, Testcontainers, JaCoCo, Docker, GitHub Actions.

## Tests and CI

```bash
./mvnw verify    # needs Docker: Testcontainers starts PostgreSQL
```

- Unit tests with Mockito for services and domain rules.
- Integration tests against a real PostgreSQL 17, never H2: row locks, triggers and
  `ON CONFLICT` behave differently in an in-memory database.
- Concurrency tests with several threads and no sleeps: parallel opposite transfers (no
  deadlock), an account that cannot be overdrawn, one winner among concurrent reversals,
  duplicate idempotent payments, concurrent transitions of the same order.
- End-to-end tests through the real HTTP layer with real tokens.
- GitHub Actions runs `./mvnw verify` on every pull request and push to `main`. The JaCoCo gate
  fails the build below 90% line and 85% branch coverage. `main` only accepts changes through a
  pull request whose check is green.

## Known limits

This is a portfolio project, not a payment system. On purpose, or because of the scope:

- **No deposit endpoint.** The API cannot add money to an account; funds come from the demo seed
  and from test data. Only EUR is supported.
- **No refund after CONSOLIDATED.** Once the merchant has been paid the order is final.
- **Reversals are total** (no partial reversals) and can fail if the money has already been spent.
- **Tokens cannot be revoked** before they expire (1 hour); no refresh tokens, no rate limiting.
- **Idempotency keys are global, not per user**, so an `idempotency-key-reused` answer reveals
  that the key exists.
- **No list endpoints or pagination**, and no endpoint that reads ledger entries.
- 401 and 403 responses produced by the security filter have no `ProblemDetail` body.
- The database does not enforce that debits equal credits (the domain and the tests do), and a
  database superuser can disable the immutability triggers. In production, migrations and
  application would use separate roles.
- No lock timeout is configured and there is no health endpoint (no Actuator).
- The live demo uses the `dev` profile on purpose, to have public demo data. Never do that with
  real data.

## License

MIT, see [LICENSE](LICENSE).
