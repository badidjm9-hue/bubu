'use strict';
// BUBU driver prepaid wallet (design/WALLET_V3.md, owner decisions 2026-12-15).
//
//  - The passenger pays the driver in CASH (unchanged). BUBU takes a FLAT commission per COMPLETED ride, deducted from the driver's
//    prepaid balance in the same transaction that completes the ride. One deduction per ride id, ever (UNIQUE idempotency key).
//  - Balance = SUM(driver_wallet_ledger.amount_cents). Money is stored as integer hundredths of a dinar so 31.25 DA is exact.
//  - A driver whose balance is below the flat commission cannot go online / accept requests. COMPUTED on read, never a stored flag.
//  - Top-ups are manual (BaridiMob / Flexy + proof), reviewed by staff; approving credits the ledger exactly once.
//
// Pure functions over a db handle (SQLite or the Postgres twin): no HTTP, no globals. server.js wires routes, storage and notifications.
// The flat amount lives in platform_config.commission_flat_dzd and is NEVER put in a driver/passenger response as a field.

const crypto = require('node:crypto');
const C = require('./commission');

const uuid = () => crypto.randomUUID();
const nowIso = () => new Date().toISOString();

const KINDS = ['topup', 'ride_fee', 'refund', 'adjustment'];
const METHODS = ['baridimob', 'flexy'];
const STATUSES = ['pending', 'approved', 'rejected', 'needs_info'];
const OPEN = "('pending','needs_info')";
const REJECT_CODES = C.REJECT_CODES;
const LABEL_KEY = { topup: 'wallet.topup', ride_fee: 'wallet.ride_fee', refund: 'wallet.refund', adjustment: 'wallet.adjustment' };
const DEFAULT_FLAT_CENTS = 3125;
const LOW_RIDES_THRESHOLD = 3; // notify the driver when fewer than this many rides are left

class WalletError extends Error {
  constructor(code, message, status) { super(message); this.code = code; this.status = status || 400; }
}
const err = (code, msg, status) => new WalletError(code, msg, status || 400);

const envInt = (k, d, min, max) => { const v = parseInt(process.env[k] || '', 10); return Number.isFinite(v) && v >= min && v <= max ? v : d; };
const policy = () => ({
  topup_min_dzd: envInt('WALLET_TOPUP_MIN_DZD', 100, 1, 100000),
  topup_max_dzd: envInt('WALLET_TOPUP_MAX_DZD', 100000, 100, 10000000),
  max_open_topups: envInt('WALLET_MAX_OPEN_TOPUPS', 3, 1, 20),
  submit_per_hour: envInt('WALLET_SUBMIT_PER_HOUR', 10, 1, 1000),
  adjust_max_dzd: envInt('WALLET_ADJUST_MAX_DZD', 100000, 1, 10000000),
});

// ---------------------------------------------------------------- money helpers (integer hundredths)
const toCents = (dzd) => Math.round(Number(dzd) * 100);
const fromCents = (c) => Math.round(Number(c)) / 100;
// A client amount must be a finite number with at most 2 decimals; returns integer cents.
function parseAmountCents(v, field) {
  if (typeof v === 'string' && /^\d+(\.\d{1,2})?$/.test(v.trim())) v = Number(v);
  if (typeof v !== 'number' || !Number.isFinite(v)) throw err('bad_amount', (field || 'amount_dzd') + ' must be a number');
  const c = Math.round(v * 100);
  if (Math.abs(c - v * 100) > 1e-6) throw err('bad_amount', (field || 'amount_dzd') + ' has at most 2 decimals');
  return c;
}

// ---------------------------------------------------------------- config
function flatCents(db) {
  const r = db.prepare('SELECT commission_flat_dzd FROM platform_config WHERE id = 1').get();
  const v = r && r.commission_flat_dzd != null ? toCents(r.commission_flat_dzd) : DEFAULT_FLAT_CENTS;
  return v > 0 ? v : DEFAULT_FLAT_CENTS;
}
function defaultPackages() {
  return [{ id: 'pack_20', price_dzd: 625, rides: 20 }, { id: 'pack_40', price_dzd: 1250, rides: 40 }, { id: 'pack_100', price_dzd: 3125, rides: 100 }];
}
function packages(db) {
  const r = db.prepare('SELECT wallet_packages FROM platform_config WHERE id = 1').get();
  let list = null;
  try { list = JSON.parse((r && r.wallet_packages) || 'null'); } catch (_) { list = null; }
  return Array.isArray(list) ? list : defaultPackages();
}
// Validates a staff-edited package list: [{ id, price_dzd, rides }], 0-12 entries, unique ids, price 1..100000 (2 decimals), rides 1..10000.
function validatePackages(list) {
  if (!Array.isArray(list) || list.length > 12) throw err('bad_packages', 'wallet_packages must be a list of at most 12 packages');
  const seen = new Set();
  return list.map((p) => {
    if (!p || typeof p !== 'object') throw err('bad_packages', 'each package must be an object');
    const id = String(p.id == null ? '' : p.id).trim();
    if (!/^[a-z0-9_-]{1,32}$/i.test(id) || seen.has(id)) throw err('bad_packages', 'package id must be 1-32 letters/digits/_/- and unique');
    seen.add(id);
    const price = parseAmountCents(p.price_dzd, 'package.price_dzd');
    const rides = Number(p.rides);
    if (price < 100 || price > 10000000) throw err('bad_packages', 'package.price_dzd must be between 1 and 100000');
    if (!Number.isInteger(rides) || rides < 1 || rides > 10000) throw err('bad_packages', 'package.rides must be an integer 1-10000');
    return { id, price_dzd: fromCents(price), rides };
  });
}

// ---------------------------------------------------------------- balance and block rule
function isTester(db, driverId) {
  return !!db.prepare('SELECT 1 FROM driver_profiles dp JOIN users u ON u.id = dp.user_id WHERE dp.id = ? AND u.is_tester = 1').get(driverId);
}
function balanceCents(db, driverId) {
  return Number(db.prepare('SELECT COALESCE(SUM(amount_cents),0) AS s FROM driver_wallet_ledger WHERE driver_id = ?').get(driverId).s);
}
function pendingTopupCents(db, driverId) {
  return Number(db.prepare("SELECT COALESCE(SUM(amount_cents),0) AS s FROM wallet_topups WHERE driver_id = ? AND status IN " + OPEN).get(driverId).s);
}
function activeTrips(db, driverId) {
  return Number(db.prepare("SELECT COUNT(*) AS c FROM trips WHERE driver_id = ? AND status NOT IN ('completed','cancelled')").get(driverId).c);
}
// COMPUTED on every read. blocked = balance below the flat commission. With { bind: true } (accepting / confirming a ride) the commission of the rides
// the driver is ALREADY carrying (active trips, not completed yet) is reserved first, so the balance can never be driven negative by overlapping trips.
// Tester accounts are exempt, like they are from commission accruals.
function blockState(db, driverId, opts) {
  const flat = flatCents(db), bal = balanceCents(db, driverId);
  const tester = isTester(db, driverId);
  const reserved = opts && opts.bind ? activeTrips(db, driverId) * flat : 0;
  const avail = bal - reserved;
  return { blocked: !tester && avail < flat, balance_cents: bal, available_cents: avail, flat_cents: flat, tester };
}
function ridesLeft(db, driverId) {
  return Math.max(0, Math.floor(balanceCents(db, driverId) / flatCents(db)));
}
// What the driver app gets. The flat commission is deliberately NOT a field: rides_left already says what the app needs.
function summary(db, driverId) {
  const b = blockState(db, driverId);
  return {
    balance_dzd: fromCents(b.balance_cents),
    rides_left: Math.max(0, Math.floor(b.balance_cents / b.flat_cents)),
    blocked: b.blocked,
    blocked_reason: b.blocked ? 'wallet_low' : null,
    pending_topup_dzd: fromCents(pendingTopupCents(db, driverId)),
  };
}

// ---------------------------------------------------------------- ledger
function insertLedger(db, { driverId, kind, amountCents, rideId, topupId, key, actor, at }) {
  if (!KINDS.includes(kind)) throw err('bad_kind', 'unknown ledger kind');
  const id = uuid();
  const r = db.prepare(`INSERT INTO driver_wallet_ledger (id, driver_id, kind, amount_cents, ride_id, topup_id, idempotency_key, created_at, actor)
    VALUES (?,?,?,?,?,?,?,?,?) ON CONFLICT (idempotency_key) DO NOTHING`)
    .run(id, driverId, kind, amountCents, rideId || null, topupId || null, key, at || nowIso(), actor || 'system');
  return r.changes === 1 ? id : null; // null = this key was already applied (idempotent replay)
}

// Flat per-ride deduction. Call INSIDE the transaction that completes the ride. Exactly one row per ride id, ever:
// the idempotency key 'ride_fee:<rideId>' is UNIQUE, and a second call (retry, double completion, concurrent completion) is a no-op.
// Returns { charged, before_cents, after_cents } (charged=false for a replay, a tester account or a missing driver).
function chargeRide(db, { driverProfileId, rideId, at }) {
  if (!driverProfileId || !rideId) return { charged: false };
  if (isTester(db, driverProfileId)) return { charged: false, tester: true };
  const flat = flatCents(db);
  const before = balanceCents(db, driverProfileId);
  const id = insertLedger(db, { driverId: driverProfileId, kind: 'ride_fee', amountCents: -flat, rideId, key: 'ride_fee:' + rideId, actor: 'system', at });
  return { charged: !!id, before_cents: before, after_cents: before - (id ? flat : 0), flat_cents: flat };
}
// 'low' when the balance just fell below LOW_RIDES_THRESHOLD rides, 'empty' when it can no longer cover one ride; null otherwise.
function crossing(charge) {
  if (!charge || !charge.charged) return null;
  const f = charge.flat_cents, left = (c) => Math.floor(c / f);
  if (left(charge.after_cents) < 1 && left(charge.before_cents) >= 1) return 'empty';
  if (left(charge.after_cents) < LOW_RIDES_THRESHOLD && left(charge.before_cents) >= LOW_RIDES_THRESHOLD) return 'low';
  return null;
}

function ledgerPage(db, driverId, { cursor, limit }) {
  const n = Math.min(100, Math.max(1, parseInt(limit, 10) || 30));
  let where = 'driver_id = ?'; const args = [driverId];
  if (cursor) {
    let c = null;
    try { c = JSON.parse(Buffer.from(String(cursor), 'base64url').toString('utf8')); } catch (_) { c = null; }
    if (!c || typeof c.t !== 'string' || typeof c.i !== 'string') throw err('bad_cursor', 'cursor is not valid');
    where += ' AND (created_at < ? OR (created_at = ? AND id < ?))'; args.push(c.t, c.t, c.i);
  }
  const rows = db.prepare('SELECT * FROM driver_wallet_ledger WHERE ' + where + ' ORDER BY created_at DESC, id DESC LIMIT ?').all(...args, n + 1);
  const page = rows.slice(0, n);
  const last = page[page.length - 1];
  return {
    data: page.map(ledgerLine),
    next_cursor: rows.length > n && last ? Buffer.from(JSON.stringify({ t: last.created_at, i: last.id }), 'utf8').toString('base64url') : null,
  };
}
const ledgerLine = (r) => ({ id: r.id, kind: r.kind, amount_dzd: fromCents(r.amount_cents), created_at: r.created_at, label_key: LABEL_KEY[r.kind] || 'wallet.adjustment' });

// ---------------------------------------------------------------- top-up instructions
const STEP_KEYS = ['wallet.step.pay_outside_app', 'wallet.step.note_your_name', 'wallet.step.photo_of_receipt', 'wallet.step.upload_with_receipt_number', 'wallet.step.wait_for_review'];
function instructions(db) {
  const info = C.globalConfig(db).payment_info;
  const methods = METHODS.map((m) => {
    const i = C.paymentInstructions(info, m);
    if (!i.enabled) return { method: m, enabled: false, requires_proof: true };
    const id = m === 'flexy' ? i.number : i.rip;
    return { method: m, ...i, copy_text: (m === 'flexy' ? 'Flexy ' : 'BaridiMob RIP ') + id + (i.holder ? ' - ' + i.holder : '') };
  });
  const p = policy();
  return { methods, steps: STEP_KEYS, min_amount_dzd: p.topup_min_dzd, max_amount_dzd: p.topup_max_dzd };
}

// ---------------------------------------------------------------- top-up submission
const refNorm = (ref) => String(ref).toUpperCase().replace(/[^A-Z0-9]/g, '');
// Reference + proof rules, shared by a new submission and by a needs_info reply (excludeId = the top-up being answered).
function checkReferenceAndProof(db, { driverId, method, reference, proof, excludeId, requireProof }) {
  const ref = String(reference == null ? '' : reference).trim();
  if (!ref) throw err('reference_required', 'the operator receipt / transaction number is required');
  const norm = refNorm(ref);
  if (!C.REFERENCE_RE.test(ref) || norm.length < 3) throw err('bad_reference', 'reference must be 4-40 characters with at least 3 letters or digits (allowed: space . _ / -)');
  if (requireProof && !(proof && (proof.hash || proof.url))) throw err('proof_required', 'a payment proof file is required for ' + method);
  const ex = excludeId || '';
  const flags = [];
  if (db.prepare('SELECT id FROM wallet_topups WHERE driver_id = ? AND method = ? AND status IN (\'pending\',\'approved\',\'needs_info\') AND id <> ? AND reference_norm = ? LIMIT 1').get(driverId, method, ex, norm))
    throw err('duplicate_reference', 'you already submitted a top-up with this receipt number', 409);
  if (db.prepare('SELECT id FROM wallet_topups WHERE driver_id <> ? AND method = ? AND reference_norm = ? LIMIT 1').get(driverId, method, norm)) flags.push('duplicate_reference_other_driver');
  if (proof && proof.hash) {
    if (db.prepare('SELECT id FROM wallet_topups WHERE driver_id = ? AND proof_hash = ? AND status IN (\'pending\',\'approved\',\'needs_info\') AND id <> ? LIMIT 1').get(driverId, proof.hash, ex))
      throw err('duplicate_proof', 'this proof file was already used for another top-up', 409);
    if (db.prepare('SELECT id FROM wallet_topups WHERE driver_id <> ? AND proof_hash = ? LIMIT 1').get(driverId, proof.hash)) flags.push('duplicate_proof_other_driver');
  } else if (proof && proof.url) flags.push('proof_url_unverified');
  return { ref, norm, flags };
}

// Every rule except the insert. The route runs this BEFORE storing the file (no orphan blobs); submitTopup runs it again at insert time.
function checkTopup(db, o) {
  if (!METHODS.includes(o.method)) throw err('bad_method', 'method must be one of ' + METHODS.join(', '));
  const info = C.paymentInstructions(C.globalConfig(db).payment_info, o.method);
  if (!info.enabled) throw err('method_unavailable', o.method + ' top-up is not available right now', 409);
  const p = policy();
  let cents;
  let pkg = null;
  if (o.packageId !== undefined && o.packageId !== null && o.packageId !== '') {
    pkg = packages(db).find((x) => x.id === String(o.packageId));
    if (!pkg) throw err('bad_package', 'unknown package_id');
    cents = toCents(pkg.price_dzd);
    if (o.amountDzd !== undefined && o.amountDzd !== null && o.amountDzd !== '' && parseAmountCents(o.amountDzd) !== cents) throw err('amount_mismatch', 'amount_dzd does not match the package price');
  } else {
    if (o.amountDzd === undefined || o.amountDzd === null || o.amountDzd === '') throw err('bad_amount', 'amount_dzd (or package_id) is required');
    cents = parseAmountCents(o.amountDzd);
  }
  if (cents < p.topup_min_dzd * 100 || cents > p.topup_max_dzd * 100) throw err('bad_amount', 'amount_dzd must be between ' + p.topup_min_dzd + ' and ' + p.topup_max_dzd);
  const open = db.prepare('SELECT COUNT(*) AS n FROM wallet_topups WHERE driver_id = ? AND status IN ' + OPEN).get(o.driverProfileId).n;
  if (open >= p.max_open_topups) throw err('too_many_pending', 'at most ' + p.max_open_topups + ' top-ups can wait for review', 409);
  const rp = checkReferenceAndProof(db, { driverId: o.driverProfileId, method: o.method, reference: o.reference, proof: o.proof, requireProof: true });
  return { cents, pkg, ...rp };
}
// proof = { storageKey, url, hash, mime, size } (hash = SHA-256 hex of the uploaded file; url-only proofs are flagged).
function submitTopup(db, o) {
  const v = checkTopup(db, o);
  const id = uuid(), t = nowIso(), proof = o.proof || {};
  db.prepare(`INSERT INTO wallet_topups (id, driver_id, method, amount_cents, package_id, reference, reference_norm, proof_url, proof_storage_key, proof_hash, proof_mime, proof_size,
    flags, status, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)`)
    .run(id, o.driverProfileId, o.method, v.cents, v.pkg ? v.pkg.id : null, v.ref, v.norm, proof.url || null, proof.storageKey || null, proof.hash || null, proof.mime || null, proof.size || null,
      v.flags.length ? JSON.stringify(v.flags) : null, 'pending', t, t);
  return get(db, id);
}
const get = (db, id) => db.prepare('SELECT * FROM wallet_topups WHERE id = ?').get(id);

// Driver answers a needs_info question: message and/or a new proof, back to 'pending'.
function checkRespond(db, { topupId, driverProfileId, message, reference, proof }) {
  const p = get(db, topupId);
  if (!p || p.driver_id !== driverProfileId) throw err('not_found', 'Top-up not found', 404);
  if (p.status !== 'needs_info') throw err('not_needs_info', 'staff did not ask this top-up for more information', 409);
  const msg = String(message == null ? '' : message).trim();
  if (msg.length > 500) throw err('message_too_long', 'message must be at most 500 characters');
  if (!msg && !(proof && (proof.hash || proof.url))) throw err('message_required', 'send a message and/or a new proof');
  if (proof && proof.hash && proof.hash === p.proof_hash) throw err('duplicate_proof', 'this is the same file you already sent: send a different proof or just a message', 409);
  const newRef = reference !== undefined && reference !== null && String(reference).trim() !== '';
  const rp = checkReferenceAndProof(db, { driverId: driverProfileId, method: p.method, reference: newRef ? reference : p.reference, proof, excludeId: p.id, requireProof: false });
  return { p, msg, ...rp };
}
function respond(db, o) {
  const v = checkRespond(db, o);
  const t = nowIso(), proof = o.proof || {};
  const flags = [...new Set([...parseFlags(v.p), ...v.flags])];
  const r = db.prepare(`UPDATE wallet_topups SET status = 'pending', info_question = NULL, driver_message = ?, updated_at = ?, flags = ?, reference = ?, reference_norm = ?,
    proof_url = COALESCE(?, proof_url), proof_storage_key = COALESCE(?, proof_storage_key), proof_hash = COALESCE(?, proof_hash), proof_mime = COALESCE(?, proof_mime), proof_size = COALESCE(?, proof_size)
    WHERE id = ? AND status = 'needs_info'`)
    .run(v.msg || null, t, flags.length ? JSON.stringify(flags) : null, v.ref, v.norm, proof.url || null, proof.storageKey || null, proof.hash || null, proof.mime || null, proof.size || null, v.p.id);
  if (r.changes !== 1) throw err('not_needs_info', 'staff did not ask this top-up for more information', 409);
  return get(db, v.p.id);
}
function parseFlags(p) { try { return p && p.flags ? JSON.parse(p.flags) : []; } catch (_) { return []; } }

// ---------------------------------------------------------------- staff review
// Approve credits the ledger EXACTLY ONCE: the status flip is conditional (WHERE status is open) and the ledger key 'topup:<id>' is UNIQUE.
// Everything commits in ONE transaction (`tx` = db.js withTransaction, passed in so this file stays free of db.js).
function review(db, tx, { topupId, reviewerId, action, reasonCode, reason, question, note }) {
  const p = get(db, topupId);
  if (!p) throw err('not_found', 'Top-up not found', 404);
  if (!['pending', 'needs_info'].includes(p.status)) throw err('already_reviewed', 'Top-up is already ' + p.status, 409);
  const t = nowIso();
  if (action === 'needs_info') {
    if (p.status === 'needs_info') throw err('already_needs_info', 'a question is already waiting for the driver', 409);
    const q = String(question == null ? '' : question).trim();
    if (q.length < 3 || q.length > 500) throw err('question_required', 'question must be 3-500 characters');
    const r = db.prepare("UPDATE wallet_topups SET status = 'needs_info', info_question = ?, reviewed_by = ?, updated_at = ? WHERE id = ? AND status = 'pending'").run(q, reviewerId || null, t, p.id);
    if (r.changes !== 1) throw err('already_reviewed', 'Top-up changed state, reload it', 409);
    return { topup: get(db, p.id), unblocked: false };
  }
  let code = null, text = null;
  if (action === 'reject') {
    const rc = reasonCode === undefined || reasonCode === null || reasonCode === '' ? null : String(reasonCode);
    if (rc && !REJECT_CODES.includes(rc)) throw err('bad_reason_code', 'reason_code must be one of ' + REJECT_CODES.join(', '));
    const free = reason && String(reason).trim() ? String(reason).trim().slice(0, 500) : '';
    if (!rc && !free) throw err('reason_required', 'a rejection reason is required (reason_code and/or reason)');
    code = rc || 'other'; text = free || C.REASON_LABEL.en[code];
  } else if (action !== 'approve') throw err('bad_action', 'unknown action');
  return tx(db, () => {
    const wasBlocked = blockState(db, p.driver_id).blocked;
    const r = db.prepare('UPDATE wallet_topups SET status = ?, rejection_reason = ?, rejection_code = ?, review_note = ?, reviewed_by = ?, reviewed_at = ?, updated_at = ? WHERE id = ? AND status IN ' + OPEN)
      .run(action === 'approve' ? 'approved' : 'rejected', text, code, note ? String(note).trim().slice(0, 1000) : null, reviewerId || null, t, t, p.id);
    if (r.changes !== 1) throw err('already_reviewed', 'Top-up was reviewed by someone else', 409);
    if (action === 'approve') insertLedger(db, { driverId: p.driver_id, kind: 'topup', amountCents: p.amount_cents, topupId: p.id, key: 'topup:' + p.id, actor: 'staff:' + (reviewerId || ''), at: t });
    const nowBlocked = blockState(db, p.driver_id).blocked;
    return { topup: get(db, p.id), unblocked: action === 'approve' && wasBlocked && !nowBlocked };
  });
}

// Staff correction (kind adjustment | refund). Signed amount, bounded; the balance can never be pushed below zero. Idempotent per key.
function adjust(db, tx, { driverProfileId, kind, amountDzd, key, reviewerId, rideId }) {
  if (!['adjustment', 'refund'].includes(kind)) throw err('bad_kind', 'kind must be adjustment or refund');
  const cents = parseAmountCents(amountDzd);
  const max = policy().adjust_max_dzd * 100;
  if (cents === 0 || Math.abs(cents) > max) throw err('bad_amount', 'amount_dzd must be non-zero and at most ' + policy().adjust_max_dzd + ' in absolute value');
  if (!/^[A-Za-z0-9:_.-]{8,80}$/.test(String(key || ''))) throw err('bad_key', 'an idempotency key of 8-80 characters is required');
  if (!db.prepare('SELECT 1 FROM driver_profiles WHERE id = ?').get(driverProfileId)) throw err('not_found', 'Driver not found', 404);
  if (kind === 'refund' && cents < 0) throw err('bad_amount', 'a refund must be positive');
  return tx(db, () => {
    const full = 'adj:' + driverProfileId + ':' + key;
    const prior = db.prepare('SELECT id FROM driver_wallet_ledger WHERE idempotency_key = ?').get(full);
    if (prior) return { applied: false, id: prior.id };
    // never below zero, and never below the fee of the rides the driver is carrying right now
    const floor = cents < 0 ? activeTrips(db, driverProfileId) * flatCents(db) : 0;
    if (balanceCents(db, driverProfileId) + cents < floor) throw err('would_go_negative', 'this adjustment would make the balance negative', 409);
    const id = insertLedger(db, { driverId: driverProfileId, kind, amountCents: cents, rideId, key: full, actor: 'staff:' + (reviewerId || '') });
    return { applied: !!id, id };
  });
}

// ---------------------------------------------------------------- shapes
const topupOut = (p) => ({
  id: p.id, method: p.method, amount_dzd: fromCents(p.amount_cents), package_id: p.package_id || null, reference: p.reference, status: p.status,
  needs_info_question: p.status === 'needs_info' ? p.info_question || null : null,
  rejection_code: p.rejection_code || null, rejection_reason: p.status === 'rejected' ? p.rejection_reason || null : null,
  has_proof: !!(p.proof_storage_key || p.proof_url || p.proof_hash), created_at: p.created_at, updated_at: p.updated_at, reviewed_at: p.reviewed_at || null,
});
const topupStaffOut = (p) => ({ ...topupOut(p), driver_id: p.driver_id, flags: parseFlags(p), proof_hash: p.proof_hash || null, proof_mime: p.proof_mime || null, proof_size: p.proof_size || null,
  driver_message: p.driver_message || null, review_note: p.review_note || null, reviewed_by: p.reviewed_by || null });
function listForDriver(db, driverId, { limit, offset }) {
  const total = db.prepare('SELECT COUNT(*) AS c FROM wallet_topups WHERE driver_id = ?').get(driverId).c;
  const rows = db.prepare('SELECT * FROM wallet_topups WHERE driver_id = ? ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?').all(driverId, limit, offset);
  return { rows, total };
}
function listForStaff(db, q, { limit, offset }) {
  const where = [], args = [];
  if (q.status) {
    if (!STATUSES.includes(String(q.status))) throw err('bad_status', 'status must be one of ' + STATUSES.join(', '));
    where.push('status = ?'); args.push(String(q.status));
  }
  if (q.driver_id) { where.push('driver_id = ?'); args.push(String(q.driver_id)); }
  if (q.method) { if (!METHODS.includes(String(q.method))) throw err('bad_method', 'method must be one of ' + METHODS.join(', ')); where.push('method = ?'); args.push(String(q.method)); }
  const w = where.length ? ' WHERE ' + where.join(' AND ') : '';
  const total = db.prepare('SELECT COUNT(*) AS c FROM wallet_topups' + w).get(...args).c;
  const rows = db.prepare('SELECT * FROM wallet_topups' + w + " ORDER BY CASE WHEN status IN ('pending','needs_info') THEN 0 ELSE 1 END, created_at ASC, id ASC LIMIT ? OFFSET ?").all(...args, limit, offset);
  return { rows, total };
}

// ---------------------------------------------------------------- notification texts (merged into the proactive-notification service by sched.js)
// None of them states the per-ride amount: balance and rides left only.
const T = (en, fr, ar) => ({ en, fr, ar, dz: ar });
const NOTIFY_TPL = {
  wallet_topup_approved: T(['Top-up approved', 'Your top-up of {amount} DZD was added. You can receive requests ({rides} rides left).'], ['Recharge validée', 'Votre recharge de {amount} DZD a été ajoutée. Vous pouvez recevoir des demandes ({rides} courses restantes).'], ['تمت الموافقة على الشحن', 'تمت إضافة {amount} دج إلى رصيدك. يمكنك استقبال الطلبات (متبقي {rides} رحلة).']),
  wallet_topup_rejected: T(['Top-up rejected', 'Your top-up of {amount} DZD was rejected. Reason: {reason}. You can send a new one with a clear proof.'], ['Recharge refusée', 'Votre recharge de {amount} DZD a été refusée. Motif : {reason}. Vous pouvez en envoyer une nouvelle avec une preuve claire.'], ['تم رفض الشحن', 'تم رفض شحن {amount} دج. السبب: {reason}. يمكنك إرسال طلب جديد مع إثبات واضح.']),
  wallet_topup_needs_info: T(['Question about your top-up', 'Staff asked: "{question}". Answer in the app or the top-up will not be processed.'], ['Question sur votre recharge', 'L’équipe demande : « {question} ». Répondez dans l’application, sinon la recharge ne sera pas traitée.'], ['سؤال حول شحنك', 'سأل الفريق: «{question}». أجب في التطبيق وإلا لن تتم معالجة الشحن.']),
  wallet_low: T(['Balance running low', 'You have {rides} rides left. Top up your balance to keep receiving requests.'], ['Solde bientôt épuisé', 'Il vous reste {rides} courses. Rechargez votre solde pour continuer à recevoir des demandes.'], ['رصيدك على وشك النفاد', 'متبقي لديك {rides} رحلات. اشحن رصيدك لمواصلة استقبال الطلبات.']),
  wallet_empty: T(['Top up to receive requests', 'Your balance is too low to receive requests. Top up your account to go online again.'], ['Rechargez pour recevoir des courses', 'Votre solde est trop bas pour recevoir des demandes. Rechargez votre compte pour repasser en ligne.'], ['اشحن لاستقبال الطلبات', 'رصيدك غير كافٍ لاستقبال الطلبات. اشحن حسابك لتعود متصلاً.']),
};
const NOTIFY_PRIORITY = { wallet_topup_approved: 'high', wallet_topup_rejected: 'high', wallet_topup_needs_info: 'high', wallet_low: 'high', wallet_empty: 'high' };

module.exports = {
  WalletError, KINDS, METHODS, STATUSES, REJECT_CODES, LOW_RIDES_THRESHOLD, policy, toCents, fromCents, parseAmountCents,
  flatCents, packages, defaultPackages, validatePackages, balanceCents, pendingTopupCents, blockState, ridesLeft, summary,
  chargeRide, crossing, insertLedger, ledgerPage, instructions, checkTopup, submitTopup, checkRespond, respond, review, adjust, get,
  topupOut, topupStaffOut, listForDriver, listForStaff, NOTIFY_TPL, NOTIFY_PRIORITY, uuid, nowIso,
};
