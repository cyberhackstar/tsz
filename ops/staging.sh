#!/usr/bin/env bash
# Start a dedicated staging project on loopback. External services are never inherited.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
file=".env.staging"
if [[ ! -f "$file" ]]; then
  temp=$(mktemp .env.staging.XXXXXXXX)
  trap 'rm -f "$temp"' EXIT
  {
    printf 'DB_PASSWORD=%s\n' "$(openssl rand -hex 24)"
    printf 'JWT_SECRET=%s\n' "$(openssl rand -hex 48)"
    printf 'ADMIN_PHONE=9000000000\nADMIN_PASSWORD=%s\n' "$(openssl rand -hex 16)"
  } >"$temp"
  ln "$temp" "$file"
fi
chmod 600 "$file"
unset JWT_SECRET ADMIN_PHONE ADMIN_PASSWORD DB_PASSWORD COMPOSE_FILE COMPOSE_PROJECT_NAME
export SELF_CHECK_IN=false BASELINE_EXISTING_TSZ=false TSZ_WA_ENABLED=false
export TSZ_AI_KEY='' TSZ_AI_MODEL='' TSZ_WA_TOKEN='' TSZ_WA_PHONE_ID='' TSZ_WA_TEMPLATE=''
export RAZORPAY_KEY_ID='' RAZORPAY_KEY_SECRET='' RAZORPAY_WEBHOOK_SECRET=''
export TSZ_HTTP_PORT="${TSZ_STAGE_PORT:-4088}"
[[ "$TSZ_HTTP_PORT" =~ ^[0-9]{4,5}$ ]] && (( 10#$TSZ_HTTP_PORT >= 1024 && 10#$TSZ_HTTP_PORT <= 65535 )) || {
  echo "Choose a free staging port from 1024 to 65535." >&2
  exit 2
}
compose=(docker compose --project-name tsz-staging --env-file "$file" --file docker-compose.yml)
case "${1:-up}" in
  up)
    "${compose[@]}" up -d --build
    url="http://127.0.0.1:$TSZ_HTTP_PORT"
    for attempt in {1..90}; do
      if curl --silent --fail --max-time 3 "$url/api/public/club" | grep -q '"branches"'; then
        printf 'Staging ready at %s. Read the initial owner login privately in %s.\n' "$url" "$file"
        exit 0
      fi
      sleep 2
    done
    "${compose[@]}" ps
    echo "Staging did not become ready. Inspect staging logs." >&2
    exit 1
    ;;
  stop|ps) "${compose[@]}" "$1";;
  logs) "${compose[@]}" logs --tail 100 backend web;;
  *) echo "Usage: $0 [up|stop|ps|logs]" >&2; exit 2;;
esac
