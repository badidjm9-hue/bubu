/* A47 Staff list · A48 Create staff · A49 Staff details · A50 Edit permissions · A51 Permission matrix · A52 Roles (UI presets) · A53 Staff activity log
   Staff endpoints are super_admin only on the backend; everything is enforced server-side. */
import { h, icon, iconTile, pageHead, tabs, dataList, badge, person, kv, stateView, loadInto, field, toast, errMsg, confirmDialog, busy, banner, kpi, skeletonBlock, skeletonCards, openDialog, table, avatar } from '../ui.js';
import { t, fmtDateTime, fmtNum, enumLabel, fmtRel } from '../i18n.js';
import { get, post, patch } from '../api.js';
import { isSuper } from '../state.js';
import { go, setQuery } from '../router.js';
import { permMatrix, PRESETS, ALL_PERMS, withDeps, CATEGORIES } from '../perms.js';

export default async function (ctx) {
  if (!isSuper()) { ctx.el.append(stateView('forbidden', { text: t('staff.super_only') })); return; }
  if (ctx.params.a) return detail(ctx);
  const tab = ctx.query.tab || 'list';
  const items = [{ id: 'list', label: t('staff.tab_list'), icon: 'staff' }, { id: 'roles', label: t('staff.tab_roles'), icon: 'roles' }, { id: 'matrix', label: t('staff.tab_matrix'), icon: 'permissions' }, { id: 'activity', label: t('staff.tab_activity'), icon: 'audit_log' }];
  const body = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } });
  ctx.el.append(pageHead({ title: t('staff.title'), sub: t('staff.sub'), actions: h('button', { class: 'btn primary', type: 'button', 'data-testid': 'create-staff', onclick: () => createDialog() }, icon('plus', 'sm white'), t('staff.create')) }), tabs(items, tab, (id) => setQuery({ tab: id }), t('staff.title')), body);
  if (tab === 'roles') return roles(body); if (tab === 'matrix') return matrixRef(body); if (tab === 'activity') return activity(body, null);
  const dl = dataList({
    columns: [
      { label: t('users.col_name'), render: (s) => person(s.full_name, s.phone) }, { label: t('common.status'), render: (s) => badge(s.status) },
      { label: t('staff.access'), render: (s) => (s.legacy_full_admin ? badge('legacy', t('staff.legacy_badge'), 'warn') : h('span', { class: 'chip' }, t('perm.count', { n: fmtNum(s.explicit_permissions.length), total: fmtNum(ALL_PERMS.length) }))) },
      { label: t('users.col_joined'), render: (s) => fmtRel(s.created_at) },
    ],
    load: (page, size) => get('/admin/staff', { page, page_size: size }), onRow: (s) => go('/staff/' + s.id), label: t('staff.title'),
    empty: stateView('empty', { title: t('staff.empty_title'), text: t('staff.empty_text'), action: h('button', { class: 'btn primary', type: 'button', onclick: () => createDialog() }, t('staff.create')) }),
  });
  body.append(h('section', { class: 'glass card' }, dl.el)); dl.reload(1);
}

export function createDialog(preset) {
  const phone = h('input', { class: 'input', type: 'tel', dir: 'ltr', placeholder: '+213555000111', id: 'st-phone', 'data-field': 'phone' }); const name = h('input', { class: 'input', id: 'st-name', maxlength: 100, 'data-field': 'full_name' });
  const fp = field(t('login.phone'), phone), fn = field(t('staff.full_name'), name); const matrix = permMatrix(preset ? withDeps(PRESETS[preset]) : [], { editable: true }); const err = h('div', { class: 'banner bad', role: 'alert', hidden: true });
  const presetRow = h('div', { class: 'preset-row' }, Object.keys(PRESETS).map((k) => h('button', { class: 'preset', type: 'button', 'data-preset': k, onclick: () => matrix.set(PRESETS[k]) }, t('preset.' + k), h('small', null, t('perm.count', { n: fmtNum(PRESETS[k].length), total: fmtNum(ALL_PERMS.length) })))));
  const save = h('button', { class: 'btn primary', type: 'button', 'data-testid': 'create-staff-save', onclick: () => busy(save, async () => {
    fp.setError(''); fn.setError(''); err.hidden = true; let bad = false;
    if (!/^\+213\d{9}$/.test(phone.value.replace(/\s+/g, ''))) { fp.setError(t('val.phone')); bad = true; } if (name.value.trim().length < 2) { fn.setError(t('val.name')); bad = true; }
    const perms = matrix.get(); if (!perms.length) { err.hidden = false; err.textContent = t('staff.need_one'); bad = true; } if (bad) return;
    try { const s = await post('/admin/staff', { phone: phone.value.replace(/\s+/g, ''), full_name: name.value.trim(), permissions: perms }); toast(t('staff.created')); dlg.close(); go('/staff/' + s.id); } catch (e) { if (e.details && e.details.field === 'phone') fp.setError(e.message); else { err.hidden = false; err.textContent = errMsg(e); } }
  }) }, t('staff.create'));
  const dlg = openDialog({ title: t('staff.create'), lead: t('staff.create_lead'), size: 'xl', body: h('div', { class: 'stack' }, h('div', { class: 'form-grid' }, fp, fn), h('h3', null, t('staff.start_from')), presetRow, banner(t('staff.zero_warning'), 'warn', 'warning'), matrix, err), actions: [h('button', { class: 'btn glass-btn', type: 'button', onclick: () => dlg.close() }, t('common.cancel')), save] });
}

async function detail(ctx) {
  const id = ctx.params.a; const root = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } }); ctx.el.append(root);
  async function draw() {
    await loadInto(root, async () => { const r = await get('/admin/staff', { page_size: 100 }); const s = r.data.find((x) => x.id === id); if (!s) { const e = new Error(t('staff.not_found')); e.status = 404; throw e; } return s; }, (s) => {
      const wrap = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } });
      const acts = [badge(s.status), s.status === 'active' ? h('button', { class: 'btn danger', type: 'button', 'data-testid': 'suspend-staff', onclick: () => toggle(s, 'suspend') }, icon('lock', 'sm'), t('staff.suspend')) : h('button', { class: 'btn primary', type: 'button', 'data-testid': 'reactivate-staff', onclick: () => toggle(s, 'reactivate') }, icon('check', 'sm white'), t('staff.reactivate'))];
      wrap.append(pageHead({ crumbs: [{ href: '#/staff', label: t('staff.title') }, { label: s.full_name }], title: s.full_name, sub: s.phone, actions: acts }));
      if (s.legacy_full_admin) wrap.append(banner(t('staff.legacy_note'), 'warn', 'warning'));
      const matrix = permMatrix(s.explicit_permissions, { editable: true }); const err = h('div', { class: 'banner bad', role: 'alert', hidden: true });
      const presets = h('div', { class: 'preset-row' }, Object.keys(PRESETS).map((k) => h('button', { class: 'preset', type: 'button', onclick: () => matrix.set(PRESETS[k]) }, t('preset.' + k), h('small', null, t('perm.count', { n: fmtNum(PRESETS[k].length), total: fmtNum(ALL_PERMS.length) })))));
      const save = h('button', { class: 'btn primary', type: 'button', 'data-testid': 'save-permissions', onclick: () => busy(save, async () => { const perms = matrix.get(); err.hidden = true; if (!perms.length) { err.hidden = false; err.textContent = t('staff.need_one'); return; } const r = await confirmDialog({ title: t('staff.confirm_perms'), message: t('staff.confirm_perms_text', { n: fmtNum(perms.length) }), confirmLabel: t('common.save'), onConfirm: () => patch('/admin/staff/' + id + '/permissions', { permissions: perms }) }); if (r.ok) { toast(t('staff.perms_saved')); draw(); } }) }, t('staff.save_perms'));
      wrap.append(h('div', { class: 'grid g-main-r' }, h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('users.profile'))), h('div', { class: 'row', style: { marginBottom: '14px' } }, avatar(s.full_name, 'lg')), kv([[t('users.col_name'), s.full_name], [t('users.col_phone'), h('span', { class: 'ltr' }, s.phone)], [t('common.status'), badge(s.status)], [t('staff.access'), s.legacy_full_admin ? t('staff.legacy_badge') : t('perm.count', { n: fmtNum(s.explicit_permissions.length), total: fmtNum(ALL_PERMS.length) })], [t('users.col_joined'), fmtDateTime(s.created_at)], [t('users.id'), h('code', null, s.id)]])),
        h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('staff.permissions')), h('p', { class: 'card-sub' }, t('staff.permissions_sub')))), h('h3', { style: { marginBottom: '8px' } }, t('staff.start_from')), presets, h('div', { style: { marginTop: '16px' } }, matrix), err, h('div', { class: 'form-actions' }, save))));
      const act = h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('staff.tab_activity'))), h('div', { id: 'staff-act' })); wrap.append(act); activity(act.querySelector('#staff-act'), id);
      return wrap;
    }, { skeleton: h('div', { class: 'stack' }, skeletonBlock(160), skeletonBlock(400)) });
  }
  async function toggle(s, what) { const r = await confirmDialog({ title: t('staff.' + what + '_title'), message: t('staff.' + what + '_text', { name: s.full_name }), danger: what === 'suspend', confirmLabel: t('staff.' + what), onConfirm: () => patch('/admin/staff/' + s.id + '/' + what, {}) }); if (r.ok) { toast(t('staff.' + what + '_ok')); draw(); } }
  draw();
}

function roles(body) {
  body.append(banner(t('staff.roles_note'), '', 'info'), h('div', { class: 'grid g3' }, Object.entries(PRESETS).map(([k, perms]) => h('section', { class: 'glass card', 'data-preset-card': k }, h('div', { class: 'card-head' }, h('h2', null, iconTile('roles'), t('preset.' + k))), h('p', { class: 'muted' }, t('preset_d.' + k)), h('div', { class: 'row', style: { margin: '12px 0' } }, h('span', { class: 'chip' }, t('perm.count', { n: fmtNum(perms.length), total: fmtNum(ALL_PERMS.length) }))), h('button', { class: 'btn glass-btn sm', type: 'button', onclick: () => createDialog(k) }, t('staff.create_from_preset'))))));
}
function matrixRef(body) {
  const roles = ['full_admin', 'operations', 'finance_officer', 'support_agent', 'driver_verifier', 'pricing_manager', 'safety_officer', 'auditor'];
  const catPerms = (c) => [...(c.view || []), ...(c.manage || []), ...(c.approve || []), ...(c.cancel || []), ...(c.other || [])];
  const cell = (role, c) => { const have = catPerms(c).filter((x) => PRESETS[role].includes(x)).length; const all = catPerms(c).length; const full = have === all; return h('td', { class: 'rc', 'data-state': full ? 'full' : have ? 'part' : 'none' }, full ? icon('check_circle', 'sm fill on') : have ? icon('check_circle', 'sm part') : icon('radio_button_unchecked', 'sm off'), h('span', { class: 'sr-only' }, full ? t('common.yes') : have ? t('perm.partial') : t('common.no'))); };
  const caps = h('section', { class: 'glass card', 'data-testid': 'role-caps' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('perm.role_caps')), h('p', { class: 'card-sub' }, t('perm.role_caps_sub')))),
    h('div', { class: 'table-wrap' }, h('table', { class: 'tbl role-caps' }, h('thead', null, h('tr', null, h('th', { scope: 'col' }, t('perm.category')), roles.map((r) => h('th', { scope: 'col', class: 'rc' }, t('preset.' + r))))),
      h('tbody', null, CATEGORIES.map((c) => h('tr', null, h('td', null, t('permcat.' + c.id)), roles.map((r) => cell(r, c))))))),
    h('p', { class: 'card-sub', style: { marginTop: '10px' } }, t('perm.role_caps_note')));
  body.append(banner(t('staff.matrix_note'), '', 'info'), caps, h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('perm.matrix'))), permMatrix(ALL_PERMS, { editable: false }), h('p', { class: 'card-sub', style: { marginTop: '10px' } }, t('staff.staff_manage_note'))));
}

/** A53 activity log: audit entries; filtered by staff id when given. */
export async function activity(el, staffId) {
  const dl = dataList({
    columns: [{ label: t('common.date'), render: (a) => fmtDateTime(a.created_at) }, { label: t('audit.action'), render: (a) => h('code', null, a.action) }, { label: t('audit.target'), render: (a) => (a.target_type || '-') + (a.target_id ? ' · ' + String(a.target_id).slice(0, 8) : '') }, { label: t('audit.details'), render: (a) => h('span', { class: 'muted', style: { fontSize: '12px' } }, a.details ? JSON.stringify(a.details).slice(0, 90) : '-') }],
    load: async (page, size) => { const r = await get('/admin/audit', { page, page_size: size, admin_user_id: staffId || undefined }); return r; }, label: t('staff.tab_activity'), pageSize: staffId ? 10 : 20,
    empty: stateView('empty', { compact: true, title: t('audit.empty'), text: t('audit.empty_text') }),
  });
  el.append(staffId ? dl.el : h('section', { class: 'glass card' }, dl.el)); dl.reload(1);
}
