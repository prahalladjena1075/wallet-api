# Wallet API

A small wallet service in plain Java 21 (no libraries). Balances are stored in **paise** as `long`.

## Run
Needs JDK 21+.

    ./run.sh            # starts on http://localhost:8080  (./run.sh 9000 for another port)
    ./test.sh           # runs the tests

## Endpoints
| Method | Path | Body | Result |
|---|---|---|---|
| POST | `/accounts` | – | creates account (balance 0) |
| POST | `/accounts/{id}/deposit` | `{"amount": 5000}` | new balance |
| POST | `/transfers` | `{"from":"..","to":"..","amount":2500}` | both new balances |
| GET | `/accounts/{id}` | – | balance |

Optional header `Idempotency-Key: <any string>` on `/transfers`: a retried request returns the same result and moves money once.
Errors: `400` bad input, `404` unknown account, `422` insufficient balance.

## Example
    curl -X POST localhost:8080/accounts
    curl -X POST localhost:8080/accounts/<id>/deposit -d '{"amount":10000}'
    curl -X POST localhost:8080/transfers -d '{"from":"<a>","to":"<b>","amount":3000}'

## Design
- A transfer locks both accounts in a fixed order (by id), so it is atomic and deadlock-free.
- The balance check happens inside the lock, so concurrent transfers can't overdraw.
- Tests: transfer that works, transfer that is refused, idempotency, and a 5,000-transfer concurrency test proving total money stays constant.

## What I'd change with more time
Storage is in-memory, so data is lost on restart. I'd move it to SQLite/Postgres with a transaction per transfer and store idempotency keys in a table.
