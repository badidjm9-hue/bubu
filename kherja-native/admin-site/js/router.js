/* Hash router: #/path/:param?query. Routes are registered by main.js. */
const routes = [];
export function route(pattern, handler, meta) {
  const keys = []; const re = new RegExp('^' + pattern.replace(/:[a-z_]+/gi, (m) => { keys.push(m.slice(1)); return '([^/]+)'; }) + '$');
  routes.push({ re, keys, handler, pattern, meta: meta || {} });
}
export function parseHash() {
  const raw = location.hash.replace(/^#/, '') || '/overview'; const [path, q] = raw.split('?');
  return { path: path.replace(/\/+$/, '') || '/overview', query: Object.fromEntries(new URLSearchParams(q || '').entries()) };
}
export function match() {
  const { path, query } = parseHash();
  for (const r of routes) { const m = path.match(r.re); if (m) { const params = {}; r.keys.forEach((k, i) => { params[k] = decodeURIComponent(m[i + 1]); }); return { route: r, params, query, path }; } }
  return { route: null, params: {}, query, path };
}
export function go(path, query, replace) {
  const q = new URLSearchParams(); for (const [k, v] of Object.entries(query || {})) if (v !== undefined && v !== null && v !== '') q.set(k, v);
  const h = '#' + path + (q.toString() ? '?' + q : '');
  if (replace) history.replaceState(null, '', h); else location.hash = h;
  if (replace) window.dispatchEvent(new HashChangeEvent('hashchange'));
}
export function setQuery(patch) { const { path, query } = parseHash(); go(path, { ...query, ...patch }, true); }
