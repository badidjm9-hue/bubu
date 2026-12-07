'use strict';
// Commission payments V2: the MANUAL driver payment flow (Flexy / BaridiMob + proof), design/COMMISSION_PAYMENTS_V2.md.
// Extends the commission engine (commission.js); pure functions over the db handle, no HTTP and no notifications
// (server.js wires routes, storage and notify). Chargily is out of scope and never reaches this file.
const C = require('./commission');
const { CommissionError, EPS, DAY, policy, toLocal, localDate, localDateStartMs, referenceCode, apiStatus, parseFlags, round2, nowIso, addEvent } = C;

const err = (code, msg, status) => new CommissionError(code, msg, status || 400);
const FINAL_OR_OPEN = "('pending','approved')"; // statuses that block re-using a reference / proof (rejected ones free it)

// ---------------------------------------------------------------- shapes of the admin-configured destination accounts
// SHAPES ONLY: no checksum (RIP key, Flexy operator range) is computed or claimed.
function normalizeFlexy(v) {
  let d = String(v == null ? '' : v).replace(/[\s.\-()]/g, '');
  if (d.startsWith('+213')) d = '0' + d.slice(4); else if (d.startsWith('00213')) d = '0' + d.slice(5);
  if (!/^0[567]\d{8}$/.test(d)) throw err('bad_flexy_number', 'Flexy number must be an Algerian mobile number (05/06/07 followed by 8 digits)');
  return d;
}
function normalizeRip(v) {
  const d = String(v == null ? '' : v).replace(/[\s.\-]/g, '');
  if (!/^\d{20}$/.test(d)) throw err('bad_rip', 'BaridiMob RIP must be exactly 20 digits');
  return d;
}
const refNorm = (ref) => String(ref).toUpperCase().replace(/[^A-Z0-9]/g, '');

// ---------------------------------------------------------------- instructions
function instructionsFor(db, { settlementId, driverProfileId }) {
  const s = db.prepare('SELECT * FROM commission_settlements WHERE id = ?').get(settlementId);
  if (!s || s.driver_id !== driverProfileId) throw err('not_found', 'Settlement not found', 404);
  const so = C.settlementOut(s, C.reservedOf(db, s.id));
  const info = C.globalConfig(db).payment_info;
  const code = referenceCode(s);
  const amt = so.payable_dzd;
  const methods = C.MANUAL_METHODS.map((m) => {
    const i = C.paymentInstructions(info, m);
    if (!i.enabled) return { method: m, enabled: false, requires_proof: true };
    const id = m === 'flexy' ? i.number : i.rip;
    const label = m === 'flexy' ? 'Flexy ' : 'BaridiMob RIP ';
    return { method: m, ...i, copy_text: label + id + (i.holder ? ' - ' + i.holder : '') + ' - ' + amt + ' DZD - note: ' + code };
  });
  const payBy = localDate(new Date(new Date(s.due_date).getTime() - 60000).toISOString());
  return { settlement_id: s.id, reference_code: code, status: s.status, due_dzd: s.due_dzd, paid_dzd: s.paid_dzd, pending_reserved_dzd: so.pending_reserved_dzd, payable_dzd: so.payable_dzd,
    due_date: s.due_date, due_date_local: toLocal(s.due_date), pay_by_local_date: payBy, methods,
    steps: ['pay_outside_app', 'write_reference_code_in_note', 'upload_proof_and_receipt_number', 'wait_for_review'] };
}

// ---------------------------------------------------------------- submission rules
// Reference + proof rules, shared by a new submission and by a needs_info reply (excludePaymentId = the payment being answered).
function checkReferenceAndProof(db, { driverProfileId, method, reference, proof, excludePaymentId, requireProof }) {
  const ref = String(reference == null ? '' : reference).trim();
  if (!ref) throw err('reference_required', 'the operator receipt / transaction number is required');
  const norm = refNorm(ref);
  if (!C.REFERENCE_RE.test(ref) || norm.length < 3) throw err('bad_reference', 'reference must be 4-40 characters with at least 3 letters or digits (allowed: space . _ / -)');
  if (requireProof && !(proof && (proof.hash || proof.url))) throw err('proof_required', 'a payment proof file is required for ' + method);
  const ex = excludePaymentId || '';
  if (db.prepare('SELECT id FROM commission_payments WHERE driver_id = ? AND method = ? AND status IN ' + FINAL_OR_OPEN + ' AND id <> ? AND (reference_norm = ? OR UPPER(reference) = ?) LIMIT 1')
    .get(driverProfileId, method, ex, norm, ref.toUpperCase())) throw err('duplicate_reference', 'you already submitted a payment with this receipt number', 409);
  const flags = [];
  if (db.prepare('SELECT id FROM commission_payments WHERE driver_id <> ? AND method = ? AND (reference_norm = ? OR UPPER(reference) = ?) LIMIT 1').get(driverProfileId, method, norm, ref.toUpperCase())) flags.push('duplicate_reference_other_driver');
  if (proof && proof.hash) {
    if (db.prepare('SELECT id FROM commission_payments WHERE driver_id = ? AND proof_hash = ? AND status IN ' + FINAL_OR_OPEN + ' AND id <> ? LIMIT 1').get(driverProfileId, proof.hash, ex)) throw err('duplicate_proof', 'this proof file was already used for another payment', 409);
    if (db.prepare('SELECT id FROM commission_payments WHERE driver_id <> ? AND proof_hash = ? LIMIT 1').get(driverProfileId, proof.hash)) flags.push('duplicate_proof_other_driver');
  } else if (proof && proof.url) flags.push('proof_url_unverified');
  return { ref, norm, flags };
}

// Every rule except the insert. The route runs this BEFORE storing the file (no orphan blobs), submitPayment runs it again at insert time.
function checkSubmission(db, o) {
  if (!C.MANUAL_METHODS.includes(o.method)) throw err('bad_method', 'method must be one of ' + C.MANUAL_METHODS.join(', '));
  const s = db.prepare('SELECT * FROM commission_settlements WHERE id = ?').get(o.settlementId);
  if (!s || s.driver_id !== o.driverProfileId) throw err('not_found', 'Settlement not found', 404);
  if (['paid', 'waived'].includes(s.status)) throw err('already_settled', 'Settlement is already ' + s.status, 409);
  const amount = typeof o.amountDzd === 'number' ? round2(o.amountDzd) : NaN;
  if (!Number.isFinite(amount) || !(amount > 0)) throw err('bad_amount', 'amount_dzd must be greater than 0');
  const room = round2(C.outstandingOf(s) - C.reservedOf(db, s.id));
  if (amount > room + EPS) throw err('amount_too_high', 'amount exceeds the payable balance (' + Math.max(0, room) + ' DZD still payable on this settlement)');
  const open = db.prepare("SELECT COUNT(*) AS n FROM commission_payments WHERE settlement_id = ? AND status = 'pending'").get(s.id).n;
  if (open >= policy().max_pending_per_settlement) throw err('too_many_pending', 'at most ' + policy().max_pending_per_settlement + ' payments can wait for review on one settlement', 409);
  const rp = checkReferenceAndProof(db, { driverProfileId: o.driverProfileId, method: o.method, reference: o.reference, proof: o.proof, requireProof: true });
  return { s, amount, ...rp };
}

// proof = { storageKey, url, hash, mime, size } (hash = SHA-256 hex of the uploaded file; url-only proofs are flagged).
function submitPayment(db, o) {
  const v = checkSubmission(db, o);
  const id = C.uuid(), t = nowIso(), proof = o.proof || {};
  db.prepare(`INSERT INTO commission_payments (id, settlement_id, driver_id, method, amount_dzd, reference, proof_url, proof_storage_key, status, created_at, updated_at,
    reference_norm, proof_hash, proof_mime, proof_size, flags) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)`)
    .run(id, v.s.id, o.driverProfileId, o.method, v.amount, v.ref, proof.url || null, proof.storageKey || null, 'pending', t, t,
      v.norm, proof.hash || null, proof.mime || null, proof.size || null, v.flags.length ? JSON.stringify(v.flags) : null);
  const eventId = addEvent(db, { paymentId: id, kind: 'submitted', actor: 'driver', data: { method: o.method, amount_dzd: v.amount }, at: t });
  return { payment: db.prepare('SELECT * FROM commission_payments WHERE id = ?').get(id), eventId };
}

// ---------------------------------------------------------------- needs_info loop
function requestInfo(db, { paymentId, reviewerId, question, now }) {
  const p = db.prepare('SELECT * FROM commission_payments WHERE id = ?').get(paymentId);
  if (!p) throw err('not_found', 'Payment not found', 404);
  if (p.status !== 'pending') throw err('already_reviewed', 'Payment is already ' + p.status, 409);
  if (p.review_state === 'needs_info') throw err('already_needs_info', 'a question is already waiting for the driver', 409);
  const q = String(question == null ? '' : question).trim();
  if (q.length < 3 || q.length > 500) throw err('question_required', 'question must be 3-500 characters');
  const t = now ? new Date(now).toISOString() : nowIso();
  db.prepare("UPDATE commission_payments SET review_state = 'needs_info', info_requested_at = ?, info_question = ?, updated_at = ? WHERE id = ?").run(t, q, t, p.id);
  const eventId = addEvent(db, { paymentId: p.id, kind: 'info_requested', actor: 'staff', actorUserId: reviewerId, message: q, at: t });
  return { payment: db.prepare('SELECT * FROM commission_payments WHERE id = ?').get(p.id), eventId, question: q };
}

function checkRespond(db, { paymentId, driverProfileId, message, reference, proof }) {
  const p = db.prepare('SELECT * FROM commission_payments WHERE id = ?').get(paymentId);
  if (!p || p.driver_id !== driverProfileId) throw err('not_found', 'Payment not found', 404);
  if (!(p.status === 'pending' && p.review_state === 'needs_info')) throw err('not_needs_info', 'staff did not ask this payment for more information', 409);
  const msg = String(message == null ? '' : message).trim();
  if (msg.length > 500) throw err('message_too_long', 'message must be at most 500 characters');
  if (!msg && !(proof && (proof.hash || proof.url))) throw err('message_required', 'send a message and/or a new proof');
  if (proof && proof.hash && proof.hash === p.proof_hash) throw err('duplicate_proof', 'this is the same file you already sent: send a different proof or just a message', 409);
  const newRef = reference !== undefined && reference !== null && String(reference).trim() !== '';
  const rp = checkReferenceAndProof(db, { driverProfileId, method: p.method, reference: newRef ? reference : p.reference, proof, excludePaymentId: p.id, requireProof: false });
  return { p, msg, newRef, ...rp };
}
function respondToInfo(db, o) {
  const v = checkRespond(db, o);
  const t = nowIso(), proof = o.proof || {};
  const flags = [...new Set([...parseFlags(v.p), ...v.flags])];
  db.prepare(`UPDATE commission_payments SET review_state = NULL, info_requested_at = NULL, updated_at = ?, flags = ?,
    reference = ?, reference_norm = ?,
    proof_url = COALESCE(?, proof_url), proof_storage_key = COALESCE(?, proof_storage_key), proof_hash = COALESCE(?, proof_hash), proof_mime = COALESCE(?, proof_mime), proof_size = COALESCE(?, proof_size)
    WHERE id = ?`)
    .run(t, flags.length ? JSON.stringify(flags) : null, v.ref, v.norm, proof.url || null, proof.storageKey || null, proof.hash || null, proof.mime || null, proof.size || null, v.p.id);
  const eventId = addEvent(db, { paymentId: v.p.id, kind: 'info_provided', actor: 'driver', message: v.msg || null, data: { new_proof: !!(proof.hash || proof.url), new_reference: v.newRef }, at: t });
  return { payment: db.prepare('SELECT * FROM commission_payments WHERE id = ?').get(v.p.id), eventId };
}

function addNote(db, { paymentId, userId, note }) {
  const p = db.prepare('SELECT id FROM commission_payments WHERE id = ?').get(paymentId);
  if (!p) throw err('not_found', 'Payment not found', 404);
  const n = String(note == null ? '' : note).trim();
  if (!n || n.length > 1000) throw err('note_required', 'note must be 1-1000 characters');
  return addEvent(db, { paymentId: p.id, kind: 'note', actor: 'staff', actorUserId: userId, visibility: 'staff', message: n });
}

// needs_info older than COMMISSION_NEEDS_INFO_EXPIRY_DAYS goes back to rejected (reason_code info_timeout). Returns the payments to notify about.
function expireNeedsInfo(db, now) {
  const nowMs = now ? new Date(now).getTime() : Date.now();
  const cut = new Date(nowMs - policy().needs_info_expiry_days * DAY).toISOString();
  const t = new Date(nowMs).toISOString();
  const out = [];
  for (const p of db.prepare("SELECT * FROM commission_payments WHERE status = 'pending' AND review_state = 'needs_info' AND info_requested_at <= ?").all(cut)) {
    db.exec('BEGIN IMMEDIATE');
    try {
      const upd = db.prepare("UPDATE commission_payments SET status = 'rejected', rejection_code = 'info_timeout', rejection_reason = ?, review_state = NULL, reviewed_by = NULL, reviewed_at = ?, updated_at = ? WHERE id = ? AND status = 'pending' AND review_state = 'needs_info'")
        .run(C.REASON_LABEL.en.info_timeout, t, t, p.id);
      if (upd.changes === 1) {
        const eventId = addEvent(db, { paymentId: p.id, kind: 'expired', actor: 'system', message: C.REASON_LABEL.en.info_timeout, data: { reason_code: 'info_timeout' }, at: t });
        C.recomputeSettlement(db, p.settlement_id, now);
        out.push({ payment: db.prepare('SELECT * FROM commission_payments WHERE id = ?').get(p.id), eventId });
      }
      db.exec('COMMIT');
    } catch (e) { try { db.exec('ROLLBACK'); } catch (_) { /* ignore */ } throw e; }
  }
  return out;
}

// ---------------------------------------------------------------- reminders (the caller sends them; dedupe keys make a re-run harmless)
function collectReminders(db, now) {
  const nowMs = now ? new Date(now).getTime() : Date.now();
  const days = policy().reminder_days_before;
  const out = [];
  for (const s of db.prepare("SELECT * FROM commission_settlements WHERE status IN ('due','partially_paid','overdue') AND (due_dzd - paid_dzd) > ?").all(EPS)) {
    const left = new Date(s.due_date).getTime() - nowMs;
    if (C.reservedOf(db, s.id) + EPS >= C.outstandingOf(s)) continue; // everything is already submitted and waiting for staff: nothing to nag about
    const vars = { amount: C.outstandingOf(s), code: referenceCode(s), pay_by: localDate(new Date(new Date(s.due_date).getTime() - 60000).toISOString()), days };
    if (left <= 0) out.push({ driverId: s.driver_id, settlementId: s.id, type: 'commission_overdue', dedupe: 'comm-od:' + s.id + ':' + Math.floor(-left / (3 * DAY)), vars });
    else if (left <= DAY) out.push({ driverId: s.driver_id, settlementId: s.id, type: 'commission_reminder_due_today', dedupe: 'comm-today:' + s.id, vars });
    else if (left <= days * DAY) out.push({ driverId: s.driver_id, settlementId: s.id, type: 'commission_reminder_due_soon', dedupe: 'comm-soon:' + s.id, vars });
  }
  return out;
}

// ---------------------------------------------------------------- driver views
function driverThread(db, paymentId) {
  return db.prepare("SELECT id, kind, actor, message, created_at FROM commission_payment_events WHERE payment_id = ? AND visibility = 'driver' ORDER BY created_at, id").all(paymentId)
    .map((e) => ({ ...e, created_at_local: toLocal(e.created_at) }));
}
function staffThread(db, paymentId) {
  return db.prepare('SELECT id, kind, actor, actor_user_id, visibility, message, created_at FROM commission_payment_events WHERE payment_id = ? ORDER BY created_at, id').all(paymentId)
    .map((e) => ({ ...e, created_at_local: toLocal(e.created_at) }));
}
const receiptNo = (id) => 'BUBU-R-' + String(id).replace(/-/g, '').slice(0, 8).toUpperCase();
function receiptRow(db, p) {
  const s = db.prepare('SELECT * FROM commission_settlements WHERE id = ?').get(p.settlement_id);
  return { receipt_no: receiptNo(p.id), payment_id: p.id, settlement_id: p.settlement_id, settlement_reference_code: referenceCode(s),
    week_start_local: toLocal(s.week_start), week_end_local: toLocal(s.week_end), method: p.method, reference: p.reference || null, amount_dzd: p.amount_dzd, currency: 'DZD',
    submitted_at_local: toLocal(p.created_at), reviewed_at_local: toLocal(p.reviewed_at), reviewer_role: C.reviewerRole(db, p.reviewed_by) || 'system' };
}
function paymentReceipt(db, { paymentId, driverProfileId }) {
  const p = db.prepare('SELECT * FROM commission_payments WHERE id = ?').get(paymentId);
  if (!p || p.driver_id !== driverProfileId) throw err('not_found', 'Payment not found', 404);
  if (p.status !== 'approved') throw err('receipt_not_available', 'a receipt exists only for an approved payment', 409);
  const s = db.prepare('SELECT * FROM commission_settlements WHERE id = ?').get(p.settlement_id);
  return { ...receiptRow(db, p), settlement_due_dzd: s.due_dzd, settlement_paid_dzd: s.paid_dzd, settlement_outstanding_dzd: C.outstandingOf(s), settlement_status: s.status };
}
function settlementReceipt(db, { settlementId, driverProfileId }) {
  const s = db.prepare('SELECT * FROM commission_settlements WHERE id = ?').get(settlementId);
  if (!s || s.driver_id !== driverProfileId) throw err('not_found', 'Settlement not found', 404);
  const pays = db.prepare("SELECT * FROM commission_payments WHERE settlement_id = ? AND status = 'approved' ORDER BY reviewed_at, created_at").all(s.id);
  if (!pays.length) throw err('receipt_not_available', 'a receipt exists once at least one payment is approved', 409);
  return { receipt_no: 'BUBU-S-' + String(s.id).replace(/-/g, '').slice(0, 8).toUpperCase(), settlement_id: s.id, reference_code: referenceCode(s),
    week_start_local: toLocal(s.week_start), week_end_local: toLocal(s.week_end), due_dzd: s.due_dzd, paid_dzd: s.paid_dzd, outstanding_dzd: C.outstandingOf(s),
    status: s.status, fully_paid: s.status === 'paid', currency: 'DZD', payments: pays.map((p) => receiptRow(db, p)) };
}

// ---------------------------------------------------------------- staff queue
const BUCKETS = ['fresh', 'aging', 'stale'];
const STATUSES = ['pending', 'needs_info', 'approved', 'rejected'];
function parseLocalRange(q) {
  let fromMs = NaN, toMs = NaN;
  if (q.from) { fromMs = localDateStartMs(q.from); if (!Number.isFinite(fromMs)) throw err('bad_date', 'from must be YYYY-MM-DD'); }
  if (q.to) { toMs = localDateStartMs(q.to); if (!Number.isFinite(toMs)) throw err('bad_date', 'to must be YYYY-MM-DD'); toMs += DAY; }
  return { fromMs, toMs };
}
function queueWhere(q, nowMs) {
  const where = [], args = [];
  if (q.status) {
    if (!STATUSES.includes(q.status)) throw err('bad_status', 'status must be one of ' + STATUSES.join(', '));
    if (q.status === 'needs_info') where.push("status = 'pending' AND review_state = 'needs_info'");
    else if (q.status === 'pending') where.push("status = 'pending' AND (review_state IS NULL OR review_state <> 'needs_info')");
    else { where.push('status = ?'); args.push(q.status); }
  }
  if (q.method) { where.push('method = ?'); args.push(q.method); }
  if (q.driver_id) { where.push('driver_id = ?'); args.push(q.driver_id); }
  if (q.settlement_id) { where.push('settlement_id = ?'); args.push(q.settlement_id); }
  if (q.age_bucket) {
    if (!BUCKETS.includes(q.age_bucket)) throw err('bad_age_bucket', 'age_bucket must be one of ' + BUCKETS.join(', '));
    const c24 = new Date(nowMs - DAY).toISOString(), c72 = new Date(nowMs - 3 * DAY).toISOString();
    if (q.age_bucket === 'fresh') { where.push('created_at > ?'); args.push(c24); }
    else if (q.age_bucket === 'aging') { where.push('created_at <= ? AND created_at > ?'); args.push(c24, c72); }
    else { where.push('created_at <= ?'); args.push(c72); }
  }
  if (q.driver_overdue === 'true') where.push("driver_id IN (SELECT driver_id FROM commission_settlements WHERE status = 'overdue' AND (due_dzd - paid_dzd) > 0.005)");
  if (q.flagged === 'true') where.push("flags IS NOT NULL AND flags <> '[]'");
  const { fromMs, toMs } = parseLocalRange(q);
  if (Number.isFinite(fromMs)) { where.push('created_at >= ?'); args.push(new Date(fromMs).toISOString()); }
  if (Number.isFinite(toMs)) { where.push('created_at < ?'); args.push(new Date(toMs).toISOString()); }
  if (q.week) {
    const ms = localDateStartMs(q.week); if (!Number.isFinite(ms)) throw err('bad_date', 'week must be YYYY-MM-DD');
    where.push('settlement_id IN (SELECT id FROM commission_settlements WHERE week_start = ?)'); args.push(new Date(ms).toISOString());
  }
  return { sql: where.length ? 'WHERE ' + where.join(' AND ') : '', args };
}
function queuePayments(db, q, { limit, offset }, now) {
  const nowMs = now ? new Date(now).getTime() : Date.now();
  const w = queueWhere(q, nowMs);
  const total = db.prepare('SELECT COUNT(*) AS c FROM commission_payments ' + w.sql).get(...w.args).c;
  const order = q.order === 'oldest' ? 'ASC' : 'DESC';
  const rows = db.prepare('SELECT * FROM commission_payments ' + w.sql + ' ORDER BY created_at ' + order + ', id LIMIT ? OFFSET ?').all(...w.args, limit, offset);
  return { rows, total, nowMs };
}
function decorateQueueRow(db, p, nowMs) {
  const v = C.paymentView(db, p, { staff: true });
  const open = p.status === 'pending';
  const ageH = Math.max(0, Math.round(((nowMs - new Date(p.created_at).getTime()) / 3600000) * 10) / 10);
  const sla = policy().review_sla_hours;
  const s = db.prepare('SELECT * FROM commission_settlements WHERE id = ?').get(p.settlement_id);
  const slaDue = new Date(new Date(p.created_at).getTime() + sla * 3600000).toISOString();
  return { ...v, age_hours: ageH, age_bucket: ageH < 24 ? 'fresh' : ageH < 72 ? 'aging' : 'stale', sla_due_at: slaDue, sla_due_at_local: toLocal(slaDue), sla_breached: open && ageH > sla,
    driver_overdue: C.blockState(db, p.driver_id).blocked,
    settlement: s ? { reference_code: referenceCode(s), week_start_local: toLocal(s.week_start), due_dzd: s.due_dzd, paid_dzd: s.paid_dzd, outstanding_dzd: C.outstandingOf(s), status: s.status } : null };
}
function queueSummary(db, now) {
  const nowMs = now ? new Date(now).getTime() : Date.now();
  const n = (sql, ...a) => db.prepare(sql).get(...a).c;
  const oldest = db.prepare("SELECT MIN(created_at) AS m FROM commission_payments WHERE status = 'pending' AND (review_state IS NULL OR review_state <> 'needs_info')").get().m;
  return {
    pending: n("SELECT COUNT(*) AS c FROM commission_payments WHERE status = 'pending' AND (review_state IS NULL OR review_state <> 'needs_info')"),
    needs_info: n("SELECT COUNT(*) AS c FROM commission_payments WHERE status = 'pending' AND review_state = 'needs_info'"),
    flagged: n("SELECT COUNT(*) AS c FROM commission_payments WHERE status = 'pending' AND flags IS NOT NULL AND flags <> '[]'"),
    stale: n("SELECT COUNT(*) AS c FROM commission_payments WHERE status = 'pending' AND (review_state IS NULL OR review_state <> 'needs_info') AND created_at <= ?", new Date(nowMs - 3 * DAY).toISOString()),
    oldest_pending_age_hours: oldest ? Math.round(((nowMs - new Date(oldest).getTime()) / 3600000) * 10) / 10 : null,
    sla_hours: policy().review_sla_hours,
  };
}
// Staff detail: every thread row (incl. internal notes) + who else used the same reference / proof.
function paymentDetailStaff(db, p, driverBrief) {
  const dups = [];
  const norm = p.reference_norm || (p.reference ? refNorm(p.reference) : null);
  if (norm) for (const o of db.prepare('SELECT * FROM commission_payments WHERE driver_id <> ? AND method = ? AND (reference_norm = ? OR UPPER(reference) = ?) ORDER BY created_at LIMIT 20').all(p.driver_id, p.method, norm, String(p.reference || '').toUpperCase()))
    dups.push({ payment_id: o.id, driver: driverBrief(o.driver_id), method: o.method, status: apiStatus(o), created_at: o.created_at, kind: 'reference' });
  if (p.proof_hash) for (const o of db.prepare('SELECT * FROM commission_payments WHERE driver_id <> ? AND proof_hash = ? ORDER BY created_at LIMIT 20').all(p.driver_id, p.proof_hash))
    dups.push({ payment_id: o.id, driver: driverBrief(o.driver_id), method: o.method, status: apiStatus(o), created_at: o.created_at, kind: 'proof' });
  return { thread: staffThread(db, p.id), duplicates: dups };
}

// ---------------------------------------------------------------- CSV (formula-injection safe)
function csvCell(v) {
  if (v === null || v === undefined) return '';
  let s = typeof v === 'number' ? String(v) : String(v);
  if (typeof v !== 'number' && /^[=+\-@\t\r]/.test(s)) s = "'" + s; // Excel / Sheets would evaluate these as formulas
  return /[",\n\r]/.test(s) ? '"' + s.replace(/"/g, '""') + '"' : s;
}
const CSV_COLUMNS = ['payment_id', 'settlement_id', 'reference_code', 'driver_id', 'driver_name', 'week_start_local', 'method', 'amount_dzd', 'reference', 'status', 'rejection_code', 'created_at_local', 'reviewed_at_local', 'reviewer_role', 'flags'];
const MAX_CSV_ROWS = 20000;
function paymentsCsv(db, q, nameOf) {
  const nowMs = Date.now();
  const query = { ...q };
  if (!query.from && !query.to && !query.week) { // default: the current Algiers week
    const ws = C.weekStartOf(new Date(nowMs)); query.from = localDate(ws.toISOString()); query.to = localDate(new Date(ws.getTime() + 6 * DAY).toISOString());
  }
  const { fromMs, toMs } = parseLocalRange(query);
  if (Number.isFinite(fromMs) && Number.isFinite(toMs) && toMs - fromMs > 366 * DAY) throw err('range_too_large', 'the date range may not exceed 366 days');
  const w = queueWhere(query, nowMs);
  const rows = db.prepare('SELECT * FROM commission_payments ' + w.sql + ' ORDER BY created_at, id LIMIT ?').all(...w.args, MAX_CSV_ROWS + 1);
  if (rows.length > MAX_CSV_ROWS) throw err('range_too_large', 'more than ' + MAX_CSV_ROWS + ' rows: narrow the date range');
  const lines = [CSV_COLUMNS.join(',')];
  for (const p of rows) {
    const s = db.prepare('SELECT * FROM commission_settlements WHERE id = ?').get(p.settlement_id);
    const cells = [p.id, p.settlement_id, s ? referenceCode(s) : '', p.driver_id, nameOf(p.driver_id) || '', s ? toLocal(s.week_start) : '', p.method, p.amount_dzd, p.reference || '', apiStatus(p), p.rejection_code || '',
      toLocal(p.created_at), toLocal(p.reviewed_at) || '', C.reviewerRole(db, p.reviewed_by) || '', parseFlags(p).join(' ')];
    lines.push(cells.map(csvCell).join(','));
  }
  return { csv: '﻿' + lines.join('\r\n') + '\r\n', rows: rows.length };
}

// ---------------------------------------------------------------- consistency report (read-only)
function consistencyReport(db, { week, driverId, now } = {}) {
  const nowD = now ? new Date(now) : new Date();
  const where = [], args = [];
  if (driverId) { where.push('driver_id = ?'); args.push(driverId); }
  if (week) { const ms = localDateStartMs(week); if (!Number.isFinite(ms)) throw err('bad_date', 'week must be YYYY-MM-DD'); where.push('week_start = ?'); args.push(new Date(ms).toISOString()); }
  const rows = db.prepare('SELECT * FROM commission_settlements ' + (where.length ? 'WHERE ' + where.join(' AND ') : '') + ' ORDER BY week_start DESC LIMIT 5000').all(...args);
  const mismatches = [];
  const add = (s, kind, expected, actual, detail) => mismatches.push({ settlement_id: s.id, driver_id: s.driver_id, kind, expected, actual, detail });
  for (const s of rows) {
    const ledger = round2(db.prepare("SELECT COALESCE(SUM(commission_dzd),0) AS d FROM commission_accruals WHERE settlement_id = ? AND status = 'accrued'").get(s.id).d);
    const approved = round2(db.prepare("SELECT COALESCE(SUM(amount_dzd),0) AS p FROM commission_payments WHERE settlement_id = ? AND status = 'approved'").get(s.id).p);
    const reserved = C.reservedOf(db, s.id);
    if (s.status !== 'waived') {
      if (Math.abs(ledger - s.due_dzd) > EPS) add(s, 'due_mismatch', ledger, s.due_dzd, 'settlement.due_dzd differs from the sum of its accrued ledger rows');
      if (Math.abs(approved - s.paid_dzd) > EPS) add(s, 'paid_mismatch', approved, s.paid_dzd, 'settlement.paid_dzd differs from the sum of approved payments');
      if (approved > ledger + EPS) add(s, 'overpaid', ledger, approved, 'approved payments exceed the commission due');
      const covered = approved + EPS >= ledger;
      if (s.status === 'paid' && !covered) add(s, 'status_mismatch', 'not paid', 'paid', 'marked paid while money is still outstanding');
      if (s.status !== 'paid' && covered && ledger > 0) add(s, 'status_mismatch', 'paid', s.status, 'fully covered by approved payments but not marked paid');
      if (s.status !== 'paid' && reserved > C.outstandingOf(s) + EPS) add(s, 'reserved_exceeds_outstanding', C.outstandingOf(s), reserved, 'pending payments reserve more than what is left to pay');
    } else if (approved > 0) add(s, 'approved_on_waived', 0, approved, 'approved payments exist on a waived settlement');
  }
  if (!week) {
    const cur = C.weekStartOf(nowD).toISOString();
    const orphans = db.prepare("SELECT driver_id, COUNT(*) AS n, COALESCE(SUM(commission_dzd),0) AS d FROM commission_accruals WHERE settlement_id IS NULL AND status = 'accrued' AND created_at < ?" + (driverId ? ' AND driver_id = ?' : '') + ' GROUP BY driver_id')
      .all(...(driverId ? [cur, driverId] : [cur]));
    for (const o of orphans) mismatches.push({ settlement_id: null, driver_id: o.driver_id, kind: 'unrolled_accrual', expected: 0, actual: round2(o.d), detail: o.n + ' accrual(s) from a finished week have no settlement yet (run-settlement)' });
  }
  return { generated_at: nowD.toISOString(), generated_at_local: toLocal(nowD.toISOString()), checked_settlements: rows.length, ok: mismatches.length === 0, mismatches };
}

// ---------------------------------------------------------------- notification texts (merged into the proactive-notification service by sched.js)
const T = (en, fr, ar) => ({ en, fr, ar, dz: ar });
const NOTIFY_TPL = {
  commission_payment_submitted: T(['Payment received', 'We received your {amount} DZD {method} payment (receipt {reference}). Staff will check it; you will be notified.'], ['Paiement reçu', 'Nous avons reçu votre paiement {method} de {amount} DZD (reçu {reference}). L’équipe le vérifie ; vous serez prévenu.'], ['تم استلام الدفع', 'استلمنا دفعتك {method} بقيمة {amount} دج (وصل {reference}). سيراجعها الفريق وسنخبرك.']),
  commission_payment_approved: T(['Payment confirmed', '{amount} DZD commission payment confirmed. Still to pay for this week: {remaining} DZD.'], ['Paiement confirmé', 'Paiement de commission de {amount} DZD confirmé. Reste à payer pour cette semaine : {remaining} DZD.'], ['تم تأكيد الدفع', 'تم تأكيد دفع العمولة بقيمة {amount} دج. المتبقي لهذا الأسبوع: {remaining} دج.']),
  commission_unblocked: T(['Account reactivated', 'Your commission is settled — you can receive requests again.'], ['Compte réactivé', 'Votre commission est réglée — vous pouvez de nouveau recevoir des demandes.'], ['تم إعادة تفعيل حسابك', 'تم تسوية عمولتك — يمكنك استقبال الطلبات من جديد.']),
  commission_payment_rejected: T(['Payment rejected', 'Reason: {reason}. You can send a new payment with a clear proof.'], ['Paiement rejeté', 'Motif : {reason}. Vous pouvez envoyer un nouveau paiement avec une preuve claire.'], ['تم رفض الدفع', 'السبب: {reason}. يمكنك إرسال دفعة جديدة مع إثبات واضح.']),
  commission_payment_needs_info: T(['Question about your payment', 'Staff asked: "{question}". Answer in the app within {days} days or the payment will be rejected.'], ['Question sur votre paiement', 'L’équipe demande : « {question} ». Répondez dans l’application sous {days} jours, sinon le paiement sera rejeté.'], ['سؤال حول دفعتك', 'سأل الفريق: «{question}». أجب في التطبيق خلال {days} أيام وإلا سيتم رفض الدفع.']),
  commission_reminder_due_soon: T(['Commission due soon', '{amount} DZD to pay before the end of {pay_by}. Pay by Flexy or BaridiMob, write {code} in the transfer note, then upload the proof in the app.'], ['Commission bientôt due', '{amount} DZD à payer avant la fin du {pay_by}. Payez par Flexy ou BaridiMob, écrivez {code} dans la note du virement, puis envoyez la preuve dans l’application.'], ['العمولة تستحق قريباً', 'عليك دفع {amount} دج قبل نهاية {pay_by}. ادفع عبر فليكسي أو بريدي موب واكتب {code} في ملاحظة التحويل ثم ارفع الإثبات في التطبيق.']),
  commission_reminder_due_today: T(['Commission due today', 'Last day to pay {amount} DZD ({pay_by}). Pay by Flexy or BaridiMob, write {code} in the note, then upload the proof, or your account will be blocked.'], ['Commission due aujourd’hui', 'Dernier jour pour payer {amount} DZD ({pay_by}). Payez par Flexy ou BaridiMob, écrivez {code} dans la note, puis envoyez la preuve, sinon votre compte sera bloqué.'], ['العمولة تستحق اليوم', 'آخر يوم لدفع {amount} دج ({pay_by}). ادفع عبر فليكسي أو بريدي موب واكتب {code} في الملاحظة ثم ارفع الإثبات وإلا سيتم حظر حسابك.']),
  commission_overdue: T(['Commission overdue: account blocked', '{amount} DZD is overdue, so you cannot go online or accept requests. What to do: 1) Pay by Flexy or BaridiMob and write {code} in the note. 2) Open Commission in the app and upload the proof with the receipt number. 3) Staff verify it and your account reopens automatically.'], ['Commission en retard : compte bloqué', '{amount} DZD sont en retard : vous ne pouvez plus vous mettre en ligne ni accepter de demandes. À faire : 1) Payez par Flexy ou BaridiMob et écrivez {code} dans la note. 2) Ouvrez Commission dans l’application et envoyez la preuve avec le numéro de reçu. 3) L’équipe vérifie et votre compte se rouvre automatiquement.'], ['العمولة متأخرة: الحساب محظور', 'مبلغ {amount} دج متأخر، لذا لا يمكنك الاتصال أو قبول الطلبات. ما عليك فعله: 1) ادفع عبر فليكسي أو بريدي موب واكتب {code} في الملاحظة. 2) افتح العمولة في التطبيق وارفع الإثبات مع رقم الوصل. 3) يتحقق الفريق ويُعاد فتح حسابك تلقائياً.']),
};
const NOTIFY_PRIORITY = { commission_payment_submitted: 'high', commission_payment_approved: 'high', commission_unblocked: 'high', commission_payment_rejected: 'high', commission_payment_needs_info: 'high',
  commission_reminder_due_soon: 'normal', commission_reminder_due_today: 'normal', commission_overdue: 'normal' };

module.exports = {
  normalizeFlexy, normalizeRip, refNorm, instructionsFor, checkSubmission, submitPayment, requestInfo, checkRespond, respondToInfo, addNote, expireNeedsInfo, collectReminders,
  driverThread, paymentReceipt, settlementReceipt, queuePayments, decorateQueueRow, queueSummary, paymentDetailStaff, csvCell, paymentsCsv, consistencyReport,
  NOTIFY_TPL, NOTIFY_PRIORITY, STATUSES, BUCKETS,
};
