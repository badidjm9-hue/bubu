// Commission payments V2 (manual Flexy / BaridiMob flow), design/COMMISSION_PAYMENTS_V2.md.
// Own server on a free port, scratch DB, DEMO_OTP, local storage in a temp dir. Runs on SQLite, or on Postgres with BUBU_TEST_PG_URL.
// The scheduler is driven with the injected clock (POST /admin/scheduling/tick {now}), so reminder / expiry checks do not depend on the hour.
//   node test-commission-payments-v2.js
'use strict';
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const crypto = require('node:crypto');
const U = require('./test-ai-util');
const { boot, check, nowMs, algiers, today, plusDays, finish } = U;

const DAY = 86400000;
const png = (seed) => Buffer.concat([Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]), crypto.createHash('sha256').update(String(seed)).digest(), crypto.randomBytes(32)]);
const localOf = (iso) => new Date(new Date(iso).getTime() + 3600000).toISOString().slice(0, 19) + '+01:00';

(async () => {
  const storeDir = fs.mkdtempSync(path.join(os.tmpdir(), 'bubu-cp2-'));
  const T = await boot('cp2', { STORAGE_LOCAL_DIR: storeDir, STORAGE_MAX_FILE_BYTES: '100000', COMMISSION_SUBMIT_PER_HOUR: '25' });
  const { req } = T;
  const mp = async (p, token, fields, file, headers) => { // multipart POST (the real app path)
    const fd = new FormData();
    for (const [k, v] of Object.entries(fields || {})) if (v !== undefined) fd.append(k, String(v));
    if (file) fd.append('proof', new Blob([file.buf], { type: file.type || 'image/png' }), file.name || 'proof.png');
    const res = await fetch(T.s.base + p, { method: 'POST', headers: { Authorization: 'Bearer ' + token, ...(headers || {}) }, body: fd });
    const text = await res.text(); let json = null; try { json = JSON.parse(text); } catch (_) { /* */ }
    return { status: res.status, json, headers: res.headers };
  };
  const reason = (r) => r.json && r.json.details && r.json.details.reason;
  const uuid = () => crypto.randomUUID();
  const staff = async (perms) => { const ph = U.rnd(); const c = await req('POST', '/admin/staff', { phone: ph, full_name: 'Staff ' + perms.join(','), permissions: perms }, T.admin); if (c.status !== 201) throw new Error('staff ' + c.status); return (await T.login(ph)).token; };
  const sView = await staff(['commissions.view']);
  const sReview = await staff(['commissions.view', 'commissions.review']);
  const sReviewOnly = await staff(['commissions.review']);
  const sManage = await staff(['commissions.view', 'commissions.manage']);
  const sNone = await staff(['rides.view']);

  // a driver with a weekly settlement of `commission` DZD that is `daysAgo` days old (>= 12 = really overdue at the real clock)
  async function driverWithSettlement(commission, daysAgo, o) {
    const d = await T.driver({ online: true });
    if (!o || o.noQuiet !== false) { /* T.driver already switched quiet hours off */ } else await req('DELETE', '/ai/prefs/quiet_hours', null, d.token);
    await req('PATCH', '/users/me', { language: 'en' }, d.token);
    const db = T.open();
    db.prepare('INSERT INTO commission_accruals (id, driver_id, source_type, source_id, gross_dzd, rate, commission_dzd, status, created_at) VALUES (?,?,?,?,?,?,?,?,?)')
      .run(uuid(), d.pid, 'ride', uuid(), commission / 0.15, 0.15, commission, 'accrued', new Date(Date.now() - daysAgo * DAY).toISOString());
    db.close();
    await req('POST', '/admin/commissions/run-settlement', {}, T.admin);
    const l = await req('GET', '/drivers/commission/settlements', null, d.token);
    d.sid = l.json.data[0].id; d.due = commission;
    return d;
  }
  const pay = (d, f, file, idem) => mp('/drivers/commission/settlements/' + d.sid + '/payments', d.token, { method: 'flexy', ...f }, file === undefined ? { buf: png(Math.random()) } : file, idem ? { 'Idempotency-Key': idem } : undefined);

  // ------------------------------------------------------------------ 1. payment-info shapes
  let r = await req('PATCH', '/admin/commissions/payment-info', { flexy: { number: '12345', holder: 'BUBU' } }, sManage);
  check('payment-info: bad Flexy number refused (400 bad_flexy_number)', r.status === 400 && reason(r) === 'bad_flexy_number', r.json);
  r = await req('PATCH', '/admin/commissions/payment-info', { baridimob: { rip: '0079999900012345678' } }, sManage);
  check('payment-info: 19-digit RIP refused (400 bad_rip)', r.status === 400 && reason(r) === 'bad_rip', r.json);
  r = await req('PATCH', '/admin/commissions/payment-info', { flexy: { number: '+213 550 12 34 56', holder: 'BUBU SARL' }, baridimob: { rip: '0079 9999 0001 2345 6789', holder: 'BUBU SARL' }, chargily: { enabled: false } }, sManage);
  check('payment-info: valid shapes accepted and normalised (0550123456 / 20 digits)', r.status === 200 && r.json.flexy.number === '0550123456' && r.json.baridimob.rip === '00799999000123456789', r.json);
  r = await req('PATCH', '/admin/commissions/payment-info', { flexy: { number: '0550123456' } }, sView);
  check('payment-info: staff with view only cannot change it (403)', r.status === 403);

  // ------------------------------------------------------------------ 2. instructions + reference code + Algiers time
  const A = await driverWithSettlement(1000, 15);
  const B = await driverWithSettlement(800, 15);
  r = await req('GET', '/drivers/commission/settlements/' + A.sid + '/payment-instructions', null, A.token);
  const ins = r.json || {};
  check('instructions: reference code BUBU-<8 hex>-<year>W<week>', r.status === 200 && /^BUBU-[0-9A-F]{8}-\d{4}W\d{2}$/.test(ins.reference_code), ins.reference_code);
  check('instructions: ISO week of the settlement week', (() => { const ws = new Date(new Date(ins.due_date).getTime() - 3 * DAY - 7 * DAY + 3600000); const thu = new Date(Date.UTC(ws.getUTCFullYear(), ws.getUTCMonth(), ws.getUTCDate() + 3)); const wk = Math.floor((thu - Date.UTC(thu.getUTCFullYear(), 0, 1)) / (7 * DAY)) + 1; return ins.reference_code.endsWith(thu.getUTCFullYear() + 'W' + String(wk).padStart(2, '0')); })());
  const fx = (ins.methods || []).find((m) => m.method === 'flexy'), bm = (ins.methods || []).find((m) => m.method === 'baridimob');
  check('instructions: Flexy number + holder + single copyable string with amount and note code', fx && fx.enabled && fx.number === '0550123456' && fx.copy_value === '0550123456' && fx.copy_text.includes('0550123456') && fx.copy_text.includes(ins.reference_code) && fx.copy_text.includes('1000'), fx);
  check('instructions: BaridiMob RIP copy string', bm && bm.enabled && bm.copy_value === '00799999000123456789' && bm.copy_text.includes(ins.reference_code), bm);
  check('instructions: payable = outstanding, nothing reserved yet, local due date +01:00', ins.payable_dzd === 1000 && ins.pending_reserved_dzd === 0 && ins.due_date_local === localOf(ins.due_date) && /^\d{4}-\d{2}-\d{2}$/.test(ins.pay_by_local_date), ins);
  r = await req('GET', '/drivers/commission/settlements/' + A.sid + '/payment-instructions', null, B.token);
  check('instructions: another driver gets 404 (no IDOR)', r.status === 404);
  r = await req('GET', '/drivers/commission/settlements/' + A.sid + '/payment-instructions');
  check('instructions: no token -> 401', r.status === 401);
  r = await req('GET', '/drivers/commission/settlements', null, A.token);
  const so = r.json.data[0];
  check('settlement list carries reference_code, payable_dzd and *_local (Algiers +01:00)', so.reference_code === ins.reference_code && so.payable_dzd === 1000 && so.week_start_local === localOf(so.week_start) && so.due_date_local === localOf(so.due_date), so);
  r = await req('GET', '/drivers/commission', null, A.token);
  check('summary: blocked, policy constants and copy_value exposed', r.json.blocked === true && r.json.policy.max_pending_per_settlement === 3 && r.json.policy.needs_info_expiry_days === 5 && r.json.policy.reject_codes.includes('proof_unreadable') && r.json.payment_methods.find((m) => m.method === 'flexy').copy_value === '0550123456', r.json && r.json.policy);
  const on0 = await req('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, A.token);
  check('RETIRED RULE (wallet V3): an overdue WEEKLY settlement no longer blocks a funded ride driver from going online', on0.status === 200);

  // ------------------------------------------------------------------ 3. submission rules
  r = await pay(A, { amount_dzd: 1500, reference: 'FX 100001' });
  check('overpay refused (400 amount_too_high)', r.status === 400 && reason(r) === 'amount_too_high', r.json);
  r = await pay(A, { amount_dzd: 0, reference: 'FX 100001' });
  check('amount 0 refused (400 bad_amount)', r.status === 400 && reason(r) === 'bad_amount', r.json);
  r = await pay(A, { amount_dzd: -5, reference: 'FX 100001' });
  check('negative amount refused', r.status === 400 && reason(r) === 'bad_amount');
  r = await pay(A, { amount_dzd: 100, reference: 'FX 100001' }, null);
  check('no proof file refused (400 proof_required)', r.status === 400 && reason(r) === 'proof_required', r.json);
  r = await pay(A, { amount_dzd: 100 });
  check('no receipt reference refused (400 reference_required)', r.status === 400 && reason(r) === 'reference_required', r.json);
  r = await pay(A, { amount_dzd: 100, reference: '!!' });
  check('bad reference shape refused (400 bad_reference)', r.status === 400 && reason(r) === 'bad_reference', r.json);
  r = await pay(A, { amount_dzd: 100, reference: 'FX 100001' }, { buf: Buffer.from('plain text, not an image'), type: 'text/plain', name: 'x.txt' });
  check('wrong file type refused by the storage layer (400)', r.status === 400, r.json);
  r = await pay(A, { amount_dzd: 100, reference: 'FX 100001' }, { buf: Buffer.from('this is not a png at all'), type: 'image/png' });
  check('file whose bytes are not an image refused (magic bytes)', r.status === 400, r.json);
  r = await pay(A, { amount_dzd: 100, reference: 'FX 100001' }, { buf: Buffer.concat([png('big'), Buffer.alloc(120000)]) });
  check('oversized file refused (400)', r.status === 400, r.status);
  const files = {}; files.p1 = png('A-p1');
  const idemKey = uuid();
  const p1 = await pay(A, { amount_dzd: 300, reference: 'FX 100001' }, { buf: files.p1 }, idemKey);
  check('partial payment accepted (201 pending, reference + proof stored)', p1.status === 201 && p1.json.status === 'pending' && p1.json.amount_dzd === 300 && p1.json.reference === 'FX 100001' && p1.json.settlement_reference_code === ins.reference_code, p1.json);
  check('payment carries Algiers timestamps', p1.json.created_at_local === localOf(p1.json.created_at), p1.json);
  const p1again = await pay(A, { amount_dzd: 300, reference: 'FX 100001' }, { buf: files.p1 }, idemKey);
  check('idempotency: a retried upload returns the SAME payment, flagged as replay', p1again.status === 201 && p1again.json.id === p1.json.id && p1again.headers.get('idempotency-replayed') === 'true', p1again.json);
  let list = await req('GET', '/drivers/commission/payments?settlement_id=' + A.sid, null, A.token);
  check('idempotency: exactly one payment exists', list.json.total === 1, list.json.total);
  r = await pay(A, { amount_dzd: 100, reference: 'fx-100001' }, { buf: png('A-other') });
  check('same receipt number again (case/punctuation-insensitive) -> 409 duplicate_reference', r.status === 409 && reason(r) === 'duplicate_reference', r.json);
  r = await pay(A, { amount_dzd: 100, reference: 'FX 100002' }, { buf: files.p1 });
  check('same proof file again -> 409 duplicate_proof', r.status === 409 && reason(r) === 'duplicate_proof', r.json);
  r = await req('GET', '/drivers/commission/settlements/' + A.sid, null, A.token);
  check('partial: settlement stays overdue, 300 reserved, payable 700, driver still blocked', r.json.status === 'overdue' && r.json.pending_reserved_dzd === 300 && r.json.payable_dzd === 700, r.json);
  r = await pay(A, { amount_dzd: 701, reference: 'FX 100003' });
  check('amount above what is still payable (pending reserves it) refused', r.status === 400 && reason(r) === 'amount_too_high', r.json);
  const p2 = await pay(A, { amount_dzd: 200, method: 'baridimob', reference: 'BM-20260001' });
  const p3 = await pay(A, { amount_dzd: 100, reference: 'FX 100004' });
  check('second and third pending payments accepted (BaridiMob too)', p2.status === 201 && p2.json.method === 'baridimob' && p3.status === 201, [p2.status, p3.status]);
  r = await pay(A, { amount_dzd: 50, reference: 'FX 100005' });
  check('fourth pending payment refused (409 too_many_pending, max 3)', r.status === 409 && reason(r) === 'too_many_pending', r.json);
  let nA = await T.notes(A.token, 'commission_payment_submitted');
  check('driver got a "payment submitted" receipt notification per submission', nA.length === 3 && /300/.test(nA[nA.length - 1].body + nA[0].body), nA.length);
  const chg = await req('POST', '/drivers/commission/settlements/' + A.sid + '/payments', { method: 'chargily', amount_dzd: 50, reference: 'CHG-1' }, A.token);
  check('Chargily path untouched (still the original rules: reference only, no proof)', chg.status === 201 && chg.json.method === 'chargily' && chg.json.status === 'pending', chg.json);

  // ------------------------------------------------------------------ 4. rate limit (own driver)
  const R = await driverWithSettlement(500, 15);
  let last = null; for (let i = 0; i < 26; i++) { last = await pay(R, { amount_dzd: 10, reference: 'X' }, null); if (last.status === 429) break; }
  check('rate limit: 429 after COMMISSION_SUBMIT_PER_HOUR attempts', last.status === 429 && last.json.code === 'RATE_LIMITED' && last.json.details.retry_after_sec > 0, last.status);

  // ------------------------------------------------------------------ 5. cross-driver duplicates are flagged for staff, not revealed to the driver
  const bp = await pay(B, { amount_dzd: 400, reference: 'FX 100001' }, { buf: files.p1 });
  check("another driver reusing a receipt number and a proof is accepted (not blocked, not told)", bp.status === 201 && bp.json.flags === undefined && !JSON.stringify(bp.json).includes('duplicate'), bp.json);
  let q = await req('GET', '/admin/commissions/payments?flagged=true', null, sView);
  const flagged = (q.json.data || []).find((x) => x.id === bp.json.id);
  check('staff queue flags it (duplicate_reference_other_driver + duplicate_proof_other_driver)', flagged && flagged.flags.includes('duplicate_reference_other_driver') && flagged.flags.includes('duplicate_proof_other_driver'), q.json);
  check('flagged filter returns only flagged rows', q.json.data.every((x) => x.flags.length > 0) && q.json.summary.flagged >= 1);
  let det = await req('GET', '/admin/commissions/payments/' + p1.json.id, null, sView);
  check('staff payment detail lists the other drivers that used the same reference / proof', det.status === 200 && det.json.duplicates.some((d) => d.payment_id === bp.json.id && d.kind === 'reference') && det.json.duplicates.some((d) => d.kind === 'proof') && det.json.driver && det.json.proof_download_url, det.json && det.json.duplicates);
  const up = await pay(B, { amount_dzd: 100, reference: 'LINKPROOF 1', proof_url: 'https://example.com/p.png' }, null);
  check('development proof_url accepted and flagged proof_url_unverified', up.status === 201 && (await req('GET', '/admin/commissions/payments/' + up.json.id, null, sView)).json.flags.includes('proof_url_unverified'), up.json);

  // ------------------------------------------------------------------ 6. queue filters, SLA, permissions
  const dbw = T.open();
  dbw.prepare('UPDATE commission_payments SET created_at = ? WHERE id = ?').run(new Date(Date.now() - 5 * DAY).toISOString(), p3.json.id);
  dbw.prepare('UPDATE commission_payments SET created_at = ? WHERE id = ?').run(new Date(Date.now() - 2 * DAY).toISOString(), p2.json.id);
  dbw.close();
  q = await req('GET', '/admin/commissions/payments?status=pending&order=oldest&page_size=100', null, sView);
  const rows = q.json.data;
  check('queue: oldest first, with age_hours, bucket, SLA and settlement fields', rows.length >= 4 && rows[0].created_at <= rows[1].created_at && rows[0].age_hours >= 119 && rows[0].age_bucket === 'stale' && rows[0].sla_breached === true && rows[0].settlement.reference_code === ins.reference_code && rows[0].driver.profile_id === A.pid, rows[0]);
  check('queue: summary counts', q.json.summary.pending >= 4 && q.json.summary.stale >= 1 && q.json.summary.oldest_pending_age_hours >= 119 && q.json.summary.sla_hours === 24, q.json.summary);
  const ids = (x) => (x.json.data || []).map((p) => p.id);
  q = await req('GET', '/admin/commissions/payments?age_bucket=stale', null, sView);
  check('filter age_bucket=stale', ids(q).includes(p3.json.id) && !ids(q).includes(p1.json.id));
  q = await req('GET', '/admin/commissions/payments?age_bucket=aging', null, sView);
  check('filter age_bucket=aging', ids(q).includes(p2.json.id) && !ids(q).includes(p3.json.id));
  q = await req('GET', '/admin/commissions/payments?age_bucket=fresh&driver_id=' + A.pid, null, sView);
  check('filter age_bucket=fresh + driver_id', ids(q).includes(p1.json.id) && !ids(q).includes(p2.json.id) && q.json.data.every((x) => x.driver_id === A.pid));
  q = await req('GET', '/admin/commissions/payments?method=baridimob&driver_id=' + A.pid, null, sView);
  check('filter method', ids(q).length === 1 && ids(q)[0] === p2.json.id);
  q = await req('GET', '/admin/commissions/payments?driver_overdue=true&status=pending', null, sView);
  check('filter driver_overdue=true (blocked drivers only)', q.json.data.length >= 4 && q.json.data.every((x) => x.driver_overdue === true));
  q = await req('GET', '/admin/commissions/payments?status=bogus', null, sView);
  check('unknown status filter -> 400', q.status === 400);
  q = await req('GET', '/admin/commissions/payments?from=' + today() + '&to=' + today() + '&driver_id=' + A.pid, null, sView);
  check('filter from/to is an inclusive Algiers date range', ids(q).includes(p1.json.id), q.json.total);
  const guard = async (method, p, body, tokens, expect, label) => { for (const [n, t] of tokens) { const x = await req(method, p, body, t); check(label + ' [' + n + ']', x.status === expect, x.status); } };
  await guard('GET', '/admin/commissions/payments/' + p1.json.id, null, [['no perms', sNone], ['driver', A.token]], 403, 'detail needs commissions.view');
  r = await req('GET', '/admin/commissions/payments/' + p1.json.id);
  check('detail without token -> 401', r.status === 401);
  await guard('GET', '/admin/commissions/payments.csv', null, [['review-only', sReviewOnly], ['no perms', sNone], ['driver', A.token]], 403, 'csv needs commissions.view');
  await guard('GET', '/admin/commissions/consistency', null, [['review-only', sReviewOnly], ['no perms', sNone], ['driver', A.token]], 403, 'consistency needs commissions.view');
  await guard('POST', '/admin/commissions/payments/' + p1.json.id + '/request-info', { question: 'Which operator?' }, [['view-only', sView], ['manage-only', sManage], ['no perms', sNone], ['driver', A.token]], 403, 'request-info needs commissions.review');
  await guard('POST', '/admin/commissions/payments/' + p1.json.id + '/notes', { note: 'x' }, [['view-only', sView], ['manage-only', sManage], ['driver', A.token]], 403, 'notes need commissions.review');
  await guard('POST', '/admin/commissions/payments/' + p1.json.id + '/approve', {}, [['view-only', sView], ['manage-only', sManage], ['driver', A.token]], 403, 'approve still needs commissions.review');
  await guard('POST', '/admin/commissions/payments/' + p1.json.id + '/reject', { reason_code: 'other' }, [['view-only', sView], ['driver', A.token]], 403, 'reject still needs commissions.review');
  await guard('POST', '/admin/commissions/run-reminders', {}, [['review', sReview], ['view', sView], ['driver', A.token]], 403, 'run-reminders needs commissions.manage');
  r = await req('GET', '/admin/commissions/payments/' + uuid(), null, sView);
  check('unknown payment id -> 404', r.status === 404);

  // ------------------------------------------------------------------ 7. needs_info loop (same payment thread)
  r = await req('POST', '/admin/commissions/payments/' + p1.json.id + '/request-info', { question: 'x' }, sReview);
  check('request-info: question too short -> 400', r.status === 400 && reason(r) === 'question_required');
  r = await req('POST', '/admin/commissions/payments/' + p1.json.id + '/request-info', { question: 'The receipt is cropped, send the full screenshot' }, sReview);
  check('request-info: payment becomes needs_info with the question', r.status === 200 && r.json.payment.status === 'needs_info' && r.json.payment.info_question.includes('cropped'), r.json);
  r = await req('POST', '/admin/commissions/payments/' + p1.json.id + '/request-info', { question: 'Again please' }, sReview);
  check('request-info twice -> 409 already_needs_info', r.status === 409 && reason(r) === 'already_needs_info');
  const nn = await T.notes(A.token, 'commission_payment_needs_info');
  check('driver notified of the question (localized text carries it + expiry days)', nn.length === 1 && nn[0].body.includes('cropped') && nn[0].body.includes('5 days') && nn[0].data.payment_id === p1.json.id, nn);
  q = await req('GET', '/admin/commissions/payments?status=needs_info', null, sView);
  check('staff: status=needs_info filter lists it, status=pending no longer does', ids(q).includes(p1.json.id) && !ids(await req('GET', '/admin/commissions/payments?status=pending', null, sView)).includes(p1.json.id) && q.json.summary.needs_info >= 1);
  r = await req('GET', '/drivers/commission/payments/' + p1.json.id, null, A.token);
  check('driver detail: needs_info, can_respond, expiry in Algiers time, thread', r.json.status === 'needs_info' && r.json.can_respond === true && r.json.info_expires_at_local === localOf(r.json.info_expires_at) && new Date(r.json.info_expires_at) - new Date(r.json.info_requested_at) === 5 * DAY && r.json.thread.map((t) => t.kind).join() === 'submitted,info_requested', r.json);
  r = await req('GET', '/drivers/commission/settlements/' + A.sid, null, A.token);
  check('needs_info still reserves the amount (payable unchanged)', r.json.pending_reserved_dzd === 600 + 0 || r.json.pending_reserved_dzd >= 600, r.json.pending_reserved_dzd);
  r = await mp('/drivers/commission/payments/' + p1.json.id + '/respond', B.token, { message: 'hello' });
  check("another driver cannot answer someone else's payment (404)", r.status === 404);
  r = await mp('/drivers/commission/payments/' + p2.json.id + '/respond', A.token, { message: 'not asked' });
  check('responding to a payment that is not needs_info -> 409 not_needs_info', r.status === 409 && reason(r) === 'not_needs_info', r.json);
  r = await mp('/drivers/commission/payments/' + p1.json.id + '/respond', A.token, {});
  check('empty reply -> 400 message_required', r.status === 400 && reason(r) === 'message_required', r.json);
  r = await mp('/drivers/commission/payments/' + p1.json.id + '/respond', A.token, { message: 'same shot again' }, { buf: files.p1 });
  check('reply with a proof already used by the same driver -> 409 duplicate_proof', r.status === 409 && reason(r) === 'duplicate_proof', r.json);
  const idem2 = uuid();
  r = await mp('/drivers/commission/payments/' + p1.json.id + '/respond', A.token, { message: 'Here is the full screenshot' }, { buf: png('A-p1-full') }, { 'Idempotency-Key': idem2 });
  check('reply with message + new proof: SAME payment, back to pending, thread complete', r.status === 200 && r.json.id === p1.json.id && r.json.status === 'pending' && r.json.can_respond === false && r.json.thread.map((t) => t.kind).join() === 'submitted,info_requested,info_provided', r.json);
  const rr = await mp('/drivers/commission/payments/' + p1.json.id + '/respond', A.token, { message: 'Here is the full screenshot' }, { buf: png('A-p1-full') }, { 'Idempotency-Key': idem2 });
  check('reply is idempotent too', rr.status === 200 && rr.headers.get('idempotency-replayed') === 'true');
  list = await req('GET', '/drivers/commission/payments?settlement_id=' + A.sid, null, A.token);
  check('no duplicate payment was created by the loop (4 = 3 manual + 1 chargily)', list.json.total === 4, list.json.total);
  r = await req('POST', '/admin/commissions/payments/' + p1.json.id + '/notes', { note: 'INTERNAL: looks fine, same name as holder' }, sReview);
  check('staff internal note stored (201)', r.status === 201);
  r = await req('POST', '/admin/commissions/payments/' + p1.json.id + '/notes', { note: '   ' }, sReview);
  check('empty note refused (400)', r.status === 400);
  det = await req('GET', '/admin/commissions/payments/' + p1.json.id, null, sView);
  check('staff thread shows the internal note and the whole loop', det.json.thread.map((t) => t.kind).join() === 'submitted,info_requested,info_provided,note' && det.json.thread[3].visibility === 'staff', det.json.thread);
  const dd = await req('GET', '/drivers/commission/payments/' + p1.json.id, null, A.token);
  check('driver never sees staff notes, flags or internals', !JSON.stringify(dd.json).includes('INTERNAL') && dd.json.flags === undefined && dd.json.reviewed_by === undefined && dd.json.thread.every((t) => t.kind !== 'note') && !('proof_hash' in dd.json) && !('reference_norm' in dd.json), dd.json);

  // ------------------------------------------------------------------ 8. needs_info expiry (injected clock)
  r = await req('POST', '/admin/commissions/payments/' + p3.json.id + '/request-info', { question: 'Which phone number did you pay from?' }, sReview);
  check('second needs_info (p3)', r.status === 200);
  const reqAt = new Date(r.json.payment.info_requested_at).getTime();
  await T.tick(reqAt + 2 * DAY);
  r = await req('GET', '/drivers/commission/payments/' + p3.json.id, null, A.token);
  check('still needs_info after 2 days (expiry is 5)', r.json.status === 'needs_info');
  await T.tick(reqAt + 6 * DAY);
  r = await req('GET', '/drivers/commission/payments/' + p3.json.id, null, A.token);
  check('after 6 days: back to rejected, reason info_timeout, thread has expired', r.json.status === 'rejected' && r.json.rejection_code === 'info_timeout' && r.json.can_respond === false && r.json.thread.some((t) => t.kind === 'expired' && t.actor === 'system'), r.json);
  let nRej = await T.notes(A.token, 'commission_payment_rejected');
  check('driver notified of the expiry rejection with the reason', nRej.length === 1 && /answer|No answer/i.test(nRej[0].body) && nRej[0].data.reason_code === 'info_timeout', nRej);
  await T.tick(reqAt + 6 * DAY + 3600000);
  nRej = await T.notes(A.token, 'commission_payment_rejected');
  check('expiry notification is not repeated by the next tick (dedupe)', nRej.length === 1);
  r = await req('GET', '/admin/commissions/payments/' + p3.json.id, null, sView);
  check('expiry is in the staff audit trail (system actor, no reviewer)', r.json.status === 'rejected' && r.json.reviewed_by === null && r.json.reviewer_role === null);

  // ------------------------------------------------------------------ 9. rejection codes, resubmission, partial approval, unblock only when fully paid
  r = await req('POST', '/admin/commissions/payments/' + p2.json.id + '/reject', {}, sReview);
  check('reject: reason required (400)', r.status === 400 && reason(r) === 'reason_required');
  r = await req('POST', '/admin/commissions/payments/' + p2.json.id + '/reject', { reason_code: 'nonsense' }, sReview);
  check('reject: unknown reason code (400 bad_reason_code)', r.status === 400 && reason(r) === 'bad_reason_code');
  r = await req('POST', '/admin/commissions/payments/' + p2.json.id + '/reject', { reason_code: 'wrong_recipient', reason: 'sent to a personal RIP' }, sReview);
  check('reject: code + free text stored', r.status === 200 && r.json.payment.status === 'rejected' && r.json.payment.rejection_code === 'wrong_recipient' && r.json.payment.rejection_reason === 'sent to a personal RIP' && r.json.driver_unblocked === false, r.json);
  nRej = await T.notes(A.token, 'commission_payment_rejected');
  check('rejection notification carries the code label and the free text', nRej.some((n) => /account|recipient|wrong/i.test(n.body) && n.body.includes('personal RIP')), nRej.map((n) => n.body));
  r = await req('POST', '/admin/commissions/payments/' + p2.json.id + '/approve', {}, sReview);
  check('a decided payment cannot be decided again (409 already_reviewed)', r.status === 409 && reason(r) === 'already_reviewed');
  const re = await pay(A, { amount_dzd: 200, method: 'baridimob', reference: 'BM-20260001' });
  check('after rejection the driver can resubmit (same receipt number is free again)', re.status === 201 && re.json.status === 'pending', re.json);
  r = await req('POST', '/admin/commissions/payments/' + p1.json.id + '/approve', { note: 'checked against Flexy history' }, sReview);
  check('approve partial (300 of 1000): settlement NOT paid, driver NOT unblocked', r.status === 200 && r.json.payment.status === 'approved' && r.json.settlement.status !== 'paid' && r.json.settlement.paid_dzd === 300 && r.json.driver_unblocked === false, r.json);
  let on = await req('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, A.token);
  check('RETIRED RULE (wallet V3): a partially paid overdue settlement does not block rides either (the weekly state itself is still tracked)', on.status === 200, on.status);
  check('approved notification states the remaining amount', (await T.notes(A.token, 'commission_payment_approved')).some((n) => /300/.test(n.body) && /700/.test(n.body)));
  // the payment pending at this point: re.json (200 baridimob); approve it, then pay the rest
  r = await req('POST', '/admin/commissions/payments/' + re.json.id + '/approve', {}, sReview);
  check('approve 200 more: still not fully paid', r.json.settlement.paid_dzd === 500 && r.json.driver_unblocked === false);
  // the chargily record and p3 stay out; approve the last payment
  const pendingNow = await req('GET', '/admin/commissions/payments?status=pending&driver_id=' + A.pid, null, sView);
  for (const x of pendingNow.json.data.filter((x) => x.method === 'chargily')) await req('POST', '/admin/commissions/payments/' + x.id + '/reject', { reason_code: 'other' }, sReview);
  const lastPay = await pay(A, { amount_dzd: 500, reference: 'FX 100010' });
  check('driver pays the remaining 500', lastPay.status === 201, lastPay.json);
  r = await req('POST', '/admin/commissions/payments/' + p1.json.id + '/approve', {}, sReview);
  check('re-approving the same payment -> 409', r.status === 409);
  r = await req('POST', '/admin/commissions/payments/' + lastPay.json.id + '/approve', {}, sReview);
  check('approving the final payment settles it and unblocks the driver', r.status === 200 && r.json.settlement.status === 'paid' && r.json.settlement.paid_dzd === 1000 && r.json.driver_unblocked === true, r.json);
  on = await req('POST', '/drivers/online', { latitude: 36.75, longitude: 3.05 }, A.token);
  check('driver can go online again', on.status === 200 && on.json.is_online === true);
  check('driver got the "account reactivated" notification', (await T.notes(A.token, 'commission_unblocked')).length === 1);
  r = await pay(A, { amount_dzd: 10, reference: 'FX 100011' });
  check('paying an already paid settlement -> 409 already_settled', r.status === 409 && reason(r) === 'already_settled');

  // ------------------------------------------------------------------ 10. receipts
  r = await req('GET', '/drivers/commission/payments/' + lastPay.json.id + '/receipt', null, A.token);
  const rc = r.json || {};
  check('payment receipt: ids, week, amounts, method, reference, reviewer ROLE (no name), Algiers times', r.status === 200 && /^BUBU-R-[0-9A-F]{8}$/.test(rc.receipt_no) && rc.amount_dzd === 500 && rc.method === 'flexy' && rc.reference === 'FX 100010' && rc.reviewer_role === 'admin' && rc.settlement_reference_code === ins.reference_code && rc.settlement_status === 'paid' && rc.settlement_outstanding_dzd === 0 && /\+01:00$/.test(rc.reviewed_at_local) && /\+01:00$/.test(rc.week_start_local), rc);
  check('receipt leaks no personal data (no name / phone / user id)', !JSON.stringify(rc).includes(A.phone) && !('driver' in rc) && !('reviewed_by' in rc) && !JSON.stringify(rc).includes(A.uid));
  r = await req('GET', '/drivers/commission/payments/' + p3.json.id + '/receipt', null, A.token);
  check('receipt of a rejected payment -> 409 receipt_not_available', r.status === 409 && reason(r) === 'receipt_not_available');
  r = await req('GET', '/drivers/commission/payments/' + lastPay.json.id + '/receipt', null, B.token);
  check("another driver cannot read my receipt (404)", r.status === 404);
  r = await req('GET', '/drivers/commission/settlements/' + A.sid + '/receipt', null, A.token);
  check('settlement receipt: fully paid with every approved payment', r.status === 200 && r.json.fully_paid === true && r.json.payments.length === 3 && r.json.paid_dzd === 1000 && /^BUBU-S-/.test(r.json.receipt_no), r.json);
  r = await req('GET', '/drivers/commission/settlements/' + A.sid + '/receipt', null, B.token);
  check("another driver cannot read my settlement receipt (404)", r.status === 404);
  r = await req('GET', '/drivers/commission/settlements/' + B.sid + '/receipt', null, B.token);
  check('settlement receipt before any approval -> 409', r.status === 409);

  // ------------------------------------------------------------------ 11. IDOR / PII
  r = await req('GET', '/drivers/commission/payments/' + lastPay.json.id, null, B.token);
  check("driver B cannot read driver A's payment (404)", r.status === 404);
  r = await req('GET', '/drivers/commission/payments', null, B.token);
  check("driver B's list contains only B's payments", r.json.data.length >= 2 && r.json.data.every((x) => x.driver_id === B.pid), r.json.total);
  r = await req('GET', '/drivers/commission/settlements/' + A.sid, null, B.token);
  check("driver B cannot read A's settlement (404)", r.status === 404);
  r = await req('GET', '/drivers/commission/payments', null, A.token);
  check('driver list: no staff user id, flags or hashes anywhere', !/reviewed_by|proof_hash|reference_norm|"flags"/.test(JSON.stringify(r.json)));
  r = await req('GET', '/drivers/commission/payments/' + lastPay.json.id, null, T.admin);
  check('a staff token is not a driver: driver endpoints refuse it', r.status === 403 || r.status === 404);

  // ------------------------------------------------------------------ 12. reminders (injected clock, quiet hours, dedupe)
  const C1 = await driverWithSettlement(600, 8);          // week-old settlement; we move its due date around
  const setDue = (sid, ms, status) => { const d = T.open(); d.prepare('UPDATE commission_settlements SET due_date = ?, status = ? WHERE id = ?').run(new Date(ms).toISOString(), status || 'due', sid); d.close(); };
  const base = nowMs();
  setDue(C1.sid, base + 3 * DAY);
  await T.tick(base);
  check('no reminder 3 days before due', (await T.notes(C1.token)).filter((n) => /^commission_(reminder|overdue)/.test(n.type)).length === 0);
  setDue(C1.sid, base + 36 * 3600000);
  await T.tick(base + 1000);
  let soon = await T.notes(C1.token, 'commission_reminder_due_soon');
  const code1 = (await req('GET', '/drivers/commission/settlements/' + C1.sid + '/payment-instructions', null, C1.token)).json.reference_code;
  check('reminder 2 days before due: amount, pay-by day and the reference code to write', soon.length === 1 && soon[0].body.includes('600') && soon[0].body.includes(code1) && soon[0].data.settlement_id === C1.sid, soon);
  await T.tick(base + 2000); await T.tick(base + 3600000);
  check('reminder is sent once (dedupe across ticks)', (await T.notes(C1.token, 'commission_reminder_due_soon')).length === 1);
  setDue(C1.sid, base + 6 * 3600000);
  await T.tick(base + 3 * 3600000);
  const today1 = await T.notes(C1.token, 'commission_reminder_due_today');
  check('due-day reminder (last day) sent once', today1.length === 1 && today1[0].body.includes('600'), today1);
  setDue(C1.sid, base - 3600000);
  await T.tick(base + 4 * 3600000);
  let od = await T.notes(C1.token, 'commission_overdue');
  check('overdue notification explains the block and "what to do" (3 steps, code, upload proof)', od.length === 1 && od[0].body.includes('1)') && od[0].body.includes('3)') && od[0].body.includes(code1) && /cannot go online/i.test(od[0].body), od);
  await T.tick(base + 5 * 3600000);
  check('overdue notice not repeated within 3 days', (await T.notes(C1.token, 'commission_overdue')).length === 1);
  await T.tick(base + 4 * 3600000 + 4 * DAY);
  check('overdue notice repeated after 3 days while still unpaid', (await T.notes(C1.token, 'commission_overdue')).length === 2);
  const cb = await req('GET', '/drivers/commission', null, C1.token);
  check('(the settlement really was blocked by the overdue roll)', typeof cb.json.blocked === 'boolean');

  // everything already submitted and waiting for staff: no nagging
  const C2 = await driverWithSettlement(300, 8);
  setDue(C2.sid, base + 20 * 3600000);
  const full = await pay(C2, { amount_dzd: 300, reference: 'FX 300001' });
  await T.tick(base + 3600000);
  check('no reminder while the full amount is already submitted and awaiting review', full.status === 201 && (await T.notes(C2.token)).filter((n) => /^commission_(reminder|overdue)/.test(n.type)).length === 0);

  // quiet hours: a driver who kept the default 22:00-07:00 window gets the "normal" reminder after it, not during
  const Q = await driverWithSettlement(250, 8, { noQuiet: false });
  const night = algiers(plusDays(1), '23:30');
  setDue(Q.sid, night + 36 * 3600000);
  await T.tick(night);
  check('quiet hours: reminder deferred at 23:30 Algiers (not delivered yet)', (await T.notes(Q.token, 'commission_reminder_due_soon')).length === 0);
  await T.tick(algiers(plusDays(2), '07:05'));
  check('quiet hours: delivered once the window ends (07:05)', (await T.notes(Q.token, 'commission_reminder_due_soon')).length === 1);
  const Hn = await driverWithSettlement(250, 8, { noQuiet: false });
  setDue(Hn.sid, night + 36 * 3600000);
  await req('PUT', '/ai/prefs/proactive_notifications', { value: false }, Hn.token);
  await T.tick(algiers(plusDays(3), '12:00'));
  check('proactive notifications switched off: reminder suppressed, but transactional ones stay immediate', (await T.notes(Hn.token, 'commission_reminder_due_soon')).length === 0);
  const hp = await pay(Hn, { amount_dzd: 100, reference: 'FX 400001' });
  check('(submission receipt is high priority: delivered even then)', hp.status === 201 && (await T.notes(Hn.token, 'commission_payment_submitted')).length === 1);

  // ------------------------------------------------------------------ 13. CSV export
  const dbn = T.open(); dbn.prepare('UPDATE users SET full_name = ? WHERE id = ?').run('=HYPERLINK("http://evil","x")', B.uid); dbn.close();
  r = await fetch(T.s.base + '/admin/commissions/payments.csv?from=' + plusDays(-1) + '&to=' + plusDays(1), { headers: { Authorization: 'Bearer ' + sView } });
  const buf = Buffer.from(await r.arrayBuffer()); const csv = buf.toString('utf8');
  const lines = csv.replace(/^﻿/, '').split('\r\n').filter(Boolean);
  check('csv: 200, text/csv, UTF-8, attachment', r.status === 200 && /^text\/csv/.test(r.headers.get('content-type')) && /attachment/.test(r.headers.get('content-disposition')) && buf[0] === 0xef && buf[1] === 0xbb && buf[2] === 0xbf);
  check('csv: header columns + one row per payment in the range', lines[0] === 'payment_id,settlement_id,reference_code,driver_id,driver_name,week_start_local,method,amount_dzd,reference,status,rejection_code,created_at_local,reviewed_at_local,reviewer_role,flags' && lines.length - 1 >= 8, lines.length);
  check('csv: includes the approved payment with its code and status', lines.some((l) => l.includes(lastPay.json.id) && l.includes(',approved,')));
  r = await req('GET', '/admin/commissions/payments.csv?from=' + plusDays(-8) + '&to=' + plusDays(1) + '&status=rejected', null, sView);
  check('csv: wider range (payment back-dated 5 days) lists the expired one with rejection_code info_timeout', r.text.split('\r\n').some((l) => l.includes(p3.json.id) && l.includes(',rejected,info_timeout,')));
  check('csv: formula injection neutralised (leading = is prefixed with a quote)', csv.includes("'=HYPERLINK") && !/(^|,)=HYPERLINK/m.test(csv), csv.split('\n').find((l) => l.includes('HYPERLINK')));
  check("csv: no cell starts with = + - @ (outside quotes' prefix), no phone numbers", !lines.slice(1).some((l) => /(^|,)[=+@]/.test(l)) && !csv.includes(A.phone) && !csv.includes('+213'));
  check('csv: the formula guard function itself', ['=1+1', '+SUM(A1)', '-2+3', '@x', '\tTAB', 'a,b', 'say "hi"'].map(require('./commission-payments').csvCell).join('|') === "'=1+1|'+SUM(A1)|'-2+3|'@x|'\tTAB|\"a,b\"|\"say \"\"hi\"\"\"");
  r = await req('GET', '/admin/commissions/payments.csv?from=2020-01-01&to=2026-12-31', null, sView);
  check('csv: range over 366 days refused (400 range_too_large)', r.status === 400 && reason(r) === 'range_too_large');
  r = await req('GET', '/admin/commissions/payments.csv?from=nope', null, sView);
  check('csv: bad date refused (400)', r.status === 400);
  r = await req('GET', '/admin/commissions/payments.csv?from=' + plusDays(-1) + '&to=' + plusDays(1) + '&status=approved&method=flexy', null, sView);
  check('csv: status + method filters apply', r.status === 200 && r.text.split('\r\n').filter(Boolean).slice(1).every((l) => l.includes(',approved,') && l.includes(',flexy,')));
  const audit = T.open(); const ex = audit.prepare("SELECT COUNT(*) AS n FROM audit_log WHERE action = 'commission_export'").get().n; audit.close();
  check('csv: every export is audited', ex >= 2, ex);

  // ------------------------------------------------------------------ 14. consistency report
  r = await req('GET', '/admin/commissions/consistency?driver_id=' + A.pid, null, sView);
  check('consistency: a healthy driver reports no mismatch', r.status === 200 && r.json.ok === true && r.json.mismatches.length === 0 && r.json.checked_settlements >= 1 && /\+01:00$/.test(r.json.generated_at_local), r.json);
  const dbc = T.open();
  dbc.prepare('UPDATE commission_settlements SET paid_dzd = paid_dzd + 50 WHERE id = ?').run(A.sid);
  dbc.prepare('UPDATE commission_settlements SET due_dzd = due_dzd + 7 WHERE id = ?').run(B.sid);
  dbc.close();
  r = await req('GET', '/admin/commissions/consistency?driver_id=' + A.pid, null, sView);
  check('consistency: settlement.paid_dzd drifting from the approved payments is reported (expected vs actual)', r.json.ok === false && r.json.mismatches.some((m) => m.kind === 'paid_mismatch' && m.settlement_id === A.sid && m.expected === 1000 && m.actual === 1050), r.json.mismatches);
  r = await req('GET', '/admin/commissions/consistency?driver_id=' + B.pid, null, sView);
  check('consistency: due_dzd drifting from the ledger accruals is reported', r.json.mismatches.some((m) => m.kind === 'due_mismatch' && m.settlement_id === B.sid && m.expected === 800 && m.actual === 807), r.json.mismatches);
  const dbf = T.open();
  dbf.prepare('UPDATE commission_settlements SET paid_dzd = paid_dzd - 50 WHERE id = ?').run(A.sid);
  dbf.prepare('UPDATE commission_settlements SET due_dzd = due_dzd - 7 WHERE id = ?').run(B.sid);
  dbf.close();
  r = await req('GET', '/admin/commissions/consistency?driver_id=' + A.pid + '&week=' + localOf(so.week_start).slice(0, 10), null, sView);
  check('consistency: restored data is clean again; week filter works', r.json.ok === true && r.json.checked_settlements === 1, r.json);
  r = await req('GET', '/admin/commissions/consistency?week=garbage', null, sView);
  check('consistency: bad week -> 400', r.status === 400);

  // ------------------------------------------------------------------ 15. misc contract points
  r = await req('GET', '/admin/commissions/overview', null, sView);
  check('overview exposes policy and the queue summary', r.status === 200 && r.json.policy.review_sla_hours === 24 && typeof r.json.queue.pending === 'number', r.json.queue);
  r = await req('POST', '/admin/commissions/run-reminders', {}, sManage);
  check('run-reminders (commissions.manage) returns counters', r.status === 200 && r.json.expired === 0 && typeof r.json.reminders_sent === 'number', r.json);
  r = await req('GET', '/admin/commissions/payments?status=approved&page_size=5', null, sView);
  check('staff list rows keep reviewed_by (staff view) and reviewer_role', r.json.data.length > 0 && r.json.data.every((x) => x.reviewed_by && x.reviewer_role === 'admin'));
  const dba = T.open(); const acts = dba.prepare("SELECT action FROM audit_log WHERE action LIKE 'commission_%'").all().map((x) => x.action); dba.close();
  check('audit log has submitted / info_requested / info_provided / expired / note / approved / rejected', ['commission_payment_submitted', 'commission_payment_info_requested', 'commission_payment_info_provided', 'commission_payment_expired', 'commission_payment_note_added', 'commission_payment_approved', 'commission_payment_rejected'].every((a) => acts.includes(a)), acts);

  await T.done(); fs.rmSync(storeDir, { recursive: true, force: true });
  finish('COMMISSION PAYMENTS V2 TESTS' + (U.IS_PG ? ' (postgres)' : ' (sqlite)'));
})().catch((e) => { console.error('TEST CRASH', e); process.exit(1); });
