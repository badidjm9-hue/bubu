/* A08 Users list · A09 User details · A10 Edit user · A11 Account status · support tickets (legacy parity) */
import { h, icon, iconTile, pageHead, tabs, dataList, table, badge, person, kv, stateView, loadInto, field, select, debounce, toast, errMsg, confirmDialog, busy, banner, openDialog, skeletonBlock, avatar } from '../ui.js';
import { t, fmtDate, fmtDateTime, fmtNum, enumLabel, fmtRel } from '../i18n.js';
import { get, patch, post } from '../api.js';
import { can, isSuper, state, feature } from '../state.js';
import { go, setQuery } from '../router.js';

const ROLES = ['rider', 'driver', 'courier', 'admin', 'super_admin'];
export default async function (ctx) {
  if (ctx.params.a) return detail(ctx);
  const tab = ctx.query.tab || (can('users.view') ? 'users' : 'tickets');
  const items = []; if (can('users.view')) items.push({ id: 'users', label: t('users.tab_users'), icon: 'users' }); if (can('tickets.view')) items.push({ id: 'tickets', label: t('users.tab_tickets'), icon: 'support' });
  if (can('users.view') && feature('tester_mode')) items.push({ id: 'testers', label: t('users.tab_testers'), icon: 'profile' });
  if (can('users.manage')) items.push({ id: 'data-requests', label: t('users.tab_data_requests'), icon: 'privacy' });
  const body = h('div', { class: 'stack' });
  ctx.el.append(pageHead({ title: t('users.title'), sub: t('users.sub') }), items.length > 1 ? tabs(items, tab, (id) => setQuery({ tab: id }), t('users.title')) : null, body);
  if (tab === 'tickets') return tickets(body); if (tab === 'testers') return testers(body); if (tab === 'data-requests') return dataRequests(body); return list(body);
}

function list(body) {
  let q = '', role = '';
  const dl = dataList({
    columns: [
      { label: t('users.col_name'), render: (u) => person(u.full_name, u.email || null) },
      { label: t('users.col_phone'), render: (u) => h('span', { class: 'ltr num' }, u.phone) },
      { label: t('users.col_role'), render: (u) => badge(u.role, t('role.' + u.role), u.role === 'super_admin' || u.role === 'admin' ? '' : 'neutral') },
      { label: t('users.col_rating'), render: (u) => (u.ratings_count ? h('span', { class: 'num' }, fmtNum(u.average_rating, { maximumFractionDigits: 1 }) + ' ★ (' + fmtNum(u.ratings_count) + ')') : h('span', { class: 'dash' }, '-')) },
      { label: t('common.status'), render: (u) => badge(u.status) },
      { label: t('users.col_joined'), render: (u) => fmtDate(u.created_at) },
    ],
    load: async (page, size) => { const r = await get('/admin/users', { page, page_size: size, q, role }); return r; },
    onRow: (u) => go('/users/' + u.id), label: t('users.title'),
    empty: stateView('empty', { title: t('users.empty_title'), text: t('users.empty_text') }),
  });
  const search = h('input', { class: 'input', type: 'search', placeholder: t('users.search'), 'aria-label': t('users.search'), 'data-testid': 'user-search', oninput: debounce((e) => { q = e.target.value.trim(); dl.reload(1); }) });
  const roleSel = select([['', t('users.all_roles')], ...ROLES.map((r) => [r, t('role.' + r)])], '', { 'aria-label': t('users.col_role'), onchange: (e) => { role = e.target.value; dl.reload(1); } });
  body.append(h('section', { class: 'glass card' }, h('div', { class: 'toolbar' }, h('div', { class: 'grow' }, search), roleSel, h('button', { class: 'btn glass-btn', type: 'button', onclick: () => dl.reload() }, icon('history', 'sm'), t('common.refresh'))), dl.el));
  dl.reload(1);
}

async function detail(ctx) {
  const id = ctx.params.a; const root = h('div', { class: 'stack' }); ctx.el.append(root);
  async function draw() {
    await loadInto(root, () => get('/admin/users/' + id), (u) => {
      const wrap = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } });
      const isStaff = u.role === 'admin' || u.role === 'super_admin';
      const mayStatus = can('users.manage') && !(isStaff && !isSuper());
      const actions = [];
      if (mayStatus) {
        if (u.status === 'active') actions.push(h('button', { class: 'btn danger', type: 'button', 'data-testid': 'suspend-user', onclick: () => setStatus(u, 'suspended') }, icon('lock', 'sm'), t('users.suspend')), h('button', { class: 'btn danger', type: 'button', onclick: () => setStatus(u, 'banned') }, icon('reject', 'sm'), t('users.ban')));
        else actions.push(h('button', { class: 'btn primary', type: 'button', 'data-testid': 'activate-user', onclick: () => setStatus(u, 'active') }, icon('check', 'sm white'), t('users.activate')));
      }
      wrap.append(pageHead({ crumbs: [{ href: '#/users', label: t('users.title') }, { label: u.full_name }], title: u.full_name, sub: u.phone, actions: [badge(u.status), ...actions] }));
      const info = h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('users.profile'))),
        h('div', { class: 'row', style: { marginBottom: '16px' } }, avatar(u.full_name, 'lg'), h('div', null, h('div', { style: { fontWeight: 800, fontSize: '20px' } }, u.full_name), badge(u.role, t('role.' + u.role), 'neutral'))),
        kv([[t('users.col_phone'), h('span', { class: 'ltr' }, u.phone)], [t('users.email'), u.email], [t('users.language'), (u.language || '').toUpperCase()], [t('users.col_rating'), u.ratings_count ? fmtNum(u.average_rating, { maximumFractionDigits: 1 }) + ' ★ (' + fmtNum(u.ratings_count) + ')' : '-'], [t('users.notifications'), u.notifications_enabled ? t('common.yes') : t('common.no')], [t('users.col_joined'), fmtDateTime(u.created_at)], [t('users.updated'), fmtDateTime(u.updated_at)], [t('users.id'), h('code', null, u.id)]]));
      const edit = editCard(u, mayStatus);
      wrap.append(h('div', { class: 'grid g2' }, info, edit));
      if (isStaff) wrap.append(h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('users.permissions'))), h('div', { class: 'row' }, (u.permissions || []).map((p) => h('span', { class: 'chip' }, p))), isSuper() ? h('p', { style: { marginTop: '12px' } }, h('a', { href: '#/staff/' + u.id }, t('users.manage_in_staff'))) : null));
      if (u.role === 'driver' || u.role === 'courier') { const dbox = h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('users.driver_profile')))); wrap.append(dbox); driverLink(dbox, u); }
      wrap.append(banner(t('users.no_history_note')));
      return wrap;
    }, { skeleton: skeletonBlock(360) });
  }
  async function driverLink(box, u) {
    if (!can('drivers.view')) { box.append(h('p', { class: 'muted' }, t('state.forbidden_text'))); return; }
    try { const r = await get('/admin/drivers', { page_size: 100 }); const d = r.data.find((x) => x.user_id === u.id); box.append(d ? h('a', { class: 'btn primary', href: '#/drivers/' + d.id }, icon('drivers', 'sm white'), t('users.open_driver')) : h('p', { class: 'muted' }, t('users.no_driver_profile'))); } catch (e) { box.append(h('p', { class: 'muted' }, errMsg(e))); }
  }
  function editCard(u, may) {
    const status = select(['active', 'suspended', 'banned'].map((s) => [s, enumLabel('status', s)]), u.status, { id: 'eu-status', disabled: !may, 'data-field': 'status' });
    const roleSel = select(ROLES.map((r) => [r, t('role.' + r)]), u.role, { id: 'eu-role', disabled: !isSuper() || !can('users.manage'), 'data-field': 'role' });
    const save = h('button', { class: 'btn primary', type: 'button', 'data-testid': 'save-user', disabled: !may, onclick: () => saveEdit(u, status, roleSel, save) }, t('common.save'));
    return h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('users.edit'))),
      banner(t('users.edit_note'), '', 'info'), h('div', { class: 'form-grid', style: { marginTop: '14px' } },
        field(t('users.col_name'), h('input', { class: 'input', value: u.full_name, disabled: true })), field(t('users.col_phone'), h('input', { class: 'input', value: u.phone, disabled: true, dir: 'ltr' })),
        field(t('common.status'), status, { hint: may ? null : t('users.status_denied') }), field(t('users.col_role'), roleSel, { hint: isSuper() ? t('users.role_hint') : t('users.role_denied') })),
      h('div', { class: 'form-actions' }, save));
  }
  async function saveEdit(u, statusEl, roleEl, btn) {
    const body = {}; if (statusEl.value !== u.status) body.status = statusEl.value; if (roleEl.value !== u.role) body.role = roleEl.value;
    if (!Object.keys(body).length) { toast(t('common.no_changes')); return; }
    const r = await confirmDialog({ title: t('users.confirm_edit'), message: Object.entries(body).map(([k, v]) => (k === 'role' ? t('users.col_role') + ': ' + t('role.' + u.role) + ' → ' + t('role.' + v) : t('common.status') + ': ' + enumLabel('status', u.status) + ' → ' + enumLabel('status', v))).join(' · '), confirmLabel: t('common.save'), onConfirm: () => patch('/admin/users/' + u.id, body) });
    if (r.ok) { toast(t('users.saved')); draw(); }
  }
  async function setStatus(u, status) {
    const r = await confirmDialog({ title: t('users.confirm_' + status), message: t('users.confirm_' + status + '_text', { name: u.full_name }), confirmLabel: t('users.' + (status === 'active' ? 'activate' : status === 'banned' ? 'ban' : 'suspend')), danger: status !== 'active', onConfirm: () => patch('/admin/users/' + u.id, { status }) });
    if (r.ok) { toast(t('users.saved')); draw(); }
  }
  draw();
}

/* ---------- support tickets (legacy admin parity) ---------- */
function tickets(body) {
  let status = '';
  const dl = dataList({
    columns: [
      { label: t('tickets.subject'), render: (x) => h('div', null, h('div', { style: { fontWeight: 700 } }, x.subject), h('div', { class: 'sub muted' }, x.category)) },
      { label: t('common.status'), render: (x) => badge(x.status) }, { label: t('tickets.messages'), render: (x) => fmtNum(x.messages.length) }, { label: t('common.updated'), render: (x) => fmtRel(x.updated_at) },
    ],
    load: (page, size) => get('/admin/support-tickets', { page, page_size: size, status }), onRow: (x) => openTicket(x, () => dl.reload()), label: t('users.tab_tickets'),
    empty: stateView('empty', { title: t('tickets.empty'), text: t('tickets.empty_text') }),
  });
  const sel = select([['', t('common.all')], ...['open', 'in_progress', 'resolved', 'closed'].map((s) => [s, enumLabel('status', s)])], '', { 'aria-label': t('common.status'), onchange: (e) => { status = e.target.value; dl.reload(1); } });
  body.append(h('section', { class: 'glass card' }, h('div', { class: 'toolbar' }, sel), dl.el)); dl.reload(1);
}
function openTicket(x, done) {
  const msgs = h('ul', { class: 'timeline' }, x.messages.map((m) => h('li', null, h('span', { class: 'dot ' + (m.author === 'admin' ? 'ok' : '') }), h('div', null, h('div', { class: 't-title' }, m.author === 'admin' ? t('tickets.admin') : t('tickets.user')), h('div', null, m.message), h('div', { class: 't-sub' }, fmtDateTime(m.created_at))))));
  const msg = h('textarea', { class: 'textarea', maxlength: 5000, id: 'tk-msg' }); const st = select(['in_progress', 'resolved', 'closed', 'open'].map((s) => [s, enumLabel('status', s)]), 'in_progress', { id: 'tk-status' });
  const may = can('tickets.manage'); const err = h('div', { class: 'field-err', role: 'alert', hidden: true });
  const send = h('button', { class: 'btn primary', type: 'button', disabled: !may, 'data-testid': 'ticket-reply', onclick: () => busy(send, async () => { if (!msg.value.trim()) { err.hidden = false; err.textContent = t('val.required'); return; } try { await post('/admin/support-tickets/' + x.id + '/reply', { message: msg.value.trim(), new_status: st.value }); toast(t('tickets.sent')); d.close(); done(); } catch (e) { err.hidden = false; err.textContent = errMsg(e); } }) }, t('tickets.reply'));
  const d = openDialog({ title: x.subject, lead: x.category + ' · ' + enumLabel('status', x.status), size: 'wide', body: h('div', { class: 'stack' }, msgs, may ? h('div', { class: 'form-grid' }, field(t('tickets.reply_msg'), msg), field(t('tickets.set_status'), st)) : banner(t('state.forbidden_text'), 'warn', 'lock'), err), actions: [h('button', { class: 'btn glass-btn', type: 'button', onclick: () => d.close() }, t('common.close')), send] });
}

/* ---------- tester accounts (GET/POST /admin/testers*; users.view to list, super_admin to seed/purge). Fictional pre-launch TEST DATA. ---------- */
function testers(body) {
  const sup = isSuper();
  function draw() {
    loadInto(body, () => get('/admin/testers'), (r) => {
      const wrap = h('div', { class: 'stack' });
      wrap.append(banner(t('testers.banner'), 'warn', 'warning'));
      const head = h('div', { class: 'toolbar' },
        h('span', { class: 'badge ' + (r.tester_mode ? 'ok' : 'neutral'), 'data-testid': 'tester-mode' }, t(r.tester_mode ? 'testers.mode_on' : 'testers.mode_off')),
        h('div', { class: 'grow' }),
        sup ? h('button', { class: 'btn glass-btn', type: 'button', 'data-testid': 'seed-testers', disabled: !r.tester_mode, title: r.tester_mode ? null : t('testers.mode_off_note'), onclick: () => seed() }, icon('add', 'sm'), t('testers.seed')) : null,
        sup ? h('button', { class: 'btn danger', type: 'button', 'data-testid': 'purge-testers', disabled: !(r.data || []).length, onclick: () => purge() }, icon('trash', 'sm'), t('testers.purge')) : null);
      const rows = r.data || [];
      const content = rows.length ? table([
        { label: t('users.col_name'), render: (u) => h('div', { class: 'row', style: { gap: '8px' } }, h('span', { class: 'badge bad', 'data-testid': 'test-tag' }, t('testers.tag')), person(u.full_name, u.phone)) },
        { label: t('users.col_role'), render: (u) => badge(u.role, t('role.' + u.role), 'neutral') },
        { label: t('drivers.gender'), render: (u) => (u.gender ? enumLabel('gender', u.gender) : t('drivers.gender_unset')) },
        { label: t('common.status'), render: (u) => badge(u.status) },
        { label: t('users.col_joined'), render: (u) => fmtDate(u.created_at) },
      ], rows, { label: t('users.tab_testers') }) : stateView('empty', { title: t('testers.empty'), text: sup ? t('testers.empty_text') : t('testers.empty_text_ro') });
      if (!r.tester_mode) wrap.append(banner(t('testers.mode_off_note'), '', 'info'));
      wrap.append(h('section', { class: 'glass card', 'data-testid': 'testers' }, head, content));
      return wrap;
    }, { skeleton: skeletonBlock(300) });
  }
  async function seed() { const r = await confirmDialog({ title: t('testers.seed'), message: t('testers.seed_text'), confirmLabel: t('testers.seed'), onConfirm: () => post('/admin/testers/seed', {}) }); if (r.ok) { toast(t('testers.seeded_ok')); draw(); } }
  async function purge() { let res = null; const r = await confirmDialog({ title: t('testers.purge_title'), message: t('testers.purge_text'), danger: true, confirmLabel: t('testers.purge'), onConfirm: async () => { res = await post('/admin/testers/purge', {}); } }); if (r.ok) { toast(t('testers.purged_ok', { purged: fmtNum((res && res.purged) ?? 0), anon: fmtNum((res && res.anonymised) ?? 0) })); draw(); } }
  draw();
}

/* ---------- privacy data requests (GET /admin/data-requests, complete; users.manage). Access + deletion requests. ---------- */
function dataRequests(body) {
  let status = '';
  const dl = dataList({
    columns: [
      { label: t('dreq.col_kind'), render: (x) => h('span', { class: 'chip' }, t(x.kind === 'deletion' ? 'dreq.kind_deletion' : 'dreq.kind_export')) },
      { label: t('dreq.col_user'), render: (x) => h('span', { class: 'id' }, String(x.user_id || '-').slice(0, 8)) },
      { label: t('common.status'), render: (x) => badge(x.status) },
      { label: t('dreq.col_note'), render: (x) => h('span', { class: 'muted', style: { fontSize: '12px' } }, x.note || '-') },
      { label: t('common.date'), render: (x) => fmtDateTime(x.created_at) },
      { label: '', mobileLabel: false, render: (x) => (x.status === 'pending' ? h('button', { class: 'btn primary sm', type: 'button', 'data-testid': 'complete-dreq', onclick: () => complete(x) }, t('dreq.complete')) : h('span', { class: 'dash' }, '-')) },
    ],
    load: (page, size) => get('/admin/data-requests', { page, page_size: size, status }), label: t('users.tab_data_requests'),
    empty: stateView('empty', { title: t('dreq.empty'), text: t('dreq.empty_text') }),
  });
  async function complete(x) { const r = await confirmDialog({ title: t('dreq.complete_title'), message: t(x.kind === 'deletion' ? 'dreq.complete_deletion_text' : 'dreq.complete_export_text'), danger: x.kind === 'deletion', confirmLabel: t('dreq.complete'), onConfirm: () => post('/admin/data-requests/' + x.id + '/complete', {}) }); if (r.ok) { toast(t('dreq.completed_ok')); dl.reload(); } }
  const sel = select([['', t('common.all')], ...['pending', 'completed'].map((s) => [s, enumLabel('status', s)])], '', { 'aria-label': t('common.status'), onchange: (e) => { status = e.target.value; dl.reload(1); } });
  body.append(banner(t('dreq.banner'), '', 'privacy'), h('section', { class: 'glass card' }, h('div', { class: 'toolbar' }, sel), dl.el)); dl.reload(1);
}
