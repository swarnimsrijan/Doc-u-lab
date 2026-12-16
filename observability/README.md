# Observability (local)

Optional compose profiles on top of the Postgres stack. Everything binds to `127.0.0.1`.

```sh
docker-compose --profile observability up -d --build   # Prometheus + Grafana
docker-compose --profile crash-reporting up -d         # GlitchTip (Sentry-compatible)
```

| What | URL | Login |
|---|---|---|
| Prometheus | http://127.0.0.1:9090 | none (loopback only) |
| Grafana | http://127.0.0.1:3000 | `admin` / `GRAFANA_ADMIN_PASSWORD`; dashboard "Doc-u-lab services" |
| GlitchTip | http://127.0.0.1:8100 | create the admin first (below) |

Change host ports with `PROMETHEUS_PORT`, `GRAFANA_PORT`, `GLITCHTIP_PORT` in `.env`.

`GRAFANA_ADMIN_PASSWORD` and `GLITCHTIP_SECRET_KEY` are only needed for their profiles. The
containers refuse to start if they are empty or still `change-me`; plain `docker-compose up`
(Postgres only) needs just `POSTGRES_PASSWORD`.

## Metrics: services push, Prometheus stores

Containers can't reach services bound to the host's `127.0.0.1`, so Prometheus doesn't scrape
them. Services push with Micrometer's OTLP registry to Prometheus's OTLP receiver:

Export is off by default. Turn it on per service with environment variables:

| Variable | Default | |
|---|---|---|
| `METRICS_EXPORT_ENABLED` | `false` | `true` to push |
| `OTLP_METRICS_URL` | `http://127.0.0.1:9090/api/v1/otlp/v1/metrics` | Prometheus's OTLP receiver |
| `METRICS_STEP` | `30s` | push interval |

Times are exported in seconds (`management.otlp.metrics.export.base-time-unit=seconds`). The
Micrometer default is milliseconds, which would name the series `*_milliseconds_*` and leave the
dashboard and alerts empty. Only `/actuator/health` is exposed (public, status only).

Series are named the Prometheus way (`http_server_requests_seconds_count`, `jvm_memory_used_bytes`)
with a `service_name` label. Alert rules (`prometheus/alerts.yml`): service stopped reporting,
and more than 5% 5xx responses for 10 minutes.

## Errors: Sentry SDK → GlitchTip

GlitchTip speaks the Sentry protocol, so services use the Sentry SDK with a GlitchTip DSN
(`SENTRY_DSN`). Nothing is sent when the DSN is empty, and errors stay on this machine.

| Variable | Default | |
|---|---|---|
| `SENTRY_DSN` | empty (off) | the project's DSN from GlitchTip; use `127.0.0.1` rather than `localhost` |
| `SENTRY_ENVIRONMENT` | `local` | shown on each event |

Only `ERROR` logs become events, which in these services means unexpected 500s (the
`@RestControllerAdvice` logs them). Handled 4xx responses aren't reported. Events carry no request
bodies, cookies, `Authorization` headers, IPs or host name (`send-default-pii=false`).
One outage can produce a few related issues (for example the Hibernate SQL error and the 500).

The web UI reports browser errors too, with `VITE_SENTRY_DSN` at build time; see
`frontend/README.md`.

**Create the admin right after the first start.** GlitchTip keeps sign-up open until a user
exists, even with `ENABLE_USER_REGISTRATION=false`:

```sh
docker-compose exec -e DJANGO_SUPERUSER_PASSWORD glitchtip ./manage.py createsuperuser --noinput --email you@example.com
```

(Set `DJANGO_SUPERUSER_PASSWORD` in your shell first, so it isn't on the command line.) Then create
an organisation and one project per service, and copy each project's DSN.

GlitchTip uses its own `glitchtip` database in the shared Postgres. It's created on Postgres's
first start; for an existing volume, create it once:
`docker-compose exec postgres psql -U doculab -d doculab -c 'CREATE DATABASE glitchtip'`.
