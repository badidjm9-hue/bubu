/* A04 Main overview · A05 Live platform monitoring · reference tabs Rides / Deliveries */
import { h, icon, photo, iconTile, kpi, areaChart, barChart, donut, legend, tabs, pageHead, loadInto, skeletonCards, skeletonBlock, stateView, badge, amount, svg, clear, PALETTE, errMsg, banner, table } from '../ui.js';
import { t, fmtNum, fmtDzd, fmtRel, fmtDateTime, enumLabel } from '../i18n.js';
import { get } from '../api.js';
import { can } from '../state.js';
import { dayList, ridesPerDay, financePerDay, latestDeliveries, dayOf, pct, place, fetchStatuses, RIDE_ACTIVE, nameOf, short, RIDE_ALL } from '../data.js';
import { setQuery } from '../router.js';

export default async function (ctx) {
  const tab = ctx.query.tab || 'overview';
  const items = [{ id: 'overview', label: t('overview.tab_overview'), icon: 'dashboard' }, { id: 'live', label: t('overview.tab_live'), icon: 'live_monitor' }];
  if (can('rides.view')) items.push({ id: 'rides', label: t('overview.tab_rides'), icon: 'rides' });
  if (can('goods.view') || can('parcels.view')) items.push({ id: 'deliveries', label: t('overview.tab_deliveries'), icon: 'deliveries' });
  const body = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } });
  ctx.el.append(pageHead({ title: t('overview.title'), sub: t('overview.sub') }), tabs(items, tab, (id) => setQuery({ tab: id }), t('overview.title')), body);
  if (tab === 'live') return live(ctx, body);
  if (tab === 'rides') return ridesTab(body);
  if (tab === 'deliveries') return deliveriesTab(body);
  return overview(body);
}

function delta(cur, prev, label) { const p = pct(cur, prev); if (p === null) return null; return { dir: p < 0 ? 'down' : 'up', text: (p >= 0 ? '+' : '') + fmtNum(p) + '% ' + label }; }

async function overview(body) {
  await loadInto(body, async () => {
    const days = dayList(7);
    const [stats, rides, fin, deliveries, comm] = await Promise.all([
      get('/admin/stats'),
      can('rides.view') ? ridesPerDay(days).catch(() => null) : null,
      can('finance.view') ? financePerDay(days.slice(-2)).catch(() => null) : null,
      latestDeliveries(100).catch(() => []),
      can('commissions.view') ? get('/admin/commissions/overview').catch(() => null) : null,
    ]);
    const recentRides = can('rides.view') ? await get('/admin/rides', { page_size: 6 }).catch(() => ({ data: [] })) : { data: [] };
    return { days, stats, rides, fin, deliveries, comm, recentRides };
  }, ({ days, stats, rides, fin, deliveries, comm, recentRides }) => {
    const wrap = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } });
    const vs = t('overview.vs_yesterday');
    wrap.append(h('div', { class: 'kpi-grid', 'data-testid': 'kpis' },
      kpi({ label: t('kpi.total_orders'), value: fmtNum(stats.total_orders), icon: 'trips', note: t('kpi.total_orders_note') }),
      kpi({ label: t('kpi.rides_today'), value: fmtNum(stats.rides_today), icon: 'rides', delta: rides ? delta(rides[6], rides[5], vs) : null }),
      kpi({ label: t('kpi.revenue_today'), value: fmtNum(stats.revenue_today_dzd), unit: t('cur.dzd'), icon: 'earnings', tile: 'green', delta: fin ? delta(fin[1].gross_dzd, fin[0].gross_dzd, vs) : null }),
      kpi({ label: t('kpi.active_drivers'), value: fmtNum(stats.active_drivers_now), icon: 'online', tile: 'green', note: t('kpi.of_drivers', { n: fmtNum(stats.total_drivers) }) }),
      kpi({ label: t('kpi.total_users'), value: fmtNum(stats.total_users), icon: 'users' }),
      kpi({ label: t('kpi.parcels_transit'), value: fmtNum(stats.parcels_in_transit), icon: 'parcels', tile: 'amber', href: can('parcels.view') ? '#/parcels' : null }),
      kpi({ label: t('kpi.food_today'), value: fmtNum(stats.food_orders_today), icon: 'food_delivery', tile: 'burgundy', note: t('kpi.food_total', { n: fmtNum(stats.total_food_orders) }) }),
      kpi({ label: t('kpi.pending_approvals'), value: fmtNum(stats.pending_driver_approvals), icon: 'pending_review', tile: 'burgundy', href: can('drivers.view') ? '#/drivers?status=under_review' : null, note: t('kpi.review_queue') })));
    const svc = [['car', t('nav.rides'), t('svc.rides'), can('rides.view') ? '#/rides' : null], ['scooter', t('nav.deliveries'), t('svc.deliveries'), can('goods.view') ? '#/deliveries' : null], ['parcel', t('nav.parcels'), t('svc.parcels'), can('parcels.view') ? '#/parcels' : null], ['bag', t('nav.finance'), t('svc.business'), can('finance.view') ? '#/finance' : null]];
    wrap.append(h('div', { class: 'svc-grid', 'data-testid': 'services' }, svc.map(([img, l, sub, href]) => h(href ? 'a' : 'div', { class: 'glass svc', href }, photo('tile_' + img), h('span', null, l), h('small', null, sub)))));
    // chart + attention
    const chartCard = h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('overview.activity')), h('p', { class: 'card-sub' }, t('overview.activity_sub')))));
    const series = [];
    if (rides) series.push({ label: t('overview.rides'), values: rides, color: 'var(--bubu-blue)' });
    const dl = days.map((d) => deliveries.filter((x) => dayOf(x.created_at) === d).length);
    if (deliveries.length) series.push({ label: t('overview.deliveries'), values: dl, color: 'var(--bubu-burgundy)', fill: false });
    if (series.length) { chartCard.append(areaChart({ labels: days.map((d) => d.slice(5)), series, ariaLabel: t('overview.activity') }), legend(series.map((s) => ({ label: s.label, color: s.color })))); if (deliveries.length) chartCard.append(h('p', { class: 'card-sub', style: { marginTop: '8px' } }, t('overview.sample_note', { n: fmtNum(deliveries.length) }))); }
    else chartCard.append(stateView('forbidden', { compact: true, text: t('overview.no_chart_perm') }));
    const attn = h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('overview.attention'))));
    const rows = [];
    if (can('drivers.view')) rows.push(['pending_review', t('overview.att_drivers'), stats.pending_driver_approvals, '#/drivers?status=under_review', 'burgundy']);
    if (comm) { rows.push(['payment_due', t('overview.att_payments'), comm.pending_payments, '#/commissions?tab=payments', 'amber']); rows.push(['warning', t('overview.att_blocked'), comm.blocked_drivers, '#/commissions?tab=unpaid', 'burgundy']); }
    if (can('tickets.view')) rows.push(['support', t('overview.att_tickets'), stats.open_support_tickets, '#/users?tab=tickets', 'amber']);
    attn.append(h('ul', { class: 'activity' }, rows.map(([ic, label, n, href, tn]) => h('li', null, iconTile(ic, tn), h('div', { class: 'a-main' }, h('div', { class: 'a-title' }, label), h('div', { class: 'a-sub' }, n ? t('overview.att_open', { n: fmtNum(n) }) : t('overview.att_none'))), h('a', { class: 'btn glass-btn sm', href }, t('common.open'))))));
    if (!rows.length) attn.append(stateView('empty', { compact: true }));
    wrap.append(h('div', { class: 'grid g-main' }, chartCard, attn));
    // recent activities
    const acts = [...recentRides.data.map((r) => ({ at: r.created_at, ic: 'ride', title: t('overview.act_ride'), sub: place(r.pickup) + ' → ' + place(r.dropoff) + ' · ' + fmtDzd(r.fare_dzd), st: r.status, href: '#/rides/' + r.id })),
      ...deliveries.slice(0, 6).map((d) => ({ at: d.created_at, ic: d.kind === 'food' ? 'food_delivery' : d.kind === 'goods' ? 'goods_delivery' : 'parcel', title: t('overview.act_' + d.kind), sub: (d.kind === 'food' ? ((d.restaurant && d.restaurant.name) || '') + ' · ' + fmtDzd(d.total_dzd) : place(d.pickup) + ' → ' + place(d.dropoff) + ' · ' + fmtDzd(d.price_dzd ?? d.fare_dzd)), st: d.status, href: d.kind === 'food' ? '#/deliveries/food/' + d.id : d.kind === 'goods' ? '#/deliveries/goods/' + d.id : '#/parcels/' + d.id }))]
      .sort((a, b) => (a.at < b.at ? 1 : -1)).slice(0, 8);
    const act = h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('overview.recent')), can('rides.view') ? h('a', { href: '#/rides' }, t('common.see_all')) : null));
    act.append(acts.length ? h('ul', { class: 'activity', 'data-testid': 'recent' }, acts.map((a) => h('li', null, iconTile(a.ic), h('div', { class: 'a-main' }, h('div', { class: 'a-title' }, a.title), h('div', { class: 'a-sub' }, a.sub + ' · ' + fmtRel(a.at))), badge(a.st), h('a', { class: 'icon-btn sm', href: a.href, 'aria-label': t('common.open') }, icon('chevron_right', 'sm'))))) : stateView('empty', { compact: true }));
    wrap.append(act);
    return wrap;
  }, { skeleton: h('div', { class: 'stack' }, skeletonCards(8), skeletonBlock(260)) });
}

/* ---------- A05 live monitoring ---------- */
function planMap(points, o = {}) {
  const W = 640, H = 340, pad = 34; const pts = points.filter((p) => p.lat != null && p.lng != null);
  const box = h('div', { class: 'map-box', role: 'img', 'aria-label': t('live.map_label') });
  if (!pts.length) { box.append(h('div', { class: 'state compact' }, h('p', null, t('live.map_empty')))); return box; }
  const lats = pts.map((p) => p.lat), lngs = pts.map((p) => p.lng);
  let minLa = Math.min(...lats), maxLa = Math.max(...lats), minLn = Math.min(...lngs), maxLn = Math.max(...lngs);
  const dLa = Math.max(maxLa - minLa, 0.01), dLn = Math.max(maxLn - minLn, 0.01); minLa -= dLa * 0.15; maxLa += dLa * 0.15; minLn -= dLn * 0.15; maxLn += dLn * 0.15;
  const X = (ln) => pad + ((ln - minLn) / (maxLn - minLn)) * (W - 2 * pad), Y = (la) => H - pad - ((la - minLa) / (maxLa - minLa)) * (H - 2 * pad);
  const s = svg('svg', { viewBox: '0 0 ' + W + ' ' + H }); box.append(s);
  for (let i = 1; i < 8; i++) { s.append(svg('line', { x1: (W / 8) * i, x2: (W / 8) * i, y1: 0, y2: H, stroke: 'rgba(30,58,138,0.07)' }), svg('line', { y1: (H / 5) * i, y2: (H / 5) * i, x1: 0, x2: W, stroke: 'rgba(30,58,138,0.07)' })); }
  (o.lines || []).forEach((l) => { if (l.a && l.b) s.append(svg('line', { x1: X(l.a.lng), y1: Y(l.a.lat), x2: X(l.b.lng), y2: Y(l.b.lat), stroke: l.color || 'var(--bubu-burgundy)', 'stroke-width': 3, 'stroke-dasharray': '6 6', 'stroke-linecap': 'round' })); });
  pts.forEach((p) => {
    const c = p.kind === 'driver' ? 'var(--bubu-blue)' : p.kind === 'dropoff' ? 'var(--bubu-burgundy)' : 'var(--bubu-success)';
    const g = svg('g', { transform: 'translate(' + X(p.lng) + ' ' + Y(p.lat) + ')' }, svg('circle', { r: 16, fill: c, opacity: 0.16 }), svg('circle', { r: 7, fill: c, stroke: '#fff', 'stroke-width': 3 }));
    const ti = svg('title'); ti.textContent = p.label || ''; g.append(ti); if (p.text) g.append(svg('text', { y: -14, 'text-anchor': 'middle' }, p.text)); s.append(g);
  });
  box.append(h('div', { class: 'legend', style: { padding: '8px 14px' } }, h('span', null, h('i', { style: { background: 'var(--bubu-blue)' } }), t('live.legend_driver')), h('span', null, h('i', { style: { background: 'var(--bubu-success)' } }), t('live.legend_pickup')), h('span', null, h('i', { style: { background: 'var(--bubu-burgundy)' } }), t('live.legend_dropoff'))));
  return box;
}
export { planMap };

async function live(ctx, body) {
  let timer = null; let auto = true; const stamp = h('span', { class: 'muted', style: { fontWeight: 600 }, 'data-testid': 'live-stamp' });
  const toggle = h('label', { class: 'row', style: { gap: '10px', fontWeight: 700 } }, h('span', { class: 'switch' }, h('input', { type: 'checkbox', checked: true, 'aria-label': t('live.auto'), onchange: (e) => { auto = e.target.checked; if (auto) tick(); } }), h('span', { class: 'track' })), t('live.auto'));
  const area = h('div', { class: 'stack' });
  body.append(h('div', { class: 'row spread' }, h('div', { class: 'row' }, h('span', { class: 'badge ok' }, t('live.live')), stamp), toggle), area);
  async function tick() {
    if (!area.isConnected) return;
    try {
      const [stats, active, drivers] = await Promise.all([get('/admin/stats'), can('rides.view') ? fetchStatuses('/admin/rides', RIDE_ACTIVE, 30) : { data: [], total: 0 }, can('drivers.view') ? get('/admin/drivers', { approval_status: 'approved', page_size: 100 }) : { data: [] }]);
      const online = drivers.data.filter((d) => d.is_online);
      clear(area);
      area.append(h('div', { class: 'kpi-grid' },
        kpi({ label: t('kpi.active_drivers'), value: fmtNum(stats.active_drivers_now), icon: 'online', tile: 'green' }),
        kpi({ label: t('live.active_rides'), value: fmtNum(active.total), icon: 'rides', note: can('rides.view') ? null : t('live.needs_rides') }),
        kpi({ label: t('live.waiting'), value: fmtNum(active.data.filter((r) => ['searching', 'offered', 'counter_offered'].includes(r.status)).length), icon: 'clock', tile: 'amber' }),
        kpi({ label: t('kpi.parcels_transit'), value: fmtNum(stats.parcels_in_transit), icon: 'parcels', tile: 'amber' }),
        kpi({ label: t('kpi.pending_approvals'), value: fmtNum(stats.pending_driver_approvals), icon: 'pending_review', tile: 'burgundy' })));
      const pts = [...online.map((d) => ({ kind: 'driver', lat: d.current_latitude, lng: d.current_longitude, label: nameOf(d.user), text: '' })),
        ...active.data.flatMap((r) => [r.pickup && { kind: 'pickup', lat: r.pickup.latitude, lng: r.pickup.longitude, label: place(r.pickup) }, r.dropoff && { kind: 'dropoff', lat: r.dropoff.latitude, lng: r.dropoff.longitude, label: place(r.dropoff) }].filter(Boolean))];
      area.append(h('div', { class: 'grid g-main' },
        h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('live.map'))), h('span', { class: 'chip' }, t('live.online_n', { n: fmtNum(online.length) }))), planMap(pts), h('p', { class: 'card-sub', style: { marginTop: '8px' } }, t('live.map_note'))),
        h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('live.active_rides')), h('a', { href: '#/rides?tab=active' }, t('common.see_all'))),
          active.data.length ? h('ul', { class: 'activity' }, active.data.slice(0, 7).map((r) => h('li', null, iconTile('ride'), h('div', { class: 'a-main' }, h('div', { class: 'a-title' }, place(r.pickup) + ' → ' + place(r.dropoff)), h('div', { class: 'a-sub' }, nameOf(r.rider) + ' · ' + fmtDzd(r.fare_dzd) + ' · ' + fmtRel(r.created_at))), badge(r.status), h('a', { class: 'icon-btn sm', href: '#/rides/' + r.id, 'aria-label': t('common.open') }, icon('chevron_right', 'sm'))))) : stateView('empty', { compact: true, text: t('live.no_active') }))));
      stamp.textContent = t('live.updated', { time: new Date().toLocaleTimeString(document.documentElement.lang) });
    } catch (e) { clear(area); area.append(stateView(e.status === 403 ? 'forbidden' : 'error', { text: errMsg(e), retry: tick })); }
  }
  await tick(); timer = setInterval(() => { if (auto) tick(); }, 15000); ctx.cleanup(() => clearInterval(timer));
}

/* ---------- reference tabs: Rides / Deliveries summaries ---------- */
async function ridesTab(body) {
  await loadInto(body, async () => {
    const days = dayList(14); const per = await ridesPerDay(days);
    const counts = await Promise.all(RIDE_ALL.map((s) => get('/admin/rides', { status: s, page_size: 1 }).then((r) => ({ s, n: r.total }))));
    return { days, per, counts };
  }, ({ days, per, counts }) => {
    const total = counts.reduce((a, c) => a + c.n, 0);
    const done = counts.find((c) => c.s === 'completed').n; const canc = counts.find((c) => c.s === 'cancelled').n;
    return h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } },
      h('div', { class: 'kpi-grid' }, kpi({ label: t('rides.kpi_total'), value: fmtNum(total), icon: 'rides' }), kpi({ label: t('rides.kpi_completed'), value: fmtNum(done), icon: 'completed_ride', tile: 'green' }), kpi({ label: t('rides.kpi_cancelled'), value: fmtNum(canc), icon: 'cancellation', tile: 'burgundy' }), kpi({ label: t('rides.kpi_active'), value: fmtNum(counts.filter((c) => RIDE_ACTIVE.includes(c.s)).reduce((a, c) => a + c.n, 0)), icon: 'live_monitor', tile: 'amber', href: '#/rides?tab=active' })),
      h('div', { class: 'grid g-main' }, h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('overview.rides_14'))), barChart({ labels: days.map((d) => d.slice(5)), values: per, ariaLabel: t('overview.rides_14') })),
        h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('analytics.by_status'))), h('div', { class: 'row', style: { justifyContent: 'center' } }, donut({ items: counts.filter((c) => c.n).map((c, i) => ({ label: enumLabel('status', c.s), value: c.n, color: PALETTE[i % PALETTE.length] })), center: { value: fmtNum(total), label: t('common.total') } })), legend(counts.filter((c) => c.n).map((c, i) => ({ label: enumLabel('status', c.s), value: c.n, color: PALETTE[i % PALETTE.length] }))))));
  }, { skeleton: h('div', { class: 'stack' }, skeletonCards(4), skeletonBlock(260)) });
}
async function deliveriesTab(body) {
  await loadInto(body, () => latestDeliveries(100), (rows) => {
    if (!rows.length) return stateView('empty');
    const by = (k) => rows.filter((r) => r.kind === k); const act = rows.filter((r) => !['delivered', 'cancelled', 'failed'].includes(r.status));
    const days = dayList(14);
    return h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } },
      h('p', { class: 'card-sub' }, t('overview.sample_note', { n: fmtNum(rows.length) })),
      h('div', { class: 'kpi-grid' }, kpi({ label: t('nav.parcels'), value: fmtNum(by('parcel').length), icon: 'parcels', tile: 'amber', href: can('parcels.view') ? '#/parcels' : null }), kpi({ label: t('deliveries.goods'), value: fmtNum(by('goods').length), icon: 'goods_delivery', href: can('goods.view') ? '#/deliveries?tab=goods' : null }), kpi({ label: t('deliveries.food'), value: fmtNum(by('food').length), icon: 'food_delivery', tile: 'burgundy', href: can('goods.view') ? '#/deliveries?tab=food' : null }), kpi({ label: t('deliveries.active'), value: fmtNum(act.length), icon: 'live_monitor', tile: 'green' })),
      h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('overview.deliveries_14'))), barChart({ labels: days.map((d) => d.slice(5)), values: days.map((d) => rows.filter((r) => dayOf(r.created_at) === d).length), color: 'var(--bubu-burgundy)', ariaLabel: t('overview.deliveries_14') })));
  }, { skeleton: h('div', { class: 'stack' }, skeletonCards(4), skeletonBlock(260)) });
}
