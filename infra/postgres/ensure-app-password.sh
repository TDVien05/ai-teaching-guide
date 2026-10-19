#!/bin/sh
set -eu

# PostgreSQL only consumes POSTGRES_PASSWORD when it initializes an empty
# data directory. This hook also synchronizes the application role whenever
# the container starts with an existing named volume.
escaped_password=$(printf '%s' "$DATABASE_PASSWORD" | sed "s/'/''/g")
psql --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
  --set=ON_ERROR_STOP=1 \
  --command="ALTER ROLE \"$POSTGRES_USER\" WITH PASSWORD '$escaped_password';"
