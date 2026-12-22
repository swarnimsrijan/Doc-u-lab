# notification-service

In-app (and, in a later change, email) notifications for shares, comments, replies and
mentions. Listens on `127.0.0.1:8085`.

## Run

```sh
# from the repo root: cp .env.example .env (fill it in), then docker-compose up -d
# existing Postgres volume? create the database once:
#   docker-compose exec postgres createdb -U doculab notification_service
./mvnw spring-boot:run
```

Needs `POSTGRES_PASSWORD` and the shared `JWT_SECRET`.

## Layout

| Package | Role |
|---|---|
| `controller` | HTTP only: binds and validates input, calls a service |
| `service`, `service/impl` | the rules (who may see or change what) |
| `dao`, `dao/impl` | all reads and writes, always scoped to one recipient |
| `repository` | Spring Data interfaces, used only by the DAOs |
| `model` | JPA entities and enums |
| `dto/request`, `dto/response` | API bodies (records with builders) |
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

## Test

```sh
./mvnw test      # unit tests
./mvnw verify    # + integration tests (Testcontainers Postgres; with Colima
                 #   set TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock)
```
