# comment-service

Threaded (Reddit-style) comments on documents. Listens on `127.0.0.1:8083`.

## Run

```sh
# from the repo root: cp .env.example .env (fill it in), then docker-compose up -d
./mvnw spring-boot:run
```

Needs `POSTGRES_PASSWORD`, the shared `JWT_SECRET`, and document-service at `DOCUMENT_SERVICE_URL`
(default `http://127.0.0.1:8082`). Access is checked by calling document-service
`GET /api/v1/documents/{id}` with the caller's own token; if that check can't be made, the request
fails with 503 (fail closed).

## API (`/api/v1/documents/{documentId}/comments`, bearer)

| Method | Path | Who | What |
|---|---|---|---|
| GET | `/?segmentId=` | anyone with document access | the thread as a tree, oldest first |
| POST | `/` | anyone with access | `{text, type, segmentId?, targetUserId?}` |
| POST | `/{commentId}/replies` | anyone with access | `{text, type?}`; inherits type and segment, addressed to the parent's author |
| PATCH | `/{commentId}` | author | `{text}` |
| DELETE | `/{commentId}` | author, document owner or admin | soft delete; replies stay under a `deleted` placeholder |

Types: `BUG`, `CONFLICT`, `DOUBT`, `SUGGESTION`. Text up to 5000 characters; threads nest up to 50 levels.

**Retries.** Both POSTs accept an optional `Idempotency-Key: <uuid>` header (clients queue
comments written offline and resend them). Repeating a request with the same key returns the
comment created the first time, with no duplicate and no second event. Keys are scoped to the
author. Reusing one for a different document or parent is refused with `422 IDEMPOTENCY_KEY_REUSED`.
Two identical requests racing each other can get `409 CONFLICT`; retrying then replays.

## Events

New comments and replies are announced through the transactional outbox (`libs/doculab-events`;
contract in `KafkaTopics.md`): `comment.created` and `comment.replied`, keyed by the document
id. They carry an excerpt (280 characters) and the mentioned `@usernames`, never the whole text.
Settings are the same as document-service's (`EVENTS_ENABLED`, `KAFKA_BOOTSTRAP_SERVERS`,
`KAFKA_PASSWORD`). Build `libs/doculab-events` first.

## Test

```sh
./mvnw test      # unit tests (includes the HTTP client against a local stub server)
./mvnw verify    # + integration tests (Testcontainers Postgres, stub document-service; with Colima
                 #   set TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock)
```
