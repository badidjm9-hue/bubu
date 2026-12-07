/* Commissions > Payments: manual payment review v2 (design/COMMISSION_PAYMENTS_V2.md section 4).
   Queue with filters + SLA/age, review dialog (proof, reference/amount checks, flags, thread, notes, approve / reject(code) / request info),
   CSV export and the consistency report. Backend enforces commissions.view / .review / .manage; the UI only hides what the role cannot do. */
import { h, icon, badge, person, kv, stateView, loadInto, select, toast, errMsg, confirmDialog, busy, banner, kpi, amount, openDialog, table, dataList, clear } from '../ui.js';
import { t, fmtDate, fmtNum, enumLabel, fmtDzd } from '../i18n.js';
import { get, post, api } from '../api.js';
import { can } from '../state.js';

const REJECT_CODES = ['proof_unreadable', 'amount_mismatch', 'reference_not_found', 'wrong_recipient', 'duplicate_proof', 'suspected_fraud', 'other'];
const CHECKS = ['due_mismatch', 'paid_mismatch', 'overpaid', 'status_mismatch', 'reserved_exceeds_outstanding', 'approved_on_waived', 'unrolled_accrual'];
const TZ = 'Africa/Algiers';
const dt = (iso) => (iso ? fmtDate(iso, { day: '2-digit', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit', timeZone: TZ }) : '-');
const norm = (s) => String(s || '').toUpperCase().replace(/[^A-Z0-9]/g, '');
const open = (p) => p.status === 'pending' || p.status === 'needs_info';
export function ageText(hours) { const n = Math.round(hours || 0); return n < 24 ? t('commissions.age_h', { n: fmtNum(n) }) : t('commissions.age_dh', { d: fmtNum(Math.floor(n / 24)), h: fmtNum(n % 24) }); }
/** Age/SLA badge for an open payment; closed payments show a dash. */
export function ageBadge(p) {
  if (!open(p)) return h('span', { class: 'muted' }, '-');
  const tn = p.sla_breached ? 'bad' : p.age_bucket === 'aging' ? 'warn' : 'ok';
  return badge('age', ageText(p.age_hours) + (p.sla_breached ? ' · ' + t('commissions.sla_late') : ''), tn);
}
const flagLabel = (f) => t('commissions.flag_' + f);

/* ------------------------------------------------------------------ payments tab (queue) */
export async function paymentsTab(body) {
  const f = { status: 'pending', method: '', age_bucket: '', driver_overdue: '', flagged: '', order: 'oldest', from: '', to: '', week: '' };
  const kp = h('div', { class: 'kpi-grid k5', 'data-testid': 'pay-kpis' });
  const kpis = (s) => { clear(kp); kp.append(
    kpi({ label: t('commissions.q_pending'), value: fmtNum(s.pending), icon: 'payment_due', tile: 'amber' }),
    kpi({ label: t('commissions.q_needs_info'), value: fmtNum(s.needs_info), icon: 'chat', tile: 'amber' }),
    kpi({ label: t('commissions.q_flagged'), value: fmtNum(s.flagged), icon: 'warning', tile: 'burgundy', tone2: s.flagged ? 'burgundy' : '' }),
    kpi({ label: t('commissions.q_stale'), value: fmtNum(s.stale), icon: 'clock', tile: 'burgundy', tone2: s.stale ? 'burgundy' : '', note: t('commissions.q_stale_note') }),
    kpi({ label: t('commissions.q_oldest'), value: s.oldest_pending_age_hours == null ? '-' : ageText(s.oldest_pending_age_hours), icon: 'history', note: t('commissions.q_sla', { n: fmtNum(s.sla_hours) }) })); };
  const refresh = () => { dl.reload(); window.dispatchEvent(new Event('bubu:refresh-badges')); };
  const dl = dataList({
    label: t('commissions.tab_payments'),
    columns: [
      { label: t('rides.col_driver'), render: (p) => h('div', { class: 'stack', style: { gap: '4px', alignItems: 'flex-start' } }, person((p.driver && p.driver.full_name) || '-', p.driver && p.driver.phone), p.driver_overdue ? badge('blocked', t('commissions.blocked_badge'), 'bad') : null) },
      { label: t('commissions.amount'), cls: 'right', render: (p) => h('div', { class: 'stack', style: { gap: '2px', alignItems: 'flex-end' } }, amount(p.amount_dzd), h('span', { class: 'row muted', style: { gap: '6px', flexWrap: 'nowrap', fontSize: '13px' } }, icon(p.method === 'flexy' ? 'flexy' : p.method === 'baridimob' ? 'baridimob' : 'chargily', 'sm'), enumLabel('method', p.method))) },
      { label: t('commissions.reference'), render: (p) => h('div', null, h('div', null, p.reference || '-'), h('div', { class: 'muted', style: { fontSize: '12px' } }, (p.settlement && p.settlement.reference_code) || '')) },
      { label: t('common.status'), render: (p) => h('div', { class: 'chips' }, badge(p.status), ...(p.flags || []).map((x) => badge(x, flagLabel(x), 'bad'))) },
      { label: t('commissions.age'), render: ageBadge },
    ],
    load: async (page, size) => { const r = await get('/admin/commissions/payments', { page, page_size: size, ...f }); if (r.summary) kpis(r.summary); return r; },
    onRow: (p) => paymentDialog(p, refresh),
    empty: stateView('empty', { title: t('commissions.no_payments_title'), text: t('commissions.no_payments_text') }),
  });
  const sel = (key, opts, label, testid) => select(opts, f[key], { 'aria-label': label, 'data-testid': testid, onchange: (e) => { f[key] = e.target.value; dl.reload(1); } });
  const chk = (key, label, testid) => h('label', { class: 'row', style: { gap: '8px', minHeight: '44px' } }, h('input', { type: 'checkbox', 'data-testid': testid, onchange: (e) => { f[key] = e.target.checked ? 'true' : ''; dl.reload(1); } }), label);
  const date = (key, label, testid) => h('label', { class: 'row', style: { gap: '8px', flexWrap: 'nowrap' } }, h('span', { class: 'muted' }, label), h('input', { class: 'input', type: 'date', 'aria-label': label, 'data-testid': testid, style: { width: 'auto' }, onchange: (e) => { f[key] = e.target.value; if (key === 'week') { f.from = ''; f.to = ''; } dl.reload(1); } }));
  const exp = h('button', { class: 'btn glass-btn', type: 'button', 'data-testid': 'export-csv', onclick: () => busy(exp, () => exportCsv(f)) }, icon('export', 'sm'), t('commissions.export_csv'));
  const st = ['pending', 'needs_info', 'approved', 'rejected'];
  body.append(kp, banner(t('commissions.verify_note')), h('section', { class: 'glass card' },
    h('div', { class: 'toolbar' },
      sel('status', [['', t('common.all_statuses')], ...st.map((s) => [s, enumLabel('status', s)])], t('common.status'), 'payment-status'),
      sel('method', [['', t('commissions.all_methods')], ...['flexy', 'baridimob', 'chargily'].map((m) => [m, enumLabel('method', m)])], t('commissions.method'), 'payment-method'),
      sel('age_bucket', [['', t('commissions.all_ages')], ...['fresh', 'aging', 'stale'].map((b) => [b, t('commissions.bucket_' + b)])], t('commissions.age'), 'payment-age'),
      sel('order', [['oldest', t('commissions.sort_oldest')], ['newest', t('commissions.sort_newest')]], t('commissions.sort'), 'payment-order'),
      chk('driver_overdue', t('commissions.f_overdue'), 'f-overdue'), chk('flagged', t('commissions.f_flagged'), 'f-flagged')),
    h('div', { class: 'toolbar' }, date('from', t('common.from'), 'f-from'), date('to', t('common.to'), 'f-to'), date('week', t('commissions.f_week'), 'f-week'), exp,
      h('button', { class: 'btn glass-btn', type: 'button', onclick: () => dl.reload() }, icon('history', 'sm'), t('common.refresh'))),
    h('p', { class: 'card-sub' }, t('commissions.export_hint')), dl.el));
  dl.reload(1);
}

/** CSV export: the same from/to/week/status/method filters as the queue; with none of them the server exports the current week. */
async function exportCsv(f) {
  try {
    const blob = await api('GET', '/admin/commissions/payments.csv', { query: { from: f.from, to: f.to, week: f.week, status: f.status, method: f.method }, blob: true });
    const a = h('a', { href: URL.createObjectURL(blob), download: 'commission-payments' + (f.week ? '-' + f.week : f.from || f.to ? '-' + (f.from || '') + '_' + (f.to || '') : '') + '.csv' });
    document.body.append(a); a.click(); setTimeout(() => { URL.revokeObjectURL(a.href); a.remove(); }, 500); toast(t('commissions.export_done'));
  } catch (e) { toast(errMsg(e), 'bad'); }
}

/* ------------------------------------------------------------------ proof viewer */
/** Same-origin storage links only are rendered; any other link is shown as text + a rel=noopener link when http(s). Nothing external is ever loaded into the page. */
export function proofView(p) {
  const url = p.proof_download_url; const wrap = h('div', { class: 'stack', 'data-testid': 'proof-box' }, h('h3', null, t('commissions.proof')));
  if (!url) { wrap.append(banner(t('commissions.no_proof_text'), 'warn', 'warning')); return wrap; }
  let u = null; try { u = new URL(url, location.origin); } catch (_) { /* malformed */ }
  const same = !!u && u.origin === location.origin && !url.startsWith('//'); const web = !!u && /^https?:$/.test(u.protocol);
  const pdf = /pdf/i.test(p.proof_mime || '') || /\.pdf(\?|$)/i.test(url);
  if (same && !pdf) {
    const img = h('img', { class: 'proof-img', src: url, alt: t('commissions.proof'), referrerpolicy: 'no-referrer', onerror: (e) => e.target.replaceWith(banner(t('commissions.proof_unviewable'), 'warn', 'warning')) });
    const zoom = h('button', { class: 'btn glass-btn sm', type: 'button', 'aria-pressed': 'false', 'data-testid': 'proof-zoom', onclick: () => { const z = box.classList.toggle('zoomed'); zoom.setAttribute('aria-pressed', String(z)); } }, icon('visibility', 'sm'), t('commissions.proof_zoom'));
    const box = h('div', { class: 'proof-frame' }, img); wrap.append(box, h('div', { class: 'row' }, zoom));
  } else if (!same) wrap.append(banner(web ? t('commissions.external_proof') : t('commissions.proof_unviewable'), 'warn', 'warning'));
  if (u && (same || web)) wrap.append(h('a', { class: 'btn glass-btn', href: u.href, target: '_blank', rel: 'noopener noreferrer', 'data-testid': 'view-proof' }, icon('export', 'sm'), t('commissions.view_proof')));
  if (p.proof_size) wrap.append(h('p', { class: 'card-sub' }, (p.proof_mime || '') + ' · ' + fmtNum(Math.round(p.proof_size / 1024)) + ' KB'));
  return wrap;
}

/* ------------------------------------------------------------------ review dialog */
function checks(p) {
  const s = p.settlement || {}; const out = []; const code = s.reference_code || p.settlement_reference_code; const ref = p.reference || '';
  // The driver writes the BUBU code in the transfer NOTE and enters the operator receipt number as `reference` (contract 2.3), so a plain difference is expected: only a BUBU-looking value that is not the code is a real mismatch.
  const refRow = !ref ? ['warn', t('commissions.ref_missing')] : norm(ref).includes(norm(code)) ? ['ok', t('commissions.ref_has_code')] : /^BUBU/i.test(ref.trim()) ? ['bad', t('commissions.ref_mismatch', { code })] : ['neutral', t('commissions.ref_receipt_no', { code })];
  out.push({ key: 'ref', tone: refRow[0], text: refRow[1] });
  if (open(p) && s.outstanding_dzd != null) {
    const rest = Math.round((s.outstanding_dzd - p.amount_dzd) * 100) / 100;
    out.push({ key: 'amt', ...(rest < -0.005 ? { tone: 'bad', text: t('commissions.amt_over', { amt: fmtDzd(s.outstanding_dzd) }) } : rest < 0.005 ? { tone: 'ok', text: t('commissions.amt_full') } : { tone: 'warn', text: t('commissions.amt_partial', { amt: fmtDzd(rest) }) }) });
  }
  return out;
}
const EVT_TONE = { approved: 'ok', rejected: 'bad', expired: 'bad', info_requested: 'muted', note: 'muted' };
function thread(list) {
  if (!list || !list.length) return h('p', { class: 'muted' }, t('commissions.thread_empty'));
  return h('ul', { class: 'timeline', 'data-testid': 'pay-thread' }, list.map((e) => h('li', { class: e.visibility === 'staff' ? 'staff-note' : '' },
    h('span', { class: 'dot ' + (EVT_TONE[e.kind] || '') }),
    h('div', { style: { minWidth: 0 } }, h('div', { class: 't-title' }, t('commissions.evt_' + e.kind) === 'commissions.evt_' + e.kind ? e.kind : t('commissions.evt_' + e.kind), ' ', e.visibility === 'staff' ? badge('internal', t('commissions.internal'), 'neutral') : h('span', { class: 'muted', style: { fontWeight: 500 } }, '· ' + enumLabel('actor', e.actor)) ),
      e.message ? h('div', { style: { overflowWrap: 'anywhere' } }, e.message) : null, h('div', { class: 't-sub' }, dt(e.created_at))))));
}

export function paymentDialog(row, done) {
  const box = h('div', { class: 'stack' }); let dlg;
  dlg = openDialog({ title: t('commissions.verify_title'), lead: '\u00a0', size: 'wide', body: box, actions: [] });
  const foot = dlg.el.querySelector('.form-actions'); const lead = dlg.el.querySelector('.lead');
  async function render() {
    clear(foot); foot.append(h('button', { class: 'btn glass-btn', type: 'button', onclick: () => dlg.close() }, t('common.close')));
    await loadInto(box, () => get('/admin/commissions/payments/' + row.id), (p) => { paint(p); }, { requireConnected: false });
  }
  function paint(p) {
    const review = can('commissions.review'); const canAct = review && open(p); const s = p.settlement || {};
    lead.textContent = ((p.driver && p.driver.full_name) || '-') + ' · ' + enumLabel('method', p.method) + ' · ' + fmtDzd(p.amount_dzd);
    const cks = checks(p); const dups = p.duplicates || [];
    const left = h('div', { class: 'stack' },
      h('div', { class: 'kpi-grid', style: { gridTemplateColumns: '1fr 1fr' } }, kpi({ label: t('commissions.amount'), value: fmtNum(p.amount_dzd), unit: t('cur.dzd'), icon: 'earnings', tile: 'green' }), kpi({ label: t('common.status'), value: enumLabel('status', p.status), icon: 'pending_review', tile: 'amber' })),
      open(p) ? h('div', { class: 'row', 'data-testid': 'pay-age' }, ageBadge(p), p.sla_due_at_local ? h('span', { class: 'muted' }, t('commissions.sla_due', { d: dt(p.sla_due_at) })) : null) : null,
      (p.flags || []).length ? h('div', { class: 'banner bad', role: 'note', 'data-testid': 'pay-flags' }, icon('warning', 'sm'), h('div', null, h('strong', null, t('commissions.flags_title')), h('ul', { class: 'plain' }, p.flags.map((x) => h('li', null, flagLabel(x)))), h('div', { class: 'card-sub' }, t('commissions.staff_only')))) : null,
      h('div', { class: 'stack', style: { gap: '8px' }, 'data-testid': 'pay-checks' }, cks.map((c) => h('div', { class: 'banner ' + (c.tone === 'neutral' ? '' : c.tone), role: 'note', 'data-check': c.key, 'data-tone': c.tone }, icon(c.tone === 'ok' ? 'check' : c.tone === 'bad' ? 'warning' : 'info', 'sm'), h('div', null, c.text)))),
      kv([[t('rides.col_driver'), p.driver ? h('span', null, p.driver.full_name || '-', ' ', p.driver_overdue ? badge('blocked', t('commissions.blocked_badge'), 'bad') : null) : '-'],
        [t('commissions.settlement'), s.reference_code ? h('span', null, s.reference_code, ' ', badge(s.status)) : '-'],
        [t('commissions.week'), s.week_start_local ? fmtDate(s.week_start_local, { day: '2-digit', month: 'short', year: 'numeric', timeZone: TZ }) : '-'],
        [t('commissions.due'), s.due_dzd == null ? '-' : fmtDzd(s.due_dzd) + ' · ' + t('commissions.paid') + ' ' + fmtDzd(s.paid_dzd) + ' · ' + t('commissions.outstanding') + ' ' + fmtDzd(s.outstanding_dzd)],
        [t('commissions.expected_code'), s.reference_code || null], [t('commissions.driver_reference'), p.reference],
        [t('commissions.submitted'), dt(p.created_at)], [t('commissions.reviewed_at'), p.reviewed_at ? dt(p.reviewed_at) + (p.reviewer_role ? ' · ' + enumLabel('role', p.reviewer_role) : '') : null],
        [t('commissions.reject_code'), p.rejection_code ? t('commissions.rc_' + p.rejection_code) : null], [t('commissions.reject_reason'), p.rejection_reason],
        [t('commissions.info_question'), p.info_question], [t('commissions.info_expires'), p.info_expires_at ? dt(p.info_expires_at) : null]].filter((r, n) => n < 7 || r[1])),
      !review ? banner(t('commissions.no_review_perm'), 'warn', 'lock') : null);
    const right = h('div', { class: 'stack' }, proofView(p),
      dups.length ? h('div', { class: 'stack', 'data-testid': 'pay-dups' }, h('h3', null, t('commissions.dups_title')), h('p', { class: 'card-sub' }, t('commissions.staff_only')),
        h('ul', { class: 'dup-list' }, dups.map((d) => h('li', null, badge(d.kind, t('commissions.dup_' + d.kind), 'bad'), h('span', { class: 'grow' }, ((d.driver && d.driver.full_name) || '-') + ' · ' + dt(d.created_at)), badge(d.status), h('button', { class: 'btn glass-btn sm', type: 'button', onclick: () => { dlg.close(); paymentDialog({ id: d.payment_id }, done); } }, t('common.open')))))) : null,
      h('div', { class: 'stack' }, h('h3', null, t('commissions.thread_title')), thread(p.thread)),
      review ? noteForm(p) : null);
    clear(box); box.append(h('div', { class: 'grid g2' }, left, right));
    clear(foot); foot.append(h('button', { class: 'btn glass-btn', type: 'button', onclick: () => dlg.close() }, t('common.close')));
    if (canAct && p.status === 'pending') foot.append(h('button', { class: 'btn glass-btn', type: 'button', 'data-testid': 'info-payment', onclick: () => askInfo(p) }, icon('chat', 'sm'), t('commissions.request_info')));
    if (canAct) foot.append(h('button', { class: 'btn danger', type: 'button', 'data-testid': 'reject-payment', onclick: () => rejectFlow(p) }, icon('reject', 'sm'), t('common.reject')),
      h('button', { class: 'btn primary', type: 'button', 'data-testid': 'approve-payment', onclick: () => approve(p) }, icon('check', 'sm white'), t('common.approve')));
  }
  function noteForm(p) {
    const ta = h('textarea', { class: 'textarea', rows: 2, maxlength: 1000, 'data-testid': 'note-text', placeholder: t('commissions.note_ph') }); const err = h('div', { class: 'field-err', role: 'alert', hidden: true });
    const btn = h('button', { class: 'btn glass-btn sm', type: 'button', 'data-testid': 'note-add', onclick: () => busy(btn, async () => {
      const note = ta.value.trim(); if (!note) { err.hidden = false; err.textContent = t('val.reason_min', { n: 1 }); ta.focus(); return; }
      try { await post('/admin/commissions/payments/' + p.id + '/notes', { note }); toast(t('commissions.note_added')); render(); } catch (e) { err.hidden = false; err.textContent = errMsg(e); }
    }) }, icon('plus', 'sm'), t('commissions.note_add'));
    return h('div', { class: 'stack', style: { gap: '8px' } }, h('label', { class: 'card-sub', for: 'pay-note' }, t('commissions.note_label')), (ta.id = 'pay-note', ta), err, h('div', null, btn));
  }
  async function approve(p) {
    const rest = p.settlement ? Math.round((p.settlement.outstanding_dzd - p.amount_dzd) * 100) / 100 : 0; let res;
    const r = await confirmDialog({ title: t('commissions.approve_title'), message: t('commissions.approve_text', { amt: fmtDzd(p.amount_dzd) }) + (rest > 0.005 ? ' ' + t('commissions.approve_partial', { amt: fmtDzd(rest) }) : ''), confirmLabel: t('common.approve'), onConfirm: async () => { res = await post('/admin/commissions/payments/' + p.id + '/approve', {}); } });
    if (r.ok) { toast(res && res.driver_unblocked ? t('commissions.approved_unblocked') : t('commissions.approved_ok')); dlg.close(); done(); }
  }
  function rejectFlow(p) {
    const code = select([['', t('commissions.rc_pick')], ...REJECT_CODES.map((c) => [c, t('commissions.rc_' + c)])], '', { 'data-testid': 'reject-code', id: 'rj-code' });
    const text = h('textarea', { class: 'textarea', id: 'cf-reason', rows: 3, maxlength: 500, 'data-testid': 'reject-text' });
    const e1 = h('div', { class: 'field-err', role: 'alert', hidden: true }); const e2 = h('div', { class: 'field-err', role: 'alert', hidden: true });
    const ok = h('button', { class: 'btn danger solid', type: 'button', 'data-testid': 'reject-confirm', onclick: () => busy(ok, async () => {
      const reason = text.value.trim(); e1.hidden = !!code.value; e1.textContent = t('commissions.rc_required'); e2.hidden = reason.length >= 3; e2.textContent = t('val.reason_min', { n: 3 });
      code.setAttribute('aria-invalid', String(!code.value)); text.setAttribute('aria-invalid', String(reason.length < 3)); if (!code.value) return code.focus(); if (reason.length < 3) return text.focus();
      try { await post('/admin/commissions/payments/' + p.id + '/reject', { reason_code: code.value, reason }); } catch (e) { e2.hidden = false; e2.textContent = errMsg(e); return; }
      toast(t('commissions.rejected_ok')); rj.close(); dlg.close(); done();
    }) }, t('common.reject'));
    const rj = openDialog({ title: t('commissions.reject_title'), lead: t('commissions.reject_text'), body: h('div', { class: 'stack' }, h('div', { class: 'field' }, h('label', { for: 'rj-code' }, t('commissions.reject_code') + ' *'), code, e1), h('div', { class: 'field' }, h('label', { for: 'cf-reason' }, t('commissions.reject_reason') + ' *'), text, e2)),
      actions: [h('button', { class: 'btn glass-btn', type: 'button', onclick: () => rj.close() }, t('common.cancel')), ok] });
  }
  async function askInfo(p) {
    const q = h('textarea', { class: 'textarea', id: 'info-q', rows: 3, maxlength: 500, 'data-testid': 'info-text' }); const err = h('div', { class: 'field-err', role: 'alert', hidden: true });
    const ok = h('button', { class: 'btn primary', type: 'button', 'data-testid': 'info-confirm', onclick: () => busy(ok, async () => {
      const question = q.value.trim(); if (question.length < 3) { err.hidden = false; err.textContent = t('val.reason_min', { n: 3 }); q.setAttribute('aria-invalid', 'true'); return q.focus(); }
      try { await post('/admin/commissions/payments/' + p.id + '/request-info', { question }); } catch (e) { err.hidden = false; err.textContent = errMsg(e); return; }
      toast(t('commissions.info_sent')); d2.close(); dlg.close(); done();
    }) }, t('commissions.info_send'));
    const d2 = openDialog({ title: t('commissions.request_info'), lead: t('commissions.info_text', { n: fmtNum(5) }), body: h('div', { class: 'field' }, h('label', { for: 'info-q' }, t('commissions.info_question') + ' *'), q, err), actions: [h('button', { class: 'btn glass-btn', type: 'button', onclick: () => d2.close() }, t('common.cancel')), ok] });
  }
  render();
}

/* ------------------------------------------------------------------ consistency report */
export async function consistencyTab(body, { openSettlement } = {}) {
  let week = '';
  const out = h('div', { class: 'stack', 'data-testid': 'cc-out' });
  const run = () => loadInto(out, () => get('/admin/commissions/consistency', { week }), (r) => {
    const by = {}; r.mismatches.forEach((m) => { (by[m.kind] = by[m.kind] || []).push(m); });
    const nSet = new Set(r.mismatches.map((m) => m.settlement_id || m.driver_id)).size; const fm = (v) => (typeof v === 'number' ? fmtDzd(v) : v == null ? '-' : String(v));
    return h('div', { class: 'stack' },
      h('div', { class: 'banner ' + (r.ok ? 'ok' : 'bad'), role: 'status', 'data-testid': 'cc-summary', 'data-ok': String(r.ok) }, icon(r.ok ? 'check' : 'warning', 'sm'), h('div', null, h('strong', null, r.ok ? t('commissions.cc_ok', { n: fmtNum(r.checked_settlements) }) : t('commissions.cc_bad', { n: fmtNum(r.mismatches.length), s: fmtNum(nSet), c: fmtNum(r.checked_settlements) })), h('div', { class: 'card-sub' }, t('commissions.cc_generated', { d: dt(r.generated_at) })))),
      h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('commissions.cc_checks'))),
        table([{ label: t('commissions.cc_check'), render: (k) => h('div', null, h('strong', null, t('commissions.cc_' + k)), h('div', { class: 'card-sub' }, t('commissions.cc_' + k + '_d'))) }, { label: t('common.status'), render: (k) => (by[k] ? badge(k, t('commissions.cc_mismatch', { n: fmtNum(by[k].length) }), 'bad') : badge(k, t('commissions.cc_pass'), 'ok')) }], CHECKS, { label: t('commissions.cc_checks') })),
      r.mismatches.length ? h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('commissions.cc_rows'))),
        table([{ label: t('commissions.cc_check'), render: (m) => badge(m.kind, t('commissions.cc_' + m.kind), 'bad') },
          { label: t('commissions.settlement'), render: (m) => (m.settlement_id && openSettlement ? h('button', { class: 'btn glass-btn sm', type: 'button', onclick: () => openSettlement(m.settlement_id, run) }, String(m.settlement_id).slice(0, 8)) : h('a', { href: '#/commissions/driver/' + m.driver_id }, String(m.driver_id).slice(0, 8))) },
          { label: t('commissions.cc_expected'), cls: 'right', render: (m) => fm(m.expected) }, { label: t('commissions.cc_actual'), cls: 'right', render: (m) => fm(m.actual) }, { label: t('commissions.cc_detail'), render: (m) => m.detail }], r.mismatches, { label: t('commissions.cc_rows') })) : null);
  });
  const wk = h('input', { class: 'input', type: 'date', 'aria-label': t('commissions.f_week'), 'data-testid': 'cc-week', style: { width: 'auto' }, onchange: (e) => { week = e.target.value; run(); } });
  body.append(banner(t('commissions.cc_intro')), h('section', { class: 'glass card' }, h('div', { class: 'toolbar' }, h('label', { class: 'row', style: { gap: '8px', flexWrap: 'nowrap' } }, h('span', { class: 'muted' }, t('commissions.f_week')), wk),
    h('button', { class: 'btn primary', type: 'button', 'data-testid': 'cc-run', onclick: run }, icon('history', 'sm white'), t('commissions.cc_run'))), out));
  run();
}

/** "Run reminders" (commissions.manage on the backend, same gate as run-settlement). */
export async function runReminders() {
  let res; const r = await confirmDialog({ title: t('commissions.rem_title'), message: t('commissions.rem_text'), confirmLabel: t('commissions.rem'), onConfirm: async () => { res = await post('/admin/commissions/run-reminders', {}); } });
  if (r.ok) { toast(t('commissions.rem_done', { e: fmtNum((res && res.expired) || 0), n: fmtNum((res && res.reminders_sent) || 0) })); return true; }
  return false;
}
