'use strict';
// BUBU weekly commission engine (2026-12-02).
//
// Business model (owner-approved):
//  - The passenger pays the driver in CASH. That does not change.
//  - The platform's share is ACCRUED per completed job (ride / parcel / goods
//    delivery / food-order delivery fee) at the driver's effective rate
//    (per-driver override, else the global rate), snapshotted on the accrual.
//  - Every week the accruals of the previous week are rolled into ONE
//    settlement per driver. The driver pays it via Flexy / BaridiMob / Chargily
//    and uploads proof; staff approve or reject each payment.
//  - A settlement not fully paid after its due date (week end + grace days)
//    becomes `overdue`; a driver with an overdue balance is BLOCKED from going
//    online and from accepting any work. Approving enough payments unblocks
//    the driver automatically (the block is computed, never a stored flag, so
//    it can not get stuck).
//  - SUPERSEDED FOR RIDES (2026-12-15, design/WALLET_V3.md): rides now pay a FLAT fee from a prepaid
//    wallet (wallet.js). This engine is kept, with all its tables and data, for the switched-off
//    parcel / goods / food paths and for the old settlements; no ride is accrued or blocked by it.
//
// Pure functions over a node:sqlite handle: no HTTP, no globals. server.js wires
// the routes and notifications.

const crypto = require('node:crypto');

const uuid = () => crypto.randomUUID();
const nowIso = () => new Date().toISOString();
const round2 = (n) => Math.round(Number(n) * 100) / 100;

const HOUR = 3600000;
const DAY = 24 * HOUR;
// Algeria is UTC+1 all year (no DST). Weeks run Monday 00:00 → next Monday
// 00:00 in Algiers local time, stored as UTC instants.
const TZ_OFFSET_MS = 1 * HOUR;
const EPS = 0.005;

const METHODS = ['flexy', 'baridimob', 'chargily'];
const SOURCE_TYPES = ['ride', 'parcel', 'goods_delivery', 'food_order'];
// Manual-flow V2 (design/COMMISSION_PAYMENTS_V2.md): the methods the driver pays OUTSIDE the app and proves with a file.
const MANUAL_METHODS = ['flexy', 'baridimob'];
const REJECT_CODES = ['proof_unreadable', 'amount_mismatch', 'reference_not_found', 'wrong_recipient', 'duplicate_proof', 'suspected_fraud', 'other'];
const REFERENCE_RE = /^[A-Za-z0-9][A-Za-z0-9 ._\/-]{3,39}$/;
// Policy constants (env, documented in .env.example). Read on every call so a test or an operator change needs no restart of the module.
const envInt = (k, d, min, max) => { const v = parseInt(process.env[k] || '', 10); return Number.isFinite(v) && v >= min && v <= max ? v : d; };
const policy = () => ({
  max_pending_per_settlement: envInt('COMMISSION_MAX_PENDING_PER_SETTLEMENT', 3, 1, 20),
  submit_per_hour: envInt('COMMISSION_SUBMIT_PER_HOUR', 10, 1, 1000),
  needs_info_expiry_days: envInt('COMMISSION_NEEDS_INFO_EXPIRY_DAYS', 5, 1, 60),
  reminder_days_before: envInt('COMMISSION_REMINDER_DAYS_BEFORE', 2, 1, 14),
  review_sla_hours: envInt('COMMISSION_REVIEW_SLA_HOURS', 24, 1, 720),
});

class CommissionError extends Error {
  constructor(code, message, status) { super(message); this.code = code; this.status = status || 400; }
}

// ---------------------------------------------------------------- time
function weekStartOf(date) {
  const local = new Date(new Date(date).getTime() + TZ_OFFSET_MS);
  const dow = (local.getUTCDay() + 6) % 7; // Monday = 0
  const startLocal = Date.UTC(local.getUTCFullYear(), local.getUTCMonth(), local.getUTCDate()) - dow * DAY;
  return new Date(startLocal - TZ_OFFSET_MS);
}
function weekEndOf(weekStart) { return new Date(new Date(weekStart).getTime() + 7 * DAY); }
// Algiers display time: same instant, +01:00 (no DST).
const pad2 = (n) => String(n).padStart(2, '0');
function toLocal(iso) {
  if (!iso) return null;
  const t = new Date(iso).getTime();
  if (!Number.isFinite(t)) return null;
  const l = new Date(t + TZ_OFFSET_MS);
  return l.getUTCFullYear() + '-' + pad2(l.getUTCMonth() + 1) + '-' + pad2(l.getUTCDate()) + 'T' + pad2(l.getUTCHours()) + ':' + pad2(l.getUTCMinutes()) + ':' + pad2(l.getUTCSeconds()) + '+01:00';
}
const localDate = (iso) => { const l = toLocal(iso); return l ? l.slice(0, 10) : null; };
// Algiers calendar date YYYY-MM-DD -> UTC instant of its local midnight.
function localDateStartMs(d) { const m = /^(\d{4})-(\d{2})-(\d{2})$/.exec(String(d || '')); return m ? Date.UTC(+m[1], +m[2] - 1, +m[3]) - TZ_OFFSET_MS : NaN; }
function isoWeekLabel(weekStartIso) {
  const l = new Date(new Date(weekStartIso).getTime() + TZ_OFFSET_MS); // local Monday
  const thu = new Date(Date.UTC(l.getUTCFullYear(), l.getUTCMonth(), l.getUTCDate() + 3));
  const jan1 = Date.UTC(thu.getUTCFullYear(), 0, 1);
  return thu.getUTCFullYear() + 'W' + pad2(Math.floor((thu.getTime() - jan1) / (7 * DAY)) + 1);
}
// What the driver writes in the transfer note. Deterministic and not secret (8 hex of the driver profile id + ISO week).
function referenceCode(s) { return 'BUBU-' + String(s.driver_id).replace(/-/g, '').slice(0, 8).toUpperCase() + '-' + isoWeekLabel(s.week_start); }

// ---------------------------------------------------------------- config / rate
function globalConfig(db) {
  const r = db.prepare('SELECT commission_rate, commission_grace_days, commission_payment_info FROM platform_config WHERE id = 1').get();
  let info = {};
  try { info = JSON.parse((r && r.commission_payment_info) || '{}'); } catch (_) { info = {}; }
  return {
    rate: r ? r.commission_rate : 0.15,
    grace_days: r && r.commission_grace_days != null ? r.commission_grace_days : 3,
    payment_info: info,
  };
}
function effectiveRate(db, driverProfileId) {
  const p = db.prepare('SELECT commission_rate_override FROM driver_profiles WHERE id = ?').get(driverProfileId);
  if (p && p.commission_rate_override != null) return p.commission_rate_override;
  return globalConfig(db).rate;
}
function validateRate(rate) {
  const v = Number(rate);
  if (!Number.isFinite(v) || v < 0 || v > 0.5) throw new CommissionError('bad_rate', 'commission rate must be between 0 and 0.5 (0%–50%)', 400);
  return v;
}

function setGlobalRate(db, { rate, by, note }) {
  const v = validateRate(rate);
  const old = db.prepare('SELECT commission_rate FROM platform_config WHERE id = 1').get();
  const t = nowIso();
  db.prepare('UPDATE platform_config SET commission_rate = ?, updated_at = ?, updated_by = ? WHERE id = 1').run(v, t, by || null);
  db.prepare('INSERT INTO commission_rate_history (id, scope, driver_id, old_rate, new_rate, changed_by, note, changed_at) VALUES (?,?,?,?,?,?,?,?)')
    .run(uuid(), 'global', null, old ? old.commission_rate : null, v, by || null, note || null, t);
  return v;
}
// rate = null clears the override (driver follows the global rate again).
function setDriverRate(db, { driverProfileId, rate, by, note }) {
  const p = db.prepare('SELECT id, commission_rate_override FROM driver_profiles WHERE id = ?').get(driverProfileId);
  if (!p) throw new CommissionError('not_found', 'Driver not found', 404);
  const v = rate === null || rate === undefined ? null : validateRate(rate);
  const t = nowIso();
  db.prepare('UPDATE driver_profiles SET commission_rate_override = ?, updated_at = ? WHERE id = ?').run(v, t, p.id);
  db.prepare('INSERT INTO commission_rate_history (id, scope, driver_id, old_rate, new_rate, changed_by, note, changed_at) VALUES (?,?,?,?,?,?,?,?)')
    .run(uuid(), 'driver', p.id, p.commission_rate_override, v, by || null, note || null, t);
  return v;
}
function rateHistory(db, { driverProfileId, limit } = {}) {
  const lim = Math.min(Number(limit) || 100, 500);
  if (driverProfileId) return db.prepare('SELECT * FROM commission_rate_history WHERE driver_id = ? ORDER BY changed_at DESC LIMIT ?').all(driverProfileId, lim);
  return db.prepare('SELECT * FROM commission_rate_history ORDER BY changed_at DESC LIMIT ?').all(lim);
}

// ---------------------------------------------------------------- accrual
// Idempotent per job: UNIQUE(source_type, source_id). Call inside the same
// transaction that marks the job completed.
function accrueCommission(db, { driverProfileId, sourceType, sourceId, grossDzd, at }) {
  if (!SOURCE_TYPES.includes(sourceType)) throw new CommissionError('bad_source', 'unknown source type ' + sourceType, 400);
  const gross = round2(grossDzd);
  if (!driverProfileId || !(gross >= 0)) return null;
  // Tester accounts (is_tester) never accrue real commission.
  if (db.prepare('SELECT 1 FROM driver_profiles dp JOIN users u ON u.id = dp.user_id WHERE dp.id = ? AND u.is_tester = 1').get(driverProfileId)) return null;
  const existing = db.prepare('SELECT * FROM commission_accruals WHERE source_type = ? AND source_id = ?').get(sourceType, sourceId);
  if (existing) return existing;
  const rate = effectiveRate(db, driverProfileId);
  const commission = round2(gross * rate);
  const id = uuid();
  db.prepare('INSERT INTO commission_accruals (id, driver_id, source_type, source_id, gross_dzd, rate, commission_dzd, status, created_at) VALUES (?,?,?,?,?,?,?,?,?)')
    .run(id, driverProfileId, sourceType, sourceId, gross, rate, commission, 'accrued', at || nowIso());
  return db.prepare('SELECT * FROM commission_accruals WHERE id = ?').get(id);
}
// Used when a completed job is later refunded/reversed by staff.
function reverseAccrual(db, { sourceType, sourceId }) {
  const a = db.prepare('SELECT * FROM commission_accruals WHERE source_type = ? AND source_id = ?').get(sourceType, sourceId);
  if (!a || a.status === 'reversed') return null;
  db.prepare("UPDATE commission_accruals SET status = 'reversed' WHERE id = ?").run(a.id);
  if (a.settlement_id) recomputeSettlement(db, a.settlement_id);
  return a;
}

// ---------------------------------------------------------------- settlements
function recomputeSettlement(db, settlementId, now) {
  const s = db.prepare('SELECT * FROM commission_settlements WHERE id = ?').get(settlementId);
  if (!s) return null;
  const due = round2(db.prepare("SELECT COALESCE(SUM(commission_dzd),0) AS d FROM commission_accruals WHERE settlement_id = ? AND status = 'accrued'").get(s.id).d);
  const paid = round2(db.prepare("SELECT COALESCE(SUM(amount_dzd),0) AS p FROM commission_payments WHERE settlement_id = ? AND status = 'approved'").get(s.id).p);
  let status = s.status;
  if (status !== 'waived') {
    const nowMs = (now ? new Date(now) : new Date()).getTime();
    if (paid + EPS >= due) status = 'paid';
    else if (new Date(s.due_date).getTime() < nowMs) status = 'overdue';
    else status = paid > EPS ? 'partially_paid' : 'due';
  }
  db.prepare('UPDATE commission_settlements SET due_dzd = ?, paid_dzd = ?, status = ?, updated_at = ? WHERE id = ?').run(due, paid, status, nowIso(), s.id);
  return db.prepare('SELECT * FROM commission_settlements WHERE id = ?').get(s.id);
}

// Rolls every completed week into settlements and refreshes overdue state.
// Safe to call any time and as often as needed (idempotent). `now` is
// injectable so tests can move the clock.
function rollSettlements(db, now) {
  const nowD = now ? new Date(now) : new Date();
  const currentWeekStart = weekStartOf(nowD);
  const grace = globalConfig(db).grace_days;
  const summary = { settlements_created: 0, accruals_attached: 0, marked_overdue: 0, drivers_blocked: 0, drivers_forced_offline: 0 };
  db.exec('BEGIN IMMEDIATE');
  try {
    const pending = db.prepare('SELECT * FROM commission_accruals WHERE settlement_id IS NULL AND created_at < ? ORDER BY created_at').all(currentWeekStart.toISOString());
    for (const a of pending) {
      const ws = weekStartOf(a.created_at);
      const we = weekEndOf(ws);
      let s = db.prepare('SELECT * FROM commission_settlements WHERE driver_id = ? AND week_start = ?').get(a.driver_id, ws.toISOString());
      if (!s) {
        const sid = uuid();
        const dueDate = new Date(we.getTime() + grace * DAY).toISOString();
        const t = nowIso();
        db.prepare("INSERT INTO commission_settlements (id, driver_id, week_start, week_end, due_dzd, paid_dzd, status, due_date, created_at, updated_at) VALUES (?,?,?,?,0,0,'due',?,?,?)")
          .run(sid, a.driver_id, ws.toISOString(), we.toISOString(), dueDate, t, t);
        s = db.prepare('SELECT * FROM commission_settlements WHERE id = ?').get(sid);
        summary.settlements_created++;
      }
      db.prepare('UPDATE commission_accruals SET settlement_id = ? WHERE id = ?').run(s.id, a.id);
      summary.accruals_attached++;
    }
    const touched = db.prepare("SELECT id, status FROM commission_settlements WHERE status IN ('due','partially_paid','overdue')").all();
    for (const row of touched) {
      const before = row.status;
      const after = recomputeSettlement(db, row.id, nowD);
      if (after && before !== 'overdue' && after.status === 'overdue') summary.marked_overdue++;
    }
    // Force blocked drivers offline. Wallet V3 (2026-12-15): the weekly settlement no longer blocks RIDE drivers (their block is the prepaid wallet),
    // so only couriers (parcels / food, switched off) are still taken offline here. Settlements of ride drivers stay in the database, untouched.
    const blocked = db.prepare(`SELECT DISTINCT driver_id FROM commission_settlements
      WHERE status = 'overdue' AND (due_dzd - paid_dzd) > ?`).all(EPS);
    summary.drivers_blocked = blocked.length;
    for (const b of blocked) {
      const r = db.prepare("UPDATE driver_profiles SET is_online = 0, updated_at = ? WHERE id = ? AND is_online = 1 AND user_id IN (SELECT id FROM users WHERE role = 'courier')").run(nowIso(), b.driver_id);
      summary.drivers_forced_offline += r.changes;
    }
    db.exec('COMMIT');
  } catch (e) { try { db.exec('ROLLBACK'); } catch (_) { /* ignore */ } throw e; }
  return summary;
}

// ---------------------------------------------------------------- block state
function blockState(db, driverProfileId) {
  const rows = db.prepare(`SELECT id, due_dzd, paid_dzd, due_date, week_start FROM commission_settlements
    WHERE driver_id = ? AND status = 'overdue' AND (due_dzd - paid_dzd) > ? ORDER BY due_date`).all(driverProfileId, EPS);
  if (!rows.length) return { blocked: false, overdue_dzd: 0, oldest_due_date: null, settlement_ids: [] };
  return {
    blocked: true,
    overdue_dzd: round2(rows.reduce((n, r) => n + (r.due_dzd - r.paid_dzd), 0)),
    oldest_due_date: rows[0].due_date,
    settlement_ids: rows.map((r) => r.id),
  };
}

// ---------------------------------------------------------------- driver views
function outstandingOf(s) { return round2(Math.max(0, s.due_dzd - s.paid_dzd)); }

function driverSummary(db, driverProfileId, now) {
  rollSettlements(db, now);
  const nowD = now ? new Date(now) : new Date();
  const cfg = globalConfig(db);
  const ws = weekStartOf(nowD);
  const cur = db.prepare("SELECT COALESCE(SUM(commission_dzd),0) AS c, COUNT(*) AS n, COALESCE(SUM(gross_dzd),0) AS g FROM commission_accruals WHERE driver_id = ? AND settlement_id IS NULL AND status = 'accrued'").get(driverProfileId);
  const open = db.prepare("SELECT * FROM commission_settlements WHERE driver_id = ? AND status NOT IN ('paid','waived') ORDER BY due_date").all(driverProfileId);
  const totals = db.prepare("SELECT COALESCE(SUM(due_dzd),0) AS d, COALESCE(SUM(paid_dzd),0) AS p FROM commission_settlements WHERE driver_id = ? AND status != 'waived'").get(driverProfileId);
  const pending = db.prepare("SELECT COALESCE(SUM(amount_dzd),0) AS a, COUNT(*) AS n FROM commission_payments WHERE driver_id = ? AND status = 'pending'").get(driverProfileId);
  const block = blockState(db, driverProfileId);
  const outstanding = round2(open.reduce((n, s) => n + outstandingOf(s), 0));
  return {
    rate: effectiveRate(db, driverProfileId),
    rate_is_override: (db.prepare('SELECT commission_rate_override AS o FROM driver_profiles WHERE id = ?').get(driverProfileId) || {}).o != null,
    current_week: {
      week_start: ws.toISOString(), week_end: weekEndOf(ws).toISOString(), week_start_local: toLocal(ws.toISOString()), week_end_local: toLocal(weekEndOf(ws).toISOString()),
      jobs: cur.n, gross_dzd: round2(cur.g), accrued_commission_dzd: round2(cur.c),
    },
    total_due_dzd: round2(totals.d), total_paid_dzd: round2(totals.p), outstanding_dzd: outstanding,
    pending_review_dzd: round2(pending.a), pending_review_count: pending.n,
    next_due_date: open.length ? open[0].due_date : null, next_due_date_local: open.length ? toLocal(open[0].due_date) : null,
    blocked: block.blocked, overdue_dzd: block.overdue_dzd, blocked_since: block.oldest_due_date, blocked_since_local: toLocal(block.oldest_due_date),
    grace_days: cfg.grace_days,
    payment_methods: METHODS.map((m) => ({ method: m, ...paymentInstructions(cfg.payment_info, m) })),
    needs_info_count: db.prepare("SELECT COUNT(*) AS n FROM commission_payments WHERE driver_id = ? AND status = 'pending' AND review_state = 'needs_info'").get(driverProfileId).n,
    policy: publicPolicy(),
  };
}
function publicPolicy() { return { ...policy(), reject_codes: REJECT_CODES, reference_pattern: REFERENCE_RE.source, timezone: 'Africa/Algiers' }; }
function paymentInstructions(info, method) {
  const i = (info && info[method]) || {};
  if (method === 'chargily') return { enabled: !!i.enabled, requires_proof: false };
  if (method === 'flexy') return { enabled: !!i.number, number: i.number || '', holder: i.holder || '', copy_value: i.number || '', requires_proof: true };
  return { enabled: !!i.rip, rip: i.rip || '', holder: i.holder || '', copy_value: i.rip || '', requires_proof: true };
}

function listSettlements(db, { driverProfileId, status, limit, offset }) {
  const where = [], args = [];
  if (driverProfileId) { where.push('s.driver_id = ?'); args.push(driverProfileId); }
  if (status) { where.push('s.status = ?'); args.push(status); }
  const w = where.length ? 'WHERE ' + where.join(' AND ') : '';
  const total = db.prepare('SELECT COUNT(*) AS c FROM commission_settlements s ' + w).get(...args).c;
  const rows = db.prepare('SELECT s.* FROM commission_settlements s ' + w + ' ORDER BY s.week_start DESC LIMIT ? OFFSET ?').all(...args, limit || 20, offset || 0);
  return { rows: rows.map((r) => settlementOut(r, reservedOf(db, r.id))), total };
}
// reserved = amount held by pending / needs_info payments; when given, payable_dzd (the max a new payment may be) is included.
function settlementOut(s, reserved) {
  if (!s) return null;
  const o = { id: s.id, driver_id: s.driver_id, week_start: s.week_start, week_end: s.week_end, due_dzd: s.due_dzd, paid_dzd: s.paid_dzd,
    outstanding_dzd: outstandingOf(s), status: s.status, due_date: s.due_date, waived_reason: s.waived_reason || null,
    created_at: s.created_at, updated_at: s.updated_at,
    reference_code: referenceCode(s), week_start_local: toLocal(s.week_start), week_end_local: toLocal(s.week_end), due_date_local: toLocal(s.due_date) };
  if (reserved !== undefined) { o.pending_reserved_dzd = reserved; o.payable_dzd = ['paid', 'waived'].includes(s.status) ? 0 : round2(Math.max(0, outstandingOf(s) - reserved)); }
  return o;
}
function reservedOf(db, settlementId) { return round2(db.prepare("SELECT COALESCE(SUM(amount_dzd),0) AS a FROM commission_payments WHERE settlement_id = ? AND status = 'pending'").get(settlementId).a); }
// API status: needs_info is stored as status 'pending' + review_state 'needs_info' (the status CHECK is not widened).
const apiStatus = (p) => (p.status === 'pending' && p.review_state === 'needs_info' ? 'needs_info' : p.status);
const parseFlags = (p) => { try { const f = JSON.parse(p.flags || '[]'); return Array.isArray(f) ? f : []; } catch (_) { return []; } };
// Staff-facing base shape (kept compatible with the pre-V2 shape: same keys, plus the V2 ones). Use paymentView for the driver.
function paymentOut(p) {
  if (!p) return null;
  const exp = p.info_requested_at && p.review_state === 'needs_info' ? new Date(new Date(p.info_requested_at).getTime() + policy().needs_info_expiry_days * DAY).toISOString() : null;
  return { id: p.id, settlement_id: p.settlement_id, driver_id: p.driver_id, method: p.method, amount_dzd: p.amount_dzd,
    reference: p.reference || null, proof_url: p.proof_url || null, status: apiStatus(p), rejection_code: p.rejection_code || null, rejection_reason: p.rejection_reason || null,
    info_question: p.review_state === 'needs_info' ? p.info_question || null : null, info_requested_at: p.review_state === 'needs_info' ? p.info_requested_at || null : null,
    info_requested_at_local: p.review_state === 'needs_info' ? toLocal(p.info_requested_at) : null, info_expires_at: exp, info_expires_at_local: toLocal(exp),
    can_respond: p.status === 'pending' && p.review_state === 'needs_info',
    reviewed_by: p.reviewed_by || null, reviewed_at: p.reviewed_at || null, reviewed_at_local: toLocal(p.reviewed_at),
    created_at: p.created_at, created_at_local: toLocal(p.created_at), updated_at: p.updated_at || null };
}
const reviewerRole = (db, id) => { if (!id) return null; const u = db.prepare('SELECT role FROM users WHERE id = ?').get(id); return u ? u.role : null; };
// Full view. staff:false (driver) drops the reviewer's user id and never exposes flags / internal notes.
function paymentView(db, p, { staff } = {}) {
  const o = paymentOut(p);
  if (!o) return null;
  const s = db.prepare('SELECT * FROM commission_settlements WHERE id = ?').get(p.settlement_id);
  o.settlement_reference_code = s ? referenceCode(s) : null;
  o.reviewer_role = reviewerRole(db, p.reviewed_by);
  if (staff) { o.flags = parseFlags(p); o.proof_mime = p.proof_mime || null; o.proof_size = p.proof_size || null; }
  else delete o.reviewed_by;
  return o;
}
function settlementDetail(db, settlementId) {
  const s = db.prepare('SELECT * FROM commission_settlements WHERE id = ?').get(settlementId);
  if (!s) return null;
  const accruals = db.prepare('SELECT * FROM commission_accruals WHERE settlement_id = ? ORDER BY created_at').all(s.id)
    .map((a) => ({ id: a.id, source_type: a.source_type, source_id: a.source_id, gross_dzd: a.gross_dzd, rate: a.rate, commission_dzd: a.commission_dzd, status: a.status, created_at: a.created_at }));
  const payments = db.prepare('SELECT * FROM commission_payments WHERE settlement_id = ? ORDER BY created_at DESC').all(s.id).map(paymentOut);
  return { ...settlementOut(s, reservedOf(db, s.id)), accruals, payments };
}

// ---------------------------------------------------------------- payments
const REASON_LABEL = {
  en: { proof_unreadable: 'The proof is unreadable', amount_mismatch: 'The amount on the proof does not match', reference_not_found: 'The receipt number was not found', wrong_recipient: 'The payment went to the wrong account',
    duplicate_proof: 'This proof was already used', suspected_fraud: 'The proof could not be trusted', info_timeout: 'No answer to the staff question in time', other: 'Other reason' },
  fr: { proof_unreadable: 'La preuve est illisible', amount_mismatch: 'Le montant de la preuve ne correspond pas', reference_not_found: 'Le numéro de reçu est introuvable', wrong_recipient: 'Le paiement est allé au mauvais compte',
    duplicate_proof: 'Cette preuve a déjà été utilisée', suspected_fraud: 'La preuve n’est pas fiable', info_timeout: 'Pas de réponse à la question à temps', other: 'Autre raison' },
  ar: { proof_unreadable: 'الإثبات غير مقروء', amount_mismatch: 'المبلغ في الإثبات لا يطابق', reference_not_found: 'رقم الوصل غير موجود', wrong_recipient: 'تم الدفع إلى حساب خاطئ',
    duplicate_proof: 'سبق استعمال هذا الإثبات', suspected_fraud: 'لا يمكن الوثوق بالإثبات', info_timeout: 'لم تُجب على سؤال الموظف في الوقت المحدد', other: 'سبب آخر' },
};
REASON_LABEL.dz = REASON_LABEL.ar;
const reasonLabel = (code, lang) => ((REASON_LABEL[lang] || REASON_LABEL.en)[code]) || REASON_LABEL.en.other;
// One row of a payment's review thread. visibility 'driver' rows are shown to the driver, 'staff' rows (internal notes) never.
function addEvent(db, { paymentId, kind, actor, actorUserId, visibility, message, data, at }) {
  const id = uuid();
  db.prepare('INSERT INTO commission_payment_events (id, payment_id, kind, actor, actor_user_id, visibility, message, data, created_at) VALUES (?,?,?,?,?,?,?,?,?)')
    .run(id, paymentId, kind, actor, actorUserId || null, visibility || 'driver', message || null, data ? JSON.stringify(data) : null, at || nowIso());
  return id;
}
// proof = { url, storageKey } (a stored file or an https URL).
function submitPayment(db, { settlementId, driverProfileId, method, amountDzd, reference, proof }) {
  if (!METHODS.includes(method)) throw new CommissionError('bad_method', 'method must be one of ' + METHODS.join(', '), 400);
  const s = db.prepare('SELECT * FROM commission_settlements WHERE id = ?').get(settlementId);
  if (!s || s.driver_id !== driverProfileId) throw new CommissionError('not_found', 'Settlement not found', 404);
  if (['paid', 'waived'].includes(s.status)) throw new CommissionError('already_settled', 'Settlement is already ' + s.status, 409);
  const amount = round2(amountDzd);
  if (!(amount > 0)) throw new CommissionError('bad_amount', 'amount_dzd must be greater than 0', 400);
  const pendingSum = round2(db.prepare("SELECT COALESCE(SUM(amount_dzd),0) AS a FROM commission_payments WHERE settlement_id = ? AND status = 'pending'").get(s.id).a);
  const room = round2(outstandingOf(s) - pendingSum);
  if (amount > room + EPS) throw new CommissionError('amount_too_high', 'amount exceeds the outstanding balance (' + room + ' DZD still payable on this settlement)', 400);
  if (method !== 'chargily' && !(proof && (proof.url || proof.storageKey))) throw new CommissionError('proof_required', 'payment proof is required for ' + method, 400);
  if (method === 'chargily' && !reference && !(proof && proof.url)) throw new CommissionError('reference_required', 'a Chargily reference (or proof) is required', 400);
  if (reference && String(reference).length > 120) throw new CommissionError('bad_reference', 'reference too long', 400);
  const id = uuid(), t = nowIso();
  db.prepare('INSERT INTO commission_payments (id, settlement_id, driver_id, method, amount_dzd, reference, proof_url, proof_storage_key, status, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?,?,?)')
    .run(id, s.id, driverProfileId, method, amount, reference || null, proof ? proof.url || null : null, proof ? proof.storageKey || null : null, 'pending', t, t);
  return db.prepare('SELECT * FROM commission_payments WHERE id = ?').get(id);
}

// Approve or reject a pending (or needs_info) payment. Returns the payment, the settlement and
// whether the driver is no longer blocked as a result. Rejection needs a reason_code from REJECT_CODES and/or free text
// (legacy callers send only `reason`: stored with code 'other').
function reviewPayment(db, { paymentId, reviewerId, approve, reason, reasonCode, note, now }) {
  const p = db.prepare('SELECT * FROM commission_payments WHERE id = ?').get(paymentId);
  if (!p) throw new CommissionError('not_found', 'Payment not found', 404);
  if (p.status !== 'pending') throw new CommissionError('already_reviewed', 'Payment is already ' + p.status, 409);
  let code = null, text = null;
  if (!approve) {
    const rc = reasonCode === undefined || reasonCode === null || reasonCode === '' ? null : String(reasonCode);
    if (rc && !REJECT_CODES.includes(rc)) throw new CommissionError('bad_reason_code', 'reason_code must be one of ' + REJECT_CODES.join(', '), 400);
    const free = reason && String(reason).trim() ? String(reason).trim().slice(0, 500) : '';
    if (!rc && !free) throw new CommissionError('reason_required', 'a rejection reason is required (reason_code and/or reason)', 400);
    code = rc || 'other'; text = free || REASON_LABEL.en[code];
  }
  const t = nowIso();
  db.exec('BEGIN IMMEDIATE');
  let settlement, wasBlocked, nowBlocked, eventId;
  try {
    wasBlocked = blockState(db, p.driver_id).blocked;
    db.prepare('UPDATE commission_payments SET status = ?, rejection_reason = ?, rejection_code = ?, review_state = NULL, reviewed_by = ?, reviewed_at = ?, updated_at = ? WHERE id = ?')
      .run(approve ? 'approved' : 'rejected', approve ? null : text, approve ? null : code, reviewerId || null, t, t, p.id);
    eventId = addEvent(db, { paymentId: p.id, kind: approve ? 'approved' : 'rejected', actor: 'staff', actorUserId: reviewerId, message: approve ? null : text, data: approve ? null : { reason_code: code }, at: t });
    if (note && String(note).trim()) addEvent(db, { paymentId: p.id, kind: 'note', actor: 'staff', actorUserId: reviewerId, visibility: 'staff', message: String(note).trim().slice(0, 1000), at: t });
    settlement = recomputeSettlement(db, p.settlement_id, now);
    nowBlocked = blockState(db, p.driver_id).blocked;
    db.exec('COMMIT');
  } catch (e) { try { db.exec('ROLLBACK'); } catch (_) { /* ignore */ } throw e; }
  return { payment: db.prepare('SELECT * FROM commission_payments WHERE id = ?').get(p.id), settlement, unblocked: wasBlocked && !nowBlocked, eventId };
}

function waiveSettlement(db, { settlementId, by, reason }) {
  const s = db.prepare('SELECT * FROM commission_settlements WHERE id = ?').get(settlementId);
  if (!s) throw new CommissionError('not_found', 'Settlement not found', 404);
  if (s.status === 'paid') throw new CommissionError('already_settled', 'Settlement is already paid', 409);
  if (!(reason && String(reason).trim())) throw new CommissionError('reason_required', 'a waiver reason is required', 400);
  const wasBlocked = blockState(db, s.driver_id).blocked;
  db.prepare("UPDATE commission_settlements SET status = 'waived', waived_reason = ?, waived_by = ?, updated_at = ? WHERE id = ?")
    .run(String(reason).trim().slice(0, 500), by || null, nowIso(), s.id);
  return { settlement: db.prepare('SELECT * FROM commission_settlements WHERE id = ?').get(s.id), unblocked: wasBlocked && !blockState(db, s.driver_id).blocked };
}

// Admin overview across all drivers.
function adminOverview(db, now) {
  rollSettlements(db, now);
  const t = db.prepare(`SELECT COALESCE(SUM(due_dzd),0) AS due, COALESCE(SUM(paid_dzd),0) AS paid FROM commission_settlements WHERE status != 'waived'`).get();
  const out = db.prepare(`SELECT COALESCE(SUM(due_dzd - paid_dzd),0) AS o FROM commission_settlements WHERE status IN ('due','partially_paid','overdue')`).get().o;
  const overdue = db.prepare(`SELECT COALESCE(SUM(due_dzd - paid_dzd),0) AS o, COUNT(DISTINCT driver_id) AS d FROM commission_settlements WHERE status = 'overdue'`).get();
  const pend = db.prepare("SELECT COUNT(*) AS n, COALESCE(SUM(amount_dzd),0) AS a FROM commission_payments WHERE status = 'pending'").get();
  const accrued = db.prepare("SELECT COALESCE(SUM(commission_dzd),0) AS c FROM commission_accruals WHERE status = 'accrued'").get().c;
  return {
    total_accrued_dzd: round2(accrued), total_due_dzd: round2(t.due), total_paid_dzd: round2(t.paid), outstanding_dzd: round2(out),
    overdue_dzd: round2(overdue.o), blocked_drivers: overdue.d, pending_payments: pend.n, pending_payments_dzd: round2(pend.a),
    global_rate: globalConfig(db).rate, grace_days: globalConfig(db).grace_days,
  };
}

module.exports = {
  CommissionError, METHODS, SOURCE_TYPES, weekStartOf, weekEndOf, globalConfig, effectiveRate, setGlobalRate, setDriverRate, rateHistory,
  accrueCommission, reverseAccrual, rollSettlements, recomputeSettlement, blockState, driverSummary, listSettlements, settlementOut,
  settlementDetail, paymentOut, submitPayment, reviewPayment, waiveSettlement, adminOverview, outstandingOf, paymentInstructions,
  // V2 (manual flow) building blocks, used by commission-payments.js and server.js
  MANUAL_METHODS, REJECT_CODES, REFERENCE_RE, EPS, DAY, HOUR, policy, publicPolicy, toLocal, localDate, localDateStartMs, referenceCode, apiStatus, parseFlags, paymentView,
  reservedOf, reviewerRole, REASON_LABEL, reasonLabel, addEvent, round2, uuid, nowIso,
};
