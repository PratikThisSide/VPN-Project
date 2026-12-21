#!/bin/sh
# Render infrastructure config templates with values from infrastructure/.env.
# Run from the repository root: bash scripts/infrastructure/render.sh
# Compose substitutes .env only in compose YAML, not in mounted files;
# this renders the files that need container-agnostic values (prometheus targets).

set -eu

ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
INFRA="$ROOT/infrastructure"
GENERATED="$INFRA/generated"

[ -f "$INFRA/.env" ] || { echo "error: $INFRA/.env missing (copy .env.example)"; exit 1; }

# shellcheck disable=SC1091
set -a
. "$INFRA/.env"
set +a

mkdir -p "$GENERATED"

sed -e "s|__BACKEND_PORT__|${BACKEND_PORT:-8080}|" \
    "$INFRA/prometheus/prometheus.yml.tmpl" > "$GENERATED/prometheus.yml"

echo "rendered: $GENERATED/prometheus.yml (backend port ${BACKEND_PORT:-8080})"
