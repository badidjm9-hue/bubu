/* A34 Commission management · A35 Individual driver commission · A36 Monitoring · A37 Weekly settlements · A38 Unpaid · A39 Payment verification
   + payment instructions editor + rate history. Backend enforces commissions.view / manage / review and pricing.edit. */
import { h, icon, iconTile, pageHead, tabs, dataList, badge, person, kv, stateView, loadInto, field, select, toast, errMsg, confirmDialog, busy, banner, kpi, skeletonBlock, skeletonCards, amount, openDialog, table, donut, legend, unitInput, clear } from '../ui.js';
import { t, fmtDate, fmtDateTime, fmtNum, enumLabel, fmtRel, fmtDzd, fmtPct } from '../i18n.js';
import { get, post, patch } from '../api.js';
import { can } from '../state.js';
import { go, setQuery } from '../router.js';
import { short } from '../data.js';

const METHODS = ['flexy', 'baridimob', 'chargily'];
export default async function (ctx) {
  if (ctx.params.a === 'driver' && ctx.params.b) { const el = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } }); ctx.el.append(pageHead({ crumbs: [{ href: '#/commissions', label: t('commissions.title') }, { label: t('commissions.driver') }], title: t('commissions.driver_title') }), el); return driverCommissionPanel(el, ctx.params.b); }
  const tab = ctx.query.tab || 'overview';
  const items = [{ id: 'overview', label: t('commissions.tab_overview'), icon: 'commissions' }, { id: 'unpaid', label: t('commissions.tab_unpaid'), icon: 'payment_due' }, { id: 'settlements', label: t('commissions.tab_settlements'), icon: 'weekly_settlement' }, { id: 'payments', label: t('commissions.tab_payments'), icon: 'receipt' }, { id: 'instructions', label: t('commissions.tab_instructions'), icon: 'wallet' }, { id: 'history', label: t('commissions.tab_history'), icon: 'history' }];
  const body = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } });
  const run = can('commissions.manage') ? h('button', { class: 'btn primary', type: 'button', 'data-testid': 'run-settlement', onclick: runSettlement }, icon('weekly_settlement', 'sm white'), t('commissions.run')) : null;
  ctx.el.append(pageHead({ title: t('commissions.title'), sub: t('commissions.sub'), actions: run }), tabs(items, tab, (id) => setQuery({ tab: id }), t('commissions.title')), body);
  async function runSettlement() { const r = await confirmDialog({ title: t('commissions.run_title'), message: t('commissions.run_text'), confirmLabel: t('commissions.run'), onConfirm: async () => { const res = await post('/admin/commissions/run-settlement', {}); toast(t('commissions.run_done', { n: fmtNum(res.settlements_created || 0), b: fmtNum(res.drivers_blocked || 0) })); } }); if (r.ok) { window.dispatchEvent(new Event('bubu:refresh-badges')); window.dispatchEvent(new HashChangeEvent('hashchange')); } }
  ({ overview, unpaid, settlements, payments, instructions, history })[tab] ? await ({ overview, unpaid, settlements, payments, instructions, history })[tab](body) : null;
}

const SETTLEMENT_ST = ['due', 'partially_paid', 'paid', 'overdue', 'waived'];
async function overview(body) {
  await loadInto(body, async () => { const [o, un, pend] = await Promise.all([get('/admin/commissions/overview'), get('/admin/commissions/unpaid'), get('/admin/commissions/payments', { status: 'pending', page_size: 5 })]); return { o, un, pend }; }, ({ o, un, pend }) => {
    const wrap = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } });
    wrap.append(h('div', { class: 'kpi-grid', 'data-testid': 'comm-kpis' },
      kpi({ label: t('commissions.accrued'), value: fmtNum(o.total_accrued_dzd), unit: t('cur.dzd'), icon: 'commission' }),
      kpi({ label: t('commissions.paid'), value: fmtNum(o.total_paid_dzd), unit: t('cur.dzd'), icon: 'payment_confirmed', tile: 'green' }),
      kpi({ label: t('commissions.outstanding'), value: fmtNum(o.outstanding_dzd), unit: t('cur.dzd'), icon: 'payment_due', tile: 'amber' }),
      kpi({ label: t('commissions.overdue'), value: fmtNum(o.overdue_dzd), unit: t('cur.dzd'), icon: 'warning', tile: 'burgundy' }),
      kpi({ label: t('commissions.blocked'), value: fmtNum(o.blocked_drivers), icon: 'lock', tile: 'burgundy', href: '#/commissions?tab=unpaid', note: t('commissions.blocked_note') }),
      kpi({ label: t('commissions.pending_review'), value: fmtNum(o.pending_payments), unit: '', icon: 'pending_review', tile: 'amber', href: '#/commissions?tab=payments', note: fmtDzd(o.pending_payments_dzd) })));
    const rate = h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('commissions.rate_title')), h('p', { class: 'card-sub' }, t('commissions.rate_sub')))), h('div', { class: 'row', style: { gap: '24px' } }, h('div', null, h('div', { class: 'muted' }, t('commissions.global_rate')), h('div', { style: { fontSize: '40px', fontWeight: 800, color: 'var(--bubu-navy)' }, class: 'num' }, fmtPct(o.global_rate))), h('div', null, h('div', { class: 'muted' }, t('commissions.grace')), h('div', { style: { fontSize: '40px', fontWeight: 800, color: 'var(--bubu-navy)' }, class: 'num' }, t('commissions.days', { n: fmtNum(o.grace_days) })))), h('p', { class: 'card-sub', style: { margin: '12px 0' } }, t('commissions.rate_where')), h('a', { class: 'btn glass-btn', href: '#/pricing?tab=commission' }, icon('pricing', 'sm'), t('commissions.edit_in_pricing')));
    const attn = h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('commissions.monitoring')), h('a', { href: '#/commissions?tab=unpaid' }, t('common.see_all'))),
      un.data.length ? h('ul', { class: 'activity' }, un.data.slice(0, 5).map((u) => h('li', null, iconTile(u.blocked ? 'lock' : 'payment_due', u.blocked ? 'burgundy' : 'amber'), h('div', { class: 'a-main' }, h('div', { class: 'a-title' }, (u.driver && u.driver.full_name) || '-'), h('div', { class: 'a-sub' }, t('commissions.outstanding') + ': ' + fmtDzd(u.outstanding_dzd) + ' · ' + t('commissions.oldest_due', { d: fmtDate(u.oldest_due_date) }))), u.blocked ? badge('overdue', t('commissions.blocked_badge')) : badge('due'), u.driver ? h('a', { class: 'icon-btn sm', href: '#/commissions/driver/' + u.driver.profile_id, 'aria-label': t('common.open') }, icon('chevron_right', 'sm')) : null))) : stateView('empty', { compact: true, title: t('commissions.none_unpaid'), text: '' }));
    wrap.append(h('div', { class: 'grid g2' }, rate, attn));
    return wrap;
  }, { skeleton: h('div', { class: 'stack' }, skeletonCards(6), skeletonBlock(220)) });
}

async function unpaid(body) {
  await loadInto(body, () => get('/admin/commissions/unpaid'), (r) => h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('commissions.unpaid_title')), h('p', { class: 'card-sub' }, t('commissions.unpaid_sub')))),
    r.data.length ? table([
      { label: t('rides.col_driver'), render: (u) => person((u.driver && u.driver.full_name) || '-', u.driver && u.driver.phone) },
      { label: t('commissions.settlements_n'), render: (u) => fmtNum(u.settlements) }, { label: t('commissions.outstanding'), cls: 'right', render: (u) => amount(u.outstanding_dzd) },
      { label: t('commissions.overdue'), cls: 'right', render: (u) => (u.overdue_dzd > 0 ? amount(u.overdue_dzd, 'neg') : h('span', { class: 'dash' }, '-')) }, { label: t('commissions.oldest_due_h'), render: (u) => fmtDate(u.oldest_due_date) },
      { label: t('common.status'), render: (u) => (u.blocked ? badge('overdue', t('commissions.blocked_badge')) : badge('due', t('commissions.in_grace'))) },
    ], r.data, { onRow: (u) => u.driver && go('/commissions/driver/' + u.driver.profile_id), label: t('commissions.unpaid_title') }) : stateView('empty', { title: t('commissions.none_unpaid'), text: t('commissions.none_unpaid_text') })));
}

async function settlements(body) {
  let status = '';
  const dl = dataList({
    columns: [
      { label: t('commissions.week'), render: (s) => fmtDate(s.week_start) + ' → ' + fmtDate(s.week_end) }, { label: t('rides.col_driver'), render: (s) => person((s.driver && s.driver.full_name) || '-', s.driver && s.driver.phone) },
      { label: t('commissions.due'), cls: 'right', render: (s) => amount(s.due_dzd) }, { label: t('commissions.paid'), cls: 'right', render: (s) => amount(s.paid_dzd, 'pos') }, { label: t('commissions.outstanding'), cls: 'right', render: (s) => amount(s.outstanding_dzd) },
      { label: t('commissions.due_date'), render: (s) => fmtDate(s.due_date) }, { label: t('common.status'), render: (s) => badge(s.status) },
    ],
    load: (page, size) => get('/admin/commissions/settlements', { page, page_size: size, status }), onRow: (s) => settlementDialog(s.id, () => dl.reload()), label: t('commissions.tab_settlements'),
    empty: stateView('empty', { title: t('commissions.no_settlements'), text: t('commissions.no_settlements_text') }),
  });
  const sel = select([['', t('common.all_statuses')], ...SETTLEMENT_ST.map((s) => [s, enumLabel('status', s)])], '', { 'aria-label': t('common.status'), 'data-testid': 'settlement-status', onchange: (e) => { status = e.target.value; dl.reload(1); } });
  body.append(h('section', { class: 'glass card' }, h('div', { class: 'toolbar' }, sel, h('button', { class: 'btn glass-btn', type: 'button', onclick: () => dl.reload() }, icon('history', 'sm'), t('common.refresh'))), dl.el)); dl.reload(1);
}
async function settlementDialog(id, done) {
  let d; try { d = await get('/admin/commissions/settlements/' + id); } catch (e) { toast(errMsg(e), 'bad'); return; }
  const may = can('commissions.manage'); const waivable = !['paid', 'waived'].includes(d.status);
  const dlg = openDialog({ title: t('commissions.settlement_title'), lead: fmtDate(d.week_start) + ' → ' + fmtDate(d.week_end), size: 'wide', body: h('div', { class: 'stack' },
    h('div', { class: 'kpi-grid' }, kpi({ label: t('commissions.due'), value: fmtNum(d.due_dzd), unit: t('cur.dzd') }), kpi({ label: t('commissions.paid'), value: fmtNum(d.paid_dzd), unit: t('cur.dzd'), tile: 'green' }), kpi({ label: t('commissions.outstanding'), value: fmtNum(d.outstanding_dzd), unit: t('cur.dzd'), tile: 'amber' })),
    kv([[t('rides.col_driver'), d.driver ? d.driver.full_name : '-'], [t('common.status'), badge(d.status)], [t('commissions.due_date'), fmtDate(d.due_date)], [t('commissions.waived_reason'), d.waived_reason]]),
    h('h3', null, t('commissions.payments_n')), d.payments && d.payments.length ? table([{ label: t('commissions.method'), render: (p) => enumLabel('method', p.method) }, { label: t('commissions.amount'), render: (p) => amount(p.amount_dzd) }, { label: t('common.status'), render: (p) => badge(p.status) }, { label: t('common.date'), render: (p) => fmtDateTime(p.created_at) }, { label: '', mobileLabel: false, render: (p) => h('button', { class: 'btn glass-btn sm', type: 'button', onclick: () => { dlg.close(); paymentDialog(p, done); } }, t('common.open')) }], d.payments) : h('p', { class: 'muted' }, t('commissions.no_payments'))),
    actions: [h('button', { class: 'btn glass-btn', type: 'button', onclick: () => dlg.close() }, t('common.close')), may && waivable ? h('button', { class: 'btn danger', type: 'button', 'data-testid': 'waive', onclick: async () => { const r = await confirmDialog({ title: t('commissions.waive_title'), message: t('commissions.waive_text'), danger: true, confirmLabel: t('commissions.waive'), reason: { label: t('commissions.waive_reason'), required: true, min: 3 }, onConfirm: (reason) => post('/admin/commissions/settlements/' + id + '/waive', { reason }) }); if (r.ok) { toast(t('commissions.waived_ok')); dlg.close(); done(); } } }, t('commissions.waive')) : null] });
}

/* ---------- A39 payment verification ---------- */
async function payments(body) {
  let status = 'pending';
  const dl = dataList({
    columns: [
      { label: t('rides.col_driver'), render: (p) => person((p.driver && p.driver.full_name) || '-', p.driver && p.driver.phone) }, { label: t('commissions.method'), render: (p) => h('span', { class: 'row', style: { gap: '8px', flexWrap: 'nowrap' } }, icon(p.method === 'flexy' ? 'flexy' : p.method === 'baridimob' ? 'baridimob' : 'chargily', 'sm'), enumLabel('method', p.method)) },
      { label: t('commissions.amount'), cls: 'right', render: (p) => amount(p.amount_dzd) }, { label: t('commissions.reference'), render: (p) => p.reference || '-' }, { label: t('commissions.proof'), render: (p) => (p.proof_download_url ? badge('ok', t('commissions.proof_yes'), 'ok') : badge('none', t('commissions.proof_no'), 'neutral')) },
      { label: t('common.status'), render: (p) => badge(p.status) }, { label: t('common.date'), render: (p) => fmtRel(p.created_at) },
    ],
    load: (page, size) => get('/admin/commissions/payments', { page, page_size: size, status }), onRow: (p) => paymentDialog(p, () => { dl.reload(); window.dispatchEvent(new Event('bubu:refresh-badges')); }), label: t('commissions.tab_payments'),
    empty: stateView('empty', { title: t('commissions.no_payments_title'), text: t('commissions.no_payments_text') }),
  });
  const sel = select([['', t('common.all_statuses')], ...['pending', 'approved', 'rejected'].map((s) => [s, enumLabel('status', s)])], status, { 'aria-label': t('common.status'), 'data-testid': 'payment-status', onchange: (e) => { status = e.target.value; dl.reload(1); } });
  const kp = h('div', { class: 'kpi-grid k3', 'data-testid': 'pay-kpis' });
  Promise.all([get('/admin/commissions/overview'), get('/admin/commissions/payments', { status: 'approved', page_size: 1 }), get('/admin/commissions/payments', { status: 'rejected', page_size: 1 })]).then(([o, ap, rj]) => {
    kp.append(kpi({ label: t('commissions.kpi_pending'), value: fmtNum(o.pending_payments), unit: t('commissions.receipts'), icon: 'payment_due', tile: 'amber', note: t('commissions.kpi_pending_note', { amt: fmtDzd(o.pending_payments_dzd) }) }),
      kpi({ label: t('commissions.kpi_verified'), value: fmtNum(ap.total), unit: t('commissions.receipts'), icon: 'verified', tile: 'green', tone2: 'ok', note: t('commissions.kpi_verified_note', { amt: fmtDzd(o.total_paid_dzd) }) }),
      kpi({ label: t('commissions.kpi_rejected'), value: fmtNum(rj.total), unit: t('commissions.receipts'), icon: 'receipt', tile: 'burgundy', tone2: 'burgundy', note: t('commissions.kpi_rejected_note') }));
  }).catch(() => {});
  body.append(kp, banner(t('commissions.verify_note')), h('section', { class: 'glass card' }, h('div', { class: 'toolbar' }, sel), dl.el)); dl.reload(1);
}
export function paymentDialog(p, done) {
  const may = can('commissions.review') && p.status === 'pending'; const url = p.proof_download_url; const same = url && (url.startsWith('/') || url.startsWith(location.origin));
  const proof = h('div', { class: 'stack' }, h('h3', null, t('commissions.proof')), same ? h('div', { class: 'doc-thumb' }, h('img', { src: url, alt: t('commissions.proof'), onerror: (e) => e.target.replaceWith(h('p', { class: 'muted' }, t('commissions.proof_unviewable'))) })) : null,
    url ? h('a', { class: 'btn glass-btn', href: url, target: '_blank', rel: 'noopener noreferrer', 'data-testid': 'view-proof' }, icon('export', 'sm'), t('commissions.view_proof')) : banner(t('commissions.no_proof_text'), 'warn', 'warning'), url && !same ? h('p', { class: 'card-sub' }, t('commissions.external_proof')) : null);
  const dlg = openDialog({ title: t('commissions.verify_title'), lead: ((p.driver && p.driver.full_name) || '-') + ' · ' + enumLabel('method', p.method), size: 'wide', body: h('div', { class: 'grid g2' }, h('div', { class: 'stack' }, h('div', { class: 'kpi-grid', style: { gridTemplateColumns: '1fr 1fr' } }, kpi({ label: t('commissions.amount'), value: fmtNum(p.amount_dzd), unit: t('cur.dzd'), icon: 'earnings', tile: 'green' }), kpi({ label: t('common.status'), value: enumLabel('status', p.status), icon: 'pending_review', tile: 'amber' })), kv([[t('commissions.reference'), p.reference], [t('common.date'), fmtDateTime(p.created_at)], [t('commissions.reviewed_at'), p.reviewed_at ? fmtDateTime(p.reviewed_at) : null], [t('commissions.reject_reason'), p.rejection_reason]]), !can('commissions.review') ? banner(t('commissions.no_review_perm'), 'warn', 'lock') : null), proof),
    actions: [h('button', { class: 'btn glass-btn', type: 'button', onclick: () => dlg.close() }, t('common.close')),
      may ? h('button', { class: 'btn danger', type: 'button', 'data-testid': 'reject-payment', onclick: async () => { const r = await confirmDialog({ title: t('commissions.reject_title'), message: t('commissions.reject_text'), danger: true, confirmLabel: t('common.reject'), reason: { label: t('commissions.reject_reason'), required: true, min: 3 }, onConfirm: (reason) => post('/admin/commissions/payments/' + p.id + '/reject', { reason }) }); if (r.ok) { toast(t('commissions.rejected_ok')); dlg.close(); done(); } } }, icon('reject', 'sm'), t('common.reject')) : null,
      may ? h('button', { class: 'btn primary', type: 'button', 'data-testid': 'approve-payment', onclick: async () => { const r = await confirmDialog({ title: t('commissions.approve_title'), message: t('commissions.approve_text', { amt: fmtDzd(p.amount_dzd) }), confirmLabel: t('common.approve'), onConfirm: () => post('/admin/commissions/payments/' + p.id + '/approve', {}) }); if (r.ok) { toast(t('commissions.approved_ok')); dlg.close(); done(); } } }, icon('check', 'sm white'), t('common.approve')) : null] });
}

/* ---------- payment instructions ---------- */
async function instructions(body) {
  await loadInto(body, () => get('/admin/commissions/payment-info'), (info) => {
    const may = can('commissions.manage'); const f = (v, id, ltr) => h('input', { class: 'input', id, value: v || '', disabled: !may, dir: ltr ? 'ltr' : null, 'data-field': id, maxlength: 80 });
    const fx = f(info.flexy && info.flexy.number, 'flexy_number', true), fh = f(info.flexy && info.flexy.holder, 'flexy_holder'), br = f(info.baridimob && info.baridimob.rip, 'baridimob_rip', true), bh = f(info.baridimob && info.baridimob.holder, 'baridimob_holder');
    const ch = h('input', { type: 'checkbox', checked: !!(info.chargily && info.chargily.enabled), disabled: !may, 'data-field': 'chargily' });
    const save = h('button', { class: 'btn primary', type: 'button', 'data-testid': 'save-instructions', disabled: !may, onclick: () => busy(save, async () => { try { await patch('/admin/commissions/payment-info', { flexy: { number: fx.value, holder: fh.value }, baridimob: { rip: br.value, holder: bh.value }, chargily: { enabled: ch.checked } }); toast(t('commissions.instr_saved')); } catch (e) { toast(errMsg(e), 'bad'); } }) }, t('common.save'));
    return h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('commissions.instr_title')), h('p', { class: 'card-sub' }, t('commissions.instr_sub')))), may ? null : banner(t('commissions.no_manage_perm'), 'warn', 'lock'),
      h('div', { class: 'grid g3', style: { marginTop: '12px' } },
        h('div', { class: 'stack' }, h('h3', { class: 'row' }, icon('flexy'), 'Flexy'), field(t('commissions.number'), fx), field(t('commissions.holder'), fh)),
        h('div', { class: 'stack' }, h('h3', { class: 'row' }, icon('baridimob'), 'BaridiMob'), field('RIP', br), field(t('commissions.holder'), bh)),
        h('div', { class: 'stack' }, h('h3', { class: 'row' }, icon('chargily'), 'Chargily'), h('label', { class: 'row', style: { gap: '12px', fontWeight: 700 } }, h('span', { class: 'switch' }, ch, h('span', { class: 'track' })), t('commissions.chargily_enabled')), h('p', { class: 'card-sub' }, t('commissions.chargily_note')))),
      h('div', { class: 'form-actions' }, save));
  });
}

/* ---------- rate history ---------- */
async function history(body) {
  await loadInto(body, () => get('/admin/commissions/rate-history'), (r) => h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('commissions.history_title')), h('p', { class: 'card-sub' }, t('commissions.history_sub')))),
    r.data.length ? table([{ label: t('common.date'), render: (x) => fmtDateTime(x.changed_at) }, { label: t('commissions.scope'), render: (x) => (x.scope === 'driver' ? t('commissions.scope_driver') : t('commissions.scope_global')) }, { label: t('commissions.old_rate'), render: (x) => (x.old_rate == null ? '-' : fmtPct(x.old_rate)) }, { label: t('commissions.new_rate'), render: (x) => h('strong', null, x.new_rate == null ? t('commissions.reset') : fmtPct(x.new_rate)) }, { label: t('pricing.changed_by'), render: (x) => (x.changed_by_user && x.changed_by_user.full_name) || '-' }, { label: t('commissions.note'), render: (x) => x.note || '-' }], r.data) : stateView('empty', { title: t('commissions.no_history'), text: t('commissions.no_history_text') })));
}

/* ---------- A35 individual driver commission (also used inside the driver page) ---------- */
export async function driverCommissionPanel(el, driverId) {
  await loadInto(el, () => get('/admin/drivers/' + driverId + '/commission'), (d) => {
    const s = d.summary, wrap = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } }); const mayRate = can('pricing.edit');
    if (s.blocked) wrap.append(banner(t('drivers.blocked_banner', { amt: fmtDzd(s.overdue_dzd) }), 'bad', 'warning'));
    wrap.append(h('div', { class: 'kpi-grid', 'data-testid': 'driver-comm' },
      kpi({ label: t('commissions.rate'), value: fmtPct(s.rate), icon: 'commission', note: s.rate_is_override ? t('commissions.override') : t('commissions.global') }),
      kpi({ label: t('commissions.week_accrued'), value: fmtNum(s.current_week.accrued_commission_dzd), unit: t('cur.dzd'), icon: 'earnings', tile: 'green', note: t('commissions.week_jobs', { n: fmtNum(s.current_week.jobs) }) }),
      kpi({ label: t('commissions.outstanding'), value: fmtNum(s.outstanding_dzd), unit: t('cur.dzd'), icon: 'payment_due', tile: 'amber', note: s.next_due_date ? t('commissions.next_due', { d: fmtDate(s.next_due_date) }) : null }),
      kpi({ label: t('commissions.overdue'), value: fmtNum(s.overdue_dzd), unit: t('cur.dzd'), icon: 'warning', tile: 'burgundy' }),
      kpi({ label: t('commissions.pending_review'), value: fmtNum(s.pending_review_dzd), unit: t('cur.dzd'), icon: 'pending_review', tile: 'amber', note: t('commissions.pending_n', { n: fmtNum(s.pending_review_count) }) }),
      kpi({ label: t('commissions.total_paid'), value: fmtNum(s.total_paid_dzd), unit: t('cur.dzd'), icon: 'payment_confirmed', tile: 'green', note: t('commissions.total_due', { d: fmtDzd(s.total_due_dzd) }) })));
    const rateIn = h('input', { class: 'input', type: 'number', min: 0, max: 50, step: '0.1', value: s.rate_is_override ? +(s.rate * 100).toFixed(2) : '', placeholder: String(+(s.rate * 100).toFixed(2)), disabled: !mayRate, 'data-field': 'driver_rate' }); const note = h('input', { class: 'input', maxlength: 200, disabled: !mayRate, 'data-field': 'rate_note' });
    const setRate = async (reset) => {
      let body = { note: note.value.trim() || undefined };
      if (reset) body.rate = null; else { const v = Number(rateIn.value); if (rateIn.value === '' || !(v >= 0 && v <= 50)) { toast(t('val.rate'), 'bad'); return; } body.rate = v / 100; }
      const r = await confirmDialog({ title: t('commissions.rate_confirm'), message: reset ? t('commissions.rate_reset_text') : t('commissions.rate_confirm_text', { old: fmtPct(s.rate), neu: fmtPct(body.rate) }), confirmLabel: t('common.confirm'), onConfirm: () => patch('/admin/drivers/' + driverId + '/commission-rate', body) });
      if (r.ok) { toast(t('commissions.rate_saved')); driverCommissionPanel(el, driverId); }
    };
    wrap.append(h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('commissions.driver_rate')), h('p', { class: 'card-sub' }, t('commissions.driver_rate_sub')))), mayRate ? null : banner(t('commissions.no_rate_perm'), 'warn', 'lock'),
      h('div', { class: 'form-grid', style: { marginTop: '12px' } }, field(t('commissions.rate_pct'), h('div', { class: 'input-unit' }, rateIn, h('span', { class: 'unit' }, '%'))), field(t('commissions.note'), note)),
      h('div', { class: 'form-actions' }, s.rate_is_override ? h('button', { class: 'btn glass-btn', type: 'button', disabled: !mayRate, onclick: () => setRate(true) }, t('commissions.reset_rate')) : null, h('button', { class: 'btn primary', type: 'button', 'data-testid': 'set-driver-rate', disabled: !mayRate, onclick: () => setRate(false) }, t('commissions.set_rate')))));
    wrap.append(h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('commissions.tab_settlements'))), d.settlements.length ? table([{ label: t('commissions.week'), render: (x) => fmtDate(x.week_start) + ' → ' + fmtDate(x.week_end) }, { label: t('commissions.due'), cls: 'right', render: (x) => amount(x.due_dzd) }, { label: t('commissions.paid'), cls: 'right', render: (x) => amount(x.paid_dzd, 'pos') }, { label: t('commissions.due_date'), render: (x) => fmtDate(x.due_date) }, { label: t('common.status'), render: (x) => badge(x.status) }], d.settlements, { onRow: (x) => settlementDialog(x.id, () => driverCommissionPanel(el, driverId)) }) : stateView('empty', { compact: true, title: t('commissions.no_settlements'), text: '' })));
    wrap.append(h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('commissions.tab_history'))), d.rate_history.length ? table([{ label: t('common.date'), render: (x) => fmtDateTime(x.changed_at) }, { label: t('commissions.old_rate'), render: (x) => (x.old_rate == null ? t('commissions.global') : fmtPct(x.old_rate)) }, { label: t('commissions.new_rate'), render: (x) => (x.new_rate == null ? t('commissions.reset') : fmtPct(x.new_rate)) }, { label: t('commissions.note'), render: (x) => x.note || '-' }], d.rate_history) : stateView('empty', { compact: true, title: t('commissions.no_history'), text: '' })));
    return wrap;
  }, { skeleton: h('div', { class: 'stack' }, skeletonCards(6), skeletonBlock(200)) });
}
