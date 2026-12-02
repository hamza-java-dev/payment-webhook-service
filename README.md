# payment-webhook-service

[![CI](https://github.com/hamza-java-dev/payment-webhook-service/actions/workflows/ci.yml/badge.svg)](https://github.com/hamza-java-dev/payment-webhook-service/actions/workflows/ci.yml)

A Spring Boot service that receives payment provider webhooks **exactly once** and publishes payment events to Kafka through a **transactional outbox**.

Payment providers deliver webhooks *at least once*: the same event can arrive twice, two copies can arrive at the same moment, and events can arrive out of order. This service shows how to turn that into correct, exactly-once state changes and reliable downstream events.

**Stack:** Java 21 · Spring Boot 3.5 · PostgreSQL 17 · Apache Kafka · Flyway · JPA/Hibernate · Testcontainers · Docker · GitHub Actions

## How it works

```mermaid
sequenceDiagram
    participant P as Payment provider
    participant S as payment-webhook-service
    participant DB as PostgreSQL
    participant K as Kafka

    P->>S: POST /webhooks/acme-pay (HMAC signed)
    S->>S: verify signature + timestamp window
    rect rgb(235, 245, 255)
    note over S,DB: one database transaction
    S->>DB: lock payment row (SELECT ... FOR UPDATE)
    S->>DB: event already in inbox? then DUPLICATE
    S->>DB: apply status transition (state machine)
    S->>DB: insert outbox_event
    S->>DB: insert webhook_inbox (ON CONFLICT DO NOTHING)
    end
    S-->>P: 200 {"outcome": "APPLIED"}
    loop every second
        S->>DB: claim pending outbox rows (FOR UPDATE SKIP LOCKED)
        S->>K: publish PaymentStatusChanged (key = payment reference)
        S->>DB: mark published, or schedule a retry with backoff
    end
```

## What it handles

| Problem | How it is handled |
|---|---|
| Forged or tampered webhooks | HMAC-SHA256 over `timestamp.body`, constant-time comparison, `401` on mismatch |
| Replayed requests | `Webhook-Timestamp` must be within 5 minutes of the server clock |
| The same event delivered twice | `webhook_inbox` has a unique `(provider, event_id)`; the second delivery returns `DUPLICATE` and changes nothing |
| Two copies delivered at the same moment | The payment row is locked before the inbox check, and the inbox insert uses `ON CONFLICT DO NOTHING`, so exactly one copy applies (covered by a concurrent test) |
| Events arriving out of order | Each payment keeps `last_event_at`; older events are `IGNORED` |
| Invalid transitions | A small state machine: `PENDING -> COMPLETED / FAILED`, `COMPLETED -> REFUNDED` |
| Event for a payment we do not know | Stored as `UNMATCHED` and acknowledged, so the provider stops retrying |
| Kafka down while a payment changes | The event is written to `outbox_event` in the same transaction as the payment change. The relay publishes it later, so no event is lost and none is sent for a rolled-back change |
| Kafka publish keeps failing | Exponential backoff (2s, 4s, 8s ... capped at 10 min), up to 10 attempts, last error stored on the row |
| Several service instances | The relay claims rows with `FOR UPDATE SKIP LOCKED`, so instances never publish the same row at the same time |

## Run it locally

Requirements: JDK 21+, Maven, Docker.

```bash
docker compose up -d postgres kafka
mvn spring-boot:run
```

If port 5432 is already used by another PostgreSQL, pick another one:

```bash
POSTGRES_PORT=55432 docker compose up -d postgres kafka
DB_URL=jdbc:postgresql://localhost:55432/payments mvn spring-boot:run
```

Or run everything in containers:

```bash
docker compose --profile app up --build
```

### Try it

```bash
# create a payment
curl -s -X POST localhost:8080/payments \
  -H 'Content-Type: application/json' \
  -d '{"reference":"PAY-1001","amount":"125.50","currency":"EUR"}'

# send a signed webhook (run it twice with the same event id to see DUPLICATE)
scripts/send-webhook.sh PAY-1001 COMPLETED evt-1
scripts/send-webhook.sh PAY-1001 COMPLETED evt-1

# check the payment
curl -s localhost:8080/payments/PAY-1001

# watch the published events
docker compose exec kafka /opt/kafka/bin/kafka-console-consumer.sh \
  --bootstrap-server localhost:9092 --topic payment-events --from-beginning
```

## API

| Method | Path | Description |
|---|---|---|
| `POST` | `/payments` | Create a payment in `PENDING` |
| `GET` | `/payments/{reference}` | Current status of a payment |
| `POST` | `/webhooks/{provider}` | Receive a signed provider event |

Webhook request:

```http
POST /webhooks/acme-pay
Webhook-Timestamp: 1767261600
Webhook-Signature: <hex HMAC-SHA256 of "1767261600.<raw body>">
Content-Type: application/json

{"eventId":"evt-1","paymentReference":"PAY-1001","status":"COMPLETED","occurredAt":"2026-01-01T10:00:00Z"}
```

Response: `{"eventId":"evt-1","outcome":"APPLIED"}` where `outcome` is `APPLIED`, `IGNORED`, `UNMATCHED` or `DUPLICATE`. Errors use RFC 7807 problem details.

Kafka message on `payment-events`, keyed by payment reference so all events of one payment stay in order:

```json
{"eventId":"5c0e...","paymentReference":"PAY-1001","previousStatus":"PENDING","newStatus":"COMPLETED","amount":125.5,"currency":"EUR","occurredAt":"2026-01-01T10:00:00Z"}
```

## Tests

```bash
mvn test      # unit tests: signature checks, state machine, backoff
mvn verify    # + integration tests against real PostgreSQL and Kafka (Testcontainers, needs Docker)
```

The integration tests in `WebhookFlowIT` cover duplicate delivery, five concurrent copies of one event, out-of-order events, unknown payments, forged signatures, malformed payloads, and the event actually reaching Kafka.

## Configuration

| Property | Env variable | Default |
|---|---|---|
| `spring.datasource.url` | `DB_URL` | `jdbc:postgresql://localhost:5432/payments` |
| `spring.kafka.bootstrap-servers` | `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` |
| `webhooks.providers.acme-pay.secret` | `ACME_PAY_WEBHOOK_SECRET` | dev-only value, set a real secret outside local dev |
| `webhooks.signature-tolerance` | | `5m` |
| `outbox.max-attempts` / `outbox.base-backoff` | | `10` / `2s` |

## License

MIT
