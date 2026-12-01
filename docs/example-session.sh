#!/usr/bin/env bash
# Example session against a running ledger-api (the public demo by default).
#
#   bash docs/example-session.sh
#   BASE=http://localhost:8080 bash docs/example-session.sh
set -euo pipefail

BASE="${BASE:-https://ledger-api-n9xk.onrender.com}"
ALICE_ACC=a0000000-0000-4000-8000-000000000001
BOB_ACC=a0000000-0000-4000-8000-000000000002

# Prints the access token of a demo user. The free demo may be asleep, so retry for about two minutes.
login() {
  local response token attempt
  for attempt in $(seq 1 24); do
    response=$(curl -s -X POST "$BASE/api/v1/auth/login" \
      -H 'Content-Type: application/json' \
      -d "{\"username\":\"$1\",\"password\":\"demo-password\"}" || true)
    token=$(printf '%s' "$response" | sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p')
    if [ -n "$token" ]; then
      printf '%s' "$token"
      return 0
    fi
    echo "Waiting for the service to wake up (attempt $attempt)..." >&2
    sleep 5
  done
  echo "Could not log in as $1 at $BASE" >&2
  return 1
}

# api METHOD PATH TOKEN [BODY] [IDEMPOTENCY_KEY]: prints the response body and the HTTP status.
api() {
  local method=$1 path=$2 token=$3 body=${4:-} key=${5:-}
  args=(-s -w '\n(HTTP %{http_code})' -X "$method" "$BASE$path" -H "Authorization: Bearer $token")
  if [ -n "$body" ]; then
    args+=(-H 'Content-Type: application/json' -d "$body")
  fi
  if [ -n "$key" ]; then
    args+=(-H "Idempotency-Key: $key")
  fi
  curl "${args[@]}"
  echo
}

echo "== Logging in as alice, bob and admin (password: demo-password)"
ALICE=$(login alice)
BOB=$(login bob)
ADMIN=$(login admin)

echo
echo "== 1. Idempotent payment: Alice pays Bob 10.00 EUR twice with the same Idempotency-Key"
KEY="demo-$(date +%s)"
PAYMENT="{\"sourceAccountId\":\"$ALICE_ACC\",\"destinationAccountId\":\"$BOB_ACC\",\"amountMinor\":1000}"
api POST /api/v1/payments "$ALICE" "$PAYMENT" "$KEY"
api POST /api/v1/payments "$ALICE" "$PAYMENT" "$KEY"
echo "The first call answers 201; the second answers 200 with replayed=true and moves no money."

echo
echo "== 2. Order lifecycle: CREATED -> PAID -> CONFIRMED -> CONSOLIDATED"
ORDER_BODY="{\"buyerAccountId\":\"$ALICE_ACC\",\"merchantAccountId\":\"$BOB_ACC\",\"amountMinor\":2500,\"currency\":\"EUR\"}"
CREATED=$(api POST /api/v1/orders "$ALICE" "$ORDER_BODY")
echo "$CREATED"
ORDER=$(printf '%s' "$CREATED" | sed -n 's/.*"id":"\([^"]*\)".*/\1/p' | head -n 1)
if [ -z "$ORDER" ]; then
  echo "The order was not created: see the response above." >&2
  exit 1
fi
api POST "/api/v1/orders/$ORDER/pay" "$ALICE"
api POST "/api/v1/orders/$ORDER/confirm" "$BOB"
api POST "/api/v1/orders/$ORDER/consolidate" "$ADMIN"

echo
echo "== 3. Bob sends the money back to Alice, so repeated runs leave the demo balances unchanged"
BACK="{\"sourceAccountId\":\"$BOB_ACC\",\"destinationAccountId\":\"$ALICE_ACC\",\"amountMinor\":3500}"
api POST /api/v1/payments "$BOB" "$BACK" "demo-back-$KEY"

echo
echo echo "== Alice's account after the whole session"
api GET "/api/v1/accounts/$ALICE_ACC" "$ALICE"