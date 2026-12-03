/* A41 Pricing overview · A42 Ride pricing · A43 Motorcycle pricing · A44 Delivery pricing · A45 Commission percentage · A46 Change confirmation & history.
   All values come from GET /admin/config — nothing is hard-coded. Backend requires pricing.edit for these fields (403 otherwise). */
import { h, icon, iconTile, pageHead, tabs, badge, kv, stateView, loadInto, field, toast, errMsg, confirmDialog, banner, kpi, skeletonBlock, skeletonCards, table, clear } from '../ui.js';
import { t, fmtDateTime, fmtNum, fmtDzd, fmtPct, enumLabel } from '../i18n.js';
import { get, patch } from '../api.js';
import { can } from '../state.js';
import { setQuery } from '../router.js';

const GROUPS = {
  rides: { icon: 'car', fields: ['base_fare_car_dzd', 'per_km_car_dzd'] },
  motorcycle: { icon: 'motorcycle', fields: ['base_fare_motorcycle_dzd', 'per_km_motorcycle_dzd'] },
  delivery: { icon: 'delivery', fields: ['parcel_base_dzd', 'parcel_per_km_dzd', 'food_delivery_fee_dzd', 'food_delivery_per_km_dzd'] },
};
const UNIT = (f) => (f.endsWith('per_km_dzd') ? t('pricing.unit_per_km') : t('cur.dzd'));

export default async function (ctx) {
  const tab = ctx.query.tab || 'overview';
  const items = [{ id: 'overview', label: t('pricing.tab_overview'), icon: 'pricing' }, { id: 'rides', label: t('pricing.tab_rides'), icon: 'car' }, { id: 'motorcycle', label: t('pricing.tab_motorcycle'), icon: 'motorcycle' }, { id: 'delivery', label: t('pricing.tab_delivery'), icon: 'delivery' }, { id: 'commission', label: t('pricing.tab_commission'), icon: 'commission' }, { id: 'history', label: t('pricing.tab_history'), icon: 'history' }];
  const body = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } });
  ctx.el.append(pageHead({ title: t('pricing.title'), sub: t('pricing.sub') }), tabs(items, tab, (id) => setQuery({ tab: id }), t('pricing.title')), body);
  await loadInto(body, async () => { const [cfg, hist, ov] = await Promise.all([get('/admin/config'), get('/admin/pricing/history'), can('commissions.view') ? get('/admin/commissions/overview').catch(() => null) : null]); return { cfg, hist, ov }; }, ({ cfg, hist, ov }) => {
    if (tab === 'history') return historyView(hist);
    if (tab === 'commission') return commissionEditor(cfg, hist, ctx);
    if (GROUPS[tab]) return editor(tab, cfg, ctx);
    return overview(cfg, hist);
  }, { skeleton: h('div', { class: 'stack' }, skeletonCards(4), skeletonBlock(260)) });
}

function overview(cfg, hist) {
  const card = (id, ic, title, rows) => h('section', { class: 'glass card price-card' }, h('div', { class: 'card-head' }, h('h2', null, iconTile(ic), title), h('a', { class: 'btn glass-btn sm', href: '#/pricing?tab=' + id }, icon('edit', 'sm'), can('pricing.edit') ? t('common.edit') : t('common.view'))), h('div', { class: 'stack', style: { gap: '10px' } }, rows.map(([l, v]) => h('div', { class: 'row spread' }, h('span', { class: 'muted' }, l), h('span', { class: 'big num', style: { fontSize: '22px' } }, v)))));
  const wrap = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } });
  if (!can('pricing.edit')) wrap.append(banner(t('pricing.readonly'), 'warn', 'lock'));
  wrap.append(h('div', { class: 'grid g3', 'data-testid': 'pricing-overview' },
    card('rides', 'car', t('pricing.tab_rides'), GROUPS.rides.fields.map((f) => [t('pricing.f_' + f), fmtDzd(cfg[f]) + (f.includes('per_km') ? ' / km' : '')])),
    card('motorcycle', 'motorcycle', t('pricing.tab_motorcycle'), GROUPS.motorcycle.fields.map((f) => [t('pricing.f_' + f), fmtDzd(cfg[f]) + (f.includes('per_km') ? ' / km' : '')])),
    card('delivery', 'delivery', t('pricing.tab_delivery'), GROUPS.delivery.fields.map((f) => [t('pricing.f_' + f), fmtDzd(cfg[f]) + (f.includes('per_km') ? ' / km' : '')]))));
  wrap.append(h('div', { class: 'grid g2' }, card('commission', 'commission', t('pricing.tab_commission'), [[t('pricing.f_commission_rate'), fmtPct(cfg.commission_rate)], [t('pricing.f_commission_grace_days'), t('commissions.days', { n: fmtNum(cfg.commission_grace_days) })]]),
    h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('pricing.recent_changes')), h('a', { href: '#/pricing?tab=history' }, t('common.see_all'))), historyList(hist, 4))));
  wrap.append(banner(t('pricing.server_priced'), '', 'info'));
  return wrap;
}

function editor(group, cfg, ctx) {
  const may = can('pricing.edit'); const g = GROUPS[group]; const inputs = {};
  const form = h('div', { class: 'form-grid' }, g.fields.map((f) => { const inp = h('input', { class: 'input', type: 'number', min: 0, step: 'any', value: cfg[f], disabled: !may, id: 'pf-' + f, 'data-field': f, inputmode: 'decimal' }); inputs[f] = inp; return field(t('pricing.f_' + f), h('div', { class: 'input-unit' }, inp, h('span', { class: 'unit' }, UNIT(f))), { hint: t('pricing.current', { v: fmtDzd(cfg[f]) + (f.includes('per_km') ? ' / km' : '') }) }); }));
  const review = h('button', { class: 'btn primary', type: 'button', 'data-testid': 'review-pricing', disabled: !may, onclick: async () => {
    const changes = []; let bad = false;
    for (const f of g.fields) { const raw = inputs[f].value; const v = Number(raw); inputs[f].setAttribute('aria-invalid', 'false'); if (raw === '' || !(v >= 0)) { inputs[f].setAttribute('aria-invalid', 'true'); bad = true; continue; } if (v !== Number(cfg[f])) changes.push([f, cfg[f], v]); }
    if (bad) { toast(t('val.number_min0'), 'bad'); return; } if (!changes.length) { toast(t('common.no_changes')); return; }
    const diff = h('div', { class: 'diff', 'data-testid': 'price-diff' }, h('strong', null, t('pricing.field')), h('strong', null, t('pricing.current_h')), h('span', null), h('strong', null, t('pricing.new_h')), changes.map(([f, o, n]) => [h('span', null, t('pricing.f_' + f)), h('span', { class: 'old' }, fmtDzd(o)), icon('chevron_right', 'sm'), h('span', { class: 'new' }, fmtDzd(n))]));
    const r = await confirmDialog({ title: t('pricing.confirm_title'), message: t('pricing.confirm_text'), details: h('div', { class: 'stack' }, diff, banner(t('pricing.confirm_effect'), 'warn', 'warning')), confirmLabel: t('pricing.apply'), onConfirm: () => patch('/admin/config', Object.fromEntries(changes.map(([f, , n]) => [f, n]))) });
    if (r.ok) { toast(t('pricing.saved')); window.dispatchEvent(new HashChangeEvent('hashchange')); }
  } }, icon('check', 'sm white'), t('pricing.review'));
  return h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, iconTile(g.icon), t('pricing.tab_' + group)), h('p', { class: 'card-sub' }, t('pricing.sub_' + group)))), may ? null : banner(t('pricing.readonly'), 'warn', 'lock'), h('div', { style: { marginTop: '12px' } }, form), group === 'delivery' ? banner(t('pricing.delivery_note'), '', 'info') : null, h('div', { class: 'form-actions' }, review));
}

function commissionEditor(cfg, hist, ctx) {
  const mayRate = can('pricing.edit'), mayGrace = can('config.edit');
  const rate = h('input', { class: 'input', type: 'number', min: 0, max: 50, step: '0.1', value: +(cfg.commission_rate * 100).toFixed(2), disabled: !mayRate, id: 'pf-rate', 'data-field': 'commission_rate' });
  const grace = h('input', { class: 'input', type: 'number', min: 0, max: 30, step: 1, value: cfg.commission_grace_days, disabled: !mayGrace, id: 'pf-grace', 'data-field': 'commission_grace_days' });
  const note = h('input', { class: 'input', maxlength: 200, disabled: !mayRate, id: 'pf-note', 'data-field': 'note' });
  const review = h('button', { class: 'btn primary', type: 'button', 'data-testid': 'review-commission', onclick: async () => {
    const rows = []; const body = {}; let bad = false;
    const pct = Number(rate.value); if (rate.value === '' || !(pct >= 0 && pct <= 50)) { rate.setAttribute('aria-invalid', 'true'); bad = true; } else if (mayRate && pct / 100 !== cfg.commission_rate) { rows.push([t('pricing.f_commission_rate'), fmtPct(cfg.commission_rate), fmtPct(pct / 100)]); body.commission_rate = pct / 100; if (note.value.trim()) body.note = note.value.trim(); }
    const gd = Number(grace.value); if (grace.value === '' || !Number.isInteger(gd) || gd < 0 || gd > 30) { grace.setAttribute('aria-invalid', 'true'); bad = true; } else if (mayGrace && gd !== cfg.commission_grace_days) rows.push([t('pricing.f_commission_grace_days'), String(cfg.commission_grace_days), String(gd)]);
    if (bad) { toast(t('val.commission'), 'bad'); return; } if (!rows.length) { toast(t('common.no_changes')); return; }
    const diff = h('div', { class: 'diff', 'data-testid': 'price-diff' }, h('strong', null, t('pricing.field')), h('strong', null, t('pricing.current_h')), h('span', null), h('strong', null, t('pricing.new_h')), rows.map(([l, o, n]) => [h('span', null, l), h('span', { class: 'old' }, o), icon('chevron_right', 'sm'), h('span', { class: 'new' }, n)]));
    const r = await confirmDialog({ title: t('pricing.confirm_title'), message: t('pricing.confirm_commission'), details: h('div', { class: 'stack' }, diff, banner(t('pricing.confirm_commission_effect'), 'warn', 'warning')), confirmLabel: t('pricing.apply'), onConfirm: async () => { if (body.commission_rate !== undefined) await patch('/admin/config', body); if (mayGrace && gd !== cfg.commission_grace_days) await patch('/admin/config', { commission_grace_days: gd }); } });
    if (r.ok) { toast(t('pricing.saved')); window.dispatchEvent(new HashChangeEvent('hashchange')); }
  } }, icon('check', 'sm white'), t('pricing.review'));
  return h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } }, h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, iconTile('commission', 'burgundy'), t('pricing.tab_commission')), h('p', { class: 'card-sub' }, t('pricing.sub_commission')))),
    mayRate ? null : banner(t('pricing.readonly'), 'warn', 'lock'),
    h('div', { class: 'form-grid', style: { marginTop: '12px' } }, field(t('pricing.f_commission_rate'), h('div', { class: 'input-unit' }, rate, h('span', { class: 'unit' }, '%')), { hint: t('pricing.rate_hint') }), field(t('pricing.f_commission_grace_days'), h('div', { class: 'input-unit' }, grace, h('span', { class: 'unit' }, t('common.days'))), { hint: mayGrace ? t('pricing.grace_hint') : t('pricing.grace_denied') }), field(t('commissions.note'), note)),
    h('div', { class: 'form-actions' }, review)), h('p', { class: 'muted' }, h('a', { href: '#/commissions' }, t('pricing.driver_overrides'))));
}

function historyList(hist, n) {
  const all = [...hist.pricing.map((x) => ({ at: x.changed_at, label: t('pricing.f_' + x.field), o: fmtDzd(x.old_value), n: fmtDzd(x.new_value), by: x.changed_by_user })), ...hist.commission.filter((x) => x.scope !== 'driver').map((x) => ({ at: x.changed_at, label: t('pricing.f_commission_rate'), o: x.old_rate == null ? '-' : fmtPct(x.old_rate), n: x.new_rate == null ? '-' : fmtPct(x.new_rate), by: x.changed_by_user, note: x.note }))].sort((a, b) => (a.at < b.at ? 1 : -1)).slice(0, n || 1000);
  if (!all.length) return stateView('empty', { compact: true, title: t('pricing.no_history'), text: t('pricing.no_history_text') });
  return h('ul', { class: 'activity', 'data-testid': 'price-history' }, all.map((x) => h('li', null, iconTile('history'), h('div', { class: 'a-main' }, h('div', { class: 'a-title' }, x.label + ': ', h('span', { class: 'muted' }, x.o), ' → ', h('span', null, x.n)), h('div', { class: 'a-sub' }, ((x.by && x.by.full_name) || '-') + ' · ' + fmtDateTime(x.at) + (x.note ? ' · ' + x.note : ''))))));
}
function historyView(hist) {
  return h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('pricing.history_title')), h('p', { class: 'card-sub' }, t('pricing.history_sub')))), historyList(hist));
}
