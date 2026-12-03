/* A33 Financial overview · A40 Financial history (transactions) · manual digital-payment confirmation (legacy parity) */
import { h, icon, iconTile, pageHead, tabs, dataList, badge, kv, stateView, loadInto, field, select, toast, errMsg, confirmDialog, busy, banner, kpi, skeletonBlock, skeletonCards, amount, donut, legend, areaChart, downloadCsv } from '../ui.js';
import { t, fmtDateTime, fmtNum, enumLabel, fmtDzd, fmtDate } from '../i18n.js';
import { get, post } from '../api.js';
import { can, isSuper } from '../state.js';
import { setQuery } from '../router.js';
import { dayRange, daysAgoIso, todayIso, pool, short } from '../data.js';

export default async function (ctx) {
  const items = []; if (can('finance.view')) items.push({ id: 'overview', label: t('finance.tab_overview'), icon: 'finance' }, { id: 'transactions', label: t('finance.tab_transactions'), icon: 'history' }); if (can('payments.confirm') || isSuper()) items.push({ id: 'confirm', label: t('finance.tab_confirm'), icon: 'payment_confirmed' });
  const tab = ctx.query.tab || items[0].id; const body = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } });
  ctx.el.append(pageHead({ title: t('finance.title'), sub: t('finance.sub') }), tabs(items, tab, (id) => setQuery({ tab: id }), t('finance.title')), body);
  if (tab === 'transactions') return transactions(body); if (tab === 'confirm') return confirm(body); return overview(body);
}
export function rangeBar(state, onChange) {
  const f = h('input', { class: 'input', type: 'date', value: state.from, 'aria-label': t('common.from'), style: { width: 'auto' }, 'data-testid': 'range-from', onchange: (e) => { state.from = e.target.value; onChange(); } });
  const to = h('input', { class: 'input', type: 'date', value: state.to, 'aria-label': t('common.to'), style: { width: 'auto' }, 'data-testid': 'range-to', onchange: (e) => { state.to = e.target.value; onChange(); } });
  const preset = (n, label) => h('button', { class: 'btn glass-btn sm', type: 'button', onclick: () => { state.from = daysAgoIso(n - 1); state.to = todayIso(); f.value = state.from; to.value = state.to; onChange(); } }, label);
  return h('div', { class: 'toolbar' }, h('label', { class: 'row', style: { gap: '8px' } }, t('common.from'), f), h('label', { class: 'row', style: { gap: '8px' } }, t('common.to'), to), preset(7, t('range.7')), preset(30, t('range.30')), h('button', { class: 'btn glass-btn sm', type: 'button', onclick: () => { state.from = ''; state.to = ''; f.value = ''; to.value = ''; onChange(); } }, t('range.all')));
}
function overview(body) {
  const st = { from: daysAgoIso(29), to: todayIso() }; const out = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } });
  const draw = () => loadInto(out, () => get('/admin/finance', { from: st.from, to: st.to }), (f) => {
    const split = [{ label: t('finance.cash'), value: f.cash_dzd, color: 'var(--bubu-blue)' }, { label: t('finance.digital'), value: f.digital_dzd, color: 'var(--bubu-burgundy)' }];
    return h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } },
      h('div', { class: 'kpi-grid', 'data-testid': 'fin-kpis' }, kpi({ label: t('finance.gross'), value: fmtNum(f.gross_dzd), unit: f.currency, icon: 'earnings', tone: 'accent', tile: 'green', note: t('finance.gross_note') }), kpi({ label: t('finance.commission'), value: fmtNum(f.commission_dzd), unit: f.currency, icon: 'commission', note: t('finance.commission_note') }), kpi({ label: t('finance.net'), value: fmtNum(f.net_dzd), unit: f.currency, icon: 'balance', tile: 'green', note: t('finance.net_note') }), kpi({ label: t('finance.payouts'), value: fmtNum(f.driver_payouts_dzd), unit: f.currency, icon: 'wallet', tile: 'amber' })),
      h('div', { class: 'grid g2' }, h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('finance.split'))), h('div', { class: 'row', style: { justifyContent: 'center', gap: '28px' } }, donut({ items: split, center: { value: fmtNum(f.cash_dzd + f.digital_dzd), label: t('cur.dzd') }, ariaLabel: t('finance.split') }), legend(split.map((s) => ({ ...s, value: s.value })))), h('p', { class: 'card-sub', style: { marginTop: '10px' } }, t('finance.cash_note'))),
        h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('finance.trend'))), h('div', { id: 'fin-trend' }))));
  }).then(async () => {
    const box = out.querySelector('#fin-trend'); if (!box) return; const days = dayRange(st.from || daysAgoIso(13), st.to || todayIso()).slice(-14);
    try { const rows = await pool(days, (d) => get('/admin/finance', { from: d, to: d })); box.append(areaChart({ labels: days.map((d) => d.slice(5)), series: [{ label: t('finance.gross'), values: rows.map((r) => r.gross_dzd) }], ariaLabel: t('finance.trend') }), h('p', { class: 'card-sub' }, t('finance.trend_note'))); } catch (e) { box.append(stateView('error', { compact: true, text: errMsg(e) })); }
  });
  body.append(h('section', { class: 'glass card tight' }, rangeBar(st, draw)), out); draw();
}
function transactions(body) {
  let kind = '';
  const dl = dataList({
    columns: [{ label: t('common.date'), render: (x) => fmtDateTime(x.created_at) }, { label: t('finance.kind'), render: (x) => badge(x.kind, enumLabel('txkind', x.kind), x.amount_dzd < 0 ? 'bad' : 'ok') }, { label: t('finance.user'), render: (x) => h('span', { class: 'id' }, short(x.user_id)) }, { label: t('finance.description'), render: (x) => x.description || '-' }, { label: t('commissions.amount'), cls: 'right', render: (x) => amount(x.amount_dzd, x.amount_dzd < 0 ? 'neg' : 'pos') }],
    load: async (page, size) => { const r = await get('/admin/finance/transactions', { page, page_size: size }); return kind ? { data: r.data.filter((x) => x.kind === kind), total: r.total } : r; }, label: t('finance.tab_transactions'),
    empty: stateView('empty', { title: t('finance.no_tx'), text: t('finance.no_tx_text') }),
  });
  const sel = select([['', t('finance.all_kinds')], ...['payment', 'commission', 'payout', 'refund', 'topup', 'withdrawal'].map((k) => [k, enumLabel('txkind', k)])], '', { 'aria-label': t('finance.kind'), onchange: (e) => { kind = e.target.value; dl.reload(1); } });
  body.append(h('section', { class: 'glass card' }, h('div', { class: 'toolbar' }, sel, h('button', { class: 'btn glass-btn', type: 'button', onclick: () => dl.reload() }, icon('history', 'sm'), t('common.refresh')), h('button', { class: 'btn glass-btn', type: 'button', onclick: () => { const rows = dl.last ? dl.last.data : []; downloadCsv('bubu-transactions.csv', [['date', 'kind', 'user_id', 'amount_dzd', 'description'], ...rows.map((x) => [x.created_at, x.kind, x.user_id, x.amount_dzd, x.description])]); } }, icon('export', 'sm'), t('common.export_csv'))), dl.el)); dl.reload(1);
}
function confirm(body) {
  const may = isSuper() && can('payments.confirm'); const id = h('input', { class: 'input', dir: 'ltr', placeholder: 'payment id', 'data-field': 'payment_id' }); const ref = h('input', { class: 'input', 'data-field': 'provider_reference', maxlength: 100 }); const fi = field(t('finance.payment_id'), id), fr = field(t('finance.provider_ref'), ref);
  const btn = h('button', { class: 'btn primary', type: 'button', disabled: !may, 'data-testid': 'confirm-by-id', onclick: async () => { fi.setError(''); if (!id.value.trim()) { fi.setError(t('val.required')); return; } const r = await confirmDialog({ title: t('finance.confirm_payment'), message: t('finance.confirm_by_id_text'), confirmLabel: t('common.confirm'), onConfirm: () => post('/admin/payments/' + id.value.trim() + '/confirm', ref.value.trim() ? { provider_reference: ref.value.trim() } : {}) }); if (r.ok) { toast(t('finance.payment_confirmed')); id.value = ''; ref.value = ''; } } }, t('finance.confirm_payment'));
  body.append(h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('finance.tab_confirm')), h('p', { class: 'card-sub' }, t('finance.confirm_sub')))), may ? null : banner(t('finance.confirm_denied'), 'warn', 'lock'), h('div', { class: 'form-grid', style: { marginTop: '12px' } }, fi, fr), h('div', { class: 'form-actions' }, btn)));
}
