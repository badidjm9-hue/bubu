/* BUBU Admin shell: boot -> login | app (sidebar, top bar, search, language, profile) + hash routing. */
import { setLang, initialLang, t, currentLang, LANGS, fmtNum } from './i18n.js';
import { h, icon, clear, toast, stateView, skeletonRows, skeletonCards, skeletonBlock, debounce } from './ui.js';
import { bootstrap, state, can, isSuper, setUser } from './state.js';
import { api, get, getSession, setSession } from './api.js';
import { route, match, go } from './router.js';
import { renderLogin } from './pages/login.js';

const root = document.getElementById('root');
const NAV = [
  { id: 'overview', icon: 'dashboard', ok: () => can('stats.view') },
  { id: 'users', icon: 'users', ok: () => can('users.view') || can('tickets.view') },
  { id: 'drivers', icon: 'drivers', ok: () => can('drivers.view') },
  { id: 'rides', icon: 'rides', ok: () => can('rides.view') || can('offline.view') },
  { id: 'deliveries', icon: 'deliveries', ok: () => can('goods.view') },
  { id: 'parcels', icon: 'parcels', ok: () => can('parcels.view') },
  { id: 'finance', icon: 'finance', ok: () => can('finance.view') || can('payments.confirm') },
  { id: 'commissions', icon: 'commissions', ok: () => can('commissions.view') },
  { id: 'pricing', icon: 'pricing', ok: () => can('config.view') },
  { id: 'staff', icon: 'staff', ok: () => isSuper() },
  { id: 'analytics', icon: 'analytics', ok: () => can('stats.view') || can('finance.view') },
  { id: 'settings', icon: 'settings', ok: () => true },
];
const loaders = {
  overview: () => import('./pages/overview.js'), users: () => import('./pages/users.js'), drivers: () => import('./pages/drivers.js'),
  rides: () => import('./pages/rides.js'), deliveries: () => import('./pages/deliveries.js'), parcels: () => import('./pages/parcels.js'),
  finance: () => import('./pages/finance.js'), commissions: () => import('./pages/commissions.js'), pricing: () => import('./pages/pricing.js'),
  staff: () => import('./pages/staff.js'), analytics: () => import('./pages/analytics.js'), settings: () => import('./pages/settings.js'),
};
const sections = Object.keys(loaders);
sections.forEach((s) => { route('/' + s, (c) => run(s, c)); route('/' + s + '/:a', (c) => run(s, c)); route('/' + s + '/:a/:b', (c) => run(s, c)); });
async function run(section, c) { const mod = await loaders[section](); return mod.default(c); }

let cleanups = []; let navBadges = {}; let badgeTimer = null; let renderToken = 0;
const cleanup = (f) => cleanups.push(f);

function wordmark(suffix = true) { return h('div', { class: 'wordmark', 'aria-label': 'BUBU Admin' }, h('span', null, h('span', { class: 'b' }, 'B'), h('span', { class: 'u' }, 'U'), h('span', { class: 'b' }, 'B'), h('span', { class: 'u' }, 'U')), suffix ? h('span', { class: 'adm' }, 'Admin') : null); }
export { wordmark };

function buildShell() {
  clear(root);
  const sidebar = h('aside', { class: 'sidebar', id: 'sidebar', 'aria-label': t('nav.main') });
  const navEl = h('nav', { class: 'nav', 'aria-label': t('nav.main') },
    NAV.filter((n) => n.ok()).map((n) => h('a', { href: '#/' + n.id, 'data-nav': n.id, onclick: () => closeNav() }, h('span', { class: 'tile' }, icon(n.icon)), h('span', { class: 'lb' }, t('nav.' + n.id)), h('span', { class: 'nb', hidden: true, 'data-badge': n.id }))));
  sidebar.append(
    h('button', { class: 'sb-close', type: 'button', 'aria-label': t('common.close'), onclick: () => closeNav() }, icon('close', 'sm')),
    h('div', { class: 'sb-brand' }, h('img', { src: 'assets/bubu-logo.webp', alt: 'BUBU' }), h('div', { class: 'bt' }, h('div', { class: 'bn' }, 'BUBU Admin'), h('div', { class: 'bs' }, t('app.tagline')))),
    navEl,
    h('div', { class: 'sb-foot' },
      h('a', { class: 'sb-user', href: '#/settings/profile', style: { color: '#fff', textDecoration: 'none' }, 'aria-label': t('settings.tab_profile') }, h('span', { class: 'avatar sm' }, (state.user.full_name || '?')[0]), h('div', null, h('div', { class: 'nm' }, state.user.full_name), h('div', { class: 'rl' }, t('role.' + state.user.role)))),
      h('button', { class: 'sb-logout', type: 'button', onclick: () => logout() }, icon('logout', 'sm'), h('span', { class: 'lb' }, t('auth.logout')))));

  // top bar
  const searchInput = h('input', { class: 'input', type: 'search', id: 'gsearch', placeholder: t('search.placeholder'), 'aria-label': t('search.placeholder'), autocomplete: 'off', role: 'combobox', 'aria-expanded': 'false', 'aria-controls': 'sresults' });
  const results = h('div', { class: 'search-results', id: 'sresults', role: 'listbox', hidden: true });
  const doSearch = debounce(async () => {
    const q = searchInput.value.trim(); clear(results);
    if (q.length < 2) { results.hidden = true; searchInput.setAttribute('aria-expanded', 'false'); return; }
    const pages = NAV.filter((n) => n.ok() && t('nav.' + n.id).toLowerCase().includes(q.toLowerCase()));
    if (pages.length) { results.append(h('div', { class: 'sr-h' }, t('search.pages'))); pages.forEach((n) => results.append(h('a', { href: '#/' + n.id, role: 'option', onclick: () => { results.hidden = true; searchInput.value = ''; } }, icon(n.icon, 'sm'), t('nav.' + n.id)))); }
    if (can('users.view')) {
      try {
        const r = await get('/admin/users', { q, page_size: 5 });
        if (r.data.length) { results.append(h('div', { class: 'sr-h' }, t('search.users'))); r.data.forEach((u) => results.append(h('a', { href: '#/users/' + u.id, role: 'option', onclick: () => { results.hidden = true; searchInput.value = ''; } }, h('span', { class: 'avatar sm' }, (u.full_name || '?')[0]), h('span', null, u.full_name, h('div', { class: 'sub' }, u.phone + ' · ' + t('role.' + u.role)))))); }
      } catch (_) { /* search is best-effort */ }
    }
    if (!results.firstChild) results.append(h('div', { class: 'sr-h' }, t('search.none')));
    results.hidden = false; searchInput.setAttribute('aria-expanded', 'true');
  }, 250);
  searchInput.addEventListener('input', doSearch);
  searchInput.addEventListener('keydown', (e) => { if (e.key === 'Escape') { results.hidden = true; } });
  document.addEventListener('click', (e) => { if (!e.target.closest('.search')) results.hidden = true; });

  const langBtns = h('div', { class: 'lang', role: 'group', 'aria-label': t('settings.language') }, LANGS.map((l) => h('button', { type: 'button', 'aria-pressed': l === currentLang() ? 'true' : 'false', 'data-lang': l, lang: l, onclick: () => switchLang(l) }, l.toUpperCase())));
  const pmenu = h('div', { class: 'menu', hidden: true, role: 'menu' },
    h('a', { href: '#/settings/profile', role: 'menuitem' }, icon('profile', 'sm'), t('settings.tab_profile')),
    h('a', { href: '#/settings/security', role: 'menuitem' }, icon('security', 'sm'), t('settings.tab_security')),
    h('a', { href: '#/settings/help', role: 'menuitem' }, icon('info', 'sm'), t('settings.tab_help')),
    h('div', { class: 'sep' }), h('button', { type: 'button', role: 'menuitem', onclick: () => logout() }, icon('logout', 'sm'), t('auth.logout')));
  const pbtn = h('button', { class: 'profile-btn', type: 'button', 'aria-haspopup': 'menu', 'aria-expanded': 'false', 'aria-label': t('nav.profile_menu'), onclick: () => { pmenu.hidden = !pmenu.hidden; pbtn.setAttribute('aria-expanded', String(!pmenu.hidden)); } }, h('span', { class: 'avatar sm' }, (state.user.full_name || '?')[0]), h('span', { class: 'nm' }, state.user.full_name));
  document.addEventListener('click', (e) => { if (!e.target.closest('.profile-wrap')) { pmenu.hidden = true; pbtn.setAttribute('aria-expanded', 'false'); } });
  const top = h('div', { class: 'topbar' },
    h('button', { class: 'icon-btn menu-btn', type: 'button', 'aria-label': t('nav.open_menu'), 'aria-controls': 'sidebar', onclick: () => openNav() }, icon('menu')),
    wordmark(), h('div', { class: 'search' }, icon('search'), searchInput, results), langBtns, h('div', { class: 'rel profile-wrap' }, pbtn, pmenu));
  const main = h('main', { class: 'main', id: 'main', tabindex: '-1' }, top, h('div', { class: 'page', id: 'page' }));
  root.append(h('div', { class: 'app' }, sidebar, main));
  document.querySelector('.skip-link').textContent = t('app.skip');
}
let navScrim = null;
function openNav() { document.getElementById('sidebar').classList.add('open'); navScrim = h('div', { class: 'scrim-nav', onclick: () => closeNav() }); document.body.append(navScrim); }
function closeNav() { const s = document.getElementById('sidebar'); if (s) s.classList.remove('open'); if (navScrim) { navScrim.remove(); navScrim = null; } }

async function switchLang(l) { await setLang(l); if (state.user) { buildShell(); refreshBadges(); render(); } else showLogin(); try { if (state.user) api('PATCH', '/users/me', { body: { language: l } }).catch(() => {}); } catch (_) { /* best effort */ } }

async function logout(silent) {
  try { if (!silent && getSession()) await api('POST', '/auth/logout', { body: { refresh_token: (getSession() || {}).refresh_token } }); } catch (_) { /* ignore */ }
  setSession(null); state.user = null; clearInterval(badgeTimer); showLogin();
}
window.addEventListener('bubu:logout', () => { if (state.user) { logout(true); setTimeout(() => toast(t('err.session'), 'bad'), 50); } });

function showLogin(initial) { cleanups.forEach((f) => { try { f(); } catch (_) { /* ignore */ } }); cleanups = []; renderLogin(root, { onSuccess: startApp, initial }); }

async function refreshBadges() {
  navBadges = {};
  try { if (can('stats.view')) { const s = await get('/admin/stats'); navBadges.drivers = s.pending_driver_approvals; navBadges.users = s.open_support_tickets; } } catch (_) { /* optional */ }
  try { if (can('commissions.view')) { const o = await get('/admin/commissions/overview'); navBadges.commissions = o.pending_payments; } } catch (_) { /* optional */ }
  document.querySelectorAll('[data-badge]').forEach((b) => { const v = navBadges[b.dataset.badge]; b.hidden = !v; b.textContent = v ? fmtNum(v) : ''; });
}
window.addEventListener('bubu:refresh-badges', refreshBadges);

function firstAllowed() { const n = NAV.find((x) => x.ok()); return n ? n.id : 'settings'; }
async function render() {
  const tok = ++renderToken;
  cleanups.forEach((f) => { try { f(); } catch (_) { /* ignore */ } }); cleanups = [];
  const page = document.getElementById('page'); if (!page) return;
  const m = match();
  if (location.hash === '' || location.hash === '#' || m.path === '/') { go('/' + firstAllowed(), {}, true); return; }
  clear(page);
  const sec = m.path.split('/')[1];
  document.querySelectorAll('.nav a').forEach((a) => { if (a.dataset.nav === sec) a.setAttribute('aria-current', 'page'); else a.removeAttribute('aria-current'); });
  const nav = NAV.find((n) => n.id === sec);
  document.title = (nav ? t('nav.' + sec) + ' · ' : '') + 'BUBU Admin';
  if (!m.route) { page.append(stateView('empty', { title: t('state.notfound_title'), text: t('state.notfound_text'), action: h('a', { class: 'btn primary', href: '#/' + firstAllowed() }, t('common.home')) })); return; }
  if (nav && !nav.ok()) { page.append(stateView('forbidden', { text: t('state.forbidden_nav') })); return; }
  try {
    const wrap = h('div', { class: 'page-content', style: { display: 'contents' } });
    page.append(wrap);
    await m.route.handler({ el: wrap, params: m.params, query: m.query, cleanup, path: m.path });
    if (tok !== renderToken) return;
    const title = document.getElementById('page-title'); if (title) document.title = title.textContent + ' · BUBU Admin';
    window.scrollTo(0, 0);
  } catch (e) { if (tok !== renderToken) return; clear(page); page.append(stateView(e.status === 403 ? 'forbidden' : 'error', { text: e.message, retry: render })); }
}
window.addEventListener('hashchange', () => { if (state.user) { closeNav(); render(); } });
export function rerender() { render(); }

async function startApp() {
  buildShell(); refreshBadges(); clearInterval(badgeTimer); badgeTimer = setInterval(refreshBadges, 60000);
  render();
}
(async function boot() {
  await setLang(initialLang());
  let u = null; let denied = false;
  try { u = await bootstrap(); if (u && u.denied) { denied = true; u = null; } } catch (e) { u = null; }
  if (u) startApp(); else showLogin(denied ? 'denied' : undefined);
})();
