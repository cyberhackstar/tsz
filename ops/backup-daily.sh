#!/bin/sh
# Runs in the Compose "backup" service: one checked dump a day, old ones removed.
set -u
umask 077
dir="${BACKUP_DIR_IN_CONTAINER:-/backups}"
keep="${BACKUP_KEEP_DAYS:-14}"
case "$keep" in ''|*[!0-9]*|0) echo "BACKUP_KEEP_DAYS must be a positive number" >&2; exit 2 ;; esac

while :; do
  if ! find "$dir" -name 'daily-*.dump' -mmin -1440 | grep -q .; then
    out="$dir/daily-$(date -u +%Y%m%dT%H%M%SZ).dump"
    tmp="$dir/.partial"
    if pg_dump --no-owner -Fc -f "$tmp" && pg_restore --list "$tmp" >/dev/null && mv "$tmp" "$out"; then
      echo "Wrote $out"
      # Prune only after a good dump, so failures never eat the history.
      find "$dir" -name 'daily-*.dump' -mtime +"$keep" -exec rm -f {} +
    else
      rm -f "$tmp"
      echo "Backup failed; will retry" >&2
    fi
  fi
  [ "${BACKUP_ONCE:-}" = true ] && break
  sleep 900
done
