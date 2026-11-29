# BUBU backend — backup schedule (Phase 7, workstream H)

Scripts: `backend/scripts/backup.sh` (SQLite `.backup` + optional
`pg_dump`) and `backend/scripts/restore-verify.sh` (restore to a scratch
DB, integrity + row counts, boot the server against it, hit `/health`).
Both were run end-to-end on this VM on 2026-11-29 — see
`../PHASE7_WORKSTREAM_H.md` for exact commands and outputs. This file is
only the schedule: **when** to run them and **where** the copies live.

## What gets backed up

| Item | How | Where |
|---|---|---|
| SQLite DB (`kherja.db`) | `backup.sh` — `sqlite3 .backup` (online-safe, safe while the server runs), SHA-256 + manifest with row counts | `backend/backups/` on the host (default), 30-day retention (pruned by the script). Copy off the host nightly (see below). |
| Postgres (after migration) | `backup.sh --pg-dump` with `DATABASE_URL` set — `pg_dump --format=custom` + SHA-256. Managed-host automated backups are the **primary** Postgres path (Render/Railway/Fly — see `../PRODUCTION.md` §2.6); `pg_dump` is the second copy. | Same backup dir. |
| Everything else | Env file / secret store contents (encrypted, offline), FCM service-account JSON, APNs `.p8` (both downloadable once — if lost, revoke and re-create). The scripts do **not** back these up. | Operator's secure offline store. |

## Schedule (production host)

**systemd timer (preferred — matches `kherja.service`):**

```ini
# /etc/systemd/system/kherja-backup.service
[Unit]
Description=BUBU nightly database backup
After=network.target

[Service]
Type=oneshot
User=kherja
WorkingDirectory=/opt/kherja/backend
EnvironmentFile=/opt/kherja/.env
ExecStart=/opt/kherja/backend/scripts/backup.sh --pg-dump
# --pg-dump is a no-op until DATABASE_URL is set; SQLite backup always runs.

# /etc/systemd/system/kherja-backup.timer
[Unit]
Description=Run BUBU backup nightly

[Timer]
OnCalendar=02:30
RandomizedDelaySec=900
Persistent=true

[Install]
WantedBy=timers.target
```

```bash
sudo systemctl daemon-reload
sudo systemctl enable --now kherja-backup.timer
systemctl list-timers kherja-backup.timer   # confirm it is scheduled
```

**cron alternative** (if the host has no systemd — e.g. some VPS images):

```cron
# BUBU nightly backup, 02:30 local time, logs to the journal/file
30 2 * * * kherja /opt/kherja/backend/scripts/backup.sh --pg-dump >> /var/log/kherja-backup.log 2>&1
```

**Off-host copy (required — a backup on the same disk as the DB is not
a backup):** after the local backup, sync `backend/backups/` off the
host (e.g. `rsync` to a second machine, S3-compatible bucket, or the
host's own backup storage). The script does not do this itself — the
destination is deployment-specific.

**Restore test (required, monthly — a backup that was never restored is
not a backup):**

```bash
# SQLite: picks the newest backup, restores to a temp DB, verifies
# integrity + all 31 tables' row counts, boots the server on a scratch
# port and checks /health + send-otp (no demo code).
backend/scripts/restore-verify.sh backend/backups/kherja-<latest>.db

# Postgres dump: restores into a scratch database and checks counts.
backend/scripts/restore-verify.sh backend/backups/bubu-<latest>.dump \
  --pg-target "postgresql://<user>@<host>:5432/<scratch-db>"
```

## On this dev VM (what exists today)

- No scheduled backup exists yet — this VM has no production data and
  no systemd timer was installed (deliberately: no live deployment).
  The commands above are for the production host.
- Scratch verification runs done 2026-11-29 (all against **copies**,
  never the live `kherja.db`):
  - `backup.sh --db /tmp/h-work/kherja-copy.db --dir /tmp/h-work/backups`
    → `kherja-2026-11-29T194142Z.db`, integrity `ok`, users=34 rides=38
    parcels=6, manifest + SHA-256 written.
  - `restore-verify.sh … --compare-db /tmp/h-work/kherja-copy.db` →
    ALL CHECKS PASSED (integrity ok, all 31 tables' counts match,
    644 rows; scratch server on :18099 with `NODE_ENV=production`,
    `DEMO_OTP=false` served `/health` with `demo_otp:false`, and
    send-otp returned only `{"expires_in_seconds":300}`).
  - `backup.sh --pg-dump` against the migrated `bubu_clean` Postgres DB
    → `bubu-2026-11-29T194654Z.dump` (117,487 bytes) + SHA-256.
  - `restore-verify.sh bubu-*.dump --pg-target …/bubu_clean2` →
    pg_restore OK, counts match (users 34, rides 38, parcels 6,
    payments 21, driver_profiles 5).
