# notification-service

In-app and email notifications for shares, comments, replies and mentions. Listens on `127.0.0.1:8085`.

## Run

```sh
# from the repo root: cp .env.example .env (fill it in), then docker-compose up -d
# existing Postgres volume? create the database once:
#   docker-compose exec postgres createdb -U doculab notification_service
./mvnw spring-boot:run
```

Needs `POSTGRES_PASSWORD` and the shared `JWT_SECRET`. To turn events into notifications, also
start Kafka (`docker-compose --profile events up -d`) and set `EVENTS_ENABLED=true` and
`KAFKA_PASSWORD`. Build `libs/doculab-events` first (`./mvnw install` there).

## Layout

| Package | Role |
|---|---|
| `controller` | HTTP only: binds and validates input, calls a service |
| `consumer` | Kafka only: hands each message to `EventIngestService` |
| `service/handler` | one handler per group of topics (strategy), picked by topic |
| `service`, `service/impl` | the rules (who may see or change what) |
| `dao`, `dao/impl` | all reads and writes, always scoped to one recipient |
| `repository` | Spring Data interfaces, used only by the DAOs |
| `model` | JPA entities and enums |
| `dto/request`, `dto/response` | API bodies (records with builders) |
| `dto/event` | the event payloads it reads (contract in `KafkaTopics.md`) |
| `mapper` | model to response |

## API (`/api/v1/notifications`, bearer)

Every call works on the caller's own notifications only; there is no recipient parameter.

| Method | Path | What |
|---|---|---|
| GET | `/?unreadOnly=&page=&size=` | newest first; `size` 1 to 50 (default 20) |
| GET | `/unread-count` | `{unread}` |
| POST | `/{id}/read` | `{marked, unread}`; 404 if it isn't yours |
| POST | `/read` | `{ids: [...]}` (1 to 100); ids that aren't yours are ignored |
| POST | `/read-all` | `{marked, unread}` |

Each notification keeps the event that caused it; an event notifies a recipient at most once, so
redelivered events don't duplicate.

## Events in

It listens to `user.*`, `document.*` and `comment.*` (group `notification-service`) and keeps
its own copies of what it needs: users (names for display and @mentions, emails for mail), and
who can see each document (owner and members). It never calls other services.

| Event | Effect |
|---|---|
| `document.shared` | the person gets `DOCUMENT_SHARED` (also when their role changes) |
| `comment.created` | the document owner and the addressed user get `COMMENT_ADDED` |
| `comment.replied` | the parent comment's author gets `COMMENT_REPLY` |
| either comment event | each @mentioned user gets `MENTION` instead |

Nobody is notified about their own action, and only people who can currently see the document
are notified (an unknown document notifies nobody). A mention that matches more than one known
user (possible for a moment while renames propagate) is ignored.

Each message is handled in one transaction with its event id recorded, so redeliveries are
skipped. A failing message is retried 4 times (1 s doubling to 10 s), then sent to
`<topic>.DLT`; a malformed one goes there at once. The service creates the `.DLT` topics.
Payloads are never logged. Handled event ids are kept 30 days.

## Email

With `EMAIL_ENABLED=true`, every new notification also queues one email (`email_deliveries`, in
the same transaction). A job sends due emails every 10 s, 20 at a time; parallel instances don't
send the same one (`FOR UPDATE SKIP LOCKED`). A failure, including a recipient whose address
hasn't arrived yet, is retried after 30 s, doubling up to 30 min. After 6 attempts the email is
marked `FAILED`, and `doculab.notifications.email.sent` / `.failed` count the outcomes.

Emails are plain text: who did what on which document, and a link (`APP_URL`, default
`http://localhost:5173`). Comment text stays in the app. Names and titles are stripped of control
characters, so they can't inject headers. Addresses and SMTP replies are never logged or stored.

| Variable | Default | |
|---|---|---|
| `EMAIL_ENABLED` | `false` | queue and send |
| `SMTP_HOST` / `SMTP_PORT` | `127.0.0.1` / `1025` | Mailpit from `--profile events` |
| `SMTP_USERNAME` / `SMTP_PASSWORD` | `doculab` / `MAILPIT_PASSWORD` | |
| `SMTP_STARTTLS` | `false` | set `true` for any non-local server (TLS then required) |
| `EMAIL_FROM` | `Doc-u-lab <no-reply@doculab.local>` | |

Sent mail can be read in Mailpit at http://127.0.0.1:8025 (login `doculab` / `MAILPIT_PASSWORD`).
A mail server outage doesn't affect `/actuator/health`.

## Test

```sh
./mvnw test      # unit tests
./mvnw verify    # + integration tests (Testcontainers Postgres, Kafka and Mailpit; with Colima
                 #   set TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock)
```
