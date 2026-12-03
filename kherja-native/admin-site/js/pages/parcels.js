/* A28 All parcels · A29 Parcel details · A30 Parcel tracking · A31 PIN verification status · A32 Admin parcel cancellation */
import { h, icon, photoBand, iconTile, pageHead, tabs, dataList, badge, person, kv, stateView, loadInto, select, toast, errMsg, confirmDialog, busy, banner, kpi, skeletonBlock, skeletonCards, amount, openDialog, field } from '../ui.js';
import { t, fmtDateTime, fmtNum, enumLabel, fmtRel, fmtDzd } from '../i18n.js';
import { get, post } from '../api.js';
import { can } from '../state.js';
import { go } from '../router.js';
import { PARCEL_ALL, place, short, nameOf } from '../data.js';

const STAGES = ['created', 'driver_assigned', 'picked_up', 'in_transit', 'at_hub', 'out_for_delivery', 'delivered'];

/** A31 — PIN status. The PIN itself is NEVER shown (and never returned by the admin API); there is no QR anywhere. */
export function pinCard(pin, title) {
  const left = Math.max(0, pin.max_attempts - pin.attempts);
  return h('section', { class: 'glass card', 'data-testid': 'pin-status' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, icon('pin_code'), title || t('pin.title')), h('p', { class: 'card-sub' }, t('pin.sub')))),
    h('div', { class: 'row', style: { gap: '16px', marginBottom: '14px' } }, h('div', { class: 'pin-box', 'aria-hidden': 'true' }, [0, 1, 2, 3].map(() => h('span', null, '•'))), pin.confirmed ? badge('delivered', t('pin.confirmed'), 'ok') : pin.locked ? badge('locked', t('pin.locked'), 'bad') : badge('pending', t('pin.waiting'), 'warn')),
    h('div', { class: 'bar ' + (pin.locked ? 'bad' : pin.attempts ? 'warn' : ''), role: 'progressbar', 'aria-valuenow': pin.attempts, 'aria-valuemin': 0, 'aria-valuemax': pin.max_attempts, 'aria-label': t('pin.attempts') }, h('i', { style: { width: Math.min(100, (pin.attempts / pin.max_attempts) * 100) + '%' } })),
    h('p', { style: { marginTop: '8px', fontWeight: 700 } }, t('pin.attempts_of', { n: fmtNum(pin.attempts), max: fmtNum(pin.max_attempts) }) + (pin.confirmed ? '' : ' · ' + t('pin.left', { n: fmtNum(left) }))),
    pin.locked ? banner(t('pin.locked_note'), 'bad', 'lock') : null, h('p', { class: 'card-sub', style: { marginTop: '10px' } }, t('pin.never_shown')));
}
export async function assignDialog(kind, id, done) {
  const sel = select([['', t('common.loading')]], ''); const err = h('div', { class: 'field-err', role: 'alert', hidden: true });
  const btn = h('button', { class: 'btn primary', type: 'button', 'data-testid': 'assign-confirm', onclick: () => busy(btn, async () => { if (!sel.value) { err.hidden = false; err.textContent = t('val.required'); return; } try { await post('/' + kind + '/' + id + '/assign', { driver_id: sel.value }); toast(t('parcels.assigned_ok')); d.close(); done(); } catch (e) { err.hidden = false; err.textContent = errMsg(e); } }) }, t('parcels.assign'));
  const d = openDialog({ title: t('parcels.assign_title'), lead: t('parcels.assign_text'), body: h('div', { class: 'stack' }, field(t('rides.col_driver'), sel), err), actions: [h('button', { class: 'btn glass-btn', type: 'button', onclick: () => d.close() }, t('common.cancel')), btn] });
  try { const r = await get('/admin/drivers', { approval_status: 'approved', page_size: 100 }); sel.replaceChildren(h('option', { value: '' }, t('parcels.choose_driver')), ...r.data.map((x) => h('option', { value: x.id }, nameOf(x.user) + ' · ' + (x.vehicle ? x.vehicle.plate_number : '')))); } catch (e) { err.hidden = false; err.textContent = errMsg(e); }
}

export default async function (ctx) {
  if (ctx.params.a) return detail(ctx);
  let status = '';
  const dl = dataList({
    columns: [
      { label: t('rides.col_id'), render: (r) => h('span', { class: 'id' }, '#' + short(r.id)) }, { label: t('parcels.col_sender'), render: (r) => person(nameOf(r.sender), r.sender && r.sender.phone) },
      { label: t('rides.col_route'), render: (r) => h('div', { style: { maxWidth: '300px' } }, h('div', { style: { fontWeight: 600 } }, place(r.pickup)), h('div', { class: 'sub muted' }, '→ ' + place(r.dropoff))) },
      { label: t('parcels.col_recipient'), render: (r) => h('div', null, r.recipient_name, h('div', { class: 'sub muted ltr' }, r.recipient_phone)) }, { label: t('parcels.col_size'), render: (r) => enumLabel('size', r.size) },
      { label: t('rides.col_fare'), cls: 'right', render: (r) => amount(r.price_dzd) }, { label: t('parcels.col_stage'), render: (r) => enumLabel('stage', r.current_stage) }, { label: t('common.status'), render: (r) => badge(r.status) }, { label: t('common.date'), render: (r) => fmtRel(r.created_at) },
    ],
    load: (page, size) => get('/admin/parcels', { page, page_size: size, status }), onRow: (r) => go('/parcels/' + r.id), label: t('parcels.title'),
    empty: stateView('empty', { title: t('parcels.empty_title'), text: t('parcels.empty_text') }),
  });
  const sel = select([['', t('common.all_statuses')], ...PARCEL_ALL.map((s) => [s, enumLabel('status', s)])], '', { 'aria-label': t('common.status'), 'data-testid': 'parcel-status', onchange: (e) => { status = e.target.value; dl.reload(1); } });
  ctx.el.append(pageHead({ title: t('parcels.title'), sub: t('parcels.sub') }), photoBand('parcel_panel', t('parcels.band_title'), t('parcels.band_sub')), h('section', { class: 'glass card' }, h('div', { class: 'toolbar' }, sel, h('button', { class: 'btn glass-btn', type: 'button', onclick: () => dl.reload() }, icon('history', 'sm'), t('common.refresh'))), dl.el));
  dl.reload(1);
}

async function detail(ctx) {
  const id = ctx.params.a; const root = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } }); ctx.el.append(root);
  async function draw() {
    await loadInto(root, () => get('/admin/parcels/' + id), (d) => {
      const p = d.parcel, wrap = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } }); const terminal = ['delivered', 'cancelled', 'failed'].includes(p.status);
      const actions = [badge(p.status)];
      if (can('parcels.manage') && ['created', 'searching'].includes(p.status)) actions.push(h('button', { class: 'btn glass-btn', type: 'button', 'data-testid': 'assign-parcel', onclick: () => assignDialog('parcels', p.id, draw) }, icon('driver', 'sm'), t('parcels.assign')));
      if (can('parcels.cancel') && !terminal) actions.push(h('button', { class: 'btn danger', type: 'button', 'data-testid': 'cancel-parcel', onclick: () => cancel(p) }, icon('cancellation', 'sm'), t('parcels.cancel')));
      wrap.append(pageHead({ crumbs: [{ href: '#/parcels', label: t('parcels.title') }, { label: '#' + short(p.id) }], title: t('parcels.detail_title', { id: short(p.id) }), sub: fmtDateTime(p.created_at), actions }));
      wrap.append(h('div', { class: 'kpi-grid' }, kpi({ label: t('rides.col_fare'), value: fmtNum(p.price_dzd), unit: t('cur.dzd'), icon: 'earnings', tile: 'green' }), kpi({ label: t('parcels.col_size'), value: enumLabel('size', p.size), icon: 'parcel', tile: 'amber', note: p.weight_kg != null ? fmtNum(p.weight_kg) + ' kg' : null }), kpi({ label: t('rides.payment'), value: enumLabel('pay', p.payment_method), icon: 'cash', tile: 'burgundy' }), kpi({ label: t('parcels.col_stage'), value: enumLabel('stage', p.current_stage), icon: 'tracking' })));
      // A30 tracking
      const idx = STAGES.indexOf(p.current_stage);
      const track = h('section', { class: 'glass card', 'data-testid': 'tracking' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('parcels.tracking')), h('p', { class: 'card-sub' }, t('parcels.tracking_sub')))),
        h('ol', { class: 'timeline' }, STAGES.map((s, i) => { const ev = (d.events || []).filter((e) => e.stage === s).pop(); const done = i <= idx && !(p.status === 'cancelled'); return h('li', null, h('span', { class: 'dot ' + (ev ? (s === 'delivered' ? 'ok' : '') : done ? '' : 'muted') }), h('div', null, h('div', { class: 't-title', style: { color: ev || done ? '' : 'var(--bubu-text-secondary)' } }, enumLabel('stage', s)), h('div', { class: 't-sub' }, ev ? fmtDateTime(ev.created_at) + (ev.note ? ' · ' + ev.note : '') : t('parcels.not_reached')))); })),
        p.status === 'cancelled' ? banner(t('parcels.cancelled_banner'), 'bad', 'cancellation') : null);
      const route = h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('rides.route'))), h('ul', { class: 'timeline' }, h('li', null, h('span', { class: 'dot ok' }), h('div', null, h('div', { class: 't-title' }, t('rides.pickup')), h('div', null, place(p.pickup)))), h('li', null, h('span', { class: 'dot bad' }), h('div', null, h('div', { class: 't-title' }, t('rides.dropoff')), h('div', null, place(p.dropoff))))),
        kv([[t('parcels.col_recipient'), p.recipient_name], [t('users.col_phone'), h('span', { class: 'ltr' }, p.recipient_phone)], [t('parcels.description'), p.description], [t('parcels.delivered_at'), p.delivered_at ? fmtDateTime(p.delivered_at) : null], [t('users.id'), h('code', null, p.id)]]));
      wrap.append(h('div', { class: 'grid g-main' }, track, h('div', { class: 'stack' }, pinCard(d.pin_status), route)));
      const people = h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('rides.participants'))), h('div', { class: 'stack' }, h('div', { class: 'row spread' }, person(nameOf(d.sender), d.sender && d.sender.phone), h('span', { class: 'chip' }, t('parcels.col_sender')), can('users.view') && d.sender ? h('a', { class: 'btn glass-btn sm', href: '#/users/' + d.sender.id }, t('common.open')) : null),
        d.driver ? h('div', { class: 'row spread' }, person(nameOf(d.driver.user), d.driver.user && d.driver.user.phone, 'burgundy'), h('span', { class: 'chip' }, t('rides.driver')), can('drivers.view') ? h('a', { class: 'btn glass-btn sm', href: '#/drivers/' + d.driver.id }, t('common.open')) : null) : h('p', { class: 'muted' }, t('rides.no_driver'))));
      const com = h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('rides.money'))), kv([[t('rides.commission'), d.commission ? fmtDzd(d.commission.commission_dzd) + ' (' + fmtNum(d.commission.rate * 100, { maximumFractionDigits: 1 }) + '%)' : t('rides.no_commission')], [t('commissions.accrual_status'), d.commission ? enumLabel('status', d.commission.status) : null]]));
      wrap.append(h('div', { class: 'grid g2' }, people, com));
      return wrap;
    }, { skeleton: h('div', { class: 'stack' }, skeletonCards(4), skeletonBlock(300)) });
  }
  async function cancel(p) { const r = await confirmDialog({ title: t('parcels.cancel_title'), message: t('parcels.cancel_text'), details: banner(t('rides.cancel_audit'), 'warn', 'warning'), confirmLabel: t('parcels.cancel_confirm'), danger: true, reason: { label: t('rides.cancel_reason'), required: true, min: 3, max: 500, placeholder: t('rides.cancel_reason_ph') }, onConfirm: (reason) => post('/admin/parcels/' + p.id + '/cancel', { reason }) }); if (r.ok) { toast(t('parcels.cancelled_ok')); draw(); } }
  draw();
}
