# audit-service

Append-only audit trail of every Doc-u-lab event, readable by admins only. Listens on `127.0.0.1:8086`.

## Run

```sh
# from the repo root: cp .env.example .env (fill it in), then docker-compose up -d
# existing Postgres volume? create the database once:
#   docker-compose exec postgres createdb -U doculab audit_service
./mvnw spring-boot:run
```

Needs `POSTGRES_PASSWORD` and the shared `JWT_SECRET`. To record events, also start Kafka
(`docker-compose --profile events up -d`) and set `EVENTS_ENABLED=true` and `KAFKA_PASSWORD`.
Build `libs/doculab-events` first (`./mvnw install` there).

## What is recorded

Every topic in `KafkaTopics.md` (consumer group `audit-service`), one row per event id: type,
version, when it happened, who did it (`actorId`), the document and user it was about, and the
event data. Redeliveries are dropped. Any envelope version is kept, so history survives a
producer moving to a new version.

- **Minimal data.** `email` and `excerpt` (comment text) are removed before storing
  (`doculab.audit.redacted-fields`). The trail says who did what, not what a comment said.
- **Append-only.** Database triggers refuse `UPDATE`, `DELETE` and `TRUNCATE` on
  `audit_events`, and the API has no write endpoints. There is no retention job: removing old
  rows is a deliberate admin operation (drop the triggers, delete, recreate them).
- **Failures.** A message that fails is retried with backoff, then parked on `audit-service.DLT`
  (its own topic, separate from notification-service's `<topic>.DLT`). Malformed messages go
  there at once. Payloads are never logged.

## Layout

| Package | Role |
|---|---|
| `controller` | HTTP only: binds and validates input, admin-only |
| `consumer` | Kafka only: hands each message to `AuditIngestService` |
| `service`, `service/impl` | ingest (validate, extract ids, redact) and query |
| `service/redaction` | what of the event data is kept (strategy: `EventDataRedactor`) |
| `dao`, `dao/impl` | append and search; no update or delete |
| `repository` | Spring Data interface (insert-if-absent, specifications), used only by the DAO |
| `model` | the immutable `AuditEvent` entity |
| `dto/request`, `dto/response` | API bodies (records with builders) |
| `mapper` | model to response |

## API (`/api/v1/audit/events`, bearer, role `ADMIN`)

| Method | Path | What |
|---|---|---|
| GET | `/?type=&actorId=&documentId=&userId=&from=&to=&page=&size=` | newest first; filters are optional and combined; `from` inclusive, `to` exclusive (ISO-8601); `size` 1 to 100 (default 50) |
| GET | `/{eventId}` | one event, 404 if unknown |

Non-admins get 403. The role comes from the access token, so a demoted admin keeps access until
their token expires (15 minutes).

## Tests

```sh
export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock   # with Colima
./mvnw verify
```

Unit tests cover ingest and redaction; integration tests run Postgres (API, filters,
append-only triggers) and a real Kafka broker (all topics recorded, malformed message on the DLT,
nothing logged).
