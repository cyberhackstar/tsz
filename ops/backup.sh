#!/usr/bin/env bash
# Run from the Compose project directory. Keep the backup destination outside Git.
set -euo pipefail
umask 077
destination="${1:?Specify the private backup directory}"
mkdir -p "$destination"
output="$destination/tsz-$(date -u +%Y%m%dT%H%M%SZ).dump"
tmp="$(mktemp "$destination/.tsz-XXXXXXXX")"
trap 'rm -f -- "$tmp"' EXIT
docker compose exec -T db pg_dump -U sweatzone -d sweatzone --no-owner -Fc > "$tmp"
docker compose exec -T db pg_restore --list < "$tmp" >/dev/null
ln "$tmp" "$output"
sha256sum "$output" > "$output.sha256"
printf 'Checked archive directory and wrote %s\n' "$output"
