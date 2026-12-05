// BUBU backend load test — zero dependencies (node:http keep-alive agents).
// Spawns its OWN server (fresh seeded SQLite DB, DEMO_OTP=true) and measures it:
//   (a) read mix  — GET /restaurants, POST /rides/estimate, GET /notifications
//                   at concurrency 25 / 100 / 200, LT_READ_SEC seconds each (default 30);
//   (b) write mix — ride creation + 5 concurrent driver offers + one passenger
//                   accept per ride, LT_WRITE_SEC seconds (default 60), LT_WRITE_CONC riders.
//   (c) PIN mix   — POST /parcels (each create hashes a delivery PIN with scrypt) by 20 workers,
//                   while 5 probe workers do GET /restaurants; the probe latency shows whether
//                   hashing blocks the event loop. LT_PARCEL_SEC seconds (default 20; 0 = skip).
// Reports per phase: requests, RPS, p50/p95/p99 latency, error rate, peak server RSS,
// server CPU (from /proc/<pid>/stat, Linux) and the load generator's own
// process.cpuUsage(), DB size, and SQLite busy/lock errors seen in the server log.
//
// Usage: node loadtest.js                    (port 8097, DB /tmp/be-load.db)
//   env: LT_PORT, LT_DB, LT_READ_SEC, LT_WRITE_SEC, LT_WRITE_CONC, LT_CONCS="25,100,200", LT_JSON=out.json,
//        LT_NODE_ARGS (extra node flags for the server, e.g. "--cpu-prof --cpu-prof-dir=/tmp/prof")
// Never kills any process except the server it started itself.
'use strict';
const http = require('node:http');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const { spawn } = require('node:child_process');

const PORT = Number(process.env.LT_PORT || 8097);
const DB = process.env.LT_DB || '/tmp/be-load.db';
const READ_SEC = Number(process.env.LT_READ_SEC || 30);
const WRITE_SEC = Number(process.env.LT_WRITE_SEC || 60);
const WRITE_CONC = Number(process.env.LT_WRITE_CONC || 10);
const CONCS = (process.env.LT_CONCS || '25,100,200').split(',').map(Number);
const PARCEL_SEC = Number(process.env.LT_PARCEL_SEC ?? 20);
const SERVER_JS = process.env.LT_SERVER || path.join(__dirname, 'server.js'); // e.g. a snapshot of older code, for before/after
const LOG = DB + '.server.log';
const CLK_TCK = 100; // Linux USER_HZ

let agent = new http.Agent({ keepAlive: true, maxSockets: 256 });
function req(method, p, body, token) {
  return new Promise((resolve) => {
    const data = body ? Buffer.from(JSON.stringify(body)) : null;
    const t0 = process.hrtime.bigint();
    const r = http.request({ host: '127.0.0.1', port: PORT, path: '/api/v1' + p, method, agent,
      headers: { 'Content-Type': 'application/json', ...(data ? { 'Content-Length': data.length } : {}), ...(token ? { Authorization: 'Bearer ' + token } : {}) } }, (res) => {
      const chunks = [];
      res.on('data', (c) => chunks.push(c));
      res.on('end', () => {
        const ms = Number(process.hrtime.bigint() - t0) / 1e6;
        let json = null; try { json = JSON.parse(Buffer.concat(chunks).toString('utf8')); } catch (_) { /* empty */ }
        resolve({ status: res.statusCode, json, ms });
      });
    });
    r.on('error', (e) => resolve({ status: 0, json: null, ms: Number(process.hrtime.bigint() - t0) / 1e6, err: e.code || e.message }));
    if (data) r.write(data);
    r.end();
  });
}

// ---------------------------------------------------------------- server process + sampling
let server = null;
function startServer() {
  for (const f of [DB, DB + '-wal', DB + '-shm', LOG]) { try { fs.unlinkSync(f); } catch (_) { /* absent */ } }
  const out = fs.openSync(LOG, 'w');
  const nodeArgs = (process.env.LT_NODE_ARGS || '').split(' ').filter(Boolean); // e.g. "--cpu-prof --cpu-prof-dir=/tmp/prof"
  server = spawn(process.execPath, [...nodeArgs, SERVER_JS], {
    env: { ...process.env, PORT: String(PORT), KHERJA_DB: DB, DEMO_OTP: 'true', NODE_ENV: 'development', SMS_PROVIDER: 'log' },
    stdio: ['ignore', out, out] });
  return new Promise((resolve, reject) => {
    const until = Date.now() + 15000;
    const poll = () => {
      const r = http.get({ host: '127.0.0.1', port: PORT, path: '/health' }, (res) => { res.resume(); resolve(); });
      r.on('error', () => { if (Date.now() > until) reject(new Error('server did not start')); else setTimeout(poll, 150); });
    };
    setTimeout(poll, 200);
  });
}
function procStat() {
  try {
    const st = fs.readFileSync('/proc/' + server.pid + '/stat', 'utf8');
    const f = st.slice(st.lastIndexOf(')') + 2).split(' ');
    const status = fs.readFileSync('/proc/' + server.pid + '/status', 'utf8');
    const rss = Number((status.match(/VmRSS:\s+(\d+)/) || [])[1] || 0) * 1024;
    return { cpuSec: (Number(f[11]) + Number(f[12])) / CLK_TCK, rss };
  } catch (_) { return { cpuSec: 0, rss: 0 }; }
}
function dbSize() {
  let s = 0;
  for (const f of [DB, DB + '-wal']) { try { s += fs.statSync(f).size; } catch (_) { /* absent */ } }
  return s;
}
function lockErrors() {
  try { const t = fs.readFileSync(LOG, 'utf8'); return (t.match(/SQLITE_BUSY|database is locked|database table is locked/g) || []).length; } catch (_) { return 0; }
}

// ---------------------------------------------------------------- stats
function pct(sorted, p) { if (!sorted.length) return 0; return sorted[Math.min(sorted.length - 1, Math.floor(p / 100 * sorted.length))]; }
async function runPhase(name, seconds, workers, loop) {
  const lat = []; let errs = 0; const errKinds = {}; const tagged = {};
  const record = (r, okStatuses, tag) => {
    lat.push(r.ms);
    if (tag) (tagged[tag] = tagged[tag] || []).push(r.ms);
    if (!okStatuses.includes(r.status)) { errs++; const k = String(r.status || r.err); errKinds[k] = (errKinds[k] || 0) + 1; }
    return r;
  };
  const s0 = procStat(); const c0 = process.cpuUsage(); const lock0 = lockErrors();
  let peakRss = s0.rss;
  const sampler = setInterval(() => { const s = procStat(); if (s.rss > peakRss) peakRss = s.rss; }, 200);
  const t0 = Date.now(); const deadline = t0 + seconds * 1000;
  await Promise.all(Array.from({ length: workers }, (_, i) => (async () => { while (Date.now() < deadline) await loop(i, record); })()));
  const wall = (Date.now() - t0) / 1000;
  clearInterval(sampler);
  const s1 = procStat(); const c1 = process.cpuUsage(c0);
  if (s1.rss > peakRss) peakRss = s1.rss;
  lat.sort((a, b) => a - b);
  const out = { phase: name, workers, seconds: +wall.toFixed(1), requests: lat.length, rps: +(lat.length / wall).toFixed(1),
    p50_ms: +pct(lat, 50).toFixed(1), p95_ms: +pct(lat, 95).toFixed(1), p99_ms: +pct(lat, 99).toFixed(1), max_ms: +(lat[lat.length - 1] || 0).toFixed(1),
    errors: errs, error_rate: lat.length ? +(errs / lat.length * 100).toFixed(2) : 0, error_kinds: errKinds,
    server_peak_rss_mb: +(peakRss / 1048576).toFixed(1), server_cpu_sec: +(s1.cpuSec - s0.cpuSec).toFixed(1),
    server_cpu_util_pct: +((s1.cpuSec - s0.cpuSec) / wall * 100).toFixed(0),
    loadgen_cpu_sec: +((c1.user + c1.system) / 1e6).toFixed(1),
    db_size_mb: +(dbSize() / 1048576).toFixed(2), sqlite_lock_errors: lockErrors() - lock0 };
  for (const [t, l] of Object.entries(tagged)) {
    l.sort((a, b) => a - b);
    out['by_type'] = out['by_type'] || {};
    out.by_type[t] = { requests: l.length, rps: +(l.length / wall).toFixed(1), p50_ms: +pct(l, 50).toFixed(1), p95_ms: +pct(l, 95).toFixed(1), p99_ms: +pct(l, 99).toFixed(1), max_ms: +(l[l.length - 1] || 0).toFixed(1) };
  }
  console.log(JSON.stringify(out));
  return out;
}

// ---------------------------------------------------------------- setup helpers
let phoneSeq = 0;
const newPhone = () => '+2135' + String(60000000 + (process.pid % 1000) * 10000 + (phoneSeq++));
async function login(ph) {
  await req('POST', '/auth/phone/send-otp', { phone: ph, purpose: 'login' });
  const r = await req('POST', '/auth/phone/verify-otp', { phone: ph, otp: '1234' });
  if (!r.json || !r.json.access_token) throw new Error('login failed for ' + ph + ': HTTP ' + r.status);
  return r.json;
}
const DOCS = ['driving_licence', 'vehicle_registration', 'insurance', 'national_id', 'profile_photo'];
async function makeDriver(admin) {
  const a = await login(newPhone());
  const reg = await req('POST', '/drivers/register', { vehicle: { type: 'car', make: 'Toyota', model: 'Corolla', plate_number: 'LT-' + phoneSeq }, city: 'Algiers', wilaya: 'Alger' }, a.access_token);
  for (const d of DOCS) {
    const doc = await req('POST', '/drivers/documents', { type: d, file_url: 'https://example.com/' + d + '.pdf' }, a.access_token);
    await req('POST', '/admin/drivers/' + reg.json.id + '/documents/' + doc.json.id + '/review', { status: 'approved' }, admin);
  }
  await req('POST', '/admin/drivers/' + reg.json.id + '/approve', {}, admin);
  const tk = (await login(a.user.phone)).access_token;
  await req('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, tk);
  return { token: tk, refresh: null, phone: a.user.phone };
}

(async () => {
  const cpus = os.cpus();
  const env = { node: process.version, cpus: cpus.length, cpu_model: cpus[0] && cpus[0].model, total_ram_gb: +(os.totalmem() / 1073741824).toFixed(1),
    platform: os.platform() + ' ' + os.release(), port: PORT, db: DB };
  console.log('ENV ' + JSON.stringify(env));
  await startServer();
  console.log('server pid ' + server.pid + ' (started by this load test)');
  const results = [];
  try {
    const admin = (await login('+213555000000')).access_token;
    // Access tokens live 15 min; the full run is ~3 min, so one login per user is enough.
    const riders = [];
    for (let i = 0; i < 20; i++) riders.push((await login(newPhone())).access_token);
    const drivers = [];
    for (let i = 0; i < 5; i++) drivers.push(await makeDriver(admin));
    const estBody = { pickup: { address_text: 'Hay Hydra', latitude: 36.745, longitude: 3.05 }, dropoff: { address_text: 'Grande Poste', latitude: 36.771, longitude: 3.059 }, vehicle_type: 'car' };

    // (a) read mix
    for (const c of CONCS) {
      agent.destroy(); agent = new http.Agent({ keepAlive: true, maxSockets: c });
      let n = 0;
      results.push(await runPhase('read_c' + c, READ_SEC, c, async (i, record) => {
        const tk = riders[i % riders.length];
        const k = (n++) % 3;
        if (k === 0) record(await req('GET', '/restaurants', null, tk), [200]);
        else if (k === 1) record(await req('POST', '/rides/estimate', estBody, tk), [200]);
        else record(await req('GET', '/notifications', null, tk), [200]);
      }));
    }
    // (b) write mix — per cycle: create ride, 5 drivers offer concurrently, passenger accepts one.
    agent.destroy(); agent = new http.Agent({ keepAlive: true, maxSockets: WRITE_CONC * 6 });
    let rides = 0, accepted = 0;
    const w = await runPhase('write_ride_offer_accept', WRITE_SEC, WRITE_CONC, async (i, record) => {
      const tk = riders[i % riders.length];
      const ride = record(await req('POST', '/rides', { pickup: estBody.pickup, dropoff: estBody.dropoff, vehicle_type: 'car', payment_method: 'cash', proposed_fare: 400 }, tk), [201]);
      if (ride.status !== 201) return;
      rides++;
      const offers = await Promise.all(drivers.map((d, j) => req('POST', '/rides/' + ride.json.id + '/driver-offers', { fare_dzd: 380 + j * 10 }, d.token).then((r) => record(r, [201]))));
      const ok = offers.filter((o) => o.status === 201);
      if (!ok.length) return;
      const pick = ok[Math.floor(Math.random() * ok.length)];
      const acc = record(await req('POST', '/driver-offers/' + pick.json.id + '/accept', {}, tk), [200]);
      if (acc.status === 200) accepted++;
    });
    w.rides_created = rides; w.rides_accepted = accepted;
    console.log('write mix: rides created ' + rides + ', accepted ' + accepted);
    results.push(w);
    // (c) PIN mix: 20 parcel creators + 5 read probes.
    if (PARCEL_SEC > 0) {
      agent.destroy(); agent = new http.Agent({ keepAlive: true, maxSockets: 32 });
      const parcelBody = { pickup: estBody.pickup, dropoff: estBody.dropoff, recipient_name: 'Load', recipient_phone: '+213555987654', size: 'small', payment_method: 'cash' };
      results.push(await runPhase('pin_parcel_create_c20+probe5', PARCEL_SEC, 25, async (i, record) => {
        const tk = riders[i % riders.length];
        if (i < 20) record(await req('POST', '/parcels', parcelBody, tk), [201], 'parcel_create');
        else record(await req('GET', '/restaurants', null, tk), [200], 'probe_get_restaurants');
      }));
    }
  } finally {
    server.kill('SIGTERM');
    agent.destroy();
  }
  const summary = { env, results, finished_at: new Date().toISOString() };
  if (process.env.LT_JSON) fs.writeFileSync(process.env.LT_JSON, JSON.stringify(summary, null, 2));
  console.log('\nphase                       | reqs   | RPS    | p50 ms | p95 ms | p99 ms | err %  | peak RSS MB | srv CPU% | locks');
  for (const r of results) {
    if (r.by_type) for (const [t, x] of Object.entries(r.by_type)) console.log('   ' + t + ': ' + JSON.stringify(x));
    console.log([r.phase.padEnd(27), String(r.requests).padStart(6), String(r.rps).padStart(6), String(r.p50_ms).padStart(6), String(r.p95_ms).padStart(6),
      String(r.p99_ms).padStart(6), String(r.error_rate).padStart(6), String(r.server_peak_rss_mb).padStart(11), String(r.server_cpu_util_pct).padStart(8), String(r.sqlite_lock_errors).padStart(5)].join(' | '));
  }
  process.exit(0);
})().catch((e) => { console.error('LOADTEST CRASH', e); try { server && server.kill('SIGTERM'); } catch (_) { /* gone */ } process.exit(2); });
