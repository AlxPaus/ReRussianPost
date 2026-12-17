#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
export POSTGRES_DB=posttrack POSTGRES_USER=posttrack POSTGRES_PASSWORD=demo
export POSTGRES_HOST_PORT=0 APP_HOST_PORT="${APP_HOST_PORT:-18080}"
export PICKUP_CODE_SECRET=local-only-demo-secret-for-posttrack-04
compose() {
    docker compose --env-file .env.example -p posttrack-lab04 -f compose.yaml -f tests/compose.yaml "$@"
}
case "${1:-up}" in
    up)
        compose up -d --build
        attempts=0
        until curl -fs "http://127.0.0.1:$APP_HOST_PORT/health/ready" >/dev/null; do
            attempts=$((attempts + 1))
            if [ "$attempts" -ge 90 ]; then
                compose logs --tail=20 app
                exit 1
            fi
            sleep 1
        done
        compose exec -T postgres psql -U posttrack -v ON_ERROR_STOP=1 <<'SQL'
INSERT INTO posttrack.users (id, email, password_hash, roles, status, created_at) VALUES
('00000000-0000-4000-8000-000000000001', 'sender@example.org', 'demo', ARRAY['CLIENT'], 'ACTIVE', now()),
('00000000-0000-4000-8000-000000000002', 'office@example.org', 'demo', ARRAY['OPERATOR'], 'ACTIVE', now()),
('00000000-0000-4000-8000-000000000003', 'courier@example.org', 'demo', ARRAY['COURIER'], 'ACTIVE', now())
ON CONFLICT (id) DO NOTHING;
INSERT INTO posttrack.storage_cells (id, post_office_index, rack, shelf, cell)
VALUES ('00000000-0000-4000-8000-000000000004', '190000', 1, 2, 3)
ON CONFLICT DO NOTHING;
SQL
        echo "PostTrack: http://127.0.0.1:$APP_HOST_PORT"
        ;;
    down) compose down ;;
    *) echo "Usage: $0 [up|down]" >&2; exit 1 ;;
esac
