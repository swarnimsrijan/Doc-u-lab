# document-service

Documents, their content and who may access them. Listens on `127.0.0.1:8082`.

## Run

```sh
# from the repo root: cp .env.example .env (fill it in), then docker-compose up -d
./mvnw spring-boot:run
```

Needs `POSTGRES_PASSWORD` and the same `JWT_SECRET` as user-service (from `../.env` or the
environment). Callers authenticate with a user-service access token. API docs:
http://127.0.0.1:8082/swagger-ui.html

## API (`/api/v1/documents`, bearer)

| Method | Path | Needs | What |
|---|---|---|---|
| POST | `/` | any user | `{title?, type, content?}`; caller becomes owner; blank title → random meme name |
| GET | `/?page=&size=` | | documents you own or were shared, recently updated first |
| GET | `/search?q=&page=&size=` | | full-text search, see below |
| GET | `/{id}` | READER | metadata, content, `revision`, `myAccess` |
| PUT | `/{id}/content` | EDITOR | `{content, baseRevision}`; 409 `EDIT_CONFLICT` with `details.currentRevision` if someone saved first |
| PATCH | `/{id}` | OWNER | `{title}` |
| DELETE | `/{id}` | OWNER | soft delete |
| GET | `/{id}/download` | READER | file named from the title, with the type's media type |

Versions (`/api/v1/documents/{id}/versions`):

| Method | Path | Needs | What |
|---|---|---|---|
| POST | `/` | EDITOR | `{changeSummary?}`; snapshots the working copy as the next version; 409 `NOTHING_TO_PUBLISH` if unchanged |
| GET | `/` | READER | newest first, no content |
| GET | `/{n}` | READER | one version with content |
| POST | `/{n}/restore` | EDITOR | `{baseRevision}`; copies version n into the working copy (normal edit rules apply) |

The working copy (`/content`) is what editors change; versions are immutable published snapshots.

Sharing (`/api/v1/documents/{id}/collaborators`):

| Method | Path | Needs | What |
|---|---|---|---|
| GET | `/` | READER | owner first, then shares |
| PUT | `/{userId}` | OWNER | `{role: EDITOR\|READER}`; grants or changes |
| DELETE | `/{userId}` | OWNER, or yourself | revoke, or leave a document |

Resolve an email/username to a `userId` with user-service `GET /api/v1/users/lookup`.

Types: `JSON`, `YAML`, `XML` (validated: XML without DTDs/entities, YAML plain data only),
`MARKDOWN`, `MERMAID` (free text). Content is capped at 1 MiB.

Access levels: READER < EDITOR < OWNER < ADMIN (platform admins can do everything an owner can).
Callers with no access get 404, not 403, so document ids can't be probed.

## Search

`GET /api/v1/documents/search?q=…` searches the titles and content of the documents you own or
were shared (deleted ones excluded; admins get no wider view). Every word must match, and each word
may be the start of a longer one (`plan` finds "plans"). Results are ranked (title matches count
double), then most recently changed first; `size` is 1 to 50 (default 20). Each hit has `myAccess`
and a `snippet`: plain-text parts `{text, match}`, so clients highlight without rendering HTML.

It's Postgres full-text search (migration `V3`): generated `tsvector` columns with GIN indexes,
updated in the same transaction as every save, so there is no separate index to keep in sync.
The `simple` configuration has no stemming or stop words and doesn't fold accents (`cafe` won't
find "café"). Only the first 200,000 characters of a document are indexed. Typed operators and
punctuation are stripped before the query is built.

## Events

Changes are announced on Kafka through the transactional outbox (`libs/doculab-events`;
contract in `KafkaTopics.md`): `document.created`, `document.updated` (renames),
`document.shared` (a new share or a changed role), `document.access.revoked` and
`document.deleted`, all keyed by the document id. Content is never sent.

| Variable | Default | |
|---|---|---|
| `EVENTS_ENABLED` | `false` | publish to Kafka; when off, events wait in `outbox_events` |
| `KAFKA_BOOTSTRAP_SERVERS` | `127.0.0.1:9092` | |
| `KAFKA_PASSWORD` | empty | SASL/PLAIN password for user `doculab` (from `.env`) |

Build `libs/doculab-events` first (`./mvnw install` there), since this service depends on it.

## Test

```sh
./mvnw test      # unit tests
./mvnw verify    # + integration tests (Testcontainers Postgres; with Colima set
                 #   TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock)
```
