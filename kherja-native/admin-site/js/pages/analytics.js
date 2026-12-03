/* A06 Analytics overview · A07 Detailed reports (date filters, CSV export). Built only from real filtered API totals. */
import { h, icon, pageHead, tabs, kpi, stateView, loadInto, skeletonBlock, skeletonCards, areaChart, barChart, donut, legend, table, downloadCsv, PALETTE, banner, errMsg } from '../ui.js';
import { t, fmtNum, fmtDzd, enumLabel, fmtDate } from '../i18n.js';
import { get } from '../api.js';
import { can } from '../state.js';
import { setQuery } from '../router.js';
import { dayRange, daysAgoIso, todayIso, pool, RIDE_ALL } from '../data.js';
import { rangeBar } from './finance.js';

export default async function (ctx) {
  const tab = ctx.query.tab || 'overview'; const body = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } });
  ctx.el.append(pageHead({ title: t('analytics.title'), sub: t('analytics.sub') }), tabs([{ id: 'overview', label: t('analytics.tab_overview'), icon: 'analytics' }, { id: 'reports', label: t('analytics.tab_reports'), icon: 'reports' }], tab, (id) => setQuery({ tab: id }), t('analytics.title')), body);
  const st = { from: daysAgoIso(13), to: todayIso() }; const out = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } });
  const clamp = () => { if (!st.from) st.from = daysAgoIso(13); if (!st.to) st.to = todayIso(); if (st.from > st.to) [st.from, st.to] = [st.to, st.from]; };
  const draw = () => { clamp(); return tab === 'reports' ? reports(out, st) : analytics(out, st); };
  body.append(h('section', { class: 'glass card tight' }, rangeBar(st, draw), h('p', { class: 'card-sub' }, t('analytics.range_note'))), out); draw();
}

async function analytics(out, st) {
  await loadInto(out, async () => {
    const days = dayRange(st.from, st.to).slice(-31);
    const [fin, perDay, statuses] = await Promise.all([
      can('finance.view') ? get('/admin/finance', { from: st.from, to: st.to }) : null,
      can('rides.view') ? pool(days, (d) => get('/admin/rides', { from: d, to: d, page_size: 1 }).then((r) => r.total)) : null,
      can('rides.view') ? Promise.all(RIDE_ALL.map((s) => get('/admin/rides', { status: s, from: st.from, to: st.to, page_size: 1 }).then((r) => ({ s, n: r.total })))) : null]);
    const finDays = can('finance.view') ? await pool(days.slice(-14), (d) => get('/admin/finance', { from: d, to: d })) : null;
    return { days, fin, perDay, statuses, finDays };
  }, ({ days, fin, perDay, statuses, finDays }) => {
    const wrap = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } }); const total = perDay ? perDay.reduce((a, b) => a + b, 0) : null;
    const done = statuses && statuses.find((x) => x.s === 'completed').n; const canc = statuses && statuses.find((x) => x.s === 'cancelled').n;
    wrap.append(h('div', { class: 'kpi-grid', 'data-testid': 'an-kpis' }, total !== null ? kpi({ label: t('analytics.rides_range'), value: fmtNum(total), icon: 'rides' }) : null, statuses ? kpi({ label: t('analytics.completion'), value: total ? fmtNum(Math.round((done / total) * 100)) + '%' : '-', icon: 'completed_ride', tile: 'green', note: t('analytics.completion_note', { d: fmtNum(done), c: fmtNum(canc) }) }) : null, fin ? kpi({ label: t('finance.gross'), value: fmtNum(fin.gross_dzd), unit: t('cur.dzd'), icon: 'earnings', tile: 'green' }) : null, fin ? kpi({ label: t('finance.commission'), value: fmtNum(fin.commission_dzd), unit: t('cur.dzd'), icon: 'commission', tile: 'burgundy' }) : null));
    if (!perDay && !fin) { wrap.append(stateView('forbidden', { text: t('analytics.no_perm') })); return wrap; }
    const left = perDay ? h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('analytics.rides_per_day'))), days.length > 16 ? barChart({ labels: days.map((d) => d.slice(5)), values: perDay, ariaLabel: t('analytics.rides_per_day') }) : areaChart({ labels: days.map((d) => d.slice(5)), series: [{ label: t('overview.rides'), values: perDay }], ariaLabel: t('analytics.rides_per_day') })) : null;
    const right = statuses ? h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('analytics.by_status'))), h('div', { class: 'row', style: { justifyContent: 'center' } }, donut({ items: statuses.filter((x) => x.n).map((x, i) => ({ label: enumLabel('status', x.s), value: x.n, color: PALETTE[i % PALETTE.length] })), center: { value: fmtNum(total), label: t('common.total') } })), legend(statuses.filter((x) => x.n).map((x, i) => ({ label: enumLabel('status', x.s), value: x.n, color: PALETTE[i % PALETTE.length] })))) : null;
    wrap.append(h('div', { class: 'grid g-main' }, left, right));
    if (finDays) wrap.append(h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('analytics.revenue_per_day')), h('span', { class: 'chip' }, t('analytics.last14'))), areaChart({ labels: days.slice(-14).map((d) => d.slice(5)), series: [{ label: t('finance.gross'), values: finDays.map((x) => x.gross_dzd) }, { label: t('finance.commission'), values: finDays.map((x) => x.commission_dzd), color: 'var(--bubu-burgundy)', fill: false }], ariaLabel: t('analytics.revenue_per_day') }), legend([{ label: t('finance.gross'), color: 'var(--bubu-blue)' }, { label: t('finance.commission'), color: 'var(--bubu-burgundy)' }])));
    if (can('drivers.view')) {
      const hubs = h('section', { class: 'glass card', 'data-testid': 'hubs' }, h('div', { class: 'card-head' }, h('h2', null, t('analytics.hubs'))), h('div', { class: 'skeleton', style: { height: '90px' } })); wrap.append(hubs);
      get('/admin/drivers', { page_size: 100 }).then((r) => {
        const m = new Map(); for (const d of r.data) { const k = d.city || d.wilaya || '-'; const e = m.get(k) || { city: k, total: 0, approved: 0, online: 0, trips: 0 }; e.total++; if (d.approval_status === 'approved') e.approved++; if (d.is_online) e.online++; e.trips += Number(d.total_trips || 0); m.set(k, e); }
        const rows = [...m.values()].sort((a, b) => b.total - a.total); hubs.lastChild.replaceWith(rows.length ? table([{ label: t('analytics.hub'), render: (x) => x.city }, { label: t('analytics.hub_drivers'), render: (x) => fmtNum(x.total) }, { label: t('analytics.hub_approved'), render: (x) => fmtNum(x.approved) }, { label: t('analytics.hub_online'), render: (x) => fmtNum(x.online) }, { label: t('analytics.hub_trips'), cls: 'right', render: (x) => fmtNum(x.trips) }], rows, { label: t('analytics.hubs') }) : h('p', { class: 'muted' }, t('state.empty_text')));
      }).catch((e) => hubs.lastChild.replaceWith(h('p', { class: 'muted' }, errMsg(e))));
    }
    return wrap;
  }, { skeleton: h('div', { class: 'stack' }, skeletonCards(4), skeletonBlock(260)) });
}

async function reports(out, st) {
  await loadInto(out, async () => {
    const days = dayRange(st.from, st.to);
    const rows = await pool(days, async (d) => { const [r, f] = await Promise.all([can('rides.view') ? get('/admin/rides', { from: d, to: d, page_size: 1 }).then((x) => x.total) : null, can('finance.view') ? get('/admin/finance', { from: d, to: d }) : null]); return { d, rides: r, f }; });
    return rows;
  }, (rows) => {
    const sum = (k) => rows.reduce((a, r) => a + (r.f ? r.f[k] : 0), 0);
    const cols = [{ label: t('common.date'), render: (r) => fmtDate(r.d) }, { label: t('analytics.rides_range'), render: (r) => (r.rides === null ? '-' : fmtNum(r.rides)) }, { label: t('finance.gross'), cls: 'right', render: (r) => (r.f ? fmtDzd(r.f.gross_dzd) : '-') }, { label: t('finance.commission'), cls: 'right', render: (r) => (r.f ? fmtDzd(r.f.commission_dzd) : '-') }, { label: t('finance.net'), cls: 'right', render: (r) => (r.f ? fmtDzd(r.f.net_dzd) : '-') }, { label: t('finance.cash'), cls: 'right', render: (r) => (r.f ? fmtDzd(r.f.cash_dzd) : '-') }, { label: t('finance.digital'), cls: 'right', render: (r) => (r.f ? fmtDzd(r.f.digital_dzd) : '-') }];
    const totals = { d: t('common.total'), rides: rows.reduce((a, r) => a + (r.rides || 0), 0), f: { gross_dzd: sum('gross_dzd'), commission_dzd: sum('commission_dzd'), net_dzd: sum('net_dzd'), cash_dzd: sum('cash_dzd'), digital_dzd: sum('digital_dzd') } };
    return h('section', { class: 'glass card', 'data-testid': 'report' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('analytics.report_title')), h('p', { class: 'card-sub' }, st.from + ' → ' + st.to)), h('button', { class: 'btn primary', type: 'button', 'data-testid': 'export-report', onclick: () => downloadCsv('bubu-report-' + st.from + '_' + st.to + '.csv', [['date', 'rides', 'gross_dzd', 'commission_dzd', 'net_dzd', 'cash_dzd', 'digital_dzd'], ...rows.map((r) => [r.d, r.rides, r.f && r.f.gross_dzd, r.f && r.f.commission_dzd, r.f && r.f.net_dzd, r.f && r.f.cash_dzd, r.f && r.f.digital_dzd]), ['total', totals.rides, totals.f.gross_dzd, totals.f.commission_dzd, totals.f.net_dzd, totals.f.cash_dzd, totals.f.digital_dzd]]) }, icon('export', 'sm white'), t('common.export_csv'))),
      table(cols, [...rows, totals]), rows.length >= 62 ? banner(t('analytics.report_cap'), 'warn', 'warning') : null);
  }, { skeleton: skeletonBlock(360) });
}
