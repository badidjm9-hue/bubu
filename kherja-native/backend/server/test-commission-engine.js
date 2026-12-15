'use strict';
// Unit tests for commission.js (weekly commission engine) — no HTTP, injected clock.
// Run: KHERJA_DB=/tmp/x.db node test-commission-engine.js   (uses a throwaway DB)
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
process.env.KHERJA_DB = process.env.KHERJA_DB || path.join(os.tmpdir(), 'bubu-comm-engine-' + process.pid + '.db');
try { fs.rmSync(process.env.KHERJA_DB, { force: true }); } catch (_) { /* fresh */ }
const { openDb, seed, uuid } = require('./db.js');
const C = require('./commission.js');

let pass = 0, fail = 0;
function ok(name, cond, extra) {
  if (cond) { pass++; console.log('PASS ' + name + (extra ? ' — ' + extra : '')); }
  else { fail++; console.log('FAIL ' + name + (extra ? ' — ' + extra : '')); }
}
function throws(name, code, fn) {
  try { fn(); ok(name, false, 'did not throw'); } catch (e) { ok(name, e.code === code, 'code=' + e.code + ' msg=' + e.message); }
}

const db = openDb();
seed(db);
const drivers = db.prepare("SELECT dp.id FROM driver_profiles dp").all();
const D1 = drivers[0].id;
// second driver
const u2 = uuid(), d2 = uuid(), t0 = new Date().toISOString();
db.prepare("INSERT INTO users (id, phone, full_name, role, status, language, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?)").run(u2, '+213555777001', 'Driver Two', 'driver', 'active', 'ar', t0, t0);
db.prepare("INSERT INTO driver_profiles (id, user_id, approval_status, is_online, created_at, updated_at) VALUES (?,?,?,?,?,?)").run(d2, u2, 'approved', 1, t0, t0);
const D2 = d2;
db.prepare('UPDATE driver_profiles SET is_online = 1 WHERE id = ?').run(D1);

// Fixed clock: Wed 2026-11-04 12:00 Algiers. Week = Mon 2026-11-02 00:00 +01 .. Mon 2026-11-09.
const wed = '2026-11-04T11:00:00.000Z';
const nextTue = '2026-11-10T11:00:00.000Z';           // week after; inside grace (3d → due Thu 12 Nov 00:00 +01)
const nextFri = '2026-11-13T11:00:00.000Z';           // past due date

// --- week boundaries (Algiers UTC+1)
ok('weekStartOf Wed → Monday 00:00 local (= Sunday 23:00Z)', C.weekStartOf(wed).toISOString() === '2026-11-01T23:00:00.000Z', C.weekStartOf(wed).toISOString());
ok('weekStartOf Monday 00:30 local stays in the new week', C.weekStartOf('2026-11-01T23:30:00.000Z').toISOString() === '2026-11-01T23:00:00.000Z');
ok('weekStartOf Sunday 23:30 local belongs to the old week', C.weekStartOf('2026-11-01T22:30:00.000Z').toISOString() === '2026-10-25T23:00:00.000Z');

// --- rate validation + history
throws('rate > 50% rejected', 'bad_rate', () => C.setGlobalRate(db, { rate: 0.6, by: null }));
throws('negative rate rejected', 'bad_rate', () => C.setGlobalRate(db, { rate: -0.1, by: null }));
C.setGlobalRate(db, { rate: 0.2, by: null, note: 'test' });
ok('global rate updated to 20%', C.globalConfig(db).rate === 0.2);
ok('rate history row written (global)', C.rateHistory(db).some((h) => h.scope === 'global' && h.new_rate === 0.2));

// --- per-driver independent rates
C.setDriverRate(db, { driverProfileId: D2, rate: 0.10, by: null, note: 'promo' });
ok('driver 1 uses global 20%', C.effectiveRate(db, D1) === 0.2);
ok('driver 2 uses override 10%', C.effectiveRate(db, D2) === 0.1);
ok('driver rate history row written', C.rateHistory(db, { driverProfileId: D2 }).length === 1);

// --- accrual (idempotent, snapshot rate)
const a1 = C.accrueCommission(db, { driverProfileId: D1, sourceType: 'ride', sourceId: 'ride-A', grossDzd: 1000, at: wed });
const a1b = C.accrueCommission(db, { driverProfileId: D1, sourceType: 'ride', sourceId: 'ride-A', grossDzd: 1000, at: wed });
ok('accrual = 20% of 1000 = 200', a1.commission_dzd === 200 && a1.rate === 0.2);
ok('accrual is idempotent per job', a1.id === a1b.id && db.prepare("SELECT COUNT(*) c FROM commission_accruals WHERE source_id = 'ride-A'").get().c === 1);
C.accrueCommission(db, { driverProfileId: D1, sourceType: 'parcel', sourceId: 'parcel-A', grossDzd: 600, at: wed });      // 120
C.accrueCommission(db, { driverProfileId: D2, sourceType: 'food_order', sourceId: 'food-A', grossDzd: 450, at: wed });    // 10% = 45
C.setGlobalRate(db, { rate: 0.05, by: null });
const a3 = C.accrueCommission(db, { driverProfileId: D1, sourceType: 'goods_delivery', sourceId: 'goods-A', grossDzd: 1000, at: wed });
ok('a later global rate change does not rewrite earlier accruals', C.accrueCommission(db, { driverProfileId: D1, sourceType: 'ride', sourceId: 'ride-A', grossDzd: 1000 }).commission_dzd === 200 && a3.commission_dzd === 50);
C.setGlobalRate(db, { rate: 0.2, by: null });
throws('unknown source type rejected', 'bad_source', () => C.accrueCommission(db, { driverProfileId: D1, sourceType: 'x', sourceId: '1', grossDzd: 1 }));

// --- current week is NOT yet a settlement
let sum = C.driverSummary(db, D1, wed);
ok('current week accrual visible, nothing due yet', sum.current_week.accrued_commission_dzd === 370 && sum.outstanding_dzd === 0 && !sum.blocked, JSON.stringify({ c: sum.current_week.accrued_commission_dzd, o: sum.outstanding_dzd }));

// --- next week: settlements created per driver independently
let r = C.rollSettlements(db, nextTue);
ok('settlements created for both drivers', r.settlements_created === 2 && r.accruals_attached === 4, JSON.stringify(r));
const s1 = C.listSettlements(db, { driverProfileId: D1 }).rows[0];
const s2 = C.listSettlements(db, { driverProfileId: D2 }).rows[0];
ok('driver 1 settlement due = 200+120+50 = 370', s1.due_dzd === 370 && s1.status === 'due', JSON.stringify(s1));
ok('driver 2 settlement due = 45', s2.due_dzd === 45 && s2.status === 'due');
ok('due date = week end + 3 grace days', s1.due_date === '2026-11-11T23:00:00.000Z', s1.due_date);
ok('rolling again is idempotent', C.rollSettlements(db, nextTue).settlements_created === 0);
ok('not blocked inside the grace period', !C.blockState(db, D1).blocked);

// --- payments
throws('proof required for flexy', 'proof_required', () => C.submitPayment(db, { settlementId: s1.id, driverProfileId: D1, method: 'flexy', amountDzd: 100 }));
throws('bad method rejected', 'bad_method', () => C.submitPayment(db, { settlementId: s1.id, driverProfileId: D1, method: 'paypal', amountDzd: 100, proof: { url: 'https://x/y.png' } }));
throws('amount above outstanding rejected', 'amount_too_high', () => C.submitPayment(db, { settlementId: s1.id, driverProfileId: D1, method: 'flexy', amountDzd: 371, proof: { url: 'https://x/y.png' } }));
throws('other driver cannot pay my settlement', 'not_found', () => C.submitPayment(db, { settlementId: s1.id, driverProfileId: D2, method: 'flexy', amountDzd: 10, proof: { url: 'https://x/y.png' } }));
throws('zero amount rejected', 'bad_amount', () => C.submitPayment(db, { settlementId: s1.id, driverProfileId: D1, method: 'flexy', amountDzd: 0, proof: { url: 'https://x/y.png' } }));
const p1 = C.submitPayment(db, { settlementId: s1.id, driverProfileId: D1, method: 'baridimob', amountDzd: 200, reference: 'BM-123', proof: { url: 'https://x/proof1.png' } });
ok('payment recorded as pending', p1.status === 'pending');
throws('pending payments reserve the room (cannot overpay)', 'amount_too_high', () => C.submitPayment(db, { settlementId: s1.id, driverProfileId: D1, method: 'flexy', amountDzd: 171, proof: { url: 'https://x/z.png' } }));
sum = C.driverSummary(db, D1, nextTue);
ok('summary shows pending review amount', sum.pending_review_dzd === 200 && sum.outstanding_dzd === 370);

// --- reject needs a reason, then approve partial
throws('rejection requires a reason', 'reason_required', () => C.reviewPayment(db, { paymentId: p1.id, reviewerId: null, approve: false }));
let rv = C.reviewPayment(db, { paymentId: p1.id, reviewerId: null, approve: false, reason: 'unreadable proof', now: nextTue });
ok('rejected payment does not reduce the balance', rv.payment.status === 'rejected' && rv.settlement.paid_dzd === 0 && rv.settlement.status === 'due');
throws('cannot review twice', 'already_reviewed', () => C.reviewPayment(db, { paymentId: p1.id, reviewerId: null, approve: true }));
const p2 = C.submitPayment(db, { settlementId: s1.id, driverProfileId: D1, method: 'flexy', amountDzd: 200, reference: 'FX-9', proof: { url: 'https://x/proof2.png' } });
rv = C.reviewPayment(db, { paymentId: p2.id, reviewerId: null, approve: true, now: nextTue });
ok('approved partial payment → partially_paid', rv.settlement.paid_dzd === 200 && rv.settlement.status === 'partially_paid', JSON.stringify(rv.settlement));

// --- deadline passes → overdue → blocked → forced offline
r = C.rollSettlements(db, nextFri);
ok('after the deadline the unpaid settlement is overdue', C.listSettlements(db, { driverProfileId: D1 }).rows[0].status === 'overdue');
ok('driver 2 (also unpaid) overdue too', C.listSettlements(db, { driverProfileId: D2 }).rows[0].status === 'overdue');
const bs = C.blockState(db, D1);
ok('driver 1 blocked for the remaining 170', bs.blocked && bs.overdue_dzd === 170, JSON.stringify(bs));
// wallet V3 (2026-12-15): the weekly block no longer applies to RIDE drivers, so the roll-up only forces COURIERS offline (legacy parcel / food path); these two are role 'driver'
ok('RETIRED RULE: ride drivers are NOT forced offline by an overdue weekly settlement any more (couriers still are)', db.prepare('SELECT is_online FROM driver_profiles WHERE id = ?').get(D1).is_online === 1 && r.drivers_forced_offline === 0 && r.drivers_blocked === 2, JSON.stringify(r));

// --- paying the rest unblocks automatically (driver 2 only pays; driver 1 stays blocked)
const p3 = C.submitPayment(db, { settlementId: s2.id, driverProfileId: D2, method: 'chargily', amountDzd: 45, reference: 'CHG-1' });
rv = C.reviewPayment(db, { paymentId: p3.id, reviewerId: null, approve: true, now: nextFri });
ok('full payment → paid and driver unblocked', rv.settlement.status === 'paid' && rv.unblocked === true && !C.blockState(db, D2).blocked);
ok('driver 1 still blocked', C.blockState(db, D1).blocked);
const p4 = C.submitPayment(db, { settlementId: s1.id, driverProfileId: D1, method: 'baridimob', amountDzd: 170, proof: { url: 'https://x/p4.png' } });
rv = C.reviewPayment(db, { paymentId: p4.id, reviewerId: null, approve: true, now: nextFri });
ok('driver 1 unblocked after the last approved payment', rv.unblocked && rv.settlement.status === 'paid' && !C.blockState(db, D1).blocked);
throws('cannot pay an already-paid settlement', 'already_settled', () => C.submitPayment(db, { settlementId: s1.id, driverProfileId: D1, method: 'flexy', amountDzd: 1, proof: { url: 'https://x/q.png' } }));

// --- waiver
C.accrueCommission(db, { driverProfileId: D1, sourceType: 'ride', sourceId: 'ride-B', grossDzd: 500, at: '2026-11-11T10:00:00.000Z' });
C.rollSettlements(db, '2026-11-25T10:00:00.000Z');
const s3 = C.listSettlements(db, { driverProfileId: D1 }).rows.find((x) => x.status === 'overdue');
ok('old unpaid week becomes overdue and blocks again', !!s3 && C.blockState(db, D1).blocked);
throws('waiver requires a reason', 'reason_required', () => C.waiveSettlement(db, { settlementId: s3.id, by: null }));
const w = C.waiveSettlement(db, { settlementId: s3.id, by: null, reason: 'platform outage' });
ok('waived settlement unblocks the driver', w.settlement.status === 'waived' && w.unblocked === true);

// --- reversal of a completed job lowers the settlement
const s1d = C.settlementDetail(db, s1.id);
ok('settlement detail lists accruals and payments', s1d.accruals.length === 3 && s1d.payments.length === 3, s1d.accruals.length + ' accruals / ' + s1d.payments.length + ' payments');

const ov = C.adminOverview(db, '2026-11-25T10:00:00.000Z');
ok('admin overview totals are consistent', ov.total_paid_dzd === 415 && ov.pending_payments === 0, JSON.stringify(ov));

console.log('\nCOMMISSION ENGINE TESTS: ' + pass + ' passed, ' + fail + ' failed' + (fail ? '' : ' — ALL PASS'));
process.exit(fail ? 1 : 0);
