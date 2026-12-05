/* Permission model for the UI. The backend (staff_permissions + requirePermission) is the enforcer; this only drives editing. */
import { h } from './ui.js';
import { t, fmtNum } from './i18n.js';

export const ALL_PERMS = ['stats.view', 'users.view', 'users.manage', 'drivers.view', 'drivers.approve', 'drivers.manage', 'rides.view', 'rides.manage', 'rides.cancel', 'parcels.view', 'parcels.manage', 'parcels.cancel', 'goods.view', 'goods.manage', 'goods.cancel', 'finance.view', 'finance.manage', 'config.view', 'config.edit', 'pricing.edit', 'tickets.view', 'tickets.manage', 'staff.manage', 'audit.view', 'offline.view', 'offline.manage', 'payments.confirm', 'commissions.view', 'commissions.manage', 'commissions.review', 'safety.view', 'safety.manage', 'mesh.view'];
/* the 18 spec categories -> real backend permissions, per column */
export const CATEGORIES = [
  { id: 'users', view: ['users.view'], manage: ['users.manage'] },
  { id: 'drivers', view: ['drivers.view'], manage: ['drivers.manage'] },
  { id: 'driver_documents', approve: ['drivers.approve'] },
  { id: 'rides', view: ['rides.view'], manage: ['rides.manage'] },
  { id: 'ride_cancellation', cancel: ['rides.cancel'] },
  { id: 'deliveries', view: ['goods.view'], manage: ['goods.manage'] },
  { id: 'delivery_cancellation', cancel: ['goods.cancel'] },
  { id: 'parcels', view: ['parcels.view'], manage: ['parcels.manage'] },
  { id: 'parcel_cancellation', cancel: ['parcels.cancel'] },
  { id: 'finance', view: ['finance.view'], manage: ['finance.manage'], other: ['payments.confirm'] },
  { id: 'commissions', view: ['commissions.view'], manage: ['commissions.manage'] },
  { id: 'settlements', approve: ['commissions.review'] },
  { id: 'pricing', manage: ['pricing.edit'] },
  { id: 'safety', view: ['safety.view'], manage: ['safety.manage'] },
  { id: 'mesh', view: ['mesh.view'] },
  { id: 'staff', manage: ['staff.manage'] },
  { id: 'analytics', view: ['stats.view'] },
  { id: 'configuration', view: ['config.view'], manage: ['config.edit'], other: ['tickets.view', 'tickets.manage', 'audit.view', 'offline.view', 'offline.manage'] },
];
export const COLUMNS = ['view', 'manage', 'approve', 'cancel', 'other'];
export const DEPS = { 'users.manage': 'users.view', 'drivers.approve': 'drivers.view', 'drivers.manage': 'drivers.view', 'rides.manage': 'rides.view', 'rides.cancel': 'rides.view', 'parcels.manage': 'parcels.view', 'parcels.cancel': 'parcels.view', 'goods.manage': 'goods.view', 'goods.cancel': 'goods.view', 'finance.manage': 'finance.view', 'commissions.manage': 'commissions.view', 'commissions.review': 'commissions.view', 'pricing.edit': 'config.view', 'config.edit': 'config.view', 'tickets.manage': 'tickets.view', 'offline.manage': 'offline.view', 'safety.manage': 'safety.view' };
export const PRESETS = {
  support_agent: ['users.view', 'drivers.view', 'rides.view', 'parcels.view', 'goods.view', 'tickets.view', 'tickets.manage', 'offline.view', 'offline.manage'],
  operations: ['stats.view', 'users.view', 'drivers.view', 'rides.view', 'rides.manage', 'rides.cancel', 'parcels.view', 'parcels.manage', 'parcels.cancel', 'goods.view', 'goods.manage', 'goods.cancel', 'offline.view', 'offline.manage'],
  driver_verifier: ['users.view', 'drivers.view', 'drivers.approve', 'drivers.manage'],
  finance_officer: ['stats.view', 'finance.view', 'finance.manage', 'payments.confirm', 'commissions.view', 'commissions.manage', 'commissions.review', 'config.view'],
  safety_officer: ['stats.view', 'users.view', 'rides.view', 'safety.view', 'safety.manage', 'mesh.view', 'audit.view'],
  pricing_manager: ['stats.view', 'config.view', 'pricing.edit', 'commissions.view'],
  auditor: ['stats.view', 'users.view', 'drivers.view', 'rides.view', 'parcels.view', 'goods.view', 'finance.view', 'commissions.view', 'config.view', 'audit.view'],
  full_admin: [...ALL_PERMS],
};
export function withDeps(set) { const s = new Set(set); let ch = true; while (ch) { ch = false; for (const p of [...s]) { const d = DEPS[p]; if (d && !s.has(d)) { s.add(d); ch = true; } } } return s; }

/** Editable / read-only permission matrix. Returns element with .get() -> array, .set(arr). */
export function permMatrix(initial, { editable = true, onChange } = {}) {
  let sel = new Set(initial || []); const boxes = new Map();
  const wrap = h('div', { class: 'table-wrap', 'data-testid': 'perm-matrix' });
  const count = h('span', { class: 'chip', 'data-testid': 'perm-count' });
  function toggle(p, on) {
    if (on) { sel.add(p); const d = DEPS[p]; if (d) sel.add(d); } else { sel.delete(p); for (const [k, v] of Object.entries(DEPS)) if (v === p) sel.delete(k); }
    sync(); if (onChange) onChange([...sel]);
  }
  function sync() { for (const [p, b] of boxes) b.checked = sel.has(p); count.textContent = t('perm.count', { n: fmtNum(sel.size), total: fmtNum(ALL_PERMS.length) }); }
  const cb = (p, label) => { const b = h('input', { class: 'chk', type: 'checkbox', checked: sel.has(p), disabled: !editable, 'data-perm': p, id: 'pm-' + p.replace('.', '-'), 'aria-label': label + ' — ' + t('permcat.' + p.split('.')[0]) + ' (' + p + ')', onchange: (e) => toggle(p, e.target.checked) }); boxes.set(p, b); return b; };
  const tbl = h('table', { class: 'matrix', 'aria-label': t('perm.matrix') },
    h('thead', null, h('tr', null, h('th', { scope: 'col' }, t('perm.category')), COLUMNS.map((c) => h('th', { scope: 'col' }, t('perm.col_' + c))))),
    h('tbody', null, CATEGORIES.map((cat) => h('tr', null, h('td', { class: 'cat' }, t('permcat.' + cat.id), h('small', null, t('permcat_d.' + cat.id))),
      COLUMNS.map((c) => h('td', null, cat[c] ? h('div', { class: 'perm-cell' }, cat[c].map((p) => (c === 'other' ? h('label', { class: 'perm-opt', title: p }, cb(p, t('perm.' + p)), t('perm.' + p)) : cb(p, t('perm.col_' + c))))) : h('span', { class: 'dash', 'aria-hidden': 'true' }, '—')))))));
  wrap.append(tbl); sync();
  const root = h('div', { class: 'stack' }, h('div', { class: 'row spread' }, count, editable ? h('div', { class: 'row' }, h('button', { class: 'btn glass-btn sm', type: 'button', onclick: () => { sel = new Set(ALL_PERMS); sync(); onChange && onChange([...sel]); } }, t('perm.select_all')), h('button', { class: 'btn glass-btn sm', type: 'button', onclick: () => { sel = new Set(); sync(); onChange && onChange([...sel]); } }, t('perm.clear'))) : null), wrap);
  root.get = () => [...sel]; root.set = (arr) => { sel = withDeps(arr); sync(); onChange && onChange([...sel]); };
  return root;
}
