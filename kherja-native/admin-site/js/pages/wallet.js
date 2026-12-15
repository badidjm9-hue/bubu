/* Driver wallet V3 (design/WALLET_V3.md): top-up review queue + editable top-up packages.
   Per-km rates and the flat per-ride amount are edited on the Pricing page (pricing.edit); they are never shown outside staff screens.
   Backend enforces commissions.view (read) / commissions.review (approve, reject, ask info) / commissions.manage (packages). The UI only hides what the role cannot do. */
import { h, icon, pageHead, tabs, badge, person, kv, stateView, loadInto, select, toast, errMsg, confirmDialog, busy, banner, kpi, amount, openDialog, dataList, clear } from '../ui.js';
import { t, fmtDateTime, fmtNum, enumLabel, fmtDzd } from '../i18n.js';
import { get, post, api } from '../api.js';
import { can } from '../state.js';
import { setQuery } from '../router.js';
import { proofView } from './commission_review.js';

const REJECT_CODES = ['proof_unreadable', 'amount_mismatch', 'reference_not_found', 'wrong_recipient', 'duplicate_proof', 'suspected_fraud', 'other'];
const open = (p) => p.status === 'pending' || p.status === 'needs_info';

export default async function (ctx) {
  const tab = ctx.query.tab || 'topups';
  const items = [{ id: 'topups', label: t('wallet.tab_topups'), icon: 'balance' }, { id: 'packages', label: t('wallet.tab_packages'), icon: 'payments' }];
  const body = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } });
  ctx.el.append(pageHead({ title: t('wallet.title'), sub: t('wallet.sub') }), tabs(items, tab, (id) => setQuery({ tab: id }), t('wallet.title')), body);
  if (tab === 'packages') return packagesTab(body);
  return topupsTab(body);
}

async function topupsTab(body) {
  const f = { status: 'pending', method: '' };
  const kp = h('div', { class: 'kpi-grid', 'data-testid': 'wallet-kpis' });
  const kpis = (s) => { clear(kp); kp.append(kpi({ label: t('commissions.q_pending'), value: fmtNum(s.pending || 0), icon: 'payment_due', tile: 'amber' }), kpi({ label: t('commissions.q_needs_info'), value: fmtNum(s.needs_info || 0), icon: 'chat', tile: 'amber' }),
    kpi({ label: t('wallet.approved'), value: fmtNum(s.approved || 0), icon: 'payment_confirmed', tile: 'green' }), kpi({ label: t('wallet.rejected'), value: fmtNum(s.rejected || 0), icon: 'warning', tile: 'burgundy' })); };
  const refresh = () => dl.reload();
  const dl = dataList({
    label: t('wallet.tab_topups'),
    columns: [
      { label: t('rides.col_driver'), render: (p) => person((p.driver && p.driver.full_name) || '-', p.driver && p.driver.phone) },
      { label: t('commissions.amount'), cls: 'right', render: (p) => amount(p.amount_dzd) },
      { label: t('commissions.method'), render: (p) => enumLabel('method', p.method) },
      { label: t('commissions.reference'), render: (p) => p.reference || '-' },
      { label: t('common.status'), render: (p) => h('div', { class: 'chips' }, badge(p.status), ...(p.flags || []).map((x) => badge(x, t('commissions.flag_' + x), 'bad'))) },
      { label: t('commissions.submitted'), render: (p) => fmtDateTime(p.created_at) },
    ],
    load: async (page, size) => { const r = await get('/admin/wallet/topups', { page, page_size: size, ...f }); if (r.summary) kpis(r.summary); return r; },
    onRow: (p) => topupDialog(p, refresh),
    empty: stateView('empty', { title: t('wallet.none_title'), text: t('wallet.none_text') }),
  });
  const sel = (key, opts, label) => select(opts, f[key], { 'aria-label': label, onchange: (e) => { f[key] = e.target.value; dl.reload(1); } });
  body.append(kp, banner(t('wallet.verify_note')), h('section', { class: 'glass card' }, h('div', { class: 'toolbar' },
    sel('status', [['', t('common.all_statuses')], ...['pending', 'needs_info', 'approved', 'rejected'].map((s) => [s, enumLabel('status', s)])], t('common.status')),
    sel('method', [['', t('commissions.all_methods')], ...['baridimob', 'flexy'].map((m) => [m, enumLabel('method', m)])], t('commissions.method')),
    h('button', { class: 'btn glass-btn', type: 'button', onclick: () => dl.reload() }, icon('history', 'sm'), t('common.refresh'))), dl.el));
  dl.reload(1);
}

function topupDialog(row, done) {
  const box = h('div', { class: 'stack' }); let dlg;
  dlg = openDialog({ title: t('wallet.review_title'), lead: ' ', size: 'wide', body: box, actions: [] });
  const foot = dlg.el.querySelector('.form-actions'); const lead = dlg.el.querySelector('.lead');
  const close = h('button', { class: 'btn glass-btn', type: 'button', onclick: () => dlg.close() }, t('common.close'));
  loadInto(box, () => get('/admin/wallet/topups/' + row.id), paint, { requireConnected: false });
  function paint(p) {
    const act = can('commissions.review') && open(p);
    lead.textContent = ((p.driver && p.driver.full_name) || '-') + ' · ' + enumLabel('method', p.method) + ' · ' + fmtDzd(p.amount_dzd);
    const left = h('div', { class: 'stack' },
      h('div', { class: 'kpi-grid', style: { gridTemplateColumns: '1fr 1fr' } }, kpi({ label: t('commissions.amount'), value: fmtNum(p.amount_dzd), unit: t('cur.dzd'), icon: 'earnings', tile: 'green' }), kpi({ label: t('wallet.balance'), value: fmtNum(p.wallet.balance_dzd), unit: t('cur.dzd'), icon: 'balance', note: t('wallet.rides_left', { n: fmtNum(p.wallet.rides_left) }) })),
      (p.flags || []).length ? banner(p.flags.map((x) => t('commissions.flag_' + x)).join(' · ') + ' — ' + t('commissions.staff_only'), 'bad', 'warning') : null,
      kv([[t('rides.col_driver'), (p.driver && p.driver.full_name) || '-'], [t('commissions.method'), enumLabel('method', p.method)], [t('wallet.package'), p.package_id], [t('commissions.driver_reference'), p.reference],
        [t('common.status'), enumLabel('status', p.status)], [t('commissions.submitted'), fmtDateTime(p.created_at)], [t('commissions.reject_code'), p.rejection_code ? t('commissions.rc_' + p.rejection_code) : null], [t('commissions.reject_reason'), p.rejection_reason],
        [t('commissions.info_question'), p.needs_info_question], [t('wallet.driver_message'), p.driver_message], [t('wallet.review_note'), p.review_note]].filter((r, n) => n < 5 || r[1])),
      can('commissions.review') ? null : banner(t('commissions.no_review_perm'), 'warn', 'lock'));
    clear(box); box.append(h('div', { class: 'grid g2' }, left, proofView(p)));
    clear(foot); foot.append(close);
    if (act && p.status === 'pending') foot.append(h('button', { class: 'btn glass-btn', type: 'button', onclick: () => askInfo(p) }, icon('chat', 'sm'), t('commissions.request_info')));
    if (act) foot.append(h('button', { class: 'btn danger', type: 'button', 'data-testid': 'wallet-reject', onclick: () => rejectFlow(p) }, icon('reject', 'sm'), t('common.reject')),
      h('button', { class: 'btn primary', type: 'button', 'data-testid': 'wallet-approve', onclick: () => approve(p) }, icon('check', 'sm white'), t('common.approve')));
  }
  async function approve(p) {
    let res; const r = await confirmDialog({ title: t('wallet.approve_title'), message: t('wallet.approve_text', { amt: fmtDzd(p.amount_dzd) }), confirmLabel: t('common.approve'), onConfirm: async () => { res = await post('/admin/wallet/topups/' + p.id + '/approve', {}); } });
    if (r.ok) { toast(res && res.driver_unblocked ? t('wallet.approved_unblocked') : t('wallet.approved_ok')); dlg.close(); done(); }
  }
  function rejectFlow(p) {
    const code = select([['', t('commissions.rc_pick')], ...REJECT_CODES.map((c) => [c, t('commissions.rc_' + c)])], '', { id: 'wr-code' });
    const text = h('textarea', { class: 'textarea', id: 'wr-reason', rows: 3, maxlength: 500 }); const err = h('div', { class: 'field-err', role: 'alert', hidden: true });
    const ok = h('button', { class: 'btn danger solid', type: 'button', onclick: () => busy(ok, async () => {
      if (!code.value) { err.hidden = false; err.textContent = t('commissions.rc_required'); return code.focus(); }
      try { await post('/admin/wallet/topups/' + p.id + '/reject', { reason_code: code.value, reason: text.value.trim() || undefined }); } catch (e) { err.hidden = false; err.textContent = errMsg(e); return; }
      toast(t('commissions.rejected_ok')); rj.close(); dlg.close(); done();
    }) }, t('common.reject'));
    const rj = openDialog({ title: t('wallet.reject_title'), lead: t('commissions.reject_text'), body: h('div', { class: 'stack' }, h('div', { class: 'field' }, h('label', { for: 'wr-code' }, t('commissions.reject_code') + ' *'), code), h('div', { class: 'field' }, h('label', { for: 'wr-reason' }, t('commissions.reject_reason')), text), err),
      actions: [h('button', { class: 'btn glass-btn', type: 'button', onclick: () => rj.close() }, t('common.cancel')), ok] });
  }
  function askInfo(p) {
    const q = h('textarea', { class: 'textarea', id: 'wi-q', rows: 3, maxlength: 500 }); const err = h('div', { class: 'field-err', role: 'alert', hidden: true });
    const ok = h('button', { class: 'btn primary', type: 'button', onclick: () => busy(ok, async () => {
      const question = q.value.trim(); if (question.length < 3) { err.hidden = false; err.textContent = t('val.reason_min', { n: 3 }); return q.focus(); }
      try { await post('/admin/wallet/topups/' + p.id + '/request-info', { question }); } catch (e) { err.hidden = false; err.textContent = errMsg(e); return; }
      toast(t('commissions.info_sent')); d2.close(); dlg.close(); done();
    }) }, t('commissions.info_send'));
    const d2 = openDialog({ title: t('commissions.request_info'), body: h('div', { class: 'field' }, h('label', { for: 'wi-q' }, t('commissions.info_question') + ' *'), q, err), actions: [h('button', { class: 'btn glass-btn', type: 'button', onclick: () => d2.close() }, t('common.cancel')), ok] });
  }
}

/* ------------------------------------------------------------------ packages (suggestions shown to drivers: "625 DA = 20 rides") */
async function packagesTab(body) {
  const editable = can('commissions.manage');
  await loadInto(body, () => get('/admin/wallet/packages'), (r) => {
    const rows = r.data.map((x) => ({ ...x }));
    const list = h('div', { class: 'stack', style: { gap: '8px' } });
    const inp = (v, attrs) => h('input', { class: 'input', value: v, disabled: !editable, ...attrs });
    const paint = () => { clear(list); rows.forEach((x, i) => {
      const id = inp(x.id, { maxlength: 32, 'aria-label': 'id', oninput: (e) => { x.id = e.target.value; } });
      const price = inp(x.price_dzd, { type: 'number', min: 1, step: '0.01', 'aria-label': t('wallet.price'), oninput: (e) => { x.price_dzd = Number(e.target.value); } });
      const rides = inp(x.rides, { type: 'number', min: 1, step: '1', 'aria-label': t('wallet.rides'), oninput: (e) => { x.rides = Number(e.target.value); } });
      list.append(h('div', { class: 'row', style: { gap: '8px', flexWrap: 'wrap' } }, id, price, rides, editable ? h('button', { class: 'btn glass-btn sm', type: 'button', onclick: () => { rows.splice(i, 1); paint(); } }, icon('close', 'sm'), t('wallet.remove')) : null));
    }); };
    paint();
    const err = h('div', { class: 'field-err', role: 'alert', hidden: true });
    const save = h('button', { class: 'btn primary', type: 'button', onclick: () => busy(save, async () => {
      try { await api('PUT', '/admin/wallet/packages', { body: { packages: rows } }); err.hidden = true; toast(t('wallet.saved')); } catch (e) { err.hidden = false; err.textContent = errMsg(e); }
    }) }, t('common.save'));
    return h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('wallet.tab_packages')), h('p', { class: 'card-sub' }, t('wallet.packages_sub')))),
      editable ? null : banner(t('wallet.readonly'), 'warn', 'lock'), list, err,
      editable ? h('div', { class: 'row' }, h('button', { class: 'btn glass-btn', type: 'button', onclick: () => { rows.push({ id: 'pack_' + (rows.length + 1), price_dzd: 500, rides: 16 }); paint(); } }, icon('plus', 'sm'), t('wallet.add')), save) : null,
      h('p', { class: 'card-sub' }, t('wallet.rates_hint'), ' ', h('a', { href: '#/pricing?tab=rides' }, t('nav.pricing'))));
  });
}
