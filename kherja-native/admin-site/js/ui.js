/* BUBU glass UI kit: DOM helper, icons, toast, dialogs, states, tables, charts. Everything is built with textContent
   (never innerHTML with data) so API strings cannot inject markup. */
import { t, fmtNum, fmtDzd, enumLabel } from './i18n.js';
import * as motion from './motion.js';

const SVGNS = 'http://www.w3.org/2000/svg';
export function h(tag, props, ...kids) {
  const el = document.createElement(tag);
  for (const [k, v] of Object.entries(props || {})) {
    if (v === null || v === undefined || v === false) continue;
    if (k === 'class') el.className = v;
    else if (k === 'style' && typeof v === 'object') Object.assign(el.style, v);
    else if (k === 'dataset') Object.assign(el.dataset, v);
    else if (k.startsWith('on') && typeof v === 'function') el.addEventListener(k.slice(2).toLowerCase(), v);
    else if (k === 'value' || k === 'checked' || k === 'disabled' || k === 'selected' || k === 'indeterminate') el[k] = v;
    else if (v === true) el.setAttribute(k, '');
    else el.setAttribute(k, String(v));
  }
  add(el, kids); return el;
}
export function add(el, kids) {
  for (const k of kids.flat(Infinity)) { if (k === null || k === undefined || k === false) continue; el.append(k instanceof Node ? k : document.createTextNode(String(k))); }
  return el;
}
export function svg(tag, attrs, ...kids) {
  const el = document.createElementNS(SVGNS, tag);
  for (const [k, v] of Object.entries(attrs || {})) if (v !== null && v !== undefined) el.setAttribute(k, String(v));
  for (const k of kids.flat()) if (k) el.append(k);
  return el;
}
export const clear = (el) => { while (el.firstChild) el.removeChild(el.firstChild); return el; };
export const $ = (sel, root) => (root || document).querySelector(sel);

/* ---------- icons ---------- */
const MIRROR = new Set(['back', 'chevron_left', 'chevron_right', 'navigation', 'logout', 'trend_up', 'trend_down', 'export', 'share']);
const SYM = { dashboard: 'dashboard', users: 'group', drivers: 'local_taxi', rides: 'route', deliveries: 'two_wheeler', parcels: 'inventory_2', finance: 'account_balance', commissions: 'payments', pricing: 'sell', staff: 'admin_panel_settings', analytics: 'analytics', settings: 'settings',
  accept: 'check_circle', audit_log: 'fact_check', back: 'arrow_back', balance: 'account_balance_wallet', baridimob: 'credit_card', bell_permission: 'notifications', business: 'work', calendar: 'schedule', camera: 'photo_camera', cancellation: 'cancel', car: 'directions_car', cash: 'payments', chargily: 'credit_card', chat: 'chat', check: 'check', chevron_left: 'chevron_left', chevron_right: 'chevron_right', clock: 'schedule', close: 'close', commission: 'payments', completed_ride: 'check_circle', configuration: 'tune', counteroffer: 'sync', delivery: 'two_wheeler', destination: 'location_on', document: 'description', documents: 'description', driver: 'local_taxi', driver_license: 'badge', earnings: 'payments', edit: 'edit', error_circle: 'error', export: 'download', favorites: 'favorite', filter: 'filter_list', filter_admin: 'filter_list', flexy: 'sms', food_delivery: 'restaurant', goods_delivery: 'local_shipping', history: 'history', home: 'home', incoming_request: 'notifications', info: 'info', language: 'language', live_monitor: 'graphic_eq', location_permission: 'my_location', lock: 'lock', logout: 'logout', map: 'map', map_pin: 'location_on', menu: 'menu', minus: 'remove', motorcycle: 'two_wheeler', motorcycle_vehicle: 'two_wheeler', navigation: 'navigation', notifications: 'notifications', notifications_admin: 'notifications', offers: 'sell', offline: 'wifi_off', online: 'radio_button_unchecked', parcel: 'inventory_2', parcel_pin: 'pin', passenger: 'person', payment: 'credit_card', payment_confirmed: 'check_circle', payment_due: 'pending_actions', pending_review: 'hourglass_top', permissions: 'shield_lock', phone: 'call', pickup_location: 'my_location', pin_code: 'pin', plus: 'add', privacy: 'privacy_tip', profile: 'person', proof_upload: 'upload_file', receipt: 'receipt_long', reject: 'cancel', rejected_doc: 'cancel', reports: 'bar_chart', ride: 'directions_car', ride_requests: 'notifications', roles: 'shield', route: 'route', search: 'search', security: 'shield_lock', settlements: 'receipt_long', share: 'share', shield: 'shield', speed: 'trending_up', star: 'star', success_circle: 'check_circle', support: 'support_agent', tracking: 'navigation', trash: 'delete', trend_down: 'trending_up', trend_up: 'trending_up', trips: 'route', upload: 'upload_file', vehicle: 'directions_car', verified: 'verified', wallet: 'account_balance_wallet', warning: 'warning', weekly_settlement: 'receipt_long', add: 'add', refresh: 'refresh', visibility: 'visibility', visibility_off: 'visibility_off', hub: 'hub' };
const FLIP = new Set(['trend_down']);
export function icon(name, cls, label) {
  const sym = SYM[name] || name; const fill = cls && /\bfill\b/.test(cls);
  const u = 'url(assets/symbols/' + sym + (fill ? '-fill' : '') + '.svg)';
  return h('span', { class: 'ic' + (cls ? ' ' + cls : '') + (MIRROR.has(name) ? ' mirror' : '') + (FLIP.has(name) ? ' flipy' : ''), role: label ? 'img' : null, 'aria-label': label || null, 'aria-hidden': label ? null : 'true', style: { webkitMaskImage: u, maskImage: u } });
}
export function photo(name, cls, alt) { return h('img', { class: 'photo ' + (cls || ''), src: 'assets/ill/photo_' + name + '.png', alt: alt || '', 'aria-hidden': alt ? null : 'true', loading: 'lazy' }); }
/** Photoreal banner panel (rounded 24, object-fit cover) used in page headers, as in the reference board. */
export function photoBand() { return h('div', { hidden: true, 'aria-hidden': 'true' }); } // Stitch admin list/detail pages carry no hero art
export function iconTile(name, tone) { return h('span', { class: 'icon-tile ' + (tone || '') }, icon(name)); }
export function illus(name, cls, alt) { return h('img', { class: cls || '', src: 'assets/ill/ill_' + name + '.png', alt: alt || '', 'aria-hidden': alt ? null : 'true' }); }

/* ---------- small formatters / bits ---------- */
export const initials = (n) => String(n || '?').trim().split(/\s+/).slice(0, 2).map((x) => x[0]).join('').toUpperCase() || '?';
export function avatar(name, cls) { return h('span', { class: 'avatar ' + (cls || ''), 'aria-hidden': 'true' }, initials(name)); }
export function person(name, sub, cls) { return h('div', { class: 'person' }, avatar(name, cls), h('div', { style: { minWidth: 0 } }, h('div', { class: 'nm' }, name || '-'), sub ? h('div', { class: 'sub' }, sub) : null)); }
const TONE = {
  ok: ['active', 'approved', 'completed', 'delivered', 'paid', 'confirmed', 'resolved', 'accepted', 'online', 'accrued', 'true'],
  warn: ['pending', 'needs_info', 'pending_documents', 'under_review', 'searching', 'offered', 'counter_offered', 'due', 'partially_paid', 'placed', 'preparing', 'ready', 'created', 'in_progress', 'open', 'pending_sms', 'requested', 'processing', 'matched', 'driver_en_route', 'arrived', 'picked_up', 'in_transit', 'out_for_delivery', 'dispatched'],
  bad: ['rejected', 'cancelled', 'suspended', 'banned', 'overdue', 'failed', 'no_driver_found', 'expired', 'conflict', 'reversed', 'locked'],
  neutral: ['waived', 'closed', 'offline', 'refunded'],
};
export function tone(v) { for (const [k, arr] of Object.entries(TONE)) if (arr.includes(String(v))) return k; return ''; }
export function badge(value, label, toneOverride) {
  const tn = toneOverride !== undefined ? toneOverride : tone(value);
  return h('span', { class: 'badge ' + tn }, label !== undefined ? label : enumLabel('status', value));
}
export function amount(n, kind) { return h('span', { class: 'amt ' + (kind || '') }, fmtDzd(n)); }
export function copyBtn(text) {
  return h('button', { class: 'icon-btn sm', type: 'button', 'aria-label': t('common.copy'), onclick: async () => { try { await navigator.clipboard.writeText(text); toast(t('common.copied')); } catch (_) { toast(t('common.copy_failed'), 'bad'); } } }, icon('document', 'sm'));
}

/* ---------- toast ---------- */
let toastBox;
export function toast(msg, kind) {
  if (!toastBox) { toastBox = h('div', { class: 'toasts', role: 'status', 'aria-live': 'polite' }); document.body.append(toastBox); }
  const el = h('div', { class: 'toast ' + (kind || 'ok'), role: kind === 'bad' ? 'alert' : 'status' }, icon(kind === 'bad' ? 'error_circle' : 'success_circle'), h('span', null, msg));
  toastBox.append(el); motion.toastIn(el); setTimeout(() => el.remove(), kind === 'bad' ? 6500 : 3800);
}
export function errMsg(e) {
  if (!e) return t('err.generic');
  if (e.status === 0) return t('err.network');
  if (e.status === 403) return t('err.forbidden') + (e.message ? ' (' + e.message + ')' : '');
  if (e.status === 401) return t('err.session');
  if (e.status === 429) return t('err.rate');
  return e.message || t('err.generic');
}

/* ---------- busy button ---------- */
export async function busy(btn, fn) {
  if (btn.disabled) return;
  const html = Array.from(btn.childNodes); btn.disabled = true; btn.setAttribute('aria-busy', 'true');
  const sp = h('span', { class: 'spin', 'aria-hidden': 'true' }); btn.prepend(sp);
  try { return await fn(); } finally { sp.remove(); btn.disabled = false; btn.removeAttribute('aria-busy'); void html; }
}

/* ---------- dialog ---------- */
const FOCUSABLE = 'a[href],button:not([disabled]),input:not([disabled]),select:not([disabled]),textarea:not([disabled]),[tabindex]:not([tabindex="-1"])';
export function openDialog({ title, lead, body, actions, size, drawer, onClose, labelledBy }) {
  const prev = document.activeElement;
  const titleId = 'dlg-' + Math.random().toString(36).slice(2, 8);
  const closeBtn = h('button', { class: 'icon-btn sm', type: 'button', 'aria-label': t('common.close'), onclick: () => close() }, icon('close', 'sm'));
  const dlg = h('div', { class: 'dialog ' + (size || '') + (drawer ? ' drawer' : ''), role: 'dialog', 'aria-modal': 'true', 'aria-labelledby': labelledBy || titleId },
    h('div', { class: 'dialog-head' }, h('div', null, h('h2', { id: titleId }, title), lead ? h('p', { class: 'lead' }, lead) : null), closeBtn),
    body || null, actions ? h('div', { class: 'form-actions' }, actions) : null);
  const scrim = h('div', { class: 'scrim' + (drawer ? ' drawer-scrim' : ''), onmousedown: (e) => { if (e.target === scrim) close(); } }, dlg);
  function close(result) { document.removeEventListener('keydown', key, true); scrim.remove(); if (prev && prev.focus) try { prev.focus(); } catch (_) { /* gone */ } if (onClose) onClose(result); }
  function key(e) {
    if (e.key === 'Escape') { e.stopPropagation(); close(); return; }
    if (e.key !== 'Tab') return;
    const f = Array.from(dlg.querySelectorAll(FOCUSABLE)).filter((x) => x.offsetParent !== null); if (!f.length) return;
    const first = f[0], last = f[f.length - 1];
    if (e.shiftKey && document.activeElement === first) { e.preventDefault(); last.focus(); } else if (!e.shiftKey && document.activeElement === last) { e.preventDefault(); first.focus(); }
  }
  document.addEventListener('keydown', key, true);
  document.body.append(scrim); motion.dialogIn(scrim, dlg, drawer);
  const first = dlg.querySelector('input:not([type=hidden]),select,textarea') || dlg.querySelector('.form-actions .btn') || closeBtn; setTimeout(() => first.focus(), 30);
  return { close, el: dlg, scrim };
}
/** Confirmation dialog. opts.reason = {label, required, min}. Resolves { ok, reason }. */
export function confirmDialog(o) {
  return new Promise((resolve) => {
    let done = false; let reasonEl = null; let errEl = null;
    const finish = (v) => { if (done) return; done = true; dlg.close(); resolve(v); };
    const body = h('div', { class: 'stack' }, o.message ? h('p', null, o.message) : null, o.details || null);
    if (o.reason) {
      reasonEl = h('textarea', { class: 'textarea', id: 'cf-reason', rows: 3, maxlength: o.reason.max || 500, placeholder: o.reason.placeholder || '', 'aria-required': o.reason.required ? 'true' : null });
      errEl = h('div', { class: 'field-err', role: 'alert', hidden: true });
      body.append(h('div', { class: 'field' }, h('label', { for: 'cf-reason' }, o.reason.label + (o.reason.required ? ' *' : '')), reasonEl, errEl));
    }
    const okBtn = h('button', { class: 'btn ' + (o.danger ? 'danger solid' : 'primary'), type: 'button', onclick: async () => {
      let reason = null;
      if (reasonEl) { reason = reasonEl.value.trim(); const min = o.reason.min || (o.reason.required ? 1 : 0); if (reason.length < min) { reasonEl.setAttribute('aria-invalid', 'true'); errEl.hidden = false; errEl.textContent = t('val.reason_min', { n: min }); reasonEl.focus(); return; } }
      if (o.onConfirm) { try { await busy(okBtn, () => o.onConfirm(reason)); finish({ ok: true, reason }); } catch (e) { if (errEl) { errEl.hidden = false; errEl.textContent = errMsg(e); } else toast(errMsg(e), 'bad'); } return; }
      finish({ ok: true, reason });
    } }, o.confirmLabel || t('common.confirm'));
    const dlg = openDialog({ title: o.title, lead: o.lead, body, actions: [h('button', { class: 'btn glass-btn', type: 'button', onclick: () => finish({ ok: false }) }, t('common.cancel')), okBtn], onClose: () => finish({ ok: false }) });
  });
}

/* ---------- states ---------- */
export function skeletonRows(n = 6, cols = 4) {
  return h('div', { role: 'status', 'aria-label': t('common.loading'), 'aria-busy': 'true' }, Array.from({ length: n }, () => h('div', { class: 'sk-row' }, Array.from({ length: cols }, (_, i) => h('div', { class: 'skeleton', style: { height: '18px', flex: i === 0 ? '2' : '1' } })))));
}
export function skeletonCards(n = 4) { return h('div', { class: 'kpi-grid', role: 'status', 'aria-label': t('common.loading'), 'aria-busy': 'true' }, Array.from({ length: n }, () => h('div', { class: 'glass kpi' }, h('div', { class: 'skeleton', style: { height: '16px', width: '50%' } }), h('div', { class: 'skeleton', style: { height: '36px', width: '70%' } }), h('div', { class: 'skeleton', style: { height: '14px', width: '40%' } })))); }
export function skeletonBlock(height = 220) { return h('div', { class: 'glass card', role: 'status', 'aria-busy': 'true', 'aria-label': t('common.loading') }, h('div', { class: 'skeleton', style: { height: height + 'px' } })); }
export function stateView(kind, o = {}) {
  const map = { empty: ['empty_box', 'state.empty_title', 'state.empty_text'], error: ['error_cloud', 'state.error_title', 'state.error_text'], forbidden: [null, 'state.forbidden_title', 'state.forbidden_text'], unavailable: ['route_dots', 'state.unavail_title', 'state.unavail_text'] };
  const [img, tt, tx] = map[kind];
  return h('div', { class: 'state' + (o.compact ? ' compact' : ''), role: kind === 'error' ? 'alert' : 'status', dataset: { state: kind } },
    img ? illus(img) : iconTile('lock', 'burgundy'), h('h3', null, o.title || t(tt)), h('p', null, o.text || t(tx)),
    o.retry ? h('button', { class: 'btn primary', type: 'button', onclick: o.retry }, icon('history', 'sm white'), t('common.retry')) : null, o.action || null);
}
/** Load data into a container: skeleton -> content | forbidden | error(retry). */
export async function loadInto(el, fetcher, renderer, opts = {}) {
  clear(el); el.append(opts.skeleton || skeletonRows());
  try {
    const data = await fetcher();
    if (!el.isConnected && opts.requireConnected !== false) return;
    clear(el); const out = renderer(data); if (out) el.append(out); motion.enter(el);
  } catch (e) {
    if (!el.isConnected) return;
    clear(el);
    if (e.status === 403) el.append(stateView('forbidden', { text: errMsg(e) }));
    else el.append(stateView('error', { text: errMsg(e), retry: () => loadInto(el, fetcher, renderer, opts) }));
  }
}

/* ---------- table / list ---------- */
export function table(cols, rows, o = {}) {
  const tbl = h('table', { class: 'tbl stack-m', 'aria-label': o.label || null },
    h('thead', null, h('tr', null, cols.map((c) => h('th', { scope: 'col', class: c.cls || '' }, c.label)))),
    h('tbody', null, rows.map((r) => {
      const tr = h('tr', { class: o.onRow ? 'clickable' : '', tabindex: o.onRow ? '0' : null, onclick: o.onRow ? (e) => { if (!e.target.closest('a,button,input,select,label')) o.onRow(r); } : null,
        onkeydown: o.onRow ? (e) => { if (e.key === 'Enter' && e.target === tr) o.onRow(r); } : null }, cols.map((c) => h('td', { 'data-label': c.mobileLabel === false ? '' : c.label, class: c.cls || '' }, c.render ? c.render(r) : (r[c.key] ?? '-'))));
      return tr;
    })));
  return h('div', { class: 'table-wrap' }, tbl);
}
export function pager({ page, pageSize, total, onChange }) {
  const pages = Math.max(1, Math.ceil(total / pageSize)); const from = total ? (page - 1) * pageSize + 1 : 0; const to = Math.min(total, page * pageSize);
  return h('nav', { class: 'pager', 'aria-label': t('common.pagination') },
    h('span', null, t('common.showing', { from: fmtNum(from), to: fmtNum(to), total: fmtNum(total) })),
    h('div', { class: 'btns' },
      h('button', { class: 'icon-btn sm', type: 'button', disabled: page <= 1, 'aria-label': t('common.prev'), onclick: () => onChange(page - 1) }, icon('chevron_left', 'sm')),
      h('span', { class: 'num' }, t('common.page_of', { p: fmtNum(page), n: fmtNum(pages) })),
      h('button', { class: 'icon-btn sm', type: 'button', disabled: page >= pages, 'aria-label': t('common.next'), onclick: () => onChange(page + 1) }, icon('chevron_right', 'sm'))));
}
/** Paginated server list: handles skeleton / empty / error / forbidden / pager. load(page,size) -> {data,total}. */
export function dataList({ load, columns, onRow, pageSize = 20, empty, label, filterEmpty }) {
  const root = h('div', null); let page = 1; let last = null;
  async function reload(p) {
    if (p) page = p; clear(root); root.append(skeletonRows(6, Math.min(columns.length, 5)));
    try {
      const r = await load(page, pageSize); last = r; clear(root);
      if (!r.data.length) { root.append(empty || stateView('empty')); return; }
      root.append(table(columns, r.data, { onRow, label }), pager({ page, pageSize, total: r.total, onChange: (n) => reload(n) })); motion.rows(root);
    } catch (e) {
      clear(root); root.append(e.status === 403 ? stateView('forbidden', { text: errMsg(e) }) : stateView('error', { text: errMsg(e), retry: () => reload() }));
    }
  }
  return { el: root, reload, get last() { return last; } };
}

/* ---------- form helpers ---------- */
let fid = 0;
export function field(label, control, { hint, err, id } = {}) {
  const i = id || 'f' + (++fid); control.id = control.id || i;
  const e = h('div', { class: 'field-err', role: 'alert', id: i + '-err', hidden: !err }, err || '');
  control.setAttribute('aria-describedby', i + '-err');
  const wrap = h('div', { class: 'field' }, h('label', { for: control.id }, label), control, hint ? h('div', { class: 'field-hint' }, hint) : null, e);
  wrap.setError = (m) => { e.hidden = !m; e.textContent = m || ''; control.setAttribute('aria-invalid', m ? 'true' : 'false'); };
  return wrap;
}
export function unitInput(o) { return h('div', { class: 'input-unit' }, h('input', { class: 'input', type: 'number', step: o.step || 'any', min: o.min ?? 0, max: o.max, value: o.value ?? '', inputmode: 'decimal', id: o.id, name: o.name, 'data-field': o.name, disabled: o.disabled })); }
export function select(options, value, attrs) {
  return h('select', { class: 'select', ...(attrs || {}) }, options.map(([v, l]) => h('option', { value: v, selected: String(v) === String(value) }, l)));
}
export function debounce(fn, ms = 300) { let id; return (...a) => { clearTimeout(id); id = setTimeout(() => fn(...a), ms); }; }
export function tabs(items, active, onChange, label) {
  const bar = h('div', { class: 'tabs', role: 'tablist', 'aria-label': label || null },
    items.map((it) => h('button', { class: 'tab', type: 'button', role: 'tab', 'aria-selected': it.id === active ? 'true' : 'false', 'data-tab': it.id, onclick: () => onChange(it.id) }, it.icon ? icon(it.icon, 'sm') : null, it.label, it.count ? h('span', { class: 'count' + (it.warn ? ' burgundy' : '') }, fmtNum(it.count)) : null)));
  bar.addEventListener('keydown', (e) => { if (e.key !== 'ArrowRight' && e.key !== 'ArrowLeft') return; const b = Array.from(bar.querySelectorAll('.tab')); const i = b.indexOf(document.activeElement); const d = (e.key === 'ArrowRight') !== (document.documentElement.dir === 'rtl') ? 1 : -1; const n = b[(i + d + b.length) % b.length]; if (n) { n.focus(); n.click(); } });
  return bar;
}
export function pageHead({ title, sub, actions, crumbs }) {
  const tb = document.getElementById('tb-title');
  const hd = h('h1', { id: 'page-title', tabindex: '-1' }, title);
  if (tb) { clear(tb); tb.append(hd, sub ? h('p', { class: 'sub' }, sub) : null); }
  const extra = [crumbs ? h('nav', { class: 'crumbs', 'aria-label': 'breadcrumb' }, crumbs.map((c, i) => [i ? icon('chevron_right', 'sm') : null, c.href ? h('a', { href: c.href }, c.label) : h('span', null, c.label)])) : null, actions ? h('div', { class: 'actions' }, actions) : null];
  if (!tb) return h('header', { class: 'page-head' }, h('div', null, crumbs ? extra[0] : null, hd, sub ? h('p', { class: 'sub' }, sub) : null), extra[1]);
  return h('header', { class: 'page-head slim', hidden: !(crumbs || actions) }, extra[0], extra[1]);
}
export function kv(pairs) { return h('dl', { class: 'kv' }, pairs.filter(Boolean).map(([k, v]) => [h('dt', null, k), h('dd', null, v === null || v === undefined || v === '' ? '-' : v)])); }
export function banner(text, tone2, ic) { return h('div', { class: 'banner ' + (tone2 || ''), role: 'note' }, icon(ic || 'info', 'sm'), h('div', null, text)); }
export function kpi({ label, value, unit, delta, note, icon: ic, tone: tn, href, tile, tone2 }) {
  const el = h(href ? 'a' : 'div', { class: 'glass kpi ' + (tn || ''), href: href || null },
    h('div', { class: 'kpi-top' }, h('span', { class: 'kpi-label' }, label), ic ? iconTile(ic, tile) : null),
    h('div', { class: 'kpi-value num ' + (tone2 || '') }, value, unit ? h('small', null, unit) : null),
    delta ? h('div', { class: 'kpi-delta ' + (delta.dir || '') }, icon(delta.dir === 'down' ? 'trend_down' : 'trend_up', 'sm'), delta.text) : null,
    note ? h('div', { class: 'kpi-note ' + (tone2 === 'ok' ? 'ok' : '') }, note) : null);
  return el;
}
export function downloadCsv(name, rows) {
  const esc = (v) => { const s = v === null || v === undefined ? '' : String(v); return /[",\n;]/.test(s) ? '"' + s.replace(/"/g, '""') + '"' : s; };
  const blob = new Blob(['﻿' + rows.map((r) => r.map(esc).join(',')).join('\n')], { type: 'text/csv;charset=utf-8' });
  const a = h('a', { href: URL.createObjectURL(blob), download: name }); document.body.append(a); a.click(); setTimeout(() => { URL.revokeObjectURL(a.href); a.remove(); }, 500);
}

/* ---------- charts (hand-rolled SVG, no libs) ---------- */
function smooth(pts) {
  if (pts.length < 2) return pts.length ? 'M' + pts[0][0] + ',' + pts[0][1] : '';
  let d = 'M' + pts[0][0] + ',' + pts[0][1];
  for (let i = 0; i < pts.length - 1; i++) {
    const p0 = pts[i - 1] || pts[i], p1 = pts[i], p2 = pts[i + 1], p3 = pts[i + 2] || p2; const k = 0.18;
    d += ' C' + (p1[0] + (p2[0] - p0[0]) * k) + ',' + (p1[1] + (p2[1] - p0[1]) * k) + ' ' + (p2[0] - (p3[0] - p1[0]) * k) + ',' + (p2[1] - (p3[1] - p1[1]) * k) + ' ' + p2[0] + ',' + p2[1];
  }
  return d;
}
const niceMax = (m) => { if (m <= 0) return 1; const p = Math.pow(10, Math.floor(Math.log10(m))); const n = m / p; return (n <= 1 ? 1 : n <= 2 ? 2 : n <= 5 ? 5 : 10) * p; };
export function areaChart({ labels, series, height = 240, fmt, ariaLabel }) {
  const W = 720, H = height, pl = 46, pr = 14, pt = 14, pb = 28; const iw = W - pl - pr, ih = H - pt - pb;
  const max = niceMax(Math.max(1, ...series.flatMap((s) => s.values))); const f = fmt || ((v) => fmtNum(v, { notation: v >= 10000 ? 'compact' : 'standard', maximumFractionDigits: 1 }));
  const gid = 'g' + Math.random().toString(36).slice(2, 7);
  const s = svg('svg', { class: 'chart', viewBox: '0 0 ' + W + ' ' + H, role: 'img', 'aria-label': ariaLabel || '', preserveAspectRatio: 'xMidYMid meet' });
  const defs = svg('defs'); s.append(defs);
  for (let i = 0; i <= 4; i++) { const y = pt + ih - (ih * i) / 4; s.append(svg('line', { x1: pl, x2: W - pr, y1: y, y2: y, stroke: 'rgba(0,103,125,0.10)', 'stroke-dasharray': i ? '4 5' : '' }), svg('text', { x: pl - 8, y: y + 4, 'text-anchor': 'end' }, f((max * i) / 4))); }
  const n = labels.length; const x = (i) => pl + (n === 1 ? iw / 2 : (iw * i) / (n - 1));
  const every = Math.ceil(n / 8); labels.forEach((l, i) => { if (i % every === 0 || i === n - 1) s.append(svg('text', { x: x(i), y: H - 6, 'text-anchor': 'middle' }, l)); });
  series.forEach((se, si) => {
    const col = se.color || 'var(--bubu-blue)'; const pts = se.values.map((v, i) => [x(i), pt + ih - (ih * v) / max]);
    defs.append(svg('linearGradient', { id: gid + si, x1: 0, x2: 0, y1: 0, y2: 1 }, svg('stop', { offset: '0%', 'stop-color': col, 'stop-opacity': 0.30 }), svg('stop', { offset: '100%', 'stop-color': col, 'stop-opacity': 0.02 })));
    const line = smooth(pts);
    if (se.fill !== false) s.append(svg('path', { class: 'mo-area', d: line + ' L' + pts[pts.length - 1][0] + ',' + (pt + ih) + ' L' + pts[0][0] + ',' + (pt + ih) + ' Z', fill: 'url(#' + gid + si + ')' }));
    s.append(svg('path', { class: 'mo-line', d: line, fill: 'none', stroke: col, 'stroke-width': 3, 'stroke-linecap': 'round', 'stroke-linejoin': 'round' }));
    pts.forEach((p, i) => { const c = svg('circle', { class: 'mo-dot', cx: p[0], cy: p[1], r: n > 20 ? 0 : 4, fill: '#fff', stroke: col, 'stroke-width': 2.5 }); c.append(svg('title', null)); c.firstChild.textContent = (labels[i] || '') + ': ' + f(se.values[i]); s.append(c); });
  });
  return s;
}
export function barChart({ labels, values, height = 220, color, fmt, ariaLabel }) {
  const W = 720, H = height, pl = 46, pr = 14, pt = 14, pb = 28; const iw = W - pl - pr, ih = H - pt - pb; const max = niceMax(Math.max(1, ...values)); const f = fmt || ((v) => fmtNum(v));
  const s = svg('svg', { class: 'chart', viewBox: '0 0 ' + W + ' ' + H, role: 'img', 'aria-label': ariaLabel || '' });
  for (let i = 0; i <= 4; i++) { const y = pt + ih - (ih * i) / 4; s.append(svg('line', { x1: pl, x2: W - pr, y1: y, y2: y, stroke: 'rgba(0,103,125,0.10)', 'stroke-dasharray': i ? '4 5' : '' }), svg('text', { x: pl - 8, y: y + 4, 'text-anchor': 'end' }, f((max * i) / 4))); }
  const bw = iw / labels.length; const every = Math.ceil(labels.length / 10);
  labels.forEach((l, i) => { const bh = (ih * values[i]) / max; const bx = pl + bw * i + bw * 0.18; const r = svg('rect', { class: 'mo-bar', x: bx, y: pt + ih - bh, width: bw * 0.64, height: Math.max(bh, values[i] ? 2 : 0), rx: Math.min(8, bw * 0.2), fill: color || 'var(--bubu-blue)', opacity: 0.92 }); const tt = svg('title'); tt.textContent = l + ': ' + f(values[i]); r.append(tt); s.append(r); if (i % every === 0) s.append(svg('text', { x: bx + bw * 0.32, y: H - 6, 'text-anchor': 'middle' }, l)); });
  return s;
}
export const PALETTE = ['var(--bubu-blue)', 'var(--bubu-burgundy)', 'var(--bubu-success)', 'var(--bubu-warning)', 'var(--bubu-navy-mid)', 'var(--bubu-burgundy-soft)', 'var(--bubu-blue-soft)'];
export function donut({ items, size = 180, center, ariaLabel }) {
  const total = items.reduce((a, b) => a + b.value, 0) || 1; const r = 64, c = 2 * Math.PI * r; let off = 0;
  const s = svg('svg', { class: 'chart', viewBox: '0 0 180 180', width: size, height: size, role: 'img', 'aria-label': ariaLabel || '' });
  s.append(svg('circle', { cx: 90, cy: 90, r, fill: 'none', stroke: 'rgba(0,103,125,0.08)', 'stroke-width': 22 }));
  items.forEach((it, i) => { if (!it.value) return; const len = (it.value / total) * c; const e = svg('circle', { cx: 90, cy: 90, r, fill: 'none', stroke: it.color || PALETTE[i % PALETTE.length], 'stroke-width': 22, 'stroke-dasharray': len + ' ' + (c - len), 'stroke-dashoffset': -off, transform: 'rotate(-90 90 90)' }); const tt = svg('title'); tt.textContent = it.label + ': ' + fmtNum(it.value); e.append(tt); s.append(e); off += len; });
  if (center) { s.append(svg('text', { x: 90, y: 88, 'text-anchor': 'middle', style: 'font-size:22px;font-weight:800;fill:var(--bubu-navy)' }, center.value), svg('text', { x: 90, y: 106, 'text-anchor': 'middle' }, center.label)); }
  return s;
}
export function legend(items) { return h('div', { class: 'legend' }, items.map((it, i) => h('span', null, h('i', { style: { background: it.color || PALETTE[i % PALETTE.length] } }), it.label + (it.value !== undefined ? ' · ' + fmtNum(it.value) : '')))); }
export { fmtDzd };
