/* API client: same-origin /api/v1, bearer token, single-flight refresh, typed errors. Tokens live in sessionStorage. */
const BASE = '/api/v1';
const K = 'bubu_admin_session';
let mem = null;
function load() { if (mem) return mem; try { mem = JSON.parse(sessionStorage.getItem(K) || 'null'); } catch (_) { mem = null; } return mem; }
export function getSession() { return load(); }
export function setSession(s) { mem = s; try { s ? sessionStorage.setItem(K, JSON.stringify(s)) : sessionStorage.removeItem(K); } catch (_) { /* private mode */ } }

export class ApiError extends Error {
  constructor(status, code, message, details, requestId) { super(message); this.status = status; this.code = code; this.details = details; this.requestId = requestId; }
}
const uuid = () => (crypto.randomUUID ? crypto.randomUUID() : String(Date.now()) + Math.random().toString(16).slice(2));
let refreshing = null;
async function refresh() {
  const s = load();
  if (!s || !s.refresh_token) throw new ApiError(401, 'UNAUTHORIZED', 'No session');
  if (!refreshing) {
    refreshing = fetch(BASE + '/auth/refresh', { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ refresh_token: s.refresh_token }) })
      .then(async (r) => { if (!r.ok) throw new ApiError(401, 'UNAUTHORIZED', 'Session expired'); const j = await r.json(); setSession({ ...load(), access_token: j.access_token, refresh_token: j.refresh_token || s.refresh_token }); })
      .finally(() => { refreshing = null; });
  }
  return refreshing;
}
export function qs(obj) {
  const u = new URLSearchParams();
  for (const [k, v] of Object.entries(obj || {})) if (v !== undefined && v !== null && v !== '') u.set(k, v);
  const s = u.toString(); return s ? '?' + s : '';
}
export async function api(method, path, opts = {}) {
  const { body, query, blob, noAuth, retry = true } = opts;
  const s = load();
  const headers = {};
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (!noAuth && s && s.access_token) headers.Authorization = 'Bearer ' + s.access_token;
  if (method !== 'GET' && !noAuth) headers['Idempotency-Key'] = opts.idem || uuid();
  let res;
  try { res = await fetch(BASE + path + qs(query), { method, headers, body: body !== undefined ? JSON.stringify(body) : undefined }); }
  catch (e) { throw new ApiError(0, 'NETWORK', 'Network error', null); }
  if (res.status === 401 && !noAuth && retry && s && s.refresh_token) {
    try { await refresh(); } catch (e) { window.dispatchEvent(new Event('bubu:logout')); throw new ApiError(401, 'UNAUTHORIZED', 'Session expired'); }
    return api(method, path, { ...opts, retry: false });
  }
  if (res.status === 204) return null;
  if (blob && res.ok) return res.blob();
  let json = null; const text = await res.text();
  try { json = text ? JSON.parse(text) : null; } catch (_) { json = null; }
  if (!res.ok) {
    const e = new ApiError(res.status, (json && json.code) || 'ERROR', (json && json.message) || res.statusText, json && json.details, json && json.request_id);
    if (res.status === 401 && !noAuth) window.dispatchEvent(new Event('bubu:logout'));
    throw e;
  }
  return json;
}
export const get = (p, query) => api('GET', p, { query });
export const post = (p, body) => api('POST', p, { body: body || {} });
export const patch = (p, body) => api('PATCH', p, { body: body || {} });

/** Fetch a document/proof file with the bearer token and return a data: URL (CSP allows data: images, not blob:). */
export async function fetchAsDataUrl(url) {
  const s = load();
  const same = url.startsWith('/');
  const res = await fetch(same ? (url.startsWith('/api/') ? url : BASE + url) : url, { headers: same && s ? { Authorization: 'Bearer ' + s.access_token } : {} });
  if (!res.ok) throw new ApiError(res.status, 'FILE', 'File unavailable');
  const b = await res.blob();
  return new Promise((ok, no) => { const r = new FileReader(); r.onload = () => ok({ url: r.result, type: b.type }); r.onerror = no; r.readAsDataURL(b); });
}
