/* Session state + permission helpers. The backend is the enforcer; this only drives what the UI shows. */
import { getSession, setSession, api } from './api.js';
export const state = { user: null, caps: null, listeners: new Set() };
/** Public deployment feature flags (GET /config/capabilities). Best-effort; absent => feature treated as off. */
export async function loadCaps() { try { state.caps = await api('GET', '/config/capabilities', { noAuth: true }); } catch (_) { state.caps = state.caps || { features: {} }; } return state.caps; }
export function feature(name) { return !!(state.caps && state.caps.features && state.caps.features[name]); }
export function setUser(u) { state.user = u; const s = getSession() || {}; setSession({ ...s, user: u }); state.listeners.forEach((f) => f()); }
export function isSuper() { return !!state.user && state.user.role === 'super_admin'; }
export function can(...perms) { const u = state.user; if (!u) return false; if (u.role === 'super_admin') return true; const p = u.permissions || []; return perms.every((x) => p.includes(x)); }
export function canAny(...perms) { return perms.some((p) => can(p)); }
export async function bootstrap() {
  const s = getSession();
  if (!s || !s.access_token) return null;
  try { const u = await api('GET', '/users/me'); if (u.role !== 'admin' && u.role !== 'super_admin') { setSession(null); return { denied: true }; } setUser(u); return u; }
  catch (e) { if (e.status === 401 || e.status === 403) { setSession(null); return null; } throw e; }
}
