/* A12 Drivers list · A13 Driver details · A14 Verification · A15 Document review · A16 Account · A17 Vehicle */
import { h, icon, iconTile, pageHead, tabs, dataList, badge, person, kv, stateView, loadInto, field, select, debounce, toast, errMsg, confirmDialog, busy, banner, kpi, skeletonBlock, skeletonCards, openDialog, avatar, clear } from '../ui.js';
import { t, fmtDate, fmtDateTime, fmtNum, enumLabel, fmtRel, fmtPct } from '../i18n.js';
import { get, patch, post } from '../api.js';
import { can, isSuper } from '../state.js';
import { go, setQuery } from '../router.js';
import { DRIVER_STATUSES, DOC_TYPES } from '../data.js';

export default async function (ctx) {
  if (ctx.params.a) return detail(ctx);
  const status = ctx.query.status || '';
  const items = [{ id: '', label: t('common.all') }, ...DRIVER_STATUSES.map((s) => ({ id: s, label: enumLabel('status', s) }))];
  const body = h('div', { class: 'stack' });
  ctx.el.append(pageHead({ title: t('drivers.title'), sub: t('drivers.sub') }), tabs(items, status, (id) => setQuery({ status: id }), t('drivers.title')), body);
  const dl = dataList({
    columns: [
      { label: t('drivers.col_driver'), render: (d) => h('div', { class: 'row', style: { gap: '8px', flexWrap: 'wrap' } }, person(d.user && d.user.full_name, d.user && d.user.phone), d.women_driver_eligible ? h('span', { class: 'badge ok', 'data-testid': 'women-chip' }, icon('verified', 'sm'), t('drivers.women_chip')) : null) },
      { label: t('drivers.col_vehicle'), render: (d) => (d.vehicle ? h('div', null, h('div', { style: { fontWeight: 600 } }, [d.vehicle.make, d.vehicle.model].filter(Boolean).join(' ')), h('div', { class: 'sub muted ltr' }, d.vehicle.plate_number + ' · ' + enumLabel('vehicle', d.vehicle.type))) : h('span', { class: 'dash' }, '-')) },
      { label: t('common.status'), render: (d) => badge(d.approval_status) },
      { label: t('drivers.col_online'), render: (d) => (d.approval_status === 'approved' ? badge(d.is_online ? 'online' : 'offline', t(d.is_online ? 'drivers.online' : 'drivers.offline')) : h('span', { class: 'dash' }, '-')) },
      { label: t('drivers.col_rating'), render: (d) => (d.ratings_count ? fmtNum(d.average_rating, { maximumFractionDigits: 1 }) + ' ★' : '-') },
      { label: t('drivers.col_trips'), render: (d) => fmtNum(d.total_trips) },
      { label: t('drivers.col_city'), render: (d) => d.city || '-' },
      { label: t('drivers.col_applied'), render: (d) => fmtDate(d.created_at) },
    ],
    load: (page, size) => get('/admin/drivers', { page, page_size: size, approval_status: status }), onRow: (d) => go('/drivers/' + d.id), label: t('drivers.title'),
    empty: stateView('empty', { title: t('drivers.empty_title'), text: t('drivers.empty_text') }),
  });
  body.append(h('section', { class: 'glass card' }, dl.el)); dl.reload(1);
}

async function detail(ctx) {
  const id = ctx.params.a; const tab = ctx.query.tab || 'overview'; const root = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } }); ctx.el.append(root);
  async function draw() {
    await loadInto(root, async () => { const [d, docs] = await Promise.all([get('/admin/drivers/' + id), get('/admin/drivers/' + id + '/documents')]); return { d, docs: docs.data }; }, ({ d, docs }) => {
      const dr = d.driver, user = d.user || dr.user; const wrap = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } });
      const approved = DOC_TYPES.filter((ty) => docs.some((x) => x.type === ty && x.status === 'approved')).length;
      const mayApprove = can('drivers.approve');
      const act = [badge(dr.approval_status)];
      if (mayApprove && dr.approval_status === 'under_review') act.push(h('button', { class: 'btn primary', type: 'button', 'data-testid': 'approve-driver', disabled: approved < DOC_TYPES.length, title: approved < DOC_TYPES.length ? t('drivers.need_docs') : null, onclick: () => approve() }, icon('check', 'sm white'), t('drivers.approve')));
      if (mayApprove && ['under_review', 'pending_documents'].includes(dr.approval_status)) act.push(h('button', { class: 'btn danger', type: 'button', 'data-testid': 'reject-driver', onclick: () => reject() }, icon('reject', 'sm'), t('drivers.reject')));
      wrap.append(pageHead({ crumbs: [{ href: '#/drivers', label: t('drivers.title') }, { label: user.full_name }], title: user.full_name, sub: user.phone, actions: act }));
      if (dr.rejection_reason && dr.approval_status === 'rejected') wrap.append(banner(t('drivers.rejected_reason', { r: dr.rejection_reason }), 'bad', 'error_circle'));
      if (d.commission && d.commission.blocked) wrap.append(banner(t('drivers.blocked_banner', { amt: fmtNum(d.commission.overdue_dzd) + ' ' + t('cur.dzd') }), 'bad', 'warning'));
      const items = [{ id: 'overview', label: t('drivers.tab_overview'), icon: 'driver' }, { id: 'documents', label: t('drivers.tab_documents'), icon: 'documents', count: docs.filter((x) => x.status === 'pending').length, warn: true }, { id: 'vehicle', label: t('drivers.tab_vehicle'), icon: 'vehicle' }, { id: 'account', label: t('drivers.tab_account'), icon: 'lock' }];
      if (can('commissions.view')) items.push({ id: 'commission', label: t('drivers.tab_commission'), icon: 'commission' });
      const sub = h('div', { class: 'stack', style: { gap: 'var(--bubu-s-xxl)' } });
      wrap.append(tabs(items, tab, (idd) => setQuery({ tab: idd }), t('drivers.title')), sub);
      if (tab === 'documents') docsTab(sub, d, docs, approved); else if (tab === 'vehicle') vehicleTab(sub, d); else if (tab === 'account') accountTab(sub, d); else if (tab === 'commission') commissionTab(sub, d); else overviewTab(sub, d, docs, approved);
      return wrap;
    }, { skeleton: h('div', { class: 'stack' }, skeletonCards(4), skeletonBlock(300)) });
  }
  async function approve() { const r = await confirmDialog({ title: t('drivers.approve_title'), message: t('drivers.approve_text'), confirmLabel: t('drivers.approve'), onConfirm: () => post('/admin/drivers/' + id + '/approve', {}) }); if (r.ok) { toast(t('drivers.approved_ok')); draw(); window.dispatchEvent(new Event('bubu:refresh-badges')); } }
  async function reject() { const r = await confirmDialog({ title: t('drivers.reject_title'), message: t('drivers.reject_text'), confirmLabel: t('drivers.reject'), danger: true, reason: { label: t('drivers.reject_reason'), required: true, min: 3 }, onConfirm: (reason) => post('/admin/drivers/' + id + '/reject', { reason }) }); if (r.ok) { toast(t('drivers.rejected_ok')); draw(); window.dispatchEvent(new Event('bubu:refresh-badges')); } }

  function overviewTab(el, d, docs, approved) {
    const dr = d.driver, user = d.user || dr.user, j = d.jobs || {};
    el.append(h('div', { class: 'kpi-grid' }, kpi({ label: t('drivers.jobs_rides'), value: fmtNum(j.rides), icon: 'rides' }), kpi({ label: t('drivers.jobs_parcels'), value: fmtNum(j.parcels), icon: 'parcels', tile: 'amber' }), kpi({ label: t('drivers.jobs_goods'), value: fmtNum(j.goods), icon: 'goods_delivery' }), kpi({ label: t('drivers.jobs_food'), value: fmtNum(j.food_orders), icon: 'food_delivery', tile: 'burgundy' })));
    const ver = h('section', { class: 'glass card', 'data-testid': 'verification' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('drivers.verification')), h('p', { class: 'card-sub' }, t('drivers.verification_sub')))),
      h('div', { class: 'bar ' + (approved === DOC_TYPES.length ? '' : 'warn'), role: 'progressbar', 'aria-valuenow': approved, 'aria-valuemin': 0, 'aria-valuemax': DOC_TYPES.length, 'aria-label': t('drivers.verification') }, h('i', { style: { width: (approved / DOC_TYPES.length) * 100 + '%' } })),
      h('p', { style: { margin: '8px 0 14px', fontWeight: 700 } }, t('drivers.docs_progress', { n: approved, total: DOC_TYPES.length })),
      h('ul', { class: 'timeline' }, DOC_TYPES.map((ty) => { const x = docs.find((q) => q.type === ty); const st = x ? x.status : 'missing'; return h('li', null, h('span', { class: 'dot ' + (st === 'approved' ? 'ok' : st === 'rejected' ? 'bad' : st === 'missing' ? 'muted' : '') }), h('div', null, h('div', { class: 't-title' }, enumLabel('doc', ty)), h('div', { class: 't-sub' }, st === 'missing' ? t('drivers.doc_missing') : enumLabel('status', st)))); })),
      h('p', null, h('a', { href: '#/drivers/' + id + '?tab=documents' }, t('drivers.review_docs'))));
    const info = h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('drivers.profile'))),
      h('div', { class: 'row', style: { marginBottom: '16px' } }, avatar(user.full_name, 'lg'), h('div', null, h('div', { style: { fontWeight: 800, fontSize: '20px' } }, user.full_name), h('div', { class: 'muted' }, dr.city || '-'))),
      kv([[t('users.col_phone'), h('span', { class: 'ltr' }, user.phone)], [t('drivers.col_rating'), dr.ratings_count ? fmtNum(dr.average_rating, { maximumFractionDigits: 1 }) + ' ★ (' + fmtNum(dr.ratings_count) + ')' : '-'], [t('drivers.col_trips'), fmtNum(dr.total_trips)], [t('drivers.col_city'), [dr.city, dr.wilaya].filter(Boolean).join(' / ')], [t('drivers.col_online'), dr.approval_status === 'approved' ? t(dr.is_online ? 'drivers.online' : 'drivers.offline') : '-'], [t('drivers.col_applied'), fmtDateTime(dr.created_at)], [t('drivers.user_link'), h('a', { href: '#/users/' + user.id }, t('drivers.open_user'))], [t('users.id'), h('code', null, dr.id)]]));
    el.append(h('div', { class: 'grid g2' }, info, ver));
    el.append(womenCard(dr, docs));
  }

  // A13+ women-driver / gender: staff set gender + verify eligibility for women-only requests (perm drivers.manage; backend 403 is the authority).
  function womenCard(dr, docs) {
    const may = can('drivers.manage');
    const docsOk = ['national_id', 'profile_photo'].every((ty) => docs.some((x) => x.type === ty && x.status === 'approved'));
    const gl = dr.gender ? enumLabel('gender', dr.gender) : t('drivers.gender_unset');
    const body = h('div', { class: 'stack' }, kv([
      [t('drivers.gender'), h('span', { 'data-testid': 'driver-gender' }, gl)],
      [t('drivers.gender_verified'), dr.gender_verified ? badge('true', t('common.yes'), 'ok') : badge('false', t('common.no'), 'neutral')],
      [t('drivers.women_eligible'), dr.women_driver_eligible ? h('span', { class: 'badge ok', 'data-testid': 'women-eligible' }, icon('verified', 'sm'), t('drivers.women_eligible_yes')) : h('span', { class: 'badge neutral' }, t('drivers.women_eligible_no'))],
    ]));
    if (!may) { body.append(banner(t('drivers.women_denied'), 'warn', 'lock')); return card(body); }
    const gsel = select([['unspecified', enumLabel('gender', 'unspecified')], ['female', enumLabel('gender', 'female')], ['male', enumLabel('gender', 'male')]], dr.gender || 'unspecified', { 'data-testid': 'gender-select', 'aria-label': t('drivers.gender') });
    const setBtn = h('button', { class: 'btn glass-btn', type: 'button', 'data-testid': 'set-gender', onclick: () => setGender(gsel.value, dr.gender) }, t('drivers.gender_set'));
    const canVerify = (dr.gender === 'female') && docsOk;
    const vBtn = dr.gender_verified
      ? h('button', { class: 'btn danger', type: 'button', 'data-testid': 'unverify-woman', onclick: () => verifyWoman(false) }, icon('reject', 'sm'), t('drivers.unverify_woman'))
      : h('button', { class: 'btn primary', type: 'button', 'data-testid': 'verify-woman', disabled: !canVerify, title: canVerify ? null : (dr.gender !== 'female' ? t('drivers.women_need_female') : t('drivers.women_need_docs')), onclick: () => verifyWoman(true) }, icon('verified', 'sm white'), t('drivers.verify_woman'));
    body.append(h('div', { class: 'form-grid', style: { marginTop: '6px' } }, field(t('drivers.gender'), gsel, { hint: t('drivers.gender_reset_note') })), h('div', { class: 'form-actions', style: { justifyContent: 'flex-start' } }, setBtn, vBtn));
    return card(body);
    function card(b) { return h('section', { class: 'glass card', 'data-testid': 'women-driver' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('drivers.women_title')), h('p', { class: 'card-sub' }, t('drivers.women_sub')))), b); }
  }
  async function setGender(next, cur) {
    if (next === (cur || 'unspecified') && !(cur === null && next === 'unspecified')) { if (next === cur) { toast(t('common.no_changes')); return; } }
    const r = await confirmDialog({ title: t('drivers.gender_set'), message: t('drivers.gender_set_text', { g: enumLabel('gender', next) }), details: banner(t('drivers.gender_reset_note'), 'warn', 'warning'), confirmLabel: t('common.save'), onConfirm: () => patch('/admin/drivers/' + id + '/gender', { gender: next }) });
    if (r.ok) { toast(t('drivers.gender_saved')); draw(); }
  }
  async function verifyWoman(verified) {
    const r = await confirmDialog({ title: t(verified ? 'drivers.women_verify_title' : 'drivers.women_unverify_title'), message: t(verified ? 'drivers.women_verify_text' : 'drivers.women_unverify_text'), confirmLabel: t(verified ? 'drivers.verify_woman' : 'drivers.unverify_woman'), danger: !verified, onConfirm: () => patch('/admin/drivers/' + id + '/gender', { verified }) });
    if (r.ok) { toast(t(verified ? 'drivers.women_verified_ok' : 'drivers.women_unverified_ok')); draw(); }
  }

  function docsTab(el, d, docs) {
    if (!docs.length) { el.append(h('section', { class: 'glass card' }, stateView('empty', { title: t('drivers.no_docs'), text: t('drivers.no_docs_text') }))); return; }
    const mayApprove = can('drivers.approve');
    el.append(banner(t('drivers.docs_note'), '', 'info'));
    el.append(h('div', { class: 'doc-grid', 'data-testid': 'docs' }, docs.map((x) => docCard(x, mayApprove))));
  }
  function docCard(x, may) {
    const url = x.download_url || x.file_url; const same = url && (url.startsWith('/') || url.startsWith(location.origin));
    const thumb = h('div', { class: 'doc-thumb' }, same ? h('img', { src: url, alt: enumLabel('doc', x.type), onerror: (e) => { e.target.replaceWith(h('div', { class: 'state compact' }, iconTile('document'))); } }) : iconTile('document'));
    const card = h('article', { class: 'glass card tight', 'data-doc': x.type, 'data-status': x.status },
      thumb, h('div', { class: 'row spread', style: { margin: '12px 0 4px' } }, h('strong', null, enumLabel('doc', x.type)), badge(x.status)),
      h('div', { class: 'muted', style: { fontSize: '12px' } }, t('drivers.uploaded', { d: fmtDateTime(x.uploaded_at) })),
      x.rejection_reason ? h('p', { class: 'field-err', style: { marginTop: '6px' } }, t('drivers.rejected_reason', { r: x.rejection_reason })) : null,
      h('div', { class: 'row', style: { marginTop: '12px', gap: '8px' } },
        url ? h('a', { class: 'btn glass-btn sm', href: url, target: '_blank', rel: 'noopener noreferrer' }, icon('export', 'sm'), t('drivers.open_file')) : null,
        may && x.status !== 'approved' ? h('button', { class: 'btn primary sm', type: 'button', 'data-testid': 'approve-doc', onclick: () => review(x, 'approved') }, t('common.approve')) : null,
        may && x.status !== 'rejected' ? h('button', { class: 'btn danger sm', type: 'button', 'data-testid': 'reject-doc', onclick: () => review(x, 'rejected') }, t('common.reject')) : null));
    return card;
  }
  async function review(x, status) {
    const r = await confirmDialog({ title: t(status === 'approved' ? 'drivers.doc_approve_title' : 'drivers.doc_reject_title', { doc: enumLabel('doc', x.type) }), message: t(status === 'approved' ? 'drivers.doc_approve_text' : 'drivers.doc_reject_text'), confirmLabel: t(status === 'approved' ? 'common.approve' : 'common.reject'), danger: status === 'rejected', reason: status === 'rejected' ? { label: t('drivers.reject_reason'), required: true, min: 3 } : null, onConfirm: (reason) => post('/admin/drivers/' + id + '/documents/' + x.id + '/review', status === 'rejected' ? { status, reason } : { status }) });
    if (r.ok) { toast(t(status === 'approved' ? 'drivers.doc_approved_ok' : 'drivers.doc_rejected_ok')); draw(); window.dispatchEvent(new Event('bubu:refresh-badges')); }
  }

  function vehicleTab(el, d) {
    const v = d.vehicle; const may = can('drivers.manage');
    if (!v) { el.append(h('section', { class: 'glass card' }, stateView('empty', { title: t('drivers.no_vehicle'), text: t('drivers.no_vehicle_text') }))); return; }
    const f = { make: h('input', { class: 'input', value: v.make || '', disabled: !may, 'data-field': 'make', maxlength: 60 }), model: h('input', { class: 'input', value: v.model || '', disabled: !may, 'data-field': 'model', maxlength: 60 }), year: h('input', { class: 'input', type: 'number', value: v.year ?? '', disabled: !may, 'data-field': 'year', min: 1980, max: new Date().getFullYear() + 1 }), color: h('input', { class: 'input', value: v.color || '', disabled: !may, 'data-field': 'color', maxlength: 40 }), plate_number: h('input', { class: 'input', value: v.plate_number || '', disabled: !may, 'data-field': 'plate_number', maxlength: 30, dir: 'ltr' }) };
    const fw = { make: field(t('vehicle.make'), f.make), model: field(t('vehicle.model'), f.model), year: field(t('vehicle.year'), f.year), color: field(t('vehicle.color'), f.color), plate_number: field(t('vehicle.plate'), f.plate_number) };
    const save = h('button', { class: 'btn primary', type: 'button', 'data-testid': 'save-vehicle', disabled: !may, onclick: () => busy(save, async () => {
      Object.values(fw).forEach((w) => w.setError('')); const body = {}; let bad = false;
      for (const k of ['make', 'model', 'plate_number']) { if (!f[k].value.trim()) { fw[k].setError(t('val.required')); bad = true; } else if (f[k].value.trim() !== (v[k] || '')) body[k] = f[k].value.trim(); }
      if (f.color.value.trim() !== (v.color || '')) body.color = f.color.value.trim();
      if (f.year.value !== '' && Number(f.year.value) !== v.year) { const y = Number(f.year.value); if (!Number.isInteger(y) || y < 1980 || y > new Date().getFullYear() + 1) { fw.year.setError(t('val.year')); bad = true; } else body.year = y; }
      if (bad) return; if (!Object.keys(body).length) { toast(t('common.no_changes')); return; }
      try { await patch('/admin/drivers/' + id + '/vehicle', body); toast(t('drivers.vehicle_saved')); draw(); } catch (e) { if (e.details && e.details.field && fw[e.details.field]) fw[e.details.field].setError(e.message); else toast(errMsg(e), 'bad'); }
    }) }, t('common.save'));
    el.append(h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('div', null, h('h2', null, t('drivers.vehicle')), h('p', { class: 'card-sub' }, enumLabel('vehicle', v.type)))), may ? null : banner(t('state.forbidden_text'), 'warn', 'lock'), h('div', { class: 'form-grid', style: { marginTop: '12px' } }, Object.values(fw)), h('div', { class: 'form-actions' }, save)));
  }

  function accountTab(el, d) {
    const user = d.user || d.driver.user; const may = can('users.manage'); const dr = d.driver;
    const stBtns = [];
    if (may) { if (user.status === 'active') stBtns.push(h('button', { class: 'btn danger', type: 'button', 'data-testid': 'suspend-driver', onclick: () => setStatus(user, 'suspended') }, t('users.suspend')), h('button', { class: 'btn danger', type: 'button', onclick: () => setStatus(user, 'banned') }, t('users.ban'))); else stBtns.push(h('button', { class: 'btn primary', type: 'button', onclick: () => setStatus(user, 'active') }, t('users.activate'))); }
    el.append(h('div', { class: 'grid g2' },
      h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('drivers.account'))), kv([[t('common.status'), badge(user.status)], [t('drivers.approval'), badge(dr.approval_status)], [t('drivers.col_online'), dr.approval_status === 'approved' ? t(dr.is_online ? 'drivers.online' : 'drivers.offline') : '-'], [t('drivers.reviewed'), dr.reviewed_at ? fmtDateTime(dr.reviewed_at) : '-']]), h('div', { class: 'form-actions', style: { justifyContent: 'flex-start' } }, stBtns.length ? stBtns : banner(t('users.status_denied'), 'warn', 'lock'))),
      h('section', { class: 'glass card' }, h('div', { class: 'card-head' }, h('h2', null, t('drivers.account_notes'))), h('p', { class: 'muted' }, t('drivers.account_note_text')))));
  }
  async function setStatus(u, status) { const r = await confirmDialog({ title: t('users.confirm_' + status), message: t('users.confirm_' + status + '_text', { name: u.full_name }), danger: status !== 'active', confirmLabel: t('users.' + (status === 'active' ? 'activate' : status === 'banned' ? 'ban' : 'suspend')), onConfirm: () => patch('/admin/users/' + u.id, { status }) }); if (r.ok) { toast(t('users.saved')); draw(); } }
  async function commissionTab(el, d) { const m = await import('./commissions.js'); m.driverCommissionPanel(el, d.driver.id); }
  draw();
}
