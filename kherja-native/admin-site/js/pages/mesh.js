/* A61 Offline Mesh & Sync Monitor — GET /admin/mesh/stats and GET /admin/mesh/events (permission mesh.view). Read-only: the backend has no mesh write endpoint for admins.
   Shown exactly as the API returns it. Not shown, because the backend has no such data: a "pending sync queue" size (that queue lives on the phones), per-envelope
   signature algorithm labels, and any map of relay positions. Payloads are never stored by the server, so none are shown. */
import { h, icon, pageHead, badge, stateView, loadInto, select, kpi, skeletonCards, skeletonBlock, dataList, debounce } from '../ui.js';
import { t, fmtNum, fmtDateTime, fmtRel } from '../i18n.js';
import { get } from '../api.js';

const RESULTS = ['accepted', 'duplicate', 'expired', 'bad_signature', 'invalid'];
const TYPES = ['RIDE_REQUEST', 'DELIVERY_REQUEST', 'DRIVER_ACK', 'BOOKING_CONFIRM', 'SOS_ALERT', 'CANCEL'];
const rTone = (r) => (r === 'accepted' ? 'ok' : r === 'duplicate' ? 'neutral' : r === 'expired' ? 'warn' : 'bad');
const sh = (v) => (v ? String(v).slice(0, 10) : '-');

export default async function (ctx) {
  ctx.el.append(pageHead({ title: t('mesh.title'), sub: t('mesh.sub') }));
  const top = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } }); ctx.el.append(top);
  await loadInto(top, () => get('/admin/mesh/stats'), (s) => {
    const by = s.by_result || {}; const wrap = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } });
    const rejected = (by.bad_signature || 0) + (by.invalid || 0);
    wrap.append(h('div', { class: 'kpi-grid k4', 'data-testid': 'mesh-kpis' },
      kpi({ label: t('mesh.k_requests'), value: fmtNum(s.requests_created), icon: 'route', note: s.avg_hops_accepted == null ? t('mesh.no_hops') : t('mesh.avg_hops', { n: fmtNum(s.avg_hops_accepted, { maximumFractionDigits: 1 }) }), tone2: 'ok' }),
      kpi({ label: t('mesh.k_24h'), value: fmtNum(s.envelopes_last_24h), icon: 'sync', tile: 'green', note: t('mesh.total_env', { n: fmtNum(s.envelopes_total) }) }),
      kpi({ label: t('mesh.k_expired'), value: fmtNum(by.expired || 0), icon: 'schedule', tile: 'burgundy', tone2: by.expired ? 'burgundy' : '', note: t('mesh.expired_note') }),
      kpi({ label: t('mesh.k_rejected'), value: fmtNum(rejected), icon: 'shield', tile: 'amber', tone2: rejected ? 'danger' : '', note: t('mesh.rejected_note', { n: fmtNum(by.duplicate || 0) }) })));
    const acc = s.accepted_by_type || {}; const accKeys = Object.keys(acc);
    wrap.append(h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('mesh.network')), h('p', { class: 'card-sub' }, t('mesh.network_sub'))), h('span', { class: 'badge plain' }, t('mesh.rbac'))),
      h('div', { class: 'mesh-facts', 'data-testid': 'mesh-facts' },
        fact(t('mesh.f_relays'), s.distinct_relays_last_24h), fact(t('mesh.f_optin'), s.relay_opt_in_users), fact(t('mesh.f_keys'), s.active_device_keys),
        ...(accKeys.length ? accKeys.map((k) => fact(t('mesh.accepted_type', { type: t('mesh.type_' + k) }), acc[k])) : [h('div', { class: 'fact wide' }, h('span', { class: 'muted' }, t('mesh.none_accepted')))]))));
    wrap.append(events());
    return wrap;
  }, { skeleton: h('div', { class: 'stack' }, skeletonCards(4), skeletonBlock(300)) });
}
const fact = (label, n) => h('div', { class: 'fact' }, h('span', { class: 'fv num' }, fmtNum(n)), h('span', { class: 'fl muted' }, label));

function events() {
  let result = '', type = '', rid = '';
  const dl = dataList({
    columns: [
      { label: t('mesh.col_request'), render: (e) => h('span', { class: 'id', title: e.request_id || e.message_id }, sh(e.request_id || e.message_id)) },
      { label: t('mesh.col_type'), render: (e) => (e.message_type ? t('mesh.type_' + e.message_type) : '-') },
      { label: t('mesh.col_hops'), render: (e) => h('span', { class: 'num' }, e.hop_count == null ? '-' : fmtNum(e.hop_count) + ' / ' + fmtNum(e.max_hops)) },
      { label: t('mesh.col_result'), render: (e) => badge(e.result, t('mesh.res_' + e.result), rTone(e.result)) },
      { label: t('mesh.col_detail'), render: (e) => h('span', { class: e.result === 'accepted' ? 'muted' : '' }, e.detail || (e.resource_type ? e.resource_type + ' · ' + sh(e.resource_id) : '-')) },
      { label: t('mesh.col_relay'), render: (e) => (e.relay_user_id && e.relay_user_id !== e.origin_user_id ? h('span', { class: 'id' }, sh(e.relay_user_id)) : h('span', { class: 'muted' }, t('mesh.origin'))) },
      { label: t('mesh.col_received'), render: (e) => h('span', { title: fmtDateTime(e.received_at) }, fmtRel(e.received_at)) },
    ],
    load: (page, size) => get('/admin/mesh/events', { page, page_size: size, result, message_type: type, request_id: rid }), label: t('mesh.recent'),
    empty: stateView('empty', { title: t('mesh.empty_title'), text: t('mesh.empty_text') }),
  });
  const sRes = select([['', t('mesh.all_results')], ...RESULTS.map((r) => [r, t('mesh.res_' + r)])], '', { 'aria-label': t('mesh.col_result'), 'data-testid': 'mesh-result', onchange: (e) => { result = e.target.value; dl.reload(1); } });
  const sTyp = select([['', t('mesh.all_types')], ...TYPES.map((r) => [r, t('mesh.type_' + r)])], '', { 'aria-label': t('mesh.col_type'), 'data-testid': 'mesh-type', onchange: (e) => { type = e.target.value; dl.reload(1); } });
  const q = h('input', { class: 'input', type: 'search', placeholder: t('mesh.search_ph'), 'aria-label': t('mesh.search_ph'), 'data-testid': 'mesh-rid', dir: 'ltr', oninput: debounce((e) => { rid = e.target.value.trim(); dl.reload(1); }) });
  const sec = h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('mesh.recent'))), h('div', { class: 'toolbar' }, h('div', { class: 'grow' }, q), sRes, sTyp, h('button', { class: 'btn glass-btn', type: 'button', onclick: () => dl.reload() }, icon('history', 'sm'), t('common.refresh'))), dl.el, h('p', { class: 'muted small', style: { marginTop: '10px' } }, t('mesh.payload_note')));
  dl.reload(1); return sec;
}
