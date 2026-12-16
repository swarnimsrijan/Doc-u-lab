#!/bin/sh
# Refuse to start without a real admin password. Compose can't check this with ${VAR:?}
# because that would also block `docker-compose up` for the default (Postgres-only) profile.
case "${GF_SECURITY_ADMIN_PASSWORD:-}" in
  ""|change-me)
    echo "grafana: set GRAFANA_ADMIN_PASSWORD in .env (openssl rand -hex 24)" >&2
    exit 1
    ;;
esac
exec /run.sh "$@"
