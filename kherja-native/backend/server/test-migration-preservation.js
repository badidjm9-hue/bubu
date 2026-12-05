// Migration / data-preservation check: opens a database created by an OLDER backend version with the CURRENT code
// (runs migrate()), then verifies every pre-existing table, row and column value is preserved, and that the new
// tables/columns exist. Usage: node test-migration-preservation.js <old.db>   (works on a COPY; the input is never modified)
'use strict';
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const crypto = require('node:crypto');
const { DatabaseSync } = require('node:sqlite');
const src = process.argv[2];
if (!src || !fs.existsSync(src)) { console.error('usage: node test-migration-preservation.js <old.db>'); process.exit(2); }
const copy = path.join(os.tmpdir(), 'bubu-migration-' + process.pid + '.db');
fs.copyFileSync(src, copy);
let pass = 0, fail = 0;
const check = (n, c, d) => { console.log((c ? 'PASS ' : 'FAIL ') + n + (d ? ' — ' + d : '')); c ? pass++ : fail++; return !!c; };

function snapshot(file) {
  const db = new DatabaseSync(file);
  const tables = db.prepare("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' ORDER BY name").all().map((r) => r.name);
  const out = {};
  for (const t of tables) {
    const cols = db.prepare(`PRAGMA table_info(${t})`).all().map((c) => c.name);
    const pk = cols.includes('id') ? 'id' : cols.join(',');
    const rows = db.prepare(`SELECT * FROM ${t} ORDER BY ${pk}`).all();
    out[t] = { cols, rows };
  }
  db.close();
  return out;
}
const before = snapshot(copy);
process.env.KHERJA_DB = copy;
process.env.NODE_ENV = 'development';
const { openDb } = require('./db.js');
const db = openDb();                       // runs SCHEMA + migrate() exactly as the server does at startup
try { db.close && db.close(); } catch (_) { /* ignore */ }
const after = snapshot(copy);

// Tables whose CONTENT may legitimately change during migration (documented, value-only changes).
const MUTABLE = { platform_config: 'pricing defaults rewritten only when still at old defaults', restaurants: 'coordinates backfilled' };
for (const [t, b] of Object.entries(before)) {
  const a = after[t];
  if (!check(`table ${t} still exists`, !!a)) continue;
  check(`table ${t}: all ${b.cols.length} old columns kept`, b.cols.every((c) => a.cols.includes(c)), b.cols.filter((c) => !a.cols.includes(c)).join(','));
  check(`table ${t}: row count preserved (${b.rows.length})`, a.rows.length === b.rows.length, `after=${a.rows.length}`);
  if (MUTABLE[t]) continue;
  const h = (rows, cols) => crypto.createHash('sha256').update(JSON.stringify(rows.map((r) => cols.map((c) => r[c])))).digest('hex');
  check(`table ${t}: old column values identical`, h(b.rows, b.cols) === h(a.rows, b.cols));
}
for (const t of ['commission_accruals', 'commission_settlements', 'commission_payments', 'driver_offers', 'offer_events', 'pricing_history',
  'delivery_pin_events', 'device_keys', 'offline_delivery_confirmations', 'emergency_contacts', 'sos_alerts', 'mesh_events', 'mesh_requests', 'pricing_regions'])
  check(`new table ${t} created`, !!after[t]);
const pc = after.platform_config && after.platform_config.rows[0];
check('pricing: food 90 / parcel 60 DZD/km present', pc && pc.food_delivery_per_km_dzd === 90 && pc.parcel_per_km_dzd === 60, pc && `food=${pc.food_delivery_per_km_dzd} parcel=${pc.parcel_per_km_dzd}`);
// Contracts v2: additive columns exist; legacy delivery-PIN rows keep pin_length 4 (they must keep verifying).
for (const [t, c] of [['parcels', 'pin_length'], ['goods_deliveries', 'category_ext'], ['food_orders', 'pin_expires_at'], ['users', 'mesh_relay_enabled'], ['platform_config', 'min_fare_car_dzd']])
  check(`new column ${t}.${c} added`, after[t] && after[t].cols.includes(c));
check('legacy parcel rows keep pin_length = 4', after.parcels.rows.every((r) => r.pin_length === 4), after.parcels.rows.map((r) => r.pin_length).join(','));
const before2 = snapshot(copy);
const db2 = require('./db.js').openDb(); try { db2.close && db2.close(); } catch (_) { /* ignore */ }
const again = snapshot(copy);
check('migration is idempotent (second start changes nothing)', JSON.stringify(before2) === JSON.stringify(again));
fs.rmSync(copy, { force: true });
console.log(`\nMIGRATION PRESERVATION: ${pass} passed, ${fail} failed` + (fail ? '' : ' — ALL PASS'));
process.exit(fail ? 1 : 0);
