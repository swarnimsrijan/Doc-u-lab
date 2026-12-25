# user-service

Registration, login and JWT issuing for Doc-u-lab. Listens on `127.0.0.1:8081`.

## Run

```sh
# from the repo root: cp .env.example .env (fill it in), then docker-compose up -d
./mvnw spring-boot:run
```

Reads `POSTGRES_PASSWORD` and `JWT_SECRET` from `../.env` (or the environment). Startup fails if
`JWT_SECRET` is missing or decodes to fewer than 32 bytes. API docs: http://127.0.0.1:8081/swagger-ui.html

## API (`/api/v1`)

| Method | Path | Auth | What |
|---|---|---|---|
| POST | `/auth/register` | public | `{email, username, password}` → 201 with tokens |
| POST | `/auth/login` | public | `{identifier (email or username), password}` |
| POST | `/auth/refresh` | public | `{refreshToken}` → new token pair |
| GET | `/auth/username-availability?username=` | public | case-insensitive check |
| GET | `/users/me` | bearer | current user |
| PUT | `/users/me/username` | bearer | `{newUsername}` |
| PUT | `/users/me/email` | bearer | `{newEmail, currentPassword}` |
| PUT | `/users/me/password` | bearer | `{oldPassword, newPassword}`; revokes refresh tokens |
| GET | `/users/lookup?identifier=` | bearer | email or username → `{userId, username}` |
| GET | `/users/{userId}` | bearer | `{userId, username}` (no email) |
| GET | `/admin/users?page=&size=` | ADMIN | newest first, max 100 per page |
| PUT | `/admin/users/{userId}/role` | ADMIN | `{role: ADMIN\|USER}` |
| POST | `/admin/users/{userId}/block` / `unblock` | ADMIN | block revokes refresh tokens |

Access tokens last 15 minutes, refresh tokens 7 days. Refresh tokens carry a version; bumping
`users.token_version` (password change, block) revokes all of a user's refresh tokens.
A block or role change reaches the user's *access* token only when it is next refreshed (at most
15 minutes). The first admins are set with `ADMIN_EMAILS=a@example.com,...`: those emails get
ADMIN when they register. Admins can't block or demote themselves.
Other services verify access tokens with the same `JWT_SECRET` and issuer `doculab-user-service`.

## Events

Account changes are announced on Kafka through the transactional outbox (`libs/doculab-events`;
contract in `KafkaTopics.md`): `user.registered` and `user.updated` (username or email changed;
carries the current values of both), keyed by the user id. They carry the email address because
notification-service needs it; passwords and hashes are never sent. Admin actions are announced
too, for the audit trail: `user.blocked`, `user.unblocked` and `user.role.updated` (old and new
role), keyed by the target user and acted by the admin, without the email. Unchanged or refused
updates (blocking a blocked user, setting the same role) send nothing.

| Variable | Default | |
|---|---|---|
| `EVENTS_ENABLED` | `false` | publish to Kafka; when off, events wait in `outbox_events` |
| `KAFKA_BOOTSTRAP_SERVERS` | `127.0.0.1:9092` | |
| `KAFKA_PASSWORD` | empty | SASL/PLAIN password for user `doculab` (from `.env`) |

Build `libs/doculab-events` first (`./mvnw install` there), since this service depends on it.

## Test

```sh
./mvnw test      # unit tests
./mvnw verify    # unit + integration tests (*IT, Testcontainers Postgres; needs Docker)
```

With Colima, Testcontainers needs the in-VM socket path:
`export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock`.
