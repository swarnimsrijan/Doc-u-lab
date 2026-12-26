# Doc-u-lab
a colloborative document creator

| Part | Port | |
|---|---|---|
| `user-service` | 8081 | accounts, login, JWTs, admin |
| `document-service` | 8082 | documents, sharing, versions |
| `comment-service` | 8083 | threaded comments |
| `collaboration-service` | 8084 | real-time co-editing (Yjs over WebSocket) |
| `notification-service` | 8085 | in-app notifications (shares, comments, mentions) |
| `audit-service` | 8086 | append-only audit trail of all events, admins only |
| `frontend` | 5173 | web UI (Vue) |
| `mobile` | | iOS and Android app (Flutter); see `mobile/README.md` |

Everything listens on `127.0.0.1` only.

## Local development

```sh
cp .env.example .env          # replace every change-me
docker-compose up -d          # Postgres on 127.0.0.1:5432, one database per service
```

Each service then runs with `./mvnw spring-boot:run` from its own directory, and the UI with
`npm ci && npm run dev` in `frontend/`. Open http://127.0.0.1:5173.

Metrics (Prometheus + Grafana) and error tracking (GlitchTip): see `observability/README.md`.

Events and email (needed for notifications):

```sh
docker-compose --profile events up -d   # Kafka on 127.0.0.1:9092 (SASL), Mailpit SMTP 1025 / UI 8025
```

Both need passwords in `.env` (`KAFKA_PASSWORD`, `MAILPIT_PASSWORD`); log in to Mailpit's UI
at http://127.0.0.1:8025 as `doculab`. The event contract is in `KafkaTopics.md`.
The `notification_service`, `collaboration_service` and `audit_service` databases are only created on Postgres's
first start; on an existing volume create them with
`docker-compose exec postgres createdb -U doculab <name>`.
