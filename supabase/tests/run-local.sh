#!/usr/bin/env bash
# No external DB URLs, mounts, port bindings or production fixtures.
set -euo pipefail
cd "$(dirname "$0")"
pg=$(docker run --rm --detach --network none -e POSTGRES_HOST_AUTH_METHOD=trust postgres:17-alpine)
trap 'docker stop -t 1 "$pg" >/dev/null' EXIT
for i in {1..45}; do
  if docker exec "$pg" pg_isready -h 127.0.0.1 -U postgres >/dev/null; then break; fi
  sleep 1
done
cat local_fixture.sql ../migrations/*.sql workflow.sql | docker exec -i "$pg" psql -X -q -U postgres -v ON_ERROR_STOP=1
