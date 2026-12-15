/* A41 Pricing overview · A42 Ride pricing · A43 Motorcycle pricing · A44 Delivery pricing · A45 Commission percentage · A46 Change confirmation & history.
   Pricing v2 (contracts v2 §4): minimum fares, service fee, grocery/shopping rates, delivery-PIN policy, regional (wilaya) overrides (GET/PUT/DELETE /admin/pricing/regions), pricing history incl. region:<wilaya>:<field>.
   All values come from GET /admin/config and GET /admin/pricing/regions — nothing is hard-coded. Backend requires pricing.edit for every write (403 otherwise); controls are disabled without it. */
import { h, icon, iconTile, pageHead, tabs, badge, kv, stateView, loadInto, field, toast, errMsg, confirmDialog, banner, kpi, skeletonBlock, skeletonCards, table, clear, openDialog, busy } from '../ui.js';
import { t, fmtDateTime, fmtNum, fmtDzd, fmtPct, enumLabel, has } from '../i18n.js';
import { get, patch, api } from '../api.js';
import { can } from '../state.js';
import { setQuery } from '../router.js';

const GROUPS = {
  rides: { icon: 'car', fields: ['base_fare_car_dzd', 'per_km_car_dzd', 'min_fare_car_dzd'] },
  motorcycle: { icon: 'motorcycle', fields: ['base_fare_motorcycle_dzd', 'per_km_motorcycle_dzd', 'min_fare_motorcycle_dzd'] },
  delivery: { icon: 'delivery', fields: ['parcel_base_dzd', 'parcel_per_km_dzd', 'food_delivery_fee_dzd', 'food_delivery_per_km_dzd', 'grocery_per_km_dzd', 'shopping_per_km_dzd'] },
  fees: { icon: 'payments', fields: ['service_fee_dzd', 'commission_flat_dzd', 'delivery_pin_ttl_hours', 'delivery_pin_max_attempts'] }, // commission_flat_dzd = wallet V3 flat amount per completed ride (staff only)
};
/* integer policy fields, same ranges the backend enforces */
const INT_RANGE = { delivery_pin_ttl_hours: [1, 720], delivery_pin_max_attempts: [1, 20] };
const UNIT = (f) => (f.endsWith('per_km_dzd') ? t('pricing.unit_per_km') : f === 'delivery_pin_ttl_hours' ? t('pricing.unit_hours') : f === 'delivery_pin_max_attempts' ? t('pricing.unit_attempts') : t('cur.dzd'));
/** value formatter per field: DZD amounts, hours, attempts. */
const fv = (f, v) => (v === null || v === undefined || v === '' ? '-' : f === 'delivery_pin_ttl_hours' ? t('pricing.hours', { n: fmtNum(v) }) : f === 'delivery_pin_max_attempts' ? fmtNum(v) : fmtDzd(v) + (f.includes('per_km') ? ' / km' : ''));
const fl = (f) => (has('pricing.f_' + f) ? t('pricing.f_' + f) : f.replace(/_/g, ' '));
const cap = (w) => String(w || '').replace(/(^|[\s-])(\p{L})/gu, (m, a, b) => a + b.toUpperCase());
const wil = (w) => cap(w);

export default async function (ctx) {
  const tab = ctx.query.tab || 'overview';
  const items = [{ id: 'overview', label: t('pricing.tab_overview'), icon: 'pricing' }, { id: 'rides', label: t('pricing.tab_rides'), icon: 'car' }, { id: 'motorcycle', label: t('pricing.tab_motorcycle'), icon: 'motorcycle' }, { id: 'delivery', label: t('pricing.tab_delivery'), icon: 'delivery' }, { id: 'fees', label: t('pricing.tab_fees'), icon: 'payments' }, { id: 'regions', label: t('pricing.tab_regions'), icon: 'map' }, { id: 'commission', label: t('pricing.tab_commission'), icon: 'commission' }, { id: 'history', label: t('pricing.tab_history'), icon: 'history' }];
  const body = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } });
  ctx.el.append(pageHead({ title: t('pricing.title'), sub: t('pricing.sub') }), tabs(items, tab, (id) => setQuery({ tab: id }), t('pricing.title')), body);
  await loadInto(body, async () => { const [cfg, hist, ov, reg] = await Promise.all([get('/admin/config'), get('/admin/pricing/history'), can('commissions.view') ? get('/admin/commissions/overview').catch(() => null) : null, get('/admin/pricing/regions').catch(() => null)]); return { cfg, hist, ov, reg }; }, ({ cfg, hist, ov, reg }) => {
    if (tab === 'regions') return regionsView(cfg, reg);
    if (tab === 'history') return historyView(hist);
    if (tab === 'commission') return commissionEditor(cfg, hist, ctx);
    if (GROUPS[tab]) return editor(tab, cfg, ctx);
    return overview(cfg, hist, reg);
  }, { skeleton: h('div', { class: 'stack' }, skeletonCards(4), skeletonBlock(260)) });
}

function overview(cfg, hist, reg) {
  const card = (id, ic, title, rows) => h('section', { class: 'glass card price-card', 'data-card': id }, h('div', { class: 'card-head' }, h('h2', null, iconTile(ic), title), h('a', { class: 'btn glass-btn sm', href: '#/pricing?tab=' + id }, icon('edit', 'sm'), can('pricing.edit') ? t('common.edit') : t('common.view'))), h('div', { class: 'stack', style: { gap: '10px' } }, rows.map(([l, v]) => h('div', { class: 'row spread' }, h('span', { class: 'muted' }, l), h('span', { class: 'big num', style: { fontSize: '22px' } }, v)))));
  const grp = (id) => GROUPS[id].fields.map((f) => [fl(f), fv(f, cfg[f])]);
  const wrap = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } });
  if (!can('pricing.edit')) wrap.append(banner(t('pricing.readonly'), 'warn', 'lock'));
  wrap.append(h('div', { class: 'grid g3', 'data-testid': 'pricing-overview' },
    card('rides', 'car', t('pricing.tab_rides'), grp('rides')), card('motorcycle', 'motorcycle', t('pricing.tab_motorcycle'), grp('motorcycle')), card('delivery', 'delivery', t('pricing.tab_delivery'), grp('delivery'))));
  const regions = reg ? reg.data : null;
  wrap.append(h('div', { class: 'grid g3' },
    card('fees', 'payments', t('pricing.tab_fees'), grp('fees')),
    card('commission', 'commission', t('pricing.tab_commission'), [[t('pricing.f_commission_rate'), fmtPct(cfg.commission_rate)], [t('pricing.f_commission_grace_days'), t('commissions.days', { n: fmtNum(cfg.commission_grace_days) })]]),
    card('regions', 'map', t('pricing.tab_regions'), regions ? [[t('pricing.regions_count'), fmtNum(regions.length)], [t('pricing.overrides_count'), fmtNum(regions.reduce((a, r) => a + Object.keys(r.overrides || {}).length, 0))]] : [[t('pricing.regions_count'), '-']])));
  wrap.append(h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('pricing.recent_changes')), h('a', { href: '#/pricing?tab=history' }, t('common.see_all'))), historyList(hist, 4)));
  wrap.append(banner(t('pricing.server_priced'), '', 'info'));
  return wrap;
}

/** What a goods delivery category is priced with (contract v2 §4): food->food rate, grocery->grocery, shopping->shopping, everything else->parcel rate. */
function categoriesCard(cfg) {
  const rows = [
    ['food', fv('food_delivery_fee_dzd', cfg.food_delivery_fee_dzd), fv('food_delivery_per_km_dzd', cfg.food_delivery_per_km_dzd)],
    ['grocery', fv('parcel_base_dzd', cfg.parcel_base_dzd), fv('grocery_per_km_dzd', cfg.grocery_per_km_dzd)],
    ['shopping', fv('parcel_base_dzd', cfg.parcel_base_dzd), fv('shopping_per_km_dzd', cfg.shopping_per_km_dzd)],
    ['parcel', fv('parcel_base_dzd', cfg.parcel_base_dzd), fv('parcel_per_km_dzd', cfg.parcel_per_km_dzd)],
    ['documents', fv('parcel_base_dzd', cfg.parcel_base_dzd), fv('parcel_per_km_dzd', cfg.parcel_per_km_dzd)],
    ['clothes', fv('parcel_base_dzd', cfg.parcel_base_dzd), fv('parcel_per_km_dzd', cfg.parcel_per_km_dzd)],
  ];
  return h('section', { class: 'glass card', 'data-testid': 'goods-categories' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('pricing.categories')), h('p', { class: 'card-sub' }, t('pricing.categories_sub')))),
    table([{ label: t('pricing.cat_col'), render: (r) => t('pricing.cat_' + r[0]) }, { label: t('pricing.cat_base'), cls: 'right', render: (r) => h('span', { class: 'num' }, r[1]) }, { label: t('pricing.cat_perkm'), cls: 'right', render: (r) => h('span', { class: 'num' }, r[2]) }, { label: t('pricing.cat_rate'), render: (r) => h('span', { class: 'muted' }, t('pricing.rate_' + (r[0] === 'food' || r[0] === 'grocery' || r[0] === 'shopping' ? r[0] : 'parcel'))) }], rows, { label: t('pricing.categories') }));
}

function editor(group, cfg, ctx) {
  const may = can('pricing.edit'); const g = GROUPS[group]; const inputs = {};
  const form = h('div', { class: 'form-grid' }, g.fields.map((f) => { const ir = INT_RANGE[f]; const inp = h('input', { class: 'input', type: 'number', min: ir ? ir[0] : 0, max: ir ? ir[1] : null, step: ir ? 1 : 'any', value: cfg[f], disabled: !may, id: 'pf-' + f, 'data-field': f, inputmode: ir ? 'numeric' : 'decimal' }); inputs[f] = inp; return field(fl(f), h('div', { class: 'input-unit' }, inp, h('span', { class: 'unit' }, UNIT(f))), { hint: t('pricing.current', { v: fv(f, cfg[f]) }) }); }));
  const review = h('button', { class: 'btn primary', type: 'button', 'data-testid': 'review-pricing', disabled: !may, onclick: async () => {
    const changes = []; let bad = false; let badMsg = t('val.number_min0');
    for (const f of g.fields) { const raw = inputs[f].value; const v = Number(raw); inputs[f].setAttribute('aria-invalid', 'false'); const ir = INT_RANGE[f];
      if (raw === '' || !(v >= 0) || v > 1e6 || (ir && (!Number.isInteger(v) || v < ir[0] || v > ir[1]))) { inputs[f].setAttribute('aria-invalid', 'true'); bad = true; if (ir) badMsg = t('val.int_range', { f: fl(f), min: fmtNum(ir[0]), max: fmtNum(ir[1]) }); continue; }
      if (v !== Number(cfg[f])) changes.push([f, cfg[f], v]); }
    if (bad) { toast(badMsg, 'bad'); return; } if (!changes.length) { toast(t('common.no_changes')); return; }
    const diff = h('div', { class: 'diff', 'data-testid': 'price-diff' }, h('strong', null, t('pricing.field')), h('strong', null, t('pricing.current_h')), h('span', null), h('strong', null, t('pricing.new_h')), changes.map(([f, o, n]) => [h('span', null, fl(f)), h('span', { class: 'old' }, fv(f, o)), icon('chevron_right', 'sm'), h('span', { class: 'new' }, fv(f, n))]));
    const r = await confirmDialog({ title: t('pricing.confirm_title'), message: t('pricing.confirm_text'), details: h('div', { class: 'stack' }, diff, banner(t('pricing.confirm_effect'), 'warn', 'warning')), confirmLabel: t('pricing.apply'), onConfirm: () => patch('/admin/config', Object.fromEntries(changes.map(([f, , n]) => [f, n]))) });
    if (r.ok) { toast(t('pricing.saved')); window.dispatchEvent(new HashChangeEvent('hashchange')); }
  } }, icon('check', 'sm white'), t('pricing.review'));
  const notes = [group === 'delivery' ? banner(t('pricing.delivery_note'), '', 'info') : null, (group === 'rides' || group === 'motorcycle') ? banner(t('pricing.formula_note'), '', 'info') : null, group === 'fees' ? banner(t('pricing.fees_note'), '', 'info') : null];
  return h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } }, h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, iconTile(g.icon), t('pricing.tab_' + group)), h('p', { class: 'card-sub' }, t('pricing.sub_' + group)))), may ? null : banner(t('pricing.readonly'), 'warn', 'lock'), h('div', { style: { marginTop: '12px' } }, form), notes, h('div', { class: 'form-actions' }, review)), group === 'delivery' ? categoriesCard(cfg) : null);
}

/* ---------- regional (wilaya) overrides: GET /admin/pricing/regions, PUT/DELETE /admin/pricing/regions/:wilaya ---------- */
function regionsView(cfg, reg) {
  const may = can('pricing.edit');
  if (!reg) return h('section', { class: 'glass card' }, stateView('error', { text: t('pricing.regions_failed'), retry: () => window.dispatchEvent(new HashChangeEvent('hashchange')) }));
  const fields = reg.fields || [];
  const rows = reg.data || [];
  const add = h('button', { class: 'btn primary', type: 'button', 'data-testid': 'add-region', disabled: !may, title: may ? null : t('pricing.readonly'), onclick: () => regionDialog(cfg, fields, null) }, icon('plus', 'sm white'), t('pricing.add_region'));
  const cols = [
    { label: t('pricing.region_col'), render: (r) => h('b', { 'data-wilaya': r.wilaya }, wil(r.wilaya)) },
    { label: t('pricing.overrides_col'), render: (r) => h('div', { class: 'chips' }, Object.entries(r.overrides || {}).map(([f, v]) => h('span', { class: 'chip', title: t('pricing.national', { v: fv(f, cfg[f]) }) }, fl(f) + ': ', h('b', { class: 'num ltr' }, fv(f, v))))) },
    { label: t('pricing.updated_col'), render: (r) => (r.updated_at ? fmtDateTime(r.updated_at) : '-') },
    { label: '', cls: 'right', render: (r) => h('div', { class: 'row', style: { justifyContent: 'flex-end', gap: '8px' } },
      h('button', { class: 'btn glass-btn sm', type: 'button', 'data-testid': 'edit-region', onclick: () => regionDialog(cfg, fields, r) }, icon(may ? 'edit' : 'visibility', 'sm'), may ? t('common.edit') : t('common.view')),
      may ? h('button', { class: 'btn danger sm', type: 'button', 'data-testid': 'delete-region', onclick: () => removeRegion(r) }, icon('delete', 'sm'), t('pricing.remove_region')) : null) },
  ];
  return h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } },
    h('section', { class: 'glass card', 'data-testid': 'regions-card' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, iconTile('map'), t('pricing.tab_regions')), h('p', { class: 'card-sub' }, t('pricing.sub_regions'))), add),
      may ? null : banner(t('pricing.readonly'), 'warn', 'lock'),
      rows.length ? table(cols, rows, { label: t('pricing.tab_regions') }) : stateView('empty', { compact: true, title: t('pricing.regions_empty'), text: t('pricing.regions_empty_text') })),
    banner(t('pricing.regions_note'), '', 'info'));
}
function removeRegion(r) {
  confirmDialog({ title: t('pricing.remove_title', { w: wil(r.wilaya) }), message: t('pricing.remove_text', { n: fmtNum(Object.keys(r.overrides || {}).length) }), danger: true, confirmLabel: t('pricing.remove_region'),
    onConfirm: () => api('DELETE', '/admin/pricing/regions/' + encodeURIComponent(r.wilaya)) }).then((x) => { if (x.ok) { toast(t('pricing.region_removed')); window.dispatchEvent(new HashChangeEvent('hashchange')); } });
}
function regionDialog(cfg, fields, region) {
  const may = can('pricing.edit'); const cur = (region && region.overrides) || {}; const inputs = {};
  const cities = Array.isArray(cfg.service_cities) ? cfg.service_cities : [];
  const name = h('input', { class: 'input', id: 'rg-name', maxlength: 64, value: region ? wil(region.wilaya) : '', disabled: !!region || !may, list: 'rg-cities', 'data-field': 'wilaya', placeholder: t('pricing.wilaya_ph'), autocomplete: 'off' });
  const dlist = h('datalist', { id: 'rg-cities' }, cities.map((c) => h('option', { value: String(c) })));
  const nf = field(t('pricing.wilaya'), name, { hint: region ? null : t('pricing.wilaya_hint') });
  const grid = h('div', { class: 'form-grid' }, fields.map((f) => { const inp = h('input', { class: 'input', type: 'number', min: 0, max: 1e6, step: 'any', value: cur[f] !== undefined ? cur[f] : '', disabled: !may, id: 'rg-' + f, 'data-field': f, inputmode: 'decimal', placeholder: t('pricing.national_ph', { v: fv(f, cfg[f]) }) }); inputs[f] = inp; return field(fl(f), h('div', { class: 'input-unit' }, inp, h('span', { class: 'unit' }, UNIT(f))), { hint: t('pricing.national', { v: fv(f, cfg[f]) }) }); }));
  const err = h('div', { class: 'banner bad', role: 'alert', hidden: true });
  const save = h('button', { class: 'btn primary', type: 'button', 'data-testid': 'save-region', disabled: !may, onclick: async () => {
    err.hidden = true; nf.setError && nf.setError('');
    const w = (region ? region.wilaya : name.value.trim().toLowerCase());
    if (!w || w.length > 64) { nf.setError && nf.setError(t('pricing.wilaya_req')); return; }
    const body = {}; let bad = false;
    for (const f of fields) { const raw = inputs[f].value.trim(); inputs[f].setAttribute('aria-invalid', 'false');
      if (raw === '') { if (cur[f] !== undefined) body[f] = null; continue; }
      const v = Number(raw); if (!(v >= 0) || v > 1e6 || !Number.isFinite(v)) { inputs[f].setAttribute('aria-invalid', 'true'); bad = true; continue; }
      if (cur[f] === undefined || Number(cur[f]) !== v) body[f] = v; }
    if (bad) { err.hidden = false; err.textContent = t('val.number_min0'); return; }
    if (!Object.keys(body).length) { err.hidden = false; err.textContent = region ? t('common.no_changes') : t('pricing.region_need_one'); return; }
    const diff = h('div', { class: 'diff', 'data-testid': 'region-diff' }, h('strong', null, t('pricing.field')), h('strong', null, t('pricing.current_h')), h('span', null), h('strong', null, t('pricing.new_h')),
      Object.entries(body).map(([f, n]) => [h('span', null, fl(f)), h('span', { class: 'old' }, cur[f] !== undefined ? fv(f, cur[f]) : t('pricing.national', { v: fv(f, cfg[f]) })), icon('chevron_right', 'sm'), h('span', { class: 'new' }, n === null ? t('pricing.removed') : fv(f, n))]));
    const r = await confirmDialog({ title: t('pricing.region_confirm', { w: wil(w) }), message: t('pricing.region_confirm_text'), details: h('div', { class: 'stack' }, diff, banner(t('pricing.confirm_effect'), 'warn', 'warning')), confirmLabel: t('pricing.apply'),
      onConfirm: () => api('PUT', '/admin/pricing/regions/' + encodeURIComponent(w), { body }) });
    if (r.ok) { dlg.close(); toast(t('pricing.region_saved')); window.dispatchEvent(new HashChangeEvent('hashchange')); }
  } }, icon('check', 'sm white'), t('pricing.review'));
  const dlg = openDialog({ title: region ? t('pricing.region_edit', { w: wil(region.wilaya) }) : t('pricing.add_region'), lead: t('pricing.region_lead'), size: 'xl', body: h('div', { class: 'stack' }, nf, dlist, may ? null : banner(t('pricing.readonly'), 'warn', 'lock'), h('p', { class: 'muted small' }, t('pricing.region_blank')), grid, err), actions: [h('button', { class: 'btn glass-btn', type: 'button', onclick: () => dlg.close() }, t('common.close')), may ? save : null] });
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
  const lab = (f) => { const m = /^region:([^:]+):(.+)$/.exec(f || ''); return m ? t('pricing.region_label', { w: wil(m[1]), f: fl(m[2]) }) : fl(f); };
  const val = (f, v) => { if (v === null || v === undefined) return t('pricing.not_set'); const m = /^region:[^:]+:(.+)$/.exec(f || ''); return fv(m ? m[1] : f, Number(v)); };
  const all = [...hist.pricing.map((x) => ({ at: x.changed_at, label: lab(x.field), o: val(x.field, x.old_value), n: val(x.field, x.new_value), by: x.changed_by_user, region: /^region:/.test(x.field) })), ...hist.commission.filter((x) => x.scope !== 'driver').map((x) => ({ at: x.changed_at, label: t('pricing.f_commission_rate'), o: x.old_rate == null ? '-' : fmtPct(x.old_rate), n: x.new_rate == null ? '-' : fmtPct(x.new_rate), by: x.changed_by_user, note: x.note }))].sort((a, b) => (a.at < b.at ? 1 : -1)).slice(0, n || 1000);
  if (!all.length) return stateView('empty', { compact: true, title: t('pricing.no_history'), text: t('pricing.no_history_text') });
  return h('ul', { class: 'activity', 'data-testid': 'price-history' }, all.map((x) => h('li', { 'data-region': x.region ? '1' : null }, iconTile(x.region ? 'map' : 'history'), h('div', { class: 'a-main' }, h('div', { class: 'a-title' }, x.label + ': ', h('span', { class: 'muted' }, x.o), ' → ', h('span', null, x.n)), h('div', { class: 'a-sub' }, ((x.by && x.by.full_name) || '-') + ' · ' + fmtDateTime(x.at) + (x.note ? ' · ' + x.note : ''))))));
}
function historyView(hist) {
  return h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('pricing.history_title')), h('p', { class: 'card-sub' }, t('pricing.history_sub')))), historyList(hist));
}
