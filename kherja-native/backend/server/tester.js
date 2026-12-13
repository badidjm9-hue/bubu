// BUBU tester accounts (pre-launch). OFF by default: nothing here has any effect unless TESTER_MODE=true.
//  - four FICTIONAL accounts (passenger, driver, female passenger, female driver) on fixed +21355501000x phones;
//  - a fixed OTP (TESTER_OTP, default 2468) works ONLY for those phones, ONLY when TESTER_MODE=true and ONLY when the
//    user row exists with is_tester=1 (seeded by `node seed-testers.js`);
//  - tester users are flagged users.is_tester=1: excluded from commission accrual, payouts, real digital payments and
//    admin reports/finance; listable and purgeable by an admin.
// Documented in design/status/tester_accounts.md.
'use strict';
const { uuid, nowIso, withTransaction } = require('./db');

const TESTER_MODE = process.env.TESTER_MODE === 'true';
const OTP_RE = /^\d{4}$/;
// No built-in default: without an explicit TESTER_OTP the tester sign-in stays off, even with TESTER_MODE=true.
const TESTER_OTP = OTP_RE.test(process.env.TESTER_OTP || '') ? process.env.TESTER_OTP : null;
function hasExplicitOtp() { return OTP_RE.test(process.env.TESTER_OTP || ''); }

const TESTERS = [
  { key: 'passenger', phone: '+213555010001', full_name: 'Tester Passenger', role: 'rider', gender: 'male', language: 'fr' },
  { key: 'driver', phone: '+213555010002', full_name: 'Tester Driver', role: 'driver', gender: 'male', language: 'fr',
    vehicle: { type: 'car', make: 'Dacia', model: 'Logan (TEST)', year: 2021, color: 'White', plate_number: 'TEST-0001' } },
  { key: 'female_passenger', phone: '+213555010003', full_name: 'Tester Passenger F', role: 'rider', gender: 'female', language: 'ar' },
  { key: 'female_driver', phone: '+213555010004', full_name: 'Tester Driver F', role: 'driver', gender: 'female', language: 'ar',
    vehicle: { type: 'car', make: 'Renault', model: 'Symbol (TEST)', year: 2022, color: 'Blue', plate_number: 'TEST-0002' } },
];
const TESTER_PHONES = new Set(TESTERS.map((t) => t.phone));
// True only when the mode is on AND the phone is one of the listed fictional numbers.
function isTesterPhone(phone) { return TESTER_MODE && TESTER_OTP !== null && TESTER_PHONES.has(phone); }

const DOC_TYPES = ['driving_licence', 'vehicle_registration', 'insurance', 'national_id', 'profile_photo'];
const PLACES = [
  { t: 'Hydra, Alger', lat: 36.7448, lng: 3.0455 }, { t: 'Grande Poste, Alger', lat: 36.7737, lng: 3.0600 },
  { t: 'Bab Ezzouar, Alger', lat: 36.7208, lng: 3.1840 }, { t: 'El Biar, Alger', lat: 36.7650, lng: 3.0260 },
];

// Idempotent: re-running updates the fictional rows in place and never duplicates history.
function seedTesters(db) {
  const t = nowIso();
  const out = [];
  const ids = {};
  for (const x of TESTERS) {
    let u = db.prepare('SELECT * FROM users WHERE phone = ?').get(x.phone);
    if (u && !u.is_tester) throw new Error('refusing to flag an existing real account as tester: ' + x.phone);
    if (!u) {
      const id = uuid();
      db.prepare('INSERT INTO users (id, phone, full_name, role, status, language, gender, is_tester, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?)')
        .run(id, x.phone, x.full_name, x.role, 'active', x.language, x.gender, 1, t, t);
      u = { id };
    } else {
      db.prepare("UPDATE users SET full_name = ?, role = ?, status = 'active', language = ?, gender = ?, deleted_at = NULL, updated_at = ? WHERE id = ?")
        .run(x.full_name, x.role, x.language, x.gender, t, u.id);
    }
    ids[x.key] = { user_id: u.id };
    if (x.vehicle) {
      let p = db.prepare('SELECT * FROM driver_profiles WHERE user_id = ?').get(u.id);
      if (!p) {
        const pid = uuid();
        db.prepare("INSERT INTO driver_profiles (id, user_id, approval_status, reviewed_at, is_online, current_latitude, current_longitude, city, wilaya, gender_verified, gender_verified_at, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?)")
          .run(pid, u.id, 'approved', t, 0, PLACES[0].lat, PLACES[0].lng, 'Alger', 'Alger', x.gender === 'female' ? 1 : 0, x.gender === 'female' ? t : null, t, t);
        p = { id: pid };
      } else {
        db.prepare("UPDATE driver_profiles SET approval_status = 'approved', rejection_reason = NULL, gender_verified = ?, updated_at = ? WHERE id = ?").run(x.gender === 'female' ? 1 : 0, t, p.id);
      }
      ids[x.key].driver_id = p.id;
      if (!db.prepare('SELECT 1 FROM vehicles WHERE driver_id = ?').get(p.id)) {
        const v = x.vehicle;
        db.prepare('INSERT INTO vehicles (id, driver_id, type, make, model, year, color, plate_number, is_active, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?,?)')
          .run(uuid(), p.id, v.type, v.make, v.model, v.year, v.color, v.plate_number, 1, t, t);
      }
      for (const dt of DOC_TYPES) {
        if (!db.prepare('SELECT 1 FROM documents WHERE driver_id = ? AND type = ?').get(p.id, dt))
          db.prepare("INSERT INTO documents (id, driver_id, type, file_url, status, uploaded_at, reviewed_at) VALUES (?,?,?,?,?,?,?)")
            .run(uuid(), p.id, dt, 'https://tester.invalid/fictional/' + dt + '.jpg', 'approved', t, t);
      }
    } else {
      if (!db.prepare('SELECT 1 FROM addresses WHERE user_id = ?').get(u.id)) {
        db.prepare('INSERT INTO addresses (id, user_id, label, name, address_text, latitude, longitude, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?)')
          .run(uuid(), u.id, 'home', 'Home (fictional)', PLACES[0].t, PLACES[0].lat, PLACES[0].lng, t, t);
        db.prepare('INSERT INTO addresses (id, user_id, label, name, address_text, latitude, longitude, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?)')
          .run(uuid(), u.id, 'work', 'Work (fictional)', PLACES[1].t, PLACES[1].lat, PLACES[1].lng, t, t);
      }
      if (!db.prepare('SELECT 1 FROM emergency_contacts WHERE user_id = ?').get(u.id))
        db.prepare('INSERT INTO emergency_contacts (id, user_id, name, phone, relation, created_at, updated_at) VALUES (?,?,?,?,?,?,?)')
          .run(uuid(), u.id, 'Fictional Contact', '+213555010099', 'family', t, t);
    }
  }
  // Ride history (completed, cash): passenger+driver x2, female passenger+female driver x1 (women-only ride).
  const hist = [
    ['tester-seed:1', 'passenger', 'driver', 0, 1, 650, 5, 0], ['tester-seed:2', 'passenger', 'driver', 1, 2, 900, 4, 0],
    ['tester-seed:3', 'female_passenger', 'female_driver', 3, 0, 700, 5, 1],
  ];
  for (const [key, pk, dk, a, b, fare, stars, fem] of hist) {
    if (db.prepare('SELECT 1 FROM rides WHERE idempotency_key = ?').get(key)) continue;
    const rid = uuid(), tid = uuid(), when = new Date(Date.now() - (hist.findIndex((h) => h[0] === key) + 1) * 86400000).toISOString();
    const rider = ids[pk].user_id, drv = ids[dk].driver_id;
    db.prepare(`INSERT INTO rides (id, rider_id, driver_id, pickup_text, pickup_lat, pickup_lng, dropoff_text, dropoff_lat, dropoff_lng, vehicle_type, status,
      fare_dzd, distance_km, duration_minutes, eta_minutes, payment_method, sync_state, idempotency_key, prefer_female_driver, created_at, updated_at)
      VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)`).run(rid, rider, drv, PLACES[a].t, PLACES[a].lat, PLACES[a].lng, PLACES[b].t, PLACES[b].lat, PLACES[b].lng,
      'car', 'completed', fare, 6.5, 18, 4, 'cash', 'confirmed_online', key, fem, when, when);
    db.prepare("INSERT INTO trips (id, ride_id, rider_id, driver_id, status, completed_at, final_fare_dzd, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?)")
      .run(tid, rid, rider, drv, 'completed', when, fare, when, when);
    db.prepare("INSERT INTO payments (id, reference_type, reference_id, payer_id, amount_dzd, currency, method, status, cash_confirmed_at, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?,?)")
      .run(uuid(), 'ride', rid, rider, fare, 'DZD', 'cash', 'paid', when, when, when);
    db.prepare("INSERT INTO ratings (id, rater_id, target_type, target_id, stars, comment, created_at) VALUES (?,?,?,?,?,?,?)")
      .run(uuid(), rider, 'trip', tid, stars, 'Fictional tester rating', when);
    db.prepare('UPDATE driver_profiles SET total_trips = total_trips + 1 WHERE id = ?').run(drv);
  }
  for (const k of ['passenger', 'female_passenger']) {
    if (!db.prepare("SELECT 1 FROM notifications WHERE user_id = ? AND type = 'tester_welcome'").get(ids[k].user_id))
      db.prepare('INSERT INTO notifications (id, user_id, type, title, body, created_at) VALUES (?,?,?,?,?,?)')
        .run(uuid(), ids[k].user_id, 'tester_welcome', 'Welcome, tester', 'This is a fictional BUBU tester account.', t);
  }
  for (const x of TESTERS) out.push({ key: x.key, phone: x.phone, gender: x.gender, role: x.role, user_id: ids[x.key].user_id, driver_id: ids[x.key].driver_id || null });
  return out;
}

// ---- purge: hard-delete tester users and everything that references them (FK graph, children first).
// Columns that merely POINT AT a tester as reviewer/grantor are nulled instead of cascading into other people's rows.
const NULL_ON_PURGE = new Set(['reviewed_by', 'granted_by', 'updated_by', 'acknowledged_by', 'resolved_by']);
function fkEdges(db) {
  let rows;
  try {
    rows = db.prepare("SELECT c.conrelid::regclass::text AS child, a.attname AS col, c.confrelid::regclass::text AS parent FROM pg_constraint c JOIN pg_attribute a ON a.attrelid = c.conrelid AND a.attnum = ANY(c.conkey) WHERE c.contype = 'f'").all();
    return rows;
  } catch (_) { /* not Postgres */ }
  rows = [];
  for (const { name } of db.prepare("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'").all())
    for (const f of db.prepare('PRAGMA foreign_key_list(' + name + ')').all()) rows.push({ child: name, col: f.from, parent: f.table });
  return rows;
}
function purgeTesters(db) {
  const edges = fkEdges(db);
  const del = (table, where, params, depth) => {
    if (depth > 12) throw new Error('purge: FK depth exceeded at ' + table);
    for (const e of edges.filter((x) => x.parent === table)) {
      const sub = '(SELECT id FROM ' + table + ' WHERE ' + where + ')';
      if (NULL_ON_PURGE.has(e.col)) db.prepare('UPDATE ' + e.child + ' SET ' + e.col + ' = NULL WHERE ' + e.col + ' IN ' + sub).run(...params);
      else del(e.child, e.col + ' IN ' + sub, params, depth + 1);
    }
    db.prepare('DELETE FROM ' + table + ' WHERE ' + where).run(...params);
  };
  const users = db.prepare('SELECT id FROM users WHERE is_tester = 1').all();
  let purged = 0, anonymised = 0;
  for (const u of users) {
    try {
      withTransaction(db, () => del('users', 'id = ?', [u.id], 0));
      purged++;
    } catch (e) {
      // Could not hard-delete (unexpected reference): keep the row but make it unusable and personal-data free.
      db.prepare("UPDATE users SET full_name = 'Deleted Tester', phone = ?, status = 'banned', deleted_at = ?, updated_at = ? WHERE id = ?")
        .run('deleted:' + u.id, nowIso(), nowIso(), u.id);
      anonymised++;
    }
  }
  return { purged, anonymised };
}

module.exports = { TESTER_MODE, TESTER_OTP, TESTERS, isTesterPhone, hasExplicitOtp, seedTesters, purgeTesters, fkEdges };
