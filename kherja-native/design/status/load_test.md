# BUBU backend — load test (2026-12-03)

All numbers below were measured in this container with `backend/server/loadtest.js`; nothing is extrapolated.
Raw outputs: `loadtest.js` prints one JSON line per phase (set `LT_JSON=<file>` to save the full run).

## Environment

| | |
|---|---|
| Machine | this dev container, `os.cpus()` = **4 × Intel Xeon @ 2.30 GHz**, **15.7 GB RAM**, Linux 6.18 |
| Runtime | Node **v22.23.5**, one server process (single event loop), `node:sqlite`, file DB on local disk |
| Server | `server.js` spawned by the load test itself on port 8097, fresh seeded DB, `DEMO_OTP=true`, `SMS_PROVIDER=log`, access log on (written to a file) |
| Client | load generator in the **same container** (shares the 4 CPUs), `node:http` keep-alive agents, loopback network |

## Workload

| Phase | What | Duration |
|---|---|---|
| `read_c25/100/200` | 25 / 100 / 200 concurrent workers, round-robin over 20 logged-in riders: `GET /restaurants`, `POST /rides/estimate` (with coordinates — a read: computes a fare, writes nothing), `GET /notifications` | 30 s each |
| `write_ride_offer_accept` | 10 riders loop: `POST /rides` → **5 drivers** `POST /rides/:id/driver-offers` **concurrently** → passenger `POST /driver-offers/:id/accept` (atomic ride+trip creation, other threads closed) | 60 s |
| `pin_parcel_create_c20+probe5` (extra) | 20 workers `POST /parcels` (each create scrypt-hashes a delivery PIN) while 5 probe workers `GET /restaurants`; the probe shows whether hashing blocks other users | 20 s |

Metrics: RPS, p50/p95/p99/max latency, error rate (any non-expected status or socket error), server peak RSS (`/proc/<pid>/status`, sampled every 200 ms), server CPU (`/proc/<pid>/stat` utime+stime; 100 % = one core), load-generator CPU (`process.cpuUsage()`), DB size (file + WAL), SQLite busy/lock errors (`SQLITE_BUSY` / `database is locked` lines in the server log).

## Bottlenecks found (evidence, not guesses)

1. **fsync on every commit on the event loop.** The write mix ran at only **28–32 % server CPU** with p99 0.7–1.6 s: the process was waiting, not computing. `--cpu-prof` (now possible via `LT_NODE_ARGS`) put **21 % of samples in `withTransaction` (COMMIT) and 15.5 % in `notify()`** — every notification INSERT is its own autocommit transaction. Default rollback journal + `synchronous=FULL` = one fsync per commit, blocking the single thread.
2. **SQL re-compiled on every query.** Every call site does `db.prepare(sql)` inline; `getUser()` (a primary-key lookup) alone was **9.4 %** of CPU.
3. **Missing indexes** (`EXPLAIN QUERY PLAN`): `vehicles` had **no `driver_id` index → full `SCAN vehicles`** on every `rideOut`/`offerOutFull`/driver-eligibility check; `notifications`, rider ride lists and the restaurant list used a **temp B-tree sort**; `expireStaleOffers()` without a ride id did a **full `SCAN driver_offers`**.
4. **`platform_config` read several times per request** (`restaurantOut` calls `getConfig()` 3× per restaurant).
5. **Synchronous scrypt (~50–60 ms) on the request path** for OTP send/verify and every parcel/goods/food creation: while one PIN is hashed, nobody else is served (probe p99 **8.96 s** in the "before" PIN phase).

## Fixes applied (all safe/additive)

| # | Fix | Where |
|---|---|---|
| 1 | `PRAGMA journal_mode=WAL` + `synchronous=NORMAL` (env `SQLITE_SYNCHRONOUS=FULL` restores fsync-per-commit), `busy_timeout=5000` | `db.js openDb()` |
| 2 | Prepared-statement cache keyed by SQL text (bounded, 2000 entries; SQLite re-prepares on schema change) | `db.js installStatementCache()` |
| 3 | Additive indexes (migration step 15): `vehicles(driver_id,is_active,created_at)`, `notifications(user_id,created_at)`, `rides(rider_id,created_at)`, `driver_offers(status,expires_at)`, `restaurants(is_active,rating)` | `db.js migrate()` |
| 4 | Config cache (invalidated on `PATCH /admin/config` and regional-pricing writes, 5 s max age) | `server.js getConfig()` |
| 5 | Async scrypt on libuv's thread pool for PIN hash/verify and OTP hash/verify (same parameters and stored format; attempt counters reserved before the await so parallel guesses are all counted) | `db.js pinHashAsync/pinVerifyAsync/otpVerifyAsync`, `server.js` |

Plus graceful SIGTERM/SIGINT shutdown (closes the DB → WAL checkpoint) so profiles flush and process managers stop cleanly.

## Results — before vs after (same harness, same container)

"Before" = the original code (snapshot taken before any change), run twice; "after" = current code with the v2 features **and** the fixes. The two "before" runs differ by up to ~50 % on writes — container noise; treat single numbers as ±20–50 %.

### Read mix (30 s per level, 0 errors in every run, 0 SQLite lock errors)

| Concurrency | Before #1 RPS · p50/p95/p99 ms | Before #2 RPS · p50/p95/p99 ms | **After** RPS · p50/p95/p99 ms |
|---|---|---|---|
| 25 | 2 387 · 8.2 / 25.6 / 37.4 | 2 882 · 8.3 / 18.5 / 27.3 | **6 387 · 3.7 / 6.5 / 11.0** |
| 100 | 2 847 · 29.5 / 58.9 / 79.2 | 3 252 · 29.8 / 51.8 / 59.1 | **7 574 · 12.3 / 23.2 / 30.5** |
| 200 | 2 784 · 69.0 / 103.1 / 127.5 | 3 246 · 61.2 / 89.0 / 106.6 | **10 688 · 17.2 / 29.8 / 40.8** (max 1 457 ms) |

Server peak RSS: before 139–146 MB, after 178–181 MB (statement cache + larger SQLite page cache use). Server CPU: before 78–101 %, after 70–96 % of one core.

### Write mix (ride + 5 concurrent driver offers + passenger accept, 10 riders, 60 s)

| | Before #1 | Before #2 | **After** |
|---|---|---|---|
| Requests / RPS | 6 930 / 105.4 | 9 821 / 162.9 | **85 078 / 1 417.2** |
| Complete ride cycles (created = accepted) | 990 | 1 403 | **12 154** |
| p50 / p95 / p99 / max ms | 158.9 / 350.9 / 1 574.3 / 5 308.8 | 90.8 / 416.8 / 684.7 / 2 823.4 | **16.1 / 24.2 / 28.5 / 221.9** |
| Errors | 0 | 0 | 0 |
| SQLite busy/lock errors | 0 | 0 | 0 |
| Server CPU (1 core = 100 %) | 32 % | 28 % | 75 % |
| Server peak RSS | 174 MB | 178 MB | 183 MB |
| Load-generator CPU (`process.cpuUsage`) | 2.4 s | 1.6 s | 5.4 s |
| DB size at end of phase | 11.3 MB | 15.7 MB | 150.3 MB* |

\*Proportional to the work done: 11.4–12.8 KB per ride cycle in every run (rides, 5 offer threads, 10 offer events, notifications, trip). After shutdown the WAL is checkpointed; the final file was 155.5 MB for 12 155 rides / 133 700 notifications vs 17.0 MB for 1 404 rides / 15 439 notifications before.

### PIN phase (extra; 20 parcel creators + 5 GET probes, 20 s)

| | Before #2 | **After** |
|---|---|---|
| `POST /parcels` RPS · p50/p99 ms | 33.3 · 562.7 / 3 206.5 | **129.2 · 151.5 / 193.5** |
| Probe `GET /restaurants` RPS · p50/p99/max ms | 4.4 · 595.4 / 8 956.2 / 8 956.2 | **4 828 · 0.8 / 6.1 / 17.5** |
| Server CPU | 89 % (one core, blocked) | 370 % (scrypt on the 4-thread pool) |
| Errors / lock errors | 0 / 0 | 0 / 0 |

### Remaining bottlenecks (after-profile, read+write, 10 s/15 s run)

- `withTransaction` still ~31 % of samples: COMMIT + periodic WAL checkpoints (which do fsync) — the cost of real durable writes on one thread.
- Access logging ~15 % (`writev`/`console` frames): one synchronous `console.log` line per request. Kept on purpose (ops/security audit trail, P-H3); move to an async/buffered logger if this becomes the limit.
- Parcel creation is bounded by scrypt (~4 cores × ~30 hashes/s); the PIN hash cost is a deliberate security parameter.
- The write mix is now **client-limited** (10 riders doing sequential cycles; server at 75 % of one core).

## What this does NOT prove

- **Single node, single process, single SQLite file.** All writes are serialised through one event loop; there is no horizontal scaling, no replication, no failover. Production is configured for Postgres (`DB_DRIVER=postgres`), which was **not** load tested here.
- **No network latency or TLS**: loopback only, no nginx, no real mobile clients, no slow/lossy connections; the load generator shares the same 4 CPUs as the server.
- **Short runs** (30–60 s) on a small, freshly seeded DB; no hours-long soak, no large historical tables, no backups/vacuum running, no memory-leak evidence either way.
- **External providers were stubbed** (`SMS_PROVIDER=log`, push not configured, haversine maps): real SMS/push/maps latency and failures are not included.
- `synchronous=NORMAL` trades the last few commits on power loss / OS crash (never corruption) for throughput; set `SQLITE_SYNCHRONOUS=FULL` if that is unacceptable.
- It says nothing about **"millions of users"**. Roughly: one 4-core container sustained ~1.4 k write RPS (~200 complete negotiated ride bookings per second with 5 drivers each) and ~6–11 k read RPS in this synthetic mix. Real capacity planning needs realistic traffic shapes, the production database, and multi-instance tests.

## Reproduce

```
cd backend/server
node loadtest.js                                   # current code, port 8097, fresh /tmp/be-load.db
LT_SERVER=/path/to/old/server.js node loadtest.js  # same harness against another code version
LT_NODE_ARGS="--cpu-prof --cpu-prof-dir=/tmp/prof" LT_READ_SEC=10 LT_CONCS=100 node loadtest.js   # profile
```
