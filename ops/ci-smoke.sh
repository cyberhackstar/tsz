#!/usr/bin/env bash
# This script creates and tears down a disposable CI-only Compose project.
set -euo pipefail
umask 077
cd "$(dirname "$0")/.."
[[ "${GITHUB_ACTIONS:-}" == true ]] || { echo 'Run ops/staging.sh to use a persistent staging instance.' >&2; exit 2; }
export COMPOSE_PROJECT_NAME="tsz-ci-$(openssl rand -hex 8)"
export TSZ_HTTP_PORT=18488 COMPOSE_FILE=docker-compose.yml
export ADMIN_PHONE=9000000000 ADMIN_PASSWORD="$(openssl rand -hex 18)"
export JWT_SECRET="$(openssl rand -hex 48)" DB_PASSWORD="$(openssl rand -hex 20)"
export BASELINE_EXISTING_TSZ=false SELF_CHECK_IN=false TSZ_WA_ENABLED=false
export TSZ_AI_KEY='' TSZ_WA_TOKEN='' RAZORPAY_KEY_ID='' RAZORPAY_KEY_SECRET='' RAZORPAY_WEBHOOK_SECRET=''
scratch=$(mktemp -d)
export BACKUP_DIR="$scratch/daily"
cleanup() {
  docker compose down -v --remove-orphans
  sudo rm -rf "$scratch"
}
trap cleanup EXIT
docker compose up -d --build
base="http://127.0.0.1:$TSZ_HTTP_PORT"
for attempt in {1..90}; do
  if curl --silent --fail --max-time 3 "$base/api/public/club" >"$scratch/club.json" && grep -q '"branches"' "$scratch/club.json";then
    break
  fi
  sleep 2
done
docker compose exec -T web nginx -t
node ops/staging-smoke.mjs
docker compose exec -T backup sh -c 'for i in $(seq 30); do ls /backups/daily-*.dump >/dev/null 2>&1 && exit 0; sleep 2; done; exit 1'
./ops/backup.sh "$scratch"
sha256sum --check "$scratch"/*.sha256
docker compose exec -T db createdb -U sweatzone restored
docker compose exec -T db pg_restore -U sweatzone --exit-on-error --no-owner -d restored <"$scratch"/*.dump
actual=$(docker compose exec -T db psql -XAt -U sweatzone -d restored -c 'select count(*) from payments where amount>0')
[[ "$actual" == 3 ]]
benefits=$(docker compose exec -T db psql -XAt -U sweatzone -d restored -c   "SELECT COUNT(*) FROM membership_pauses p JOIN leads l ON l.referrer_id=p.member_id
   JOIN users u ON u.id=p.member_id WHERE p.state='APPROVED' AND p.credited_days=1
   AND l.rewarded_on IS NOT NULL AND l.reward_days=7 AND u.valid_until=l.reward_expiry+1")
[[ "$benefits" == 1 ]]
classes=$(docker compose exec -T db psql -XAt -U sweatzone -d restored -c "SELECT count(*) FROM class_changes WHERE NOT series AND affected=1")
[[ "$classes" == 1 ]]
updates=$(docker compose exec -T db psql -XAt -U sweatzone -d restored -c "SELECT count(*) FROM club_alerts WHERE title='Class cancelled'")
[[ "$updates" == 2 ]]
echo "Restored the single class cancellation and both club updates."
echo "Backup restored. Verified three receipts, one referral reward and one approved pause."
workouts=$(docker compose exec -T db psql -XAt -U sweatzone -d restored -c "SELECT count(*)
 FROM workouts w JOIN workout_sets s ON w.id=s.workout_id
 JOIN workout_moves m ON m.workout_id=w.id AND m.position=s.move_index
 WHERE w.feedback='Keep the same tempo.' AND w.volume_kg=180 AND s.reps=8 AND m.exercise='Goblet squat'")
[[ "$workouts" == 1 ]]
echo "Restored the reviewed workout, exercise snapshot and set."
history_count=$(docker compose exec -T db psql -XAt -U sweatzone -d restored -c "SELECT count(*) FROM membership_changes c
 JOIN renewal_notices n ON n.member_id=c.target_id AND n.expiry=c.after_end
 WHERE c.actor_name='CI Coach' AND c.action='Dates adjusted' AND n.status='POSTED'")
[[ "$history_count" == 1 ]]
echo "Restored the trainer's date correction and corresponding renewal reminder."
