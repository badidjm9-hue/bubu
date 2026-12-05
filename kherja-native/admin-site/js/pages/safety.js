/* A62 SOS Safety Incident Center — GET /admin/sos (safety.view), GET /admin/sos/:id, POST /admin/sos/:id/acknowledge|resolve (safety.manage).
   Real data only: location, channels and contacts are shown exactly as the API returns them (SMS is "not configured" while the provider is `log`).
   No "Escalate" action and no GPS-retention policy are shown: the backend has neither. The audit trail needs audit.view (filtered client-side from GET /admin/audit). */
import { h, icon, iconTile, pageHead, tabs, badge, stateView, loadInto, toast, errMsg, confirmDialog, banner, skeletonBlock, skeletonRows, pager, copyBtn, person } from '../ui.js';
import { t, fmtDateTime, fmtNum, fmtRel, enumLabel } from '../i18n.js';
import { get, post } from '../api.js';
import { can } from '../state.js';
import * as motion from '../motion.js';

const STATUSES = ['', 'open', 'acknowledged', 'resolved', 'cancelled'];
const sid = (id) => 'sos_' + String(id || '').slice(0, 8);
const SRC_ICON = { online: 'cell_tower', sms_fallback: 'call', mesh: 'hub' };
const toneOf = (s) => (s === 'open' ? 'bad' : s === 'acknowledged' ? 'warn' : s === 'resolved' ? 'ok' : 'neutral');
const chTone = (s) => (s === 'queued' || s === 'sent' ? 'ok' : s === 'failed' ? 'bad' : 'warn');
const statusBadge = (s) => badge(s, enumLabel('status', s), toneOf(s));
const channelsLine = (a) => (a.channels || []).map((c) => t('safety.ch_' + c.channel) + ': ' + t('safety.chs_' + c.status)).join(' · ');

export default async function (ctx) {
  const mayManage = can('safety.manage');
  let status = STATUSES.includes(ctx.query.status) ? ctx.query.status : 'open';
  let page = 1; let selected = ctx.query.id || null; let openTotal = null; let beaconStop = null; let timer = null;
  const queue = h('div', { class: 'stack' }); const detail = h('div', { class: 'stack' });
  const items = STATUSES.map((s) => ({ id: s || 'all', label: s ? enumLabel('status', s) : t('common.all') }));
  const bar = h('div', { class: 'tabs-wrap' });
  function drawTabs() { bar.replaceChildren(tabs(items, status || 'all', (id) => { status = id === 'all' ? '' : id; page = 1; sync(); drawTabs(); loadQueue(); }, t('safety.title'))); }
  function sync() { const q = new URLSearchParams(); if (status !== 'open') q.set('status', status || 'all'); if (selected) q.set('id', selected); history.replaceState(null, '', '#/safety' + (q.toString() ? '?' + q : '')); }
  if (ctx.query.status === 'all') status = '';

  ctx.el.append(pageHead({ title: t('safety.title'), sub: t('safety.sub') }), banner(t('safety.audit_note'), '', 'shield'), bar,
    h('div', { class: 'sos-grid' }, h('section', { class: 'glass card sos-queue' }, h('div', { class: 'card-head' }, h('h2', null, t('safety.queue')), h('span', { class: 'sos-count', 'data-testid': 'sos-open-count', hidden: true })), queue), h('section', { class: 'glass card sos-detail', 'data-testid': 'sos-detail' }, detail)));
  drawTabs(); drawDetailEmpty();

  async function loadQueue(silent) {
    if (!silent) { queue.replaceChildren(skeletonRows(4, 3)); }
    try {
      const r = await get('/admin/sos', { status, page, page_size: 15 });
      const head = ctx.el.querySelector('[data-testid=sos-open-count]');
      if (status === 'open') { openTotal = r.total; } else { try { openTotal = (await get('/admin/sos', { status: 'open', page_size: 1 })).total; } catch (_) { /* keep */ } }
      if (head) { head.hidden = openTotal === null; head.textContent = openTotal === 0 ? t('safety.no_active') : t('safety.active', { n: fmtNum(openTotal) }); head.className = 'sos-count ' + (openTotal ? 'hot' : ''); }
      queue.replaceChildren();
      if (!r.data.length) { queue.append(stateView('empty', { compact: true, title: status ? t('safety.empty_status', { s: enumLabel('status', status).toLowerCase() }) : t('safety.empty_title'), text: t('safety.empty_text') })); return; }
      const list = h('div', { class: 'inc-list', role: 'list' }, r.data.map((a) => incident(a)));
      queue.append(list); if (r.total > 15) queue.append(pager({ page, pageSize: 15, total: r.total, onChange: (n) => { page = n; loadQueue(); } }));
      if (beaconStop) beaconStop(); const dot = list.querySelector('.beacon'); beaconStop = dot ? motion.beacon(dot) : null;
      if (!silent) motion.enter(queue);
    } catch (e) { queue.replaceChildren(e.status === 403 ? stateView('forbidden', { text: errMsg(e) }) : stateView('error', { text: errMsg(e), retry: () => loadQueue() })); }
  }
  function incident(a) {
    const name = a.user && a.user.full_name;
    const el = h('article', { class: 'inc ' + a.status + (selected === a.id ? ' sel' : ''), role: 'listitem', 'data-id': a.id, 'data-status': a.status },
      h('div', { class: 'inc-main' },
        h('div', { class: 'inc-top' }, a.status === 'open' ? h('span', { class: 'beacon-wrap', 'aria-hidden': 'true' }, h('i', { class: 'beacon' }), h('i', { class: 'core' })) : null, h('span', { class: 'mono id' }, sid(a.id)),
          h('span', { class: 'pill-src' }, icon(SRC_ICON[a.source] || 'sos', 'sm'), t('safety.src_' + a.source)), statusBadge(a.status)),
        h('p', { class: 'inc-l1' }, (name || t('safety.unknown_user')) + (a.user && a.user.phone ? ' · ' : ''), a.user && a.user.phone ? h('span', { class: 'ltr' }, a.user.phone) : null),
        h('p', { class: 'inc-l2' }, (a.ride_id ? t('safety.ride_ref', { id: String(a.ride_id).slice(0, 8) }) + ' · ' : a.trip_id ? t('safety.trip_ref', { id: String(a.trip_id).slice(0, 8) }) + ' · ' : '') + fmtDateTime(a.captured_at) + ' (' + fmtRel(a.captured_at) + ')'),
        h('p', { class: 'inc-l2' }, channelsLine(a))),
      h('button', { class: 'btn primary sm', type: 'button', 'data-testid': 'inspect-sos', onclick: () => select(a.id) }, t('safety.inspect')));
    return el;
  }
  function select(id) { selected = id; sync(); queue.querySelectorAll('.inc').forEach((e) => e.classList.toggle('sel', e.dataset.id === id)); loadDetail(); const d = ctx.el.querySelector('.sos-detail'); if (d && window.innerWidth < 1100) d.scrollIntoView({ behavior: motion.reduced() ? 'auto' : 'smooth', block: 'start' }); }
  function drawDetailEmpty() { detail.replaceChildren(h('div', { class: 'state compact', 'data-state': 'pick' }, iconTile('shield'), h('h3', null, t('safety.pick_title')), h('p', null, t('safety.pick_text')))); }

  async function loadDetail() {
    if (!selected) { drawDetailEmpty(); return; }
    const id = selected;
    await loadInto(detail, async () => {
      const a = await get('/admin/sos/' + id);
      let trail = null;
      if (can('audit.view')) { try { const r = await get('/admin/audit', { target_type: 'sos_alert', page_size: 100 }); trail = r.data.filter((x) => x.target_id === id).reverse(); } catch (_) { trail = null; } }
      return { a, trail };
    }, ({ a, trail }) => {
      if (selected !== id) return null;
      const w = h('div', { class: 'stack', 'data-sos-id': a.id });
      w.append(h('div', { class: 'card-head' }, h('h2', { class: 'mono', 'data-testid': 'sos-detail-id' }, sid(a.id) + ' ' + t('safety.detail')), statusBadge(a.status)));
      const hasLoc = a.latitude != null && a.longitude != null; const coords = hasLoc ? a.latitude.toFixed(5) + ', ' + a.longitude.toFixed(5) : null;
      w.append(h('div', { class: 'loc-box' },
        h('div', { class: 'loc-k' }, t('safety.gps_label')),
        hasLoc ? h('div', { class: 'loc-v row spread' }, h('span', { class: 'ltr num' }, coords + (a.accuracy_m != null ? ' (±' + Math.round(a.accuracy_m) + ' m)' : '')), copyBtn(coords)) : h('div', { class: 'loc-v muted' }, t('safety.no_location')),
        h('div', { class: 'loc-s' }, t('safety.captured', { t: fmtDateTime(a.captured_at) }) + ' · ' + t('safety.src_' + a.source))));
      w.append(h('div', { class: 'sos-block' }, h('h3', null, t('safety.person')), a.user ? h('div', { class: 'row spread' }, person(a.user.full_name, a.user.phone), a.user.phone ? h('a', { class: 'btn glass-btn sm', href: 'tel:' + a.user.phone }, icon('call', 'sm'), t('safety.call')) : null) : h('p', { class: 'muted' }, t('safety.unknown_user')),
        (a.ride_id && can('rides.view')) ? h('p', null, h('a', { href: '#/rides/' + a.ride_id }, t('safety.open_ride', { id: String(a.ride_id).slice(0, 8) }))) : (a.ride_id || a.trip_id) ? h('p', { class: 'muted' }, a.ride_id ? t('safety.ride_ref', { id: String(a.ride_id).slice(0, 8) }) : t('safety.trip_ref', { id: String(a.trip_id).slice(0, 8) })) : null));
      const cons = a.emergency_contacts || [];
      w.append(h('div', { class: 'sos-block' }, h('h3', null, t('safety.contacts')), cons.length ? h('ul', { class: 'plain-list', 'data-testid': 'sos-contacts' }, cons.map((c) => h('li', null, h('b', null, c.name), ' · ', h('span', { class: 'ltr' }, c.phone), c.relation ? h('span', { class: 'muted' }, ' · ' + c.relation) : null))) : h('p', { class: 'muted' }, t('safety.no_contacts'))));
      w.append(h('div', { class: 'sos-block' }, h('h3', null, t('safety.channels')), (a.channels || []).length ? h('ul', { class: 'plain-list', 'data-testid': 'sos-channels' }, a.channels.map((c) => h('li', null, h('div', { class: 'row spread' }, h('b', null, t('safety.ch_' + c.channel)), badge(c.status, t('safety.chs_' + c.status), chTone(c.status))), c.detail ? h('div', { class: 'muted small' }, c.detail) : null))) : h('p', { class: 'muted' }, t('safety.no_channels')),
        h('p', { class: 'muted small' }, t('safety.sms_note'))));
      // actions
      const canAck = a.status === 'open', canRes = a.status === 'open' || a.status === 'acknowledged';
      if (mayManage) {
        w.append(h('div', { class: 'sos-actions' },
          h('button', { class: 'btn primary', type: 'button', 'data-testid': 'ack-sos', disabled: !canAck, onclick: () => act(a, 'acknowledge') }, icon('check', 'sm white'), t('safety.acknowledge')),
          h('button', { class: 'btn brand', type: 'button', 'data-testid': 'resolve-sos', disabled: !canRes, onclick: () => act(a, 'resolve') }, icon('check_circle', 'sm white'), t('safety.resolve'))));
        if (!canRes) w.append(h('p', { class: 'muted small' }, t('safety.final_' + a.status)));
      } else w.append(banner(t('safety.readonly'), 'warn', 'lock'));
      // timeline built from the alert itself
      const ev = [[a.created_at, t('safety.ev_created', { s: t('safety.src_' + a.source) })]];
      if (a.acknowledged_at) ev.push([a.acknowledged_at, t('safety.ev_ack')]); if (a.resolved_at) ev.push([a.resolved_at, t('safety.ev_resolved')]); if (a.cancelled_at) ev.push([a.cancelled_at, t('safety.ev_cancelled')]);
      w.append(h('div', { class: 'sos-block' }, h('h3', null, t('safety.timeline')), h('ul', { class: 'plain-list tl', 'data-testid': 'sos-timeline' }, ev.sort((x, y) => (x[0] < y[0] ? -1 : 1)).map(([at, tx]) => h('li', null, h('span', { class: 'num muted' }, fmtDateTime(at)), ' · ' + tx))), a.admin_note ? h('p', { class: 'note-box' }, h('b', null, t('safety.admin_note') + ': '), a.admin_note) : null));
      w.append(h('div', { class: 'sos-block' }, h('h3', null, t('safety.audit_trail')), trail === null ? h('p', { class: 'muted small' }, can('audit.view') ? t('safety.audit_failed') : t('safety.audit_denied'))
        : trail.length ? h('ul', { class: 'plain-list tl', 'data-testid': 'sos-audit' }, trail.map((x) => h('li', null, h('span', { class: 'num muted' }, fmtDateTime(x.created_at)), ' · ', h('code', null, x.action), ' · ' + String(x.actor_id || '-').slice(0, 8) + (x.details && x.details.note ? ' · ' + x.details.note : ''))))
          : h('p', { class: 'muted small' }, t('safety.audit_none'))));
      return w;
    }, { skeleton: skeletonBlock(300) });
  }
  async function act(a, kind) {
    const r = await confirmDialog({ title: t('safety.' + kind + '_title', { id: sid(a.id) }), message: t('safety.' + kind + '_text'), confirmLabel: t('safety.' + kind),
      reason: { label: t('safety.note'), required: false, max: 1000, placeholder: t('safety.note_ph') },
      onConfirm: (note) => post('/admin/sos/' + a.id + '/' + kind, note ? { note } : {}) }).catch(() => ({ ok: false }));
    if (r && r.ok) { toast(t('safety.' + kind + '_done')); window.dispatchEvent(new Event('bubu:refresh-badges')); await Promise.all([loadQueue(true), loadDetail()]); }
  }
  // live refresh: the queue is the point of this page, so poll while it is open and the tab is visible
  timer = setInterval(() => { if (!document.hidden && !document.querySelector('.scrim')) { loadQueue(true); if (selected) refreshDetailQuiet(); } }, 20000);
  async function refreshDetailQuiet() { try { const a = await get('/admin/sos/' + selected); const shown = detail.querySelector('[data-sos-id] .card-head .badge'); if (shown && shown.textContent !== enumLabel('status', a.status)) loadDetail(); } catch (_) { /* next tick */ } }
  ctx.cleanup(() => { clearInterval(timer); if (beaconStop) beaconStop(); });
  await loadQueue();
  if (selected) loadDetail();
}
