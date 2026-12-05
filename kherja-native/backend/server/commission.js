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
    // Force blocked drivers offline.
    const blocked = db.prepare(`SELECT DISTINCT driver_id FROM commission_settlements
      WHERE status = 'overdue' AND (due_dzd - paid_dzd) > ?`).all(EPS);
    summary.drivers_blocked = blocked.length;
    for (const b of blocked) {
      const r = db.prepare('UPDATE driver_profiles SET is_online = 0, updated_at = ? WHERE id = ? AND is_online = 1').run(nowIso(), b.driver_id);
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
      week_start: ws.toISOString(), week_end: weekEndOf(ws).toISOString(),
      jobs: cur.n, gross_dzd: round2(cur.g), accrued_commission_dzd: round2(cur.c),
    },
    total_due_dzd: round2(totals.d), total_paid_dzd: round2(totals.p), outstanding_dzd: outstanding,
    pending_review_dzd: round2(pending.a), pending_review_count: pending.n,
    next_due_date: open.length ? open[0].due_date : null,
    blocked: block.blocked, overdue_dzd: block.overdue_dzd, blocked_since: block.oldest_due_date,
    grace_days: cfg.grace_days,
    payment_methods: METHODS.map((m) => ({ method: m, ...paymentInstructions(cfg.payment_info, m) })),
  };
}
function paymentInstructions(info, method) {
  const i = (info && info[method]) || {};
  if (method === 'chargily') return { enabled: !!i.enabled, requires_proof: false };
  if (method === 'flexy') return { enabled: !!i.number, number: i.number || '', holder: i.holder || '', requires_proof: true };
  return { enabled: !!i.rip, rip: i.rip || '', holder: i.holder || '', requires_proof: true };
}

function listSettlements(db, { driverProfileId, status, limit, offset }) {
  const where = [], args = [];
  if (driverProfileId) { where.push('s.driver_id = ?'); args.push(driverProfileId); }
  if (status) { where.push('s.status = ?'); args.push(status); }
  const w = where.length ? 'WHERE ' + where.join(' AND ') : '';
  const total = db.prepare('SELECT COUNT(*) AS c FROM commission_settlements s ' + w).get(...args).c;
  const rows = db.prepare('SELECT s.* FROM commission_settlements s ' + w + ' ORDER BY s.week_start DESC LIMIT ? OFFSET ?').all(...args, limit || 20, offset || 0);
  return { rows: rows.map(settlementOut), total };
}
function settlementOut(s) {
  if (!s) return null;
  return { id: s.id, driver_id: s.driver_id, week_start: s.week_start, week_end: s.week_end, due_dzd: s.due_dzd, paid_dzd: s.paid_dzd,
    outstanding_dzd: outstandingOf(s), status: s.status, due_date: s.due_date, waived_reason: s.waived_reason || null,
    created_at: s.created_at, updated_at: s.updated_at };
}
function paymentOut(p) {
  if (!p) return null;
  return { id: p.id, settlement_id: p.settlement_id, driver_id: p.driver_id, method: p.method, amount_dzd: p.amount_dzd,
    reference: p.reference || null, proof_url: p.proof_url || null, status: p.status, rejection_reason: p.rejection_reason || null,
    reviewed_by: p.reviewed_by || null, reviewed_at: p.reviewed_at || null, created_at: p.created_at };
}
function settlementDetail(db, settlementId) {
  const s = db.prepare('SELECT * FROM commission_settlements WHERE id = ?').get(settlementId);
  if (!s) return null;
  const accruals = db.prepare('SELECT * FROM commission_accruals WHERE settlement_id = ? ORDER BY created_at').all(s.id)
    .map((a) => ({ id: a.id, source_type: a.source_type, source_id: a.source_id, gross_dzd: a.gross_dzd, rate: a.rate, commission_dzd: a.commission_dzd, status: a.status, created_at: a.created_at }));
  const payments = db.prepare('SELECT * FROM commission_payments WHERE settlement_id = ? ORDER BY created_at DESC').all(s.id).map(paymentOut);
  return { ...settlementOut(s), accruals, payments };
}

// ---------------------------------------------------------------- payments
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

// Approve or reject a pending payment. Returns the payment, the settlement and
// whether the driver is no longer blocked as a result.
function reviewPayment(db, { paymentId, reviewerId, approve, reason, now }) {
  const p = db.prepare('SELECT * FROM commission_payments WHERE id = ?').get(paymentId);
  if (!p) throw new CommissionError('not_found', 'Payment not found', 404);
  if (p.status !== 'pending') throw new CommissionError('already_reviewed', 'Payment is already ' + p.status, 409);
  if (!approve && !(reason && String(reason).trim())) throw new CommissionError('reason_required', 'a rejection reason is required', 400);
  const t = nowIso();
  db.exec('BEGIN IMMEDIATE');
  let settlement, wasBlocked, nowBlocked;
  try {
    wasBlocked = blockState(db, p.driver_id).blocked;
    db.prepare('UPDATE commission_payments SET status = ?, rejection_reason = ?, reviewed_by = ?, reviewed_at = ?, updated_at = ? WHERE id = ?')
      .run(approve ? 'approved' : 'rejected', approve ? null : String(reason).trim().slice(0, 500), reviewerId || null, t, t, p.id);
    settlement = recomputeSettlement(db, p.settlement_id, now);
    nowBlocked = blockState(db, p.driver_id).blocked;
    db.exec('COMMIT');
  } catch (e) { try { db.exec('ROLLBACK'); } catch (_) { /* ignore */ } throw e; }
  return { payment: db.prepare('SELECT * FROM commission_payments WHERE id = ?').get(p.id), settlement, unblocked: wasBlocked && !nowBlocked };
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
};
