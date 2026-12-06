/* A54 General · A55 Notifications · A56 Language · A57 Admin profile · A58 Security · A59 Audit logs · A60 Help */
import { h, icon, iconTile, pageHead, tabs, dataList, badge, person, kv, stateView, loadInto, field, select, toast, errMsg, confirmDialog, busy, banner, kpi, skeletonBlock, openDialog, avatar, debounce, clear } from '../ui.js';
import { t, fmtDateTime, fmtNum, enumLabel, fmtRel, setLang, currentLang, LANGS } from '../i18n.js';
import { get, patch, post, api, getSession, setSession } from '../api.js';
import { can, state, setUser } from '../state.js';
import { setQuery } from '../router.js';
import { rerender } from '../main.js';

export default async function (ctx) {
  const items = []; if (can('config.view')) items.push({ id: 'general', label: t('settings.tab_general'), icon: 'configuration' });
  items.push({ id: 'notifications', label: t('settings.tab_notifications'), icon: 'notifications_admin' }, { id: 'language', label: t('settings.tab_language'), icon: 'language' }, { id: 'profile', label: t('settings.tab_profile'), icon: 'profile' }, { id: 'security', label: t('settings.tab_security'), icon: 'security' });
  if (can('audit.view')) items.push({ id: 'audit', label: t('settings.tab_audit'), icon: 'audit_log' }); items.push({ id: 'help', label: t('settings.tab_help'), icon: 'info' });
  const tab = ctx.params.a || ctx.query.tab || items[0].id; const body = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } });
  const nav = h('div', { 'data-testid': 'settings-tabs' }, tabs(items, tab, (id) => { location.hash = '#/settings/' + id; }, t('settings.title')));
  ctx.el.append(pageHead({ title: t('settings.title'), sub: t('settings.sub') }), nav, body);
  const m = { general, notifications, language, profile, security, audit, help }; if (!items.find((i) => i.id === tab)) { body.append(stateView('forbidden', { text: t('state.forbidden_nav') })); return; } await m[tab](body, ctx);
}

async function general(body) {
  await loadInto(body, async () => { const [cfg, health] = await Promise.all([get('/admin/config'), fetch('/health').then((r) => r.json()).catch(() => null)]); return { cfg, health }; }, ({ cfg, health }) => {
    const may = can('config.edit'); const cities = h('input', { class: 'input', value: (cfg.service_cities || []).join(', '), disabled: !may, 'data-field': 'service_cities' }); const phone = h('input', { class: 'input', value: cfg.support_phone || '', disabled: !may, dir: 'ltr', 'data-field': 'support_phone' });
    const save = h('button', { class: 'btn primary', type: 'button', 'data-testid': 'save-general', disabled: !may, onclick: () => busy(save, async () => { try { await patch('/admin/config', { service_cities: cities.value.split(',').map((x) => x.trim()).filter(Boolean), support_phone: phone.value.trim() }); toast(t('common.saved')); } catch (e) { toast(errMsg(e), 'bad'); } }) }, t('common.save'));
    const days = h('input', { class: 'input', type: 'number', min: 1, value: 180, style: { width: '120px' }, 'data-field': 'max_age_days' }); const clean = h('button', { class: 'btn glass-btn', type: 'button', 'data-testid': 'cleanup-push', disabled: !may, onclick: async () => { const r = await confirmDialog({ title: t('settings.cleanup_title'), message: t('settings.cleanup_text', { n: days.value }), confirmLabel: t('settings.cleanup'), onConfirm: async () => { const res = await post('/admin/push-devices/cleanup', { max_age_days: Number(days.value) }); toast(t('settings.cleanup_done', { n: fmtNum(res.deleted ?? res.removed ?? 0) })); } }); void r; } }, icon('trash', 'sm'), t('settings.cleanup'));
    const prov = health ? Object.entries(health.providers || {}).map(([k, v]) => [t('settings.prov_' + k), v.provider + (v.configured ? ' · ' + t('settings.configured') : ' · ' + t('settings.not_configured'))]) : [];
    if (health && health.storage) prov.push([t('settings.prov_storage'), health.storage.provider + (health.storage.configured ? ' · ' + t('settings.configured') : ' · ' + t('settings.not_configured'))]);
    return h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } }, h('div', { class: 'grid g2' },
      h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('settings.general'))), may ? null : banner(t('settings.config_denied'), 'warn', 'lock'), h('div', { class: 'stack', style: { marginTop: '10px' } }, field(t('settings.cities'), cities, { hint: t('settings.cities_hint') }), field(t('settings.support_phone'), phone)), h('div', { class: 'form-actions' }, save)),
      h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('settings.platform'))), prov.length ? kv(prov) : h('p', { class: 'muted' }, t('state.unavail_text')), h('p', { class: 'card-sub', style: { marginTop: '10px' } }, t('settings.platform_note')))),
      h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('settings.maintenance')), h('p', { class: 'card-sub' }, t('settings.cleanup_sub')))), h('div', { class: 'row' }, field(t('settings.max_age'), days), clean)),
      capabilitiesCard());
  });
}

/* Read-only live-feature flags (GET /config/capabilities, loaded at boot) + privacy policy link. */
function capabilitiesCard() {
  const caps = state.caps || { features: {} };
  const feats = Object.entries(caps.features || {}).sort((a, b) => a[0].localeCompare(b[0]));
  const chip = (k, v) => h('div', { class: 'row spread', style: { padding: '4px 0', gap: '10px' } },
    h('span', { class: 'ltr', style: { fontSize: '13px' } }, k),
    typeof v === 'boolean' ? h('span', { class: 'badge ' + (v ? 'ok' : 'neutral'), 'data-cap': k }, t(v ? 'settings.cap_on' : 'settings.cap_off')) : h('span', { class: 'chip', 'data-cap': k }, String(v)));
  const ver = caps.privacy_policy_version;
  return h('section', { class: 'glass card', 'data-testid': 'capabilities' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('settings.capabilities')), h('p', { class: 'card-sub' }, t('settings.capabilities_sub')))),
    feats.length ? h('div', { class: 'grid g2', style: { gap: '2px 24px' } }, feats.map(([k, v]) => chip(k, v))) : h('p', { class: 'muted' }, t('state.unavail_text')),
    h('div', { class: 'card-head', style: { marginTop: '14px', borderTop: '1px solid var(--bubu-glass-border)', paddingTop: '12px' } }, h('div', null, h('h2', { style: { fontSize: '16px' } }, icon('privacy', 'sm'), ' ', t('settings.privacy')), ver ? h('p', { class: 'card-sub', 'data-testid': 'privacy-version' }, t('settings.privacy_version', { v: ver }) + (caps.privacy_policy_status ? ' · ' + caps.privacy_policy_status : '')) : null)),
    h('div', { class: 'row', style: { gap: '10px', marginTop: '6px' } }, h('a', { class: 'btn glass-btn sm', 'data-testid': 'privacy-link', href: '/privacy?lang=' + currentLang(), target: '_blank', rel: 'noopener noreferrer' }, icon('export', 'sm'), t('settings.privacy_view')), h('a', { class: 'btn glass-btn sm', href: '/terms?lang=' + currentLang(), target: '_blank', rel: 'noopener noreferrer' }, icon('export', 'sm'), t('settings.terms_view'))));
}

async function notifications(body) {
  const me = state.user; const sw = h('input', { type: 'checkbox', checked: !!me.notifications_enabled, 'aria-label': t('settings.notif_account'), 'data-testid': 'notif-toggle', onchange: async (e) => { try { const u = await patch('/users/me', { notifications_enabled: e.target.checked }); setUser(u); toast(t('common.saved')); } catch (er) { e.target.checked = !e.target.checked; toast(errMsg(er), 'bad'); } } });
  body.append(h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('settings.tab_notifications'))), h('div', { class: 'row spread', style: { padding: '8px 0' } }, h('div', null, h('strong', null, t('settings.notif_account')), h('div', { class: 'card-sub' }, t('settings.notif_account_sub'))), h('span', { class: 'switch' }, sw, h('span', { class: 'track' })))),
    h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('settings.notif_rules'))), stateView('unavailable', { compact: true, title: t('settings.notif_unavail_title'), text: t('settings.notif_unavail_text') })));
}
async function language(body) {
  body.append(h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('settings.tab_language')), h('p', { class: 'card-sub' }, t('settings.language_sub')))),
    h('div', { class: 'grid g3', role: 'radiogroup', 'aria-label': t('settings.tab_language') }, LANGS.map((l) => h('button', { class: 'glass card tight', type: 'button', role: 'radio', 'aria-checked': l === currentLang() ? 'true' : 'false', lang: l, 'data-lang-option': l, style: { textAlign: 'start', border: l === currentLang() ? '2px solid var(--bubu-blue)' : '1px solid var(--bubu-glass-border)', cursor: 'pointer' }, onclick: async () => { await setLang(l); try { await patch('/users/me', { language: l }); } catch (_) { /* local only */ } location.reload(); } }, h('div', { style: { fontWeight: 800, fontSize: '20px' } }, t('lang.' + l)), h('div', { class: 'muted' }, t('lang.' + l + '_sub')))))));
  body.append(banner(t('settings.rtl_note'), '', 'info'));
}
async function profile(body) {
  await loadInto(body, () => get('/users/me'), (u) => {
    const name = h('input', { class: 'input', value: u.full_name, maxlength: 100, 'data-field': 'full_name' }); const fw = field(t('staff.full_name'), name);
    const save = h('button', { class: 'btn primary', type: 'button', 'data-testid': 'save-profile', onclick: () => busy(save, async () => { fw.setError(''); if (name.value.trim().length < 2) { fw.setError(t('val.name')); return; } try { const r = await patch('/users/me', { full_name: name.value.trim() }); setUser(r); toast(t('common.saved')); rerender(); } catch (e) { fw.setError(errMsg(e)); } }) }, t('common.save'));
    return h('div', { class: 'grid g2' }, h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('settings.tab_profile'))), h('div', { class: 'row', style: { marginBottom: '16px' } }, avatar(u.full_name, 'lg'), h('div', null, h('div', { style: { fontWeight: 800, fontSize: '20px' } }, u.full_name), badge(u.role, t('role.' + u.role), 'neutral'))), h('div', { class: 'stack' }, fw, field(t('login.phone'), h('input', { class: 'input', value: u.phone, disabled: true, dir: 'ltr' }), { hint: t('settings.phone_fixed') })), h('div', { class: 'form-actions' }, save)),
      h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('users.permissions'))), u.role === 'super_admin' ? banner(t('settings.super_note'), '', 'shield') : null, h('div', { class: 'row', style: { marginTop: '12px' } }, (u.permissions || []).map((p) => h('span', { class: 'chip' }, p))), kv([[t('users.col_joined'), fmtDateTime(u.created_at)]])));
  });
}
function jwtExp() { try { const s = getSession(); const p = JSON.parse(atob(s.access_token.split('.')[0].replace(/-/g, '+').replace(/_/g, '/'))); return p.exp ? new Date(p.exp * 1000).toISOString() : null; } catch (_) { return null; } }
async function security(body) {
  const u = state.user;
  const out = async (all) => { const r = await confirmDialog({ title: t(all ? 'security.all_title' : 'security.out_title'), message: t(all ? 'security.all_text' : 'security.out_text'), confirmLabel: t('auth.logout'), danger: all, onConfirm: async () => { await api('POST', '/auth/logout', { body: { refresh_token: getSession().refresh_token, all_devices: all || undefined } }); } }); if (r.ok) { setSession(null); location.reload(); } };
  body.append(h('div', { class: 'grid g2' }, h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('settings.tab_security'))), kv([[t('security.method'), t('security.method_otp')], [t('security.role'), t('role.' + u.role)], [t('security.token_exp'), jwtExp() ? fmtDateTime(jwtExp()) : '-'], [t('security.perms'), fmtNum((u.permissions || []).length)]]), h('div', { class: 'form-actions', style: { justifyContent: 'flex-start' } }, h('button', { class: 'btn glass-btn', type: 'button', 'data-testid': 'logout-here', onclick: () => out(false) }, icon('logout', 'sm'), t('security.out_here')), h('button', { class: 'btn danger', type: 'button', onclick: () => out(true) }, icon('lock', 'sm'), t('security.out_all')))),
    h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('security.not_available'))), stateView('unavailable', { compact: true, title: t('security.na_title'), text: t('security.na_text') }))));
}
async function audit(body) {
  let action = '', target = '';
  const dl = dataList({
    columns: [{ label: t('common.date'), render: (a) => fmtDateTime(a.created_at) }, { label: t('audit.actor'), render: (a) => h('span', { class: 'id' }, String(a.actor_id || '-').slice(0, 8) + (a.actor_role ? ' · ' + a.actor_role : '')) }, { label: t('audit.action'), render: (a) => h('code', null, a.action) }, { label: t('audit.target'), render: (a) => (a.target_type || '-') + (a.target_id ? ' · ' + String(a.target_id).slice(0, 8) : '') }, { label: t('audit.details'), render: (a) => h('span', { class: 'muted', style: { fontSize: '12px' } }, a.details ? JSON.stringify(a.details).slice(0, 80) : '-') }],
    load: (page, size) => get('/admin/audit', { page, page_size: size, action, target_type: target }), label: t('settings.tab_audit'),
    onRow: (a) => { const d = openDialog({ title: a.action, lead: fmtDateTime(a.created_at), size: 'wide', body: h('pre', { class: 'mono', style: { whiteSpace: 'pre-wrap', overflowWrap: 'anywhere', background: 'rgba(0,103,125,0.06)', padding: '14px', borderRadius: '14px' } }, JSON.stringify(a, null, 2)), actions: [h('button', { class: 'btn glass-btn', type: 'button', onclick: () => d.close() }, t('common.close'))] }); },
    empty: stateView('empty', { title: t('audit.empty'), text: t('audit.empty_text') }),
  });
  const act = h('input', { class: 'input', type: 'search', placeholder: t('audit.filter_action'), 'aria-label': t('audit.filter_action'), 'data-testid': 'audit-action', oninput: debounce((e) => { action = e.target.value.trim(); dl.reload(1); }) });
  const tg = select([['', t('audit.all_targets')], ...['user', 'driver_profile', 'document', 'payment', 'ride', 'parcel', 'goods_delivery', 'food_order', 'platform_config', 'commission_payment', 'commission_settlement', 'support_ticket'].map((x) => [x, x])], '', { 'aria-label': t('audit.target'), onchange: (e) => { target = e.target.value; dl.reload(1); } });
  body.append(h('section', { class: 'glass card' }, h('div', { class: 'toolbar' }, h('div', { class: 'grow' }, act), tg, h('button', { class: 'btn glass-btn', type: 'button', onclick: () => dl.reload() }, icon('history', 'sm'), t('common.refresh'))), dl.el)); dl.reload(1);
}
async function help(body) {
  const topics = ['start', 'perms', 'cancel', 'commission', 'pricing', 'pin', 'legacy'];
  body.append(h('div', { class: 'grid g2' }, topics.map((k) => h('details', { class: 'glass card', open: k === 'start' }, h('summary', { style: { cursor: 'pointer', fontWeight: 800, color: 'var(--bubu-navy)' } }, t('help.' + k + '_t')), h('p', { style: { marginTop: '10px' } }, t('help.' + k + '_b'), k === 'legacy' ? [' ', h('a', { href: '/admin-legacy' }, '/admin-legacy')] : null)))));
  try { const c = can('config.view') ? await get('/admin/config') : null; body.append(h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('help.contact'))), h('p', null, c && c.support_phone ? t('help.contact_text', { p: c.support_phone }) : t('help.contact_none')))); } catch (_) { /* optional */ }
  body.append(h('footer', { class: 'legal-footer', 'data-testid': 'legal-footer', style: { textAlign: 'center', padding: '8px 0', color: 'var(--bubu-text-muted)', fontSize: '13px' } },
    h('a', { href: '/privacy?lang=' + currentLang(), target: '_blank', rel: 'noopener noreferrer' }, t('settings.privacy_view')), ' · ',
    h('a', { href: '/terms?lang=' + currentLang(), target: '_blank', rel: 'noopener noreferrer' }, t('settings.terms_view'))));
}
