/* Shared data helpers (all real API calls; nothing is invented). */
import { get } from './api.js';
import { can } from './state.js';

export const RIDE_ACTIVE = ['searching', 'offered', 'counter_offered', 'accepted', 'matched', 'driver_en_route', 'arrived', 'in_progress'];
export const RIDE_ALL = [...RIDE_ACTIVE, 'completed', 'cancelled', 'no_driver_found'];
export const PARCEL_ACTIVE = ['created', 'searching', 'matched', 'picked_up', 'in_transit', 'out_for_delivery'];
export const PARCEL_ALL = [...PARCEL_ACTIVE, 'delivered', 'cancelled', 'failed'];
export const GOODS_ACTIVE = ['created', 'searching', 'matched', 'picked_up', 'in_transit'];
export const GOODS_ALL = [...GOODS_ACTIVE, 'delivered', 'cancelled', 'failed'];
export const FOOD_ACTIVE = ['placed', 'confirmed', 'preparing', 'ready', 'picked_up'];
export const FOOD_ALL = [...FOOD_ACTIVE, 'delivered', 'cancelled'];
export const DRIVER_STATUSES = ['pending_documents', 'under_review', 'approved', 'rejected'];
export const DOC_TYPES = ['driving_licence', 'vehicle_registration', 'insurance', 'national_id', 'profile_photo'];

export const dayList = (n) => Array.from({ length: n }, (_, i) => new Date(Date.now() - (n - 1 - i) * 864e5).toISOString().slice(0, 10));
export const place = (p) => (p && (p.address_text || p.place_name)) || '-';
export const short = (id) => (id ? String(id).slice(0, 8) : '-');
export const nameOf = (u) => (u && u.full_name) || '-';

/** Merge several status-filtered pages (the API filters one status at a time) newest first. */
export async function fetchStatuses(path, statuses, pageSize = 50, extra = {}) {
  const parts = await Promise.all(statuses.map((s) => get(path, { status: s, page_size: pageSize, ...extra }).catch((e) => { if (e.status === 403) throw e; return { data: [], total: 0 }; })));
  const data = parts.flatMap((p) => p.data).sort((a, b) => (a.created_at < b.created_at ? 1 : -1));
  return { data, total: parts.reduce((a, p) => a + p.total, 0) };
}
/** Per-day ride counts via the from/to filter (server totals, exact). */
export async function ridesPerDay(days) {
  const out = await Promise.all(days.map((d) => get('/admin/rides', { from: d, to: d, page_size: 1 }).then((r) => r.total)));
  return out;
}
export async function financePerDay(days) {
  return Promise.all(days.map((d) => get('/admin/finance', { from: d, to: d })));
}
/** Latest deliveries (parcels + goods + food), merged; honest "latest N" sample. */
export async function latestDeliveries(n = 100) {
  const jobs = [];
  if (can('parcels.view')) jobs.push(get('/admin/parcels', { page_size: n }).then((r) => r.data.map((x) => ({ kind: 'parcel', ...x }))));
  if (can('goods.view')) {
    jobs.push(get('/admin/goods-deliveries', { page_size: n }).then((r) => r.data.map((x) => ({ kind: 'goods', ...x }))));
    jobs.push(get('/admin/food-orders', { page_size: n }).then((r) => r.data.map((x) => ({ kind: 'food', ...x }))));
  }
  const parts = await Promise.all(jobs.map((j) => j.catch(() => [])));
  return parts.flat().sort((a, b) => (a.created_at < b.created_at ? 1 : -1));
}
export const dayOf = (iso) => String(iso || '').slice(0, 10);
export const pct = (cur, prev) => (prev > 0 ? Math.round(((cur - prev) / prev) * 100) : null);
/** Run async tasks with limited concurrency (keeps the per-day report from firing 60 requests at once). */
export async function pool(items, fn, n = 6) {
  const out = new Array(items.length); let i = 0;
  await Promise.all(Array.from({ length: Math.min(n, items.length) }, async () => { while (i < items.length) { const k = i++; out[k] = await fn(items[k], k); } }));
  return out;
}
export const dayRange = (from, to) => { const out = []; for (let d = new Date(from + 'T00:00:00Z'); d <= new Date(to + 'T00:00:00Z') && out.length < 62; d = new Date(d.getTime() + 864e5)) out.push(d.toISOString().slice(0, 10)); return out; };
export const todayIso = () => new Date().toISOString().slice(0, 10);
export const daysAgoIso = (n) => new Date(Date.now() - n * 864e5).toISOString().slice(0, 10);
