/* A18 All rides · A19 Active rides · A20 Ride details · A21 Ride monitoring · A22 Admin ride cancellation · offline requests */
import { h, icon, photoBand, iconTile, pageHead, tabs, dataList, badge, person, kv, stateView, loadInto, field, select, toast, errMsg, confirmDialog, busy, banner, kpi, skeletonBlock, skeletonCards, amount, openDialog, avatar, clear } from '../ui.js';
import { t, fmtDate, fmtDateTime, fmtNum, enumLabel, fmtRel, fmtDzd } from '../i18n.js';
import { get, post } from '../api.js';
import { can, isSuper } from '../state.js';
import { go, setQuery } from '../router.js';
import { RIDE_ALL, RIDE_ACTIVE, fetchStatuses, place, short, nameOf } from '../data.js';
import { planMap } from './overview.js';

export default async function (ctx) {
  if (ctx.params.a) return detail(ctx);
  const items = []; if (can('rides.view')) items.push({ id: 'all', label: t('rides.tab_all'), icon: 'rides' }, { id: 'active', label: t('rides.tab_active'), icon: 'live_monitor' }); if (can('offline.view')) items.push({ id: 'offline', label: t('rides.tab_offline'), icon: 'offline' });
  const tab = ctx.query.tab || (items[0] && items[0].id); const body = h('div', { class: 'stack' });
  ctx.el.append(pageHead({ title: t('rides.title'), sub: t('rides.sub') }), tabs(items, tab, (id) => setQuery({ tab: id }), t('rides.title')), photoBand('car_road', t('rides.band_title'), t('rides.band_sub')), body);
  if (tab === 'offline') return offline(body); return list(body, tab === 'active');
}

export const rideCols = () => [
  { label: t('rides.col_id'), render: (r) => h('span', { class: 'id' }, '#' + short(r.id)) },
  { label: t('rides.col_rider'), render: (r) => person(nameOf(r.rider), r.rider && r.rider.phone) },
  { label: t('rides.col_route'), render: (r) => h('div', { style: { maxWidth: '300px' } }, h('div', { style: { fontWeight: 600 } }, place(r.pickup)), h('div', { class: 'sub muted' }, '→ ' + place(r.dropoff))) },
  { label: t('rides.col_driver'), render: (r) => (r.driver ? nameOf(r.driver.user) : h('span', { class: 'dash' }, '-')) },
  { label: t('rides.col_vehicle'), render: (r) => enumLabel('vehicle', r.vehicle_type) },
  { label: t('rides.col_fare'), cls: 'right', render: (r) => amount(r.fare_dzd) },
  { label: t('common.status'), render: (r) => badge(r.status) },
  { label: t('common.date'), render: (r) => fmtDateTime(r.created_at) },
];

function list(body, active) {
  let status = '', from = '', to = '';
  const dl = dataList({
    columns: rideCols(), onRow: (r) => go('/rides/' + r.id), label: t('rides.title'),
    load: async (page, size) => {
      if (active) { const all = await fetchStatuses('/admin/rides', status && RIDE_ACTIVE.includes(status) ? [status] : RIDE_ACTIVE, 50, { from, to }); return { data: all.data.slice((page - 1) * size, page * size), total: all.data.length }; }
      return get('/admin/rides', { page, page_size: size, status, from, to });
    },
    empty: stateView('empty', { title: active ? t('rides.empty_active') : t('rides.empty_title'), text: t('rides.empty_text') }),
  });
  const sel = select([['', t('common.all_statuses')], ...(active ? RIDE_ACTIVE : RIDE_ALL).map((s) => [s, enumLabel('status', s)])], '', { 'aria-label': t('common.status'), 'data-testid': 'ride-status', onchange: (e) => { status = e.target.value; dl.reload(1); } });
  const f = h('input', { class: 'input', type: 'date', 'aria-label': t('common.from'), style: { width: 'auto' }, onchange: (e) => { from = e.target.value; dl.reload(1); } });
  const tt = h('input', { class: 'input', type: 'date', 'aria-label': t('common.to'), style: { width: 'auto' }, onchange: (e) => { to = e.target.value; dl.reload(1); } });
  body.append(h('section', { class: 'glass card' }, h('div', { class: 'toolbar' }, sel, h('label', { class: 'row', style: { gap: '8px' } }, t('common.from'), f), h('label', { class: 'row', style: { gap: '8px' } }, t('common.to'), tt), h('button', { class: 'btn glass-btn', type: 'button', onclick: () => dl.reload() }, icon('history', 'sm'), t('common.refresh'))), dl.el));
  dl.reload(1);
}

/* ---------- ride detail ---------- */
async function detail(ctx) {
  const id = ctx.params.a; const root = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } }); ctx.el.append(root); let timer = null;
  async function draw(silent) {
    const render = (d) => {
      const r = d.ride, wrap = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } });
      const terminal = ['completed', 'cancelled', 'no_driver_found'].includes(r.status);
      const actions = [badge(r.status)];
      if (r.prefer_female_driver) actions.push(h('span', { class: 'badge', 'data-testid': 'women-only', title: t('rides.women_only_sub') }, icon('verified', 'sm'), t('rides.women_only')));
      if (can('rides.cancel') && !terminal) actions.push(h('button', { class: 'btn danger', type: 'button', 'data-testid': 'cancel-ride', onclick: () => cancel(r) }, icon('cancellation', 'sm'), t('rides.cancel')));
      if (isSuper() && d.payment && d.payment.method === 'digital' && d.payment.status !== 'paid') actions.push(h('button', { class: 'btn primary', type: 'button', 'data-testid': 'confirm-payment', onclick: () => confirmPay(d.payment) }, icon('payment_confirmed', 'sm white'), t('finance.confirm_payment')));
      wrap.append(pageHead({ crumbs: [{ href: '#/rides', label: t('rides.title') }, { label: '#' + short(r.id) }], title: t('rides.detail_title', { id: short(r.id) }), sub: fmtDateTime(r.created_at) + ' · ' + enumLabel('vehicle', r.vehicle_type), actions }));
      if (r.status === 'cancelled' && r.cancel_note) wrap.append(banner(t('rides.cancelled_note', { n: r.cancel_note }), 'bad', 'cancellation'));
      wrap.append(h('div', { class: 'kpi-grid' }, kpi({ label: t('rides.col_fare'), value: fmtNum(r.fare_dzd), unit: t('cur.dzd'), icon: 'earnings', tile: 'green' }), kpi({ label: t('rides.distance'), value: r.distance_km != null ? fmtNum(r.distance_km, { maximumFractionDigits: 1 }) : '-', unit: r.distance_km != null ? 'km' : '', icon: 'route' }), kpi({ label: t('rides.duration'), value: r.duration_minutes != null ? fmtNum(r.duration_minutes) : '-', unit: r.duration_minutes != null ? t('common.min') : '', icon: 'clock', tile: 'amber' }), kpi({ label: t('rides.payment'), value: enumLabel('pay', r.payment_method), icon: 'cash', tile: 'burgundy', note: d.payment ? enumLabel('status', d.payment.status) : t('rides.no_payment') })));
      // monitoring
      const pts = [r.pickup && { kind: 'pickup', lat: r.pickup.latitude, lng: r.pickup.longitude, label: place(r.pickup) }, r.dropoff && { kind: 'dropoff', lat: r.dropoff.latitude, lng: r.dropoff.longitude, label: place(r.dropoff) }, d.trip && d.trip.driver_latitude != null && { kind: 'driver', lat: d.trip.driver_latitude, lng: d.trip.driver_longitude, label: t('rides.driver_pos') }].filter(Boolean);
      const mon = h('section', { class: 'glass card', 'data-testid': 'monitor' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('rides.monitoring')), h('p', { class: 'card-sub' }, terminal ? t('rides.monitor_done') : t('rides.monitor_live'))), terminal ? null : h('span', { class: 'badge ok' }, t('live.live'))), planMap(pts, { lines: [{ a: pts.find((p) => p.kind === 'pickup'), b: pts.find((p) => p.kind === 'dropoff') }] }), h('p', { class: 'card-sub', style: { marginTop: '8px' } }, t('rides.monitor_note')));
      const route = h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('rides.route'))), h('ul', { class: 'timeline' }, h('li', null, h('span', { class: 'dot ok' }), h('div', null, h('div', { class: 't-title' }, t('rides.pickup')), h('div', null, place(r.pickup)))), h('li', null, h('span', { class: 'dot bad' }), h('div', null, h('div', { class: 't-title' }, t('rides.dropoff')), h('div', null, place(r.dropoff))))),
        kv([[t('rides.proposed'), r.proposed_fare != null ? fmtDzd(r.proposed_fare) : null], [t('rides.eta'), r.eta_minutes != null ? fmtNum(r.eta_minutes) + ' ' + t('common.min') : null], [t('rides.scheduled'), r.scheduled_for ? fmtDateTime(r.scheduled_for) : null], [t('common.updated'), fmtDateTime(r.updated_at)], [t('users.id'), h('code', null, r.id)]]));
      wrap.append(h('div', { class: 'grid g-main' }, mon, route));
      const people = h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('rides.participants'))), h('div', { class: 'stack' },
        h('div', { class: 'row spread' }, person(nameOf(d.rider), (d.rider && d.rider.phone) || null), h('span', { class: 'chip' }, t('rides.rider')), can('users.view') && d.rider ? h('a', { class: 'btn glass-btn sm', href: '#/users/' + d.rider.id }, t('common.open')) : null),
        d.driver ? h('div', { class: 'row spread' }, person(nameOf(d.driver.user), d.driver.user && d.driver.user.phone, 'burgundy'), h('span', { class: 'chip' }, t('rides.driver')), can('drivers.view') ? h('a', { class: 'btn glass-btn sm', href: '#/drivers/' + d.driver.id }, t('common.open')) : null) : h('p', { class: 'muted' }, t('rides.no_driver'))));
      const tl = h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('rides.timeline'))), d.trip_events && d.trip_events.length ? h('ul', { class: 'timeline' }, d.trip_events.map((e) => h('li', null, h('span', { class: 'dot ' + (e.status === 'cancelled' ? 'bad' : e.status === 'completed' ? 'ok' : '') }), h('div', null, h('div', { class: 't-title' }, enumLabel('status', e.status || e.to_status)), h('div', { class: 't-sub' }, fmtDateTime(e.created_at)))))) : h('p', { class: 'muted' }, t('rides.no_events')));
      wrap.append(h('div', { class: 'grid g2' }, people, tl));
      const bottom = []; 
      if (d.offers && d.offers.length) bottom.push(h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('rides.offers'))), h('div', { class: 'table-wrap' }, h('table', { class: 'tbl stack-m' }, h('thead', null, h('tr', null, [t('rides.col_driver'), t('rides.col_fare'), t('common.status'), t('common.date')].map((x) => h('th', null, x)))), h('tbody', null, d.offers.map((o) => h('tr', null, h('td', { 'data-label': t('rides.col_driver') }, h('span', { class: 'id' }, short(o.driver_id))), h('td', { 'data-label': t('rides.col_fare') }, amount(o.fare_dzd)), h('td', { 'data-label': t('common.status') }, badge(o.status)), h('td', { 'data-label': t('common.date') }, fmtDateTime(o.created_at)))))))));
      if (Array.isArray(d.driver_offers) && d.driver_offers.length) {
        const dn = (o) => (o.driver && ((o.driver.user && o.driver.user.full_name) || o.driver.full_name)) || o.driver_name || short(o.driver_id);
        bottom.push(h('section', { class: 'glass card', 'data-testid': 'driver-offers' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('rides.driver_offers')), h('p', { class: 'card-sub' }, t('rides.driver_offers_sub', { n: fmtNum(d.driver_offers.length) })))),
          h('div', { class: 'table-wrap' }, h('table', { class: 'tbl stack-m' }, h('thead', null, h('tr', null, [t('rides.col_driver'), t('rides.col_fare'), t('common.status'), t('common.date')].map((x) => h('th', null, x)))),
            h('tbody', null, d.driver_offers.map((o) => h('tr', null, h('td', { 'data-label': t('rides.col_driver') }, dn(o)), h('td', { 'data-label': t('rides.col_fare'), class: 'amount' }, fmtDzd(o.fare_dzd ?? o.offered_fare_dzd ?? o.amount_dzd ?? o.price_dzd)), h('td', { 'data-label': t('common.status') }, badge(o.status || 'pending')), h('td', { 'data-label': t('common.date') }, fmtDateTime(o.created_at || o.updated_at)))))))));
      }
      const fin = h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('rides.money'))), kv([[t('rides.payment'), d.payment ? enumLabel('pay', d.payment.method) + ' · ' + enumLabel('status', d.payment.status) : t('rides.no_payment')], [t('rides.amount'), d.payment ? fmtDzd(d.payment.amount_dzd) : null], [t('rides.commission'), d.commission ? fmtDzd(d.commission.commission_dzd) + ' (' + fmtNum(d.commission.rate * 100, { maximumFractionDigits: 1 }) + '%)' : t('rides.no_commission')], [t('rides.payment_id'), d.payment ? h('code', null, d.payment.id) : null]]));
      bottom.push(fin); wrap.append(h('div', { class: 'grid g2' }, bottom));
      return wrap;
    };
    if (silent) { try { const d = await get('/admin/rides/' + id); if (root.isConnected) { clear(root); root.append(render(d)); } } catch (_) { /* keep last */ } return; }
    await loadInto(root, () => get('/admin/rides/' + id), (d) => { if (!['completed', 'cancelled', 'no_driver_found'].includes(d.ride.status)) { clearInterval(timer); timer = setInterval(() => draw(true), 15000); } return render(d); }, { skeleton: h('div', { class: 'stack' }, skeletonCards(4), skeletonBlock(300)) });
  }
  ctx.cleanup(() => clearInterval(timer));
  async function cancel(r) {
    const res = await confirmDialog({ title: t('rides.cancel_title'), message: t('rides.cancel_text'), details: banner(t('rides.cancel_audit'), 'warn', 'warning'), confirmLabel: t('rides.cancel_confirm'), danger: true, reason: { label: t('rides.cancel_reason'), required: true, min: 3, max: 500, placeholder: t('rides.cancel_reason_ph') }, onConfirm: (reason) => post('/admin/rides/' + r.id + '/cancel', { reason }) });
    if (res.ok) { toast(t('rides.cancelled_ok')); draw(); }
  }
  async function confirmPay(p) { const r = await confirmDialog({ title: t('finance.confirm_payment'), message: t('finance.confirm_payment_text', { amt: fmtDzd(p.amount_dzd) }), confirmLabel: t('common.confirm'), onConfirm: () => post('/admin/payments/' + p.id + '/confirm', {}) }); if (r.ok) { toast(t('finance.payment_confirmed')); draw(); } }
  draw();
}

/* ---------- offline requests ---------- */
function offline(body) {
  let status = ''; const may = can('offline.manage');
  const dl = dataList({
    columns: [
      { label: t('rides.col_id'), render: (r) => h('span', { class: 'id' }, '#' + short(r.id)) }, { label: t('users.col_phone'), render: (r) => h('span', { class: 'ltr' }, r.phone) },
      { label: t('rides.col_route'), render: (r) => h('div', null, h('div', { style: { fontWeight: 600 } }, r.pickup_address || '-'), h('div', { class: 'sub muted' }, '→ ' + (r.dropoff_address || '-'))) },
      { label: t('rides.col_vehicle'), render: (r) => enumLabel('vehicle', r.vehicle_type) }, { label: t('rides.col_fare'), render: (r) => (r.proposed_fare != null ? amount(r.proposed_fare) : '-') },
      { label: t('rides.channel'), render: (r) => r.channel || '-' }, { label: t('common.status'), render: (r) => badge(r.status) }, { label: t('common.date'), render: (r) => fmtRel(r.created_at) },
      { label: '', mobileLabel: false, render: (r) => h('div', { class: 'row', style: { gap: '6px', flexWrap: 'nowrap' } }, may && r.status === 'pending_sms' ? h('button', { class: 'btn primary sm', type: 'button', onclick: () => act(r, 'dispatch') }, t('rides.dispatch')) : null, may && ['pending_sms', 'dispatched'].includes(r.status) ? h('button', { class: 'btn danger sm', type: 'button', onclick: () => act(r, 'expire') }, t('rides.expire')) : null) },
    ],
    load: (page, size) => get('/admin/offline-requests', { page, page_size: size, status }), label: t('rides.tab_offline'),
    empty: stateView('empty', { title: t('rides.offline_empty'), text: t('rides.offline_empty_text') }),
  });
  async function act(r, what) { const res = await confirmDialog({ title: t('rides.' + what + '_title'), message: t('rides.' + what + '_text'), confirmLabel: t('rides.' + what), danger: what === 'expire', onConfirm: () => post('/offline-requests/' + r.id + '/' + what, {}) }); if (res.ok) { toast(t('common.saved')); dl.reload(); } }
  const sel = select([['', t('common.all_statuses')], ...['pending_sms', 'dispatched', 'accepted', 'matched', 'expired', 'failed'].map((s) => [s, enumLabel('status', s)])], '', { 'aria-label': t('common.status'), onchange: (e) => { status = e.target.value; dl.reload(1); } });
  body.append(banner(t('rides.offline_note')), h('section', { class: 'glass card' }, h('div', { class: 'toolbar' }, sel), dl.el)); dl.reload(1);
}
