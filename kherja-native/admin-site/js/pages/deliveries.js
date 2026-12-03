/* A23 All deliveries · A24 Active deliveries · A25 Delivery details · A26 Goods management · A27 Admin delivery cancellation (goods + food; PIN only) */
import { h, icon, photoBand, iconTile, pageHead, tabs, dataList, badge, person, kv, stateView, loadInto, select, toast, confirmDialog, banner, kpi, skeletonBlock, skeletonCards, amount, table } from '../ui.js';
import { t, fmtDateTime, fmtNum, enumLabel, fmtRel, fmtDzd } from '../i18n.js';
import { get, post } from '../api.js';
import { can } from '../state.js';
import { go, setQuery } from '../router.js';
import { GOODS_ALL, GOODS_ACTIVE, FOOD_ALL, FOOD_ACTIVE, fetchStatuses, place, short, nameOf } from '../data.js';
import { pinCard, assignDialog } from './parcels.js';

const kindIcon = { goods: 'goods_delivery', food: 'food_delivery' };
export default async function (ctx) {
  if (ctx.params.a && ctx.params.b) return detail(ctx);
  const items = [{ id: 'all', label: t('deliveries.all'), icon: 'deliveries' }, { id: 'active', label: t('deliveries.active'), icon: 'live_monitor' }, { id: 'goods', label: t('deliveries.goods'), icon: 'goods_delivery' }, { id: 'food', label: t('deliveries.food'), icon: 'food_delivery' }];
  const tab = ctx.query.tab || 'all'; const body = h('div', { class: 'stack' });
  ctx.el.append(pageHead({ title: t('deliveries.title'), sub: t('deliveries.sub') }), tabs(items, tab, (id) => setQuery({ tab: id }), t('deliveries.title')), photoBand(tab === 'food' ? 'food_panel' : 'courier_panel', t('deliveries.band_title'), t('deliveries.band_sub')), body);
  const norm = (kind, x) => ({ kind, id: x.id, who: kind === 'food' ? x.user : x.sender, label: kind === 'food' ? (x.restaurant && x.restaurant.name) || '-' : enumLabel('cat', x.category), route: kind === 'food' ? [(x.restaurant && x.restaurant.name) || '', x.delivery_address] : [place(x.pickup), place(x.dropoff)], total: kind === 'food' ? x.total_dzd : x.fare_dzd, status: x.status, created_at: x.created_at, driver: x.driver_id });
  const cols = () => [
    { label: t('rides.col_id'), render: (r) => h('span', { class: 'id' }, '#' + short(r.id)) },
    { label: t('deliveries.col_type'), render: (r) => h('span', { class: 'row', style: { gap: '8px', flexWrap: 'nowrap' } }, icon(kindIcon[r.kind], 'sm'), h('span', null, t('deliveries.' + r.kind), h('div', { class: 'sub muted' }, r.label))) },
    { label: t('deliveries.col_customer'), render: (r) => person(nameOf(r.who), r.who && r.who.phone) },
    { label: t('rides.col_route'), render: (r) => h('div', { style: { maxWidth: '280px' } }, h('div', { style: { fontWeight: 600 } }, r.route[0]), h('div', { class: 'sub muted' }, '→ ' + (r.route[1] || '-'))) },
    { label: t('deliveries.col_total'), cls: 'right', render: (r) => amount(r.total) }, { label: t('common.status'), render: (r) => badge(r.status) }, { label: t('common.date'), render: (r) => fmtRel(r.created_at) },
  ];
  const toDetail = (r) => go('/deliveries/' + r.kind + '/' + r.id);
  let status = '', category = '';
  const load = async (page, size) => {
    if (tab === 'goods') { const r = await get('/admin/goods-deliveries', { page, page_size: size, status, category }); return { data: r.data.map((x) => norm('goods', x)), total: r.total }; }
    if (tab === 'food') { const r = await get('/admin/food-orders', { page, page_size: size, status }); return { data: r.data.map((x) => norm('food', x)), total: r.total }; }
    const gS = tab === 'active' ? (status && GOODS_ACTIVE.includes(status) ? [status] : GOODS_ACTIVE) : null; const fS = tab === 'active' ? (status && FOOD_ACTIVE.includes(status) ? [status] : FOOD_ACTIVE) : null;
    const [g, f] = await Promise.all([gS ? fetchStatuses('/admin/goods-deliveries', gS, 50) : get('/admin/goods-deliveries', { page_size: 100, status }), fS ? fetchStatuses('/admin/food-orders', fS, 50) : get('/admin/food-orders', { page_size: 100, status })]);
    const all = [...g.data.map((x) => norm('goods', x)), ...f.data.map((x) => norm('food', x))].sort((a, b) => (a.created_at < b.created_at ? 1 : -1));
    return { data: all.slice((page - 1) * size, page * size), total: all.length };
  };
  const dl = dataList({ columns: cols(), load, onRow: toDetail, label: t('deliveries.title'), empty: stateView('empty', { title: t('deliveries.empty_title'), text: t('deliveries.empty_text') }) });
  const statuses = tab === 'goods' ? GOODS_ALL : tab === 'food' ? FOOD_ALL : tab === 'active' ? [...new Set([...GOODS_ACTIVE, ...FOOD_ACTIVE])] : [...new Set([...GOODS_ALL, ...FOOD_ALL])];
  const sel = select([['', t('common.all_statuses')], ...statuses.map((s) => [s, enumLabel('status', s)])], '', { 'aria-label': t('common.status'), onchange: (e) => { status = e.target.value; dl.reload(1); } });
  const cat = tab === 'goods' ? select([['', t('deliveries.all_categories')], ...['food', 'parcel', 'clothes', 'documents'].map((c) => [c, enumLabel('cat', c)])], '', { 'aria-label': t('deliveries.category'), onchange: (e) => { category = e.target.value; dl.reload(1); } }) : null;
  body.append(banner(t('deliveries.pin_note'), '', 'pin_code'), h('section', { class: 'glass card' }, h('div', { class: 'toolbar' }, sel, cat, h('button', { class: 'btn glass-btn', type: 'button', onclick: () => dl.reload() }, icon('history', 'sm'), t('common.refresh'))), tab === 'all' || tab === 'active' ? h('p', { class: 'card-sub', style: { marginBottom: '10px' } }, t('deliveries.merge_note')) : null, dl.el));
  dl.reload(1);
}

async function detail(ctx) {
  const kind = ctx.params.a; const id = ctx.params.b; const root = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } }); ctx.el.append(root);
  if (!['goods', 'food'].includes(kind)) { root.append(stateView('empty')); return; }
  const path = kind === 'goods' ? '/admin/goods-deliveries/' : '/admin/food-orders/';
  async function draw() {
    await loadInto(root, () => get(path + id), (d) => {
      const o = kind === 'goods' ? d.goods_delivery : d.food_order; const who = kind === 'goods' ? d.sender : d.customer; const wrap = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } });
      const terminal = ['delivered', 'cancelled', 'failed'].includes(o.status); const actions = [badge(o.status)];
      if (kind === 'goods' && can('goods.manage') && ['created', 'searching'].includes(o.status)) actions.push(h('button', { class: 'btn glass-btn', type: 'button', 'data-testid': 'assign-goods', onclick: () => assignDialog('goods-deliveries', o.id, draw) }, icon('driver', 'sm'), t('parcels.assign')));
      if (can('goods.cancel') && !terminal) actions.push(h('button', { class: 'btn danger', type: 'button', 'data-testid': 'cancel-delivery', onclick: () => cancel(o) }, icon('cancellation', 'sm'), t('deliveries.cancel')));
      wrap.append(pageHead({ crumbs: [{ href: '#/deliveries?tab=' + kind, label: t('deliveries.title') }, { label: '#' + short(o.id) }], title: t('deliveries.detail_title_' + kind, { id: short(o.id) }), sub: fmtDateTime(o.created_at), actions }));
      const total = kind === 'food' ? o.total_dzd : o.fare_dzd;
      wrap.append(h('div', { class: 'kpi-grid' }, kpi({ label: t('deliveries.col_total'), value: fmtNum(total), unit: t('cur.dzd'), icon: 'earnings', tile: 'green' }), kind === 'food' ? kpi({ label: t('deliveries.fee'), value: fmtNum(o.delivery_fee_dzd), unit: t('cur.dzd'), icon: 'delivery', tile: 'amber', note: t('deliveries.fee_note') }) : kpi({ label: t('deliveries.category'), value: enumLabel('cat', o.category), icon: 'goods_delivery', tile: 'amber', note: o.weight_kg != null ? fmtNum(o.weight_kg) + ' kg' : null }), kpi({ label: t('rides.payment'), value: enumLabel('pay', o.payment_method), icon: 'cash', tile: 'burgundy' }), kpi({ label: t('common.status'), value: enumLabel('status', o.status), icon: 'tracking' })));
      const left = h('div', { class: 'stack' });
      if (kind === 'food') {
        left.append(h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, (o.restaurant && o.restaurant.name) || t('deliveries.food')), h('p', { class: 'card-sub' }, o.delivery_address))),
          table([{ label: t('deliveries.item'), render: (x) => x.name || x.name_snapshot }, { label: t('deliveries.qty'), render: (x) => fmtNum(x.quantity) }, { label: t('deliveries.unit'), cls: 'right', render: (x) => fmtDzd(x.unit_price_dzd) }], o.items || []),
          kv([[t('deliveries.items_total'), fmtDzd(o.items_total_dzd)], [t('deliveries.fee'), fmtDzd(o.delivery_fee_dzd)], [t('deliveries.col_total'), fmtDzd(o.total_dzd)], [t('deliveries.note'), o.note]])));
      } else {
        left.append(h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('rides.route'))), h('ul', { class: 'timeline' }, h('li', null, h('span', { class: 'dot ok' }), h('div', null, h('div', { class: 't-title' }, t('rides.pickup')), h('div', null, place(o.pickup)))), h('li', null, h('span', { class: 'dot bad' }), h('div', null, h('div', { class: 't-title' }, t('rides.dropoff')), h('div', null, place(o.dropoff))))), kv([[t('parcels.description'), o.description], [t('users.id'), h('code', null, o.id)]])));
      }
      wrap.append(h('div', { class: 'grid g-main' }, left, pinCard(d.pin_status)));
      wrap.append(h('div', { class: 'grid g2' },
        h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('rides.participants'))), h('div', { class: 'stack' }, h('div', { class: 'row spread' }, person(nameOf(who), who && who.phone), h('span', { class: 'chip' }, t('deliveries.col_customer')), can('users.view') && who ? h('a', { class: 'btn glass-btn sm', href: '#/users/' + who.id }, t('common.open')) : null), d.driver ? h('div', { class: 'row spread' }, person(nameOf(d.driver.user), d.driver.user && d.driver.user.phone, 'burgundy'), h('span', { class: 'chip' }, t('rides.driver')), can('drivers.view') ? h('a', { class: 'btn glass-btn sm', href: '#/drivers/' + d.driver.id }, t('common.open')) : null) : h('p', { class: 'muted' }, t('rides.no_driver')))),
        h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('rides.money'))), kv([[t('rides.commission'), d.commission ? fmtDzd(d.commission.commission_dzd) + ' (' + fmtNum(d.commission.rate * 100, { maximumFractionDigits: 1 }) + '%)' : t('rides.no_commission')]]))));
      return wrap;
    }, { skeleton: h('div', { class: 'stack' }, skeletonCards(4), skeletonBlock(300)) });
  }
  async function cancel(o) { const r = await confirmDialog({ title: t('deliveries.cancel_title'), message: t('deliveries.cancel_text'), details: banner(t('rides.cancel_audit'), 'warn', 'warning'), confirmLabel: t('deliveries.cancel_confirm'), danger: true, reason: { label: t('rides.cancel_reason'), required: true, min: 3, max: 500, placeholder: t('rides.cancel_reason_ph') }, onConfirm: (reason) => post('/admin/' + (kind === 'goods' ? 'goods-deliveries' : 'food-orders') + '/' + o.id + '/cancel', { reason }) }); if (r.ok) { toast(t('deliveries.cancelled_ok')); draw(); } }
  draw();
}
