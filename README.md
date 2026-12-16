# Doc-u-lab
a colloborative document creator

| Part | Port | |
|---|---|---|
| `user-service` | 8081 | accounts, login, JWTs, admin |
| `document-service` | 8082 | documents, sharing, versions |
| `comment-service` | 8083 | threaded comments |
| `collaboration-service` | 8084 | real-time co-editing (Yjs over WebSocket) |
| `frontend` | 5173 | web UI (Vue) |

Everything listens on `127.0.0.1` only.

## Local development

```sh
cp .env.example .env          # replace every change-me
docker-compose up -d          # Postgres on 127.0.0.1:5432, one database per service
```

Each service then runs with `./mvnw spring-boot:run` from its own directory, and the UI with
`npm ci && npm run dev` in `frontend/`. Open http://127.0.0.1:5173.

Metrics (Prometheus + Grafana) and error tracking (GlitchTip): see `observability/README.md`.
