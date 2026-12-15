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

Access tokens last 15 minutes, refresh tokens 7 days. Refresh tokens carry a version; bumping
`users.token_version` (password change, block) revokes all of a user's refresh tokens.
Other services verify access tokens with the same `JWT_SECRET` and issuer `doculab-user-service`.

## Test

```sh
./mvnw test      # unit tests
./mvnw verify    # unit + integration tests (*IT, Testcontainers Postgres; needs Docker)
```

With Colima, Testcontainers needs the in-VM socket path:
`export TESTCONTAINERS_DOCKER_SOCKET_OVERRIDE=/var/run/docker.sock`.
