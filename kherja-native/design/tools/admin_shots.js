/* Screenshots of every admin page/state: design/evidence/admin/<screen>_<state>_<lang>_<width>.png (deviceScaleFactor 2). Usage: node admin_shots.js [filter] */
const { chromium, apiLogin, newPage, BASE } = require('./admin_lib.js'); const fs = require('fs'); const path = require('path');
const OUT = path.join(__dirname, '..', 'evidence', 'admin'); fs.mkdirSync(OUT, { recursive: true });
const filter = process.argv[2] || '';
(async () => {
  const sess = await apiLogin('+213555000000'); const b = await chromium.launch();
  const ids = {}; const get = async (p) => (await (await fetch(BASE + '/api/v1' + p, { headers: { Authorization: 'Bearer ' + sess.access_token } })).json());
  const drivers = (await get('/admin/drivers?page_size=100')).data; const byName = (n) => drivers.find((d) => d.user.full_name === n).id;
  ids.d0 = byName('Ahmed Bensalem'); ids.d1 = byName('Rachid Mansouri'); ids.d5 = byName('Hakim Belkacem'); ids.d6 = byName('Tarek Ouali');
  ids.user = (await get('/admin/users?q=Samira')).data[0].id;
  const rides = (await get('/admin/rides?page_size=100')).data; ids.rideDone = rides.find((r) => r.status === 'completed').id; ids.rideActive = rides.find((r) => r.status === 'in_progress').id; ids.rideCancelled = rides.find((r) => r.status === 'cancelled').id;
  const parcels = (await get('/admin/parcels?page_size=100')).data; ids.parcelLocked = parcels.find((p) => p.status === 'in_transit').id; ids.parcelDone = parcels.find((p) => p.status === 'delivered').id;
  ids.goods = (await get('/admin/goods-deliveries?page_size=5')).data[0].id; ids.food = (await get('/admin/food-orders?page_size=5')).data.find((f) => f.status === 'delivered').id;
  ids.staff = (await get('/admin/staff')).data[0].id;
  const S = [ // [screen id, state, route, extra width list]
    ['A04', 'default', 'overview'], ['A05', 'live', 'overview?tab=live'], ['A04', 'rides-tab', 'overview?tab=rides'], ['A04', 'deliveries-tab', 'overview?tab=deliveries'],
    ['A06', 'default', 'analytics'], ['A07', 'reports', 'analytics?tab=reports'],
    ['A08', 'list', 'users'], ['A09', 'detail', 'users/' + ids.user], ['A10', 'edit', 'users/' + ids.user], ['A59', 'tickets', 'users?tab=tickets'],
    ['A12', 'list', 'drivers'], ['A12', 'under-review', 'drivers?status=under_review'], ['A13', 'detail', 'drivers/' + ids.d0], ['A14', 'verification', 'drivers/' + ids.d6], ['A15', 'documents', 'drivers/' + ids.d5 + '?tab=documents'], ['A16', 'account', 'drivers/' + ids.d0 + '?tab=account'], ['A17', 'vehicle', 'drivers/' + ids.d0 + '?tab=vehicle'], ['A35', 'driver-commission', 'drivers/' + ids.d1 + '?tab=commission'],
    ['A18', 'list', 'rides'], ['A19', 'active', 'rides?tab=active'], ['A20', 'detail', 'rides/' + ids.rideDone], ['A21', 'monitoring', 'rides/' + ids.rideActive], ['A22', 'cancelled', 'rides/' + ids.rideCancelled], ['A18', 'offline', 'rides?tab=offline'],
    ['A23', 'list', 'deliveries'], ['A24', 'active', 'deliveries?tab=active'], ['A26', 'goods', 'deliveries?tab=goods'], ['A25', 'food-list', 'deliveries?tab=food'], ['A25', 'goods-detail', 'deliveries/goods/' + ids.goods], ['A25', 'food-detail', 'deliveries/food/' + ids.food],
    ['A28', 'list', 'parcels'], ['A29', 'detail-pin', 'parcels/' + ids.parcelLocked], ['A30', 'delivered', 'parcels/' + ids.parcelDone],
    ['A33', 'overview', 'finance'], ['A40', 'transactions', 'finance?tab=transactions'], ['A33', 'confirm', 'finance?tab=confirm'],
    ['A34', 'overview', 'commissions'], ['A38', 'unpaid', 'commissions?tab=unpaid'], ['A37', 'settlements', 'commissions?tab=settlements'], ['A39', 'payments', 'commissions?tab=payments'], ['A34', 'instructions', 'commissions?tab=instructions'], ['A36', 'history', 'commissions?tab=history'], ['A35', 'driver', 'commissions/driver/' + ids.d1],
    ['A41', 'overview', 'pricing'], ['A42', 'rides', 'pricing?tab=rides'], ['A43', 'motorcycle', 'pricing?tab=motorcycle'], ['A44', 'delivery', 'pricing?tab=delivery'], ['A45', 'commission', 'pricing?tab=commission'], ['A46', 'history', 'pricing?tab=history'],
    ['A47', 'list', 'staff'], ['A49', 'detail', 'staff/' + ids.staff], ['A52', 'roles', 'staff?tab=roles'], ['A51', 'matrix', 'staff?tab=matrix'], ['A53', 'activity', 'staff?tab=activity'],
    ['A54', 'general', 'settings/general'], ['A55', 'notifications', 'settings/notifications'], ['A56', 'language', 'settings/language'], ['A57', 'profile', 'settings/profile'], ['A58', 'security', 'settings/security'], ['A59', 'audit', 'settings/audit'], ['A60', 'help', 'settings/help'],
  ];
  const heavy = ['A04_default', 'A12_list', 'A13_detail', 'A34_overview', 'A39_payments', 'A41_overview', 'A42_rides', 'A51_matrix', 'A49_detail'];
  const jobs = [];
  for (const [id, st, r] of S) { jobs.push([id, st, r, 'en', 1440]); if (heavy.includes(id + '_' + st)) { jobs.push([id, st, r, 'ar', 1440], [id, st, r, 'fr', 1440]); } }
  for (const w of [1024, 768, 390]) for (const [id, st, r] of S.filter(([i, s]) => ['A04_default', 'A12_list', 'A42_rides', 'A41_overview'].includes(i + '_' + s))) jobs.push([id, st, r, 'en', w]);
  jobs.push(['A12', 'list-ar', 'drivers', 'ar', 1440]);
  for (const [id, st, r, lang, w] of jobs) {
    const name = `${id}_${st}_${lang}_${w}`; if (filter && !name.includes(filter)) continue;
    const p = await newPage(b, { session: sess, width: w, lang, height: w < 800 ? 900 : 900 }); await p.goto(BASE + '/admin/#/' + r); await p.waitForTimeout(2200);
    if (p.errors.length) console.log('ERR', name, p.errors[0]);
    { const hh = await p.evaluate(() => document.documentElement.scrollHeight); await p.setViewportSize({ width: w, height: Math.max(900, hh) }); await p.waitForTimeout(250); } await p.screenshot({ path: path.join(OUT, name + '.png') }); await p.context().close(); console.log(name);
  }
  // login states
  for (const lang of ['en', 'ar']) { const p = await newPage(b, { width: 1440, lang }); await p.goto(BASE + '/admin/'); await p.waitForTimeout(1200); await p.screenshot({ path: path.join(OUT, `A01_phone_${lang}_1440.png`) }); await p.fill('input[name=phone]', '+213555000000'); await p.click('[data-testid=send-otp]'); await p.waitForTimeout(800); await p.screenshot({ path: path.join(OUT, `A02_otp_${lang}_1440.png`) }); await p.context().close(); }
  { const p = await newPage(b, { width: 390, lang: 'en' }); await p.goto(BASE + '/admin/'); await p.waitForTimeout(1000); await p.screenshot({ path: path.join(OUT, 'A01_phone_en_390.png') }); await p.context().close(); }
  await b.close();
})();
