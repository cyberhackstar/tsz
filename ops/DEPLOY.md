# Deployment and verification

## First deployment

Use a dedicated Compose project and volume. The web container binds to 127.0.0.1:8088. Check that the port is available or change the host side of the mapping. Only the web container should be reachable through the HTTPS proxy or tunnel.

```sh
umask 077
cp .env.example .env
chmod 600 .env
```

Set a unique database password, a long random JWT secret, the first owner's ten-digit mobile number and a unique owner password. Generate the JWT secret locally with `openssl rand -hex 32`. Keep the environment file outside Git. Never put live credentials in the client bundle. The owner account is created once. Changing bootstrap variables later will not reset it.

```sh
docker compose config -q
docker compose up -d --build
docker compose ps
docker compose logs --tail 80 backend
curl --fail http://127.0.0.1:8088/api/public/club
```

Verify the public HTTPS URL, both mobile layouts, the real phone numbers, program availability and prices. Confirm the proxy passes the original host and configure client IP handling for your trusted proxy chain. The bundled Nginx uses its direct peer for request limits. A tunnel can otherwise group all visitors under one address. Camera scanning needs HTTPS outside localhost. The image picker and staff attendance action are alternatives.

Use **Pricing** to publish or retire plans. New installations start with the flyer rate. Publish recurring sessions from **Classes**. Keep `SELF_CHECK_IN=false` for staff verification. Setting it to true permits an active member to check in remotely.

## Upgrading the original TSZ database

1. Keep the original Compose project name, database credentials, JWT secret and volume. Record the currently deployed image tags. Stop writes before the final backup. Do not run `docker compose down -v`.
2. Run `./ops/backup.sh "$HOME/private-backups/tsz"` with the original database running. Test restoration in a separate, empty PostgreSQL database. Confirm the restored tables belong to the original TSZ schema. Check the owner, membership, payment and attendance counts.
3. For a verified pre-Flyway TSZ database only, set `BASELINE_EXISTING_TSZ=true` for the first startup against the restored copy. Flyway records version 1 and applies versions 2 through 8. Verify sign-in, an existing member, a lead and historical receipts. Never baseline an unknown database.
4. Repeat on the intended database during maintenance. Return the variable to false and recreate the backend. Check for schema validation errors and compare the counts before reopening writes.
5. On failure, keep writes stopped, preserve the failed database, restore the backup into a separate database and point the previous app release at that restored copy. Verify the original data before reopening access.

The Compose `backup` service also writes a checked dump to `BACKUP_DIR` once a day and removes dumps older than `BACKUP_KEEP_DAYS`. These stay on the same host, so copy them elsewhere. `docker compose ps` shows it unhealthy when no recent dump exists.

The backup helper uses a private file, checks the archive directory with pg_restore and writes a checksum. Schedule it on the host, copy archives to encrypted off-host storage, monitor failures and practise restores. An archive listing alone does not verify a restore.

## Upgrading an existing Flyway installation

V8 adds workout snapshots, logged sets and feedback. Existing plans and lift entries are unchanged. Test the upgrade against a restored copy first. After the previous application stops writing, start the new backend and confirm that Flyway reaches version 8 before switching the frontend. Keep the baseline flag off for a database with Flyway history. Verify a draft across two signed-in devices, one completed lift, one review, and assignment changes. Confirm the restored copy also contains the original exercise and the actual logged set.

## Optional online renewals

Set `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET` and an independent `RAZORPAY_WEBHOOK_SECRET` together. Start with test-mode credentials. Configure the **payment_link.paid** event on the public HTTPS host at `/api/public/razorpay/webhook`. Leave all three values blank to keep checkout disabled.

A member requests a 30-minute hosted link for an active paid plan. Only one pending link is offered at a time. The backend records its member, reference, price and duration. A signed webhook or member status refresh fetches the provider's current link. The reference, link ID, currency, quoted amount, paid amount and paid status must match. The member lock and receipt key guard retries. Never record a desk receipt for the same online payment. The member can refresh after returning from the hosted checkout.

Before enabling live mode, verify an unpaid link, expiry, a successful test payment, delayed and repeated webhook delivery, the status refresh, exactly one receipt and the resulting expiry. Check provider settlement reports against the ledger. Return refunded money yourself, then record it under **Payments → Refund**. Recording a refund removes the days that receipt added. Handle disputes manually.

Reference — [Create a standard payment link](https://razorpay.com/docs/api/payments/payment-links/create-standard/), [fetch by ID](https://razorpay.com/docs/api/payments/payment-links/fetch-id-standard/) and [verify webhook signatures](https://razorpay.com/docs/webhooks/validate-test/).

## Go-live checklist

- Test each role, account blocking, password reset and trainer reassignment with separate browser sessions.
- Check real camera scanning on Android and iOS, the same-day duplicate guard and manual entry.
- Verify real coaches, class capacities and schedules. Test the last spot and waitlist promotion.
- Replace all demo content. Agree on personal-data retention, access reviews, an incident contact and the club’s cancellation and refund terms.
- Complete a restore drill, device checks, a representative load test and an independent security review. Set up uptime and backup monitoring. The repository does not provision those services.

## Updating installations that already use Flyway

Keep the baseline setting false. With writes paused, back up and restore into an isolated database first. V3 assigns earlier club records to Tonk Road, leaves previous trainer commissions unattributed, and creates the operations tables. V4 adds separate personal-training credits and keeps old receipts marked as membership receipts. V5 adds pause history, invitation attribution and owner settings with zero allowances. Confirm policy with the club before enabling it. Check the existing branch, historic revenue and trainer statements after migration. Apply V6 (refund records) before V7 (class operations). Rehearse on a restored copy and compare booking counts by class and date. For future sessions, V7 archives previously hidden ineligible bookings in legacy_released_bookings and preserves queue order for eligible members. Verify that live bookings plus archived rows equal the previous total. Historic places are kept with blank attendance marks. Set a retention period for the archive and inbox. Test with the [club operations checklist](CLUB.md) before restoring traffic.

## Separate staging rehearsal

Use a dedicated checkout of the release under review. From its repository root, run `./ops/staging.sh`. The first run builds the two production images, starts a private PostgreSQL 17 database under project `tsz-staging`, and waits for the public club API. The default local origin is http://127.0.0.1:4088. Set TSZ_STAGE_PORT before running if that port is occupied. The dedicated .env.staging file stores a random initial password and secrets with mode 600. Keep the file and volume together. Use the initial owner credentials privately, then change the owner password in the app. Regeneration of this file does not reset an existing account.

Use synthetic records. A fresh staging database contains the owner, Tonk Road branch and starting membership. Create a trainer and a member to test enrolment. Provider credentials, the legacy baseline flag and direct self-check-in are disabled by the launcher. Give testers access through a restricted HTTPS tunnel only after verifying the instance locally. Commands `./ops/staging.sh ps`, `./ops/staging.sh logs` and `./ops/staging.sh stop` target the same project and retain data. The launcher never publishes a domain.

PR checks use a separate disposable Compose project on a GitHub runner. They exercise the Angular build through Nginx, the real API and PostgreSQL, submit concurrent duplicate bookings, payments and benefit approvals, then restore a backup into another database. Checks verify the receipts, referral and pause credits in the restored data. The runner removes its own temporary project after the test. This process does not deploy to any VM.
