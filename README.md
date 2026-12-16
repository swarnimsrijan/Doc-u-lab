# Doc-u-lab
a colloborative document creator

## Local development

```sh
cp .env.example .env          # replace every change-me
docker-compose up -d          # Postgres on 127.0.0.1:5432, one database per service
```

Each service then runs with `./mvnw spring-boot:run` from its own directory.

Metrics (Prometheus + Grafana) and error tracking (GlitchTip): see `observability/README.md`.
