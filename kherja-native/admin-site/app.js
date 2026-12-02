/* BUBU Admin — standalone admin site (separate from the Android/iOS apps
   and from backend/admin/admin.html, which is untouched).
   Reads live data from the BUBU API when the server runs; falls back to
   seeded demo data (board numbers) when offline. Official colours, DZD,
   AR/FR/EN chrome. Micro-interactions: see moments.css / moments.js
   (UI Moments, MIT — original implementations, see the header there). */
'use strict';

/* ---------------- i18n (chrome strings; data stays as stored) ---------------- */
const I18N = {
  en: { login_title: 'BuBu Admin', login_sub: 'Sign in with your admin phone number.', phone: 'Phone number', otp: '6-digit code', send_code: 'Send code', verify: 'Verify & sign in', view_demo: 'View demo data without signing in', api_base: 'API base URL', api_base_hint: 'Local dev default. Production: https://bubu-api.onrender.com/api/v1 — the API must be started with CORS_ORIGINS set to this site’s origin.', nav_dashboard: 'Dashboard', nav_users: 'Users', nav_drivers: 'Drivers', nav_orders: 'Orders', nav_deliveries: 'Deliveries', nav_analytics: 'Analytics', nav_settings: 'Settings', logout: 'Log out', recent_activity: 'Recent Activity', kpi_users: 'Total Users', kpi_orders: 'Total Orders', kpi_deliveries: 'Deliveries', kpi_revenue: 'Revenue today', activity_overview: 'Activity Overview', activity_hint: 'Orders per day, last 7 days (rides + parcels + food).', recent_hint: 'Latest rides, orders and driver events.', users_hint: 'Search by name or phone. Suspend or reactivate an account.', search_users: 'Search name or phone…', all_roles: 'All roles', refresh: 'Refresh', th_name: 'Name', th_phone: 'Phone', th_role: 'Role', th_rating: 'Rating', th_status: 'Status', th_joined: 'Joined', drivers_review: 'Drivers review queue', drivers_hint: 'Manual review: a driver stays pending until ALL 5 documents are verified, then an admin approves or rejects (reject needs a reason). Approved drivers can go online.', pending_first: 'Pending first', all: 'All', th_driver: 'Driver', th_vehicle: 'Vehicle', th_docs: 'Documents', tab_all: 'All', tab_rides: 'Rides', tab_food: 'Food', tab_parcels: 'Parcels', tab_goods: 'Goods', all_status: 'All statuses', orders_hint: 'Rides and food orders.', th_order: 'Order', th_customer: 'Customer', th_detail: 'Detail', th_total: 'Total', th_date: 'Date', deliveries_hint: 'Parcels, goods and food deliveries. Delivery is confirmed by PIN only — never QR/barcode.', th_delivery: 'Delivery', th_type: 'Type', th_route: 'Route', th_price: 'Price', an_gross: 'Gross revenue', an_gross_sub: 'Paid payments (DZD)', an_commission: 'Commission', an_net: 'Net', an_net_sub: 'Gross − commission', an_cash: 'Cash / Digital', an_cash_sub: 'Paid payments split', an_chart: 'Orders per day', an_chart_hint: 'Last 7 days, all order types.', pricing: 'Pricing & commission', pricing_hint: 'Pricing, fees and commission require super_admin. Other fields need config.edit.', save: 'Save settings', api_settings: 'API connection', api_settings_hint: 'Change the API base URL. The API must be started with CORS_ORIGINS set to this site’s origin.' },
  fr: { login_title: 'BuBu Admin', login_sub: 'Connectez-vous avec votre numéro admin.', phone: 'Numéro de téléphone', otp: 'Code à 6 chiffres', send_code: 'Envoyer le code', verify: 'Vérifier et se connecter', view_demo: 'Voir les données démo sans connexion', api_base: 'URL de base de l’API', api_base_hint: 'Défaut local. Production : https://bubu-api.onrender.com/api/v1 — l’API doit démarrer avec CORS_ORIGINS réglé sur l’origine de ce site.', nav_dashboard: 'Tableau de bord', nav_users: 'Utilisateurs', nav_drivers: 'Chauffeurs', nav_orders: 'Commandes', nav_deliveries: 'Livraisons', nav_analytics: 'Analyses', nav_settings: 'Réglages', logout: 'Déconnexion', recent_activity: 'Activité récente', kpi_users: 'Utilisateurs', kpi_orders: 'Commandes', kpi_deliveries: 'Livraisons', kpi_revenue: 'Revenu du jour', activity_overview: 'Aperçu de l’activité', activity_hint: 'Commandes par jour, 7 derniers jours (courses + colis + repas).', recent_hint: 'Dernières courses, commandes et événements chauffeurs.', users_hint: 'Recherche par nom ou téléphone. Suspendre ou réactiver un compte.', search_users: 'Rechercher nom ou téléphone…', all_roles: 'Tous les rôles', refresh: 'Actualiser', th_name: 'Nom', th_phone: 'Téléphone', th_role: 'Rôle', th_rating: 'Note', th_status: 'Statut', th_joined: 'Inscrit', drivers_review: 'File d’examen des chauffeurs', drivers_hint: 'Examen manuel : un chauffeur reste en attente jusqu’à ce que les 5 documents soient vérifiés, puis un admin accepte ou refuse (un motif est requis pour refuser). Les chauffeurs approuvés peuvent se mettre en ligne.', pending_first: 'En attente d’abord', all: 'Tous', th_driver: 'Chauffeur', th_vehicle: 'Véhicule', th_docs: 'Documents', tab_all: 'Tous', tab_rides: 'Courses', tab_food: 'Repas', tab_parcels: 'Colis', tab_goods: 'Marchandises', all_status: 'Tous les statuts', orders_hint: 'Courses et commandes de repas.', th_order: 'Commande', th_customer: 'Client', th_detail: 'Détail', th_total: 'Total', th_date: 'Date', deliveries_hint: 'Colis, marchandises et repas. Livraison confirmée par PIN uniquement — jamais par QR/code-barres.', th_delivery: 'Livraison', th_type: 'Type', th_route: 'Trajet', th_price: 'Prix', an_gross: 'Revenu brut', an_gross_sub: 'Paiements payés (DZD)', an_commission: 'Commission', an_net: 'Net', an_net_sub: 'Brut − commission', an_cash: 'Cash / Digital', an_cash_sub: 'Répartition des paiements payés', an_chart: 'Commandes par jour', an_chart_hint: '7 derniers jours, tous types de commandes.', pricing: 'Tarifs & commission', pricing_hint: 'Tarifs, frais et commission exigent super_admin. Les autres champs exigent config.edit.', save: 'Enregistrer', api_settings: 'Connexion API', api_settings_hint: 'Changer l’URL de base de l’API. L’API doit démarrer avec CORS_ORIGINS réglé sur l’origine de ce site.' },
  ar: { login_title: 'BuBu Admin', login_sub: 'سجّل الدخول برقم هاتف المشرف.', phone: 'رقم الهاتف', otp: 'الرمز المكوّن من 6 أرقام', send_code: 'إرسال الرمز', verify: 'تحقّق وسجّل الدخول', view_demo: 'عرض البيانات التجريبية بدون تسجيل', api_base: 'رابط API', api_base_hint: 'الافتراضي للتطوير المحلي. للإنتاج: https://bubu-api.onrender.com/api/v1 — يجب تشغيل API مع CORS_ORIGINS مضبوط على مصدر هذا الموقع.', nav_dashboard: 'لوحة التحكم', nav_users: 'المستخدمون', nav_drivers: 'السائقون', nav_orders: 'الطلبات', nav_deliveries: 'التوصيل', nav_analytics: 'التحليلات', nav_settings: 'الإعدادات', logout: 'تسجيل الخروج', recent_activity: 'النشاط الأخير', kpi_users: 'مجموع المستخدمين', kpi_orders: 'مجموع الطلبات', kpi_deliveries: 'التوصيلات', kpi_revenue: 'إيراد اليوم', activity_overview: 'نظرة على النشاط', activity_hint: 'الطلبات في اليوم، آخر 7 أيام (رحلات + طرود + طعام).', recent_hint: 'أحدث الرحلات والطلبات وأحداث السائقين.', users_hint: 'ابحث بالاسم أو الهاتف. أوقف الحساب أو أعد تفعيله.', search_users: 'ابحث بالاسم أو الهاتف…', all_roles: 'كل الأدوار', refresh: 'تحديث', th_name: 'الاسم', th_phone: 'الهاتف', th_role: 'الدور', th_rating: 'التقييم', th_status: 'الحالة', th_joined: 'انضم', drivers_review: 'قائمة مراجعة السائقين', drivers_hint: 'مراجعة يدوية: يبقى السائق قيد الانتظار حتى يتم التحقق من كل الوثائق الخمس، ثم يقبل المشرف أو يرفض (الرفض يحتاج سبباً). السائقون المقبولون يمكنهم الاتصال.', pending_first: 'قيد الانتظار أولاً', all: 'الكل', th_driver: 'السائق', th_vehicle: 'المركبة', th_docs: 'الوثائق', tab_all: 'الكل', tab_rides: 'الرحلات', tab_food: 'الطعام', tab_parcels: 'الطرود', tab_goods: 'البضائع', all_status: 'كل الحالات', orders_hint: 'الرحلات وطلبات الطعام.', th_order: 'الطلب', th_customer: 'الزبون', th_detail: 'التفاصيل', th_total: 'المجموع', th_date: 'التاريخ', deliveries_hint: 'الطرود والبضائع والطعام. يتم تأكيد التوصيل بالرمز PIN فقط — وليس QR أو باركود.', th_delivery: 'التوصيل', th_type: 'النوع', th_route: 'المسار', th_price: 'السعر', an_gross: 'الإيراد الإجمالي', an_gross_sub: 'المدفوعات المدفوعة (دج)', an_commission: 'العمولة', an_net: 'الصافي', an_net_sub: 'الإجمالي − العمولة', an_cash: 'نقدي / رقمي', an_cash_sub: 'تقسيم المدفوعات المدفوعة', an_chart: 'الطلبات في اليوم', an_chart_hint: 'آخر 7 أيام، كل أنواع الطلبات.', pricing: 'الأسعار والعمولة', pricing_hint: 'الأسعار والرسوم والعمولة تتطلب super_admin. الحقول الأخرى تتطلب config.edit.', save: 'حفظ الإعدادات', api_settings: 'اتصال API', api_settings_hint: 'غيّر رابط API. يجب تشغيل API مع CORS_ORIGINS مضبوط على مصدر هذا الموقع.' },
};
let LANG = localStorage.getItem('bubu_admin_lang') || 'en';
function t(key) { return (I18N[LANG] && I18N[LANG][key]) || I18N.en[key] || key; }
function applyI18n() {
  document.documentElement.lang = LANG;
  document.documentElement.dir = LANG === 'ar' ? 'rtl' : 'ltr';
  document.querySelectorAll('[data-i18n]').forEach((el) => { el.textContent = t(el.dataset.i18n); });
  document.querySelectorAll('[data-i18n-ph]').forEach((el) => { el.placeholder = t(el.dataset.i18nPh); });
  document.querySelectorAll('#langSwitch button').forEach((b) => b.classList.toggle('active', b.dataset.lang === LANG));
  const titles = { dashboard: t('nav_dashboard'), users: t('nav_users'), drivers: t('nav_drivers'), orders: t('nav_orders'), deliveries: t('nav_deliveries'), analytics: t('nav_analytics'), settings: t('nav_settings') };
  const pt = document.getElementById('pageTitle');
  if (pt && state.section) pt.textContent = titles[state.section] || titles.dashboard;
}

/* ---------------- demo data (board numbers + known seed) ---------------- */
const DEMO = {
  stats: { total_users: 12540, total_orders: 3320, total_deliveries: 6210, revenue_today_dzd: 48720, rides_today: 312, active_drivers_now: 148, pending_driver_approvals: 2, total_drivers: 486, food_orders_today: 96, total_food_orders: 1240, parcels_in_transit: 57, open_support_tickets: 3 },
  finance: { gross_dzd: 48720, commission_dzd: 7308, net_dzd: 41412, cash_dzd: 39200, digital_dzd: 9520, currency: 'DZD' },
  config: { base_fare_car_dzd: 250, per_km_car_dzd: 40, base_fare_motorcycle_dzd: 150, per_km_motorcycle_dzd: 40, parcel_base_dzd: 300, parcel_per_km_dzd: 30, food_delivery_fee_dzd: 150, commission_rate: 0.15, service_cities: ['Algiers', 'Oran', 'Constantine'], support_phone: '+21323000000', updated_at: new Date().toISOString() },
  users: [
    { id: 'u1', phone: '+213555123456', full_name: 'Samira', role: 'rider', status: 'active', language: 'ar', average_rating: 5.0, ratings_count: 1, created_at: '2026-11-29T10:00:00Z' },
    { id: 'u2', phone: '+213555987654', full_name: 'Ahmed B.', role: 'driver', status: 'active', language: 'ar', average_rating: 4.9, ratings_count: 42, created_at: '2026-11-29T10:00:00Z' },
    { id: 'u3', phone: '+213555111222', full_name: 'Ahmed B.', role: 'driver', status: 'active', language: 'ar', average_rating: 4.9, ratings_count: 18, created_at: '2026-11-30T09:00:00Z' },
    { id: 'u4', phone: '+213555333444', full_name: 'Amina K.', role: 'rider', status: 'active', language: 'fr', average_rating: 4.8, ratings_count: 7, created_at: '2026-11-30T11:00:00Z' },
    { id: 'u5', phone: '+213555000000', full_name: 'BUBU Admin', role: 'super_admin', status: 'active', language: 'ar', average_rating: 0, ratings_count: 0, created_at: '2026-11-29T10:00:00Z' },
  ],
  drivers: [
    { id: 'd1', user_id: 'u2', user: null, vehicle: { type: 'car', make: 'Toyota', model: 'Corolla', year: 2021, color: 'White', plate_number: '12345 112 16' }, approval_status: 'approved', is_online: true, average_rating: 4.9, ratings_count: 42, total_trips: 342, city: 'Algiers', created_at: '2026-11-29T10:00:00Z', docs: ['driving_licence', 'vehicle_registration', 'insurance', 'national_id', 'profile_photo'].map((ty) => ({ id: 'doc-' + ty + '-ahmed', type: ty, status: 'approved', file_url: 'seed://documents/' + ty })) },
    { id: 'd2', user_id: 'u3', user: null, vehicle: { type: 'car', make: 'Toyota', model: 'Corolla', year: 2020, color: 'Silver', plate_number: '12345' }, approval_status: 'under_review', is_online: false, average_rating: 4.9, ratings_count: 18, total_trips: 96, city: 'Algiers', created_at: '2026-11-30T09:00:00Z', docs: [
      { id: 'doc-dl-ahmed', type: 'driving_licence', status: 'approved', file_url: 'seed://documents/driving_licence' },
      { id: 'doc-vr-ahmed', type: 'vehicle_registration', status: 'approved', file_url: 'seed://documents/vehicle_registration' },
      { id: 'doc-in-ahmed', type: 'insurance', status: 'pending', file_url: 'seed://documents/insurance' },
      { id: 'doc-ni-ahmed', type: 'national_id', status: 'pending', file_url: 'seed://documents/national_id' },
      { id: 'doc-pp-ahmed', type: 'profile_photo', status: 'pending', file_url: 'seed://documents/profile_photo' } ] },
  ],
  rides: [
    { id: 'r1', rider: 'Samira', driver: 'Ahmed B.', pickup: 'Hay Hydra, Algiers', dropoff: 'Grande Poste, Algiers', vehicle_type: 'car', status: 'completed', fare_dzd: 850, created_at: new Date(Date.now() - 2 * 3600e3).toISOString() },
    { id: 'r2', rider: 'Amina K.', driver: 'Ahmed B.', pickup: 'Algiers Centre', dropoff: 'Bab El Oued', vehicle_type: 'motorcycle', status: 'completed', fare_dzd: 320, created_at: new Date(Date.now() - 5 * 3600e3).toISOString() },
  ],
  foodOrders: [
    { id: 'f1', customer: 'Samira', restaurant: 'Pizza House', items: 'Margherita ×2, Coca Cola ×1', total_dzd: 1190, status: 'delivered', created_at: new Date(Date.now() - 3 * 3600e3).toISOString() },
    { id: 'f2', customer: 'Amina K.', restaurant: 'Burger King', items: 'Whopper ×1, French Fries ×1', total_dzd: 980, status: 'preparing', created_at: new Date(Date.now() - 40 * 60e3).toISOString() },
  ],
  parcels: [
    { id: 'p1', sender: 'Samira', route: 'Hay Hydra → Grande Poste', price_dzd: 450, status: 'delivered', current_stage: 'delivered', created_at: new Date(Date.now() - 26 * 3600e3).toISOString() },
  ],
  goods: [
    { id: 'g1', sender: 'Amina K.', category: 'clothes', route: 'Hydra → Kouba', price_dzd: 500, status: 'in_transit', created_at: new Date(Date.now() - 90 * 60e3).toISOString() },
  ],
  activity: [
    { kind: 'ride', title: 'New Ride Request', meta: 'Algiers Centre → Bab El Oued • 320 DZD', when: '12 min ago', tone: 'blue' },
    { kind: 'food', title: 'Order Delivered', meta: 'Pizza House → Samira • 1,190 DZD', when: '38 min ago', tone: 'green' },
    { kind: 'driver', title: 'New Driver', meta: 'Ahmed B. • Toyota Corolla • awaiting document review', when: '1 h ago', tone: 'amber' },
    { kind: 'parcel', title: 'Parcel Delivered', meta: 'Hay Hydra → Grande Poste • 450 DZD • PIN confirmed', when: '2 h ago', tone: 'green' },
  ],
  chart7: [1820, 2310, 1980, 2740, 3120, 2890, 3320],
};
DEMO.drivers[0].user = DEMO.users[1];
DEMO.drivers[1].user = DEMO.users[2];

/* ---------------- state + API ---------------- */
const state = { token: localStorage.getItem('bubu_admin_token') || null, user: JSON.parse(localStorage.getItem('bubu_admin_user') || 'null'), mode: 'live', section: 'dashboard', ordersTab: 'all', deliveriesTab: 'all', cache: {} };
function apiBase() { return (localStorage.getItem('bubu_admin_api') || 'http://localhost:8080/api/v1').replace(/\/$/, ''); }
async function api(path, method, body) {
  const res = await fetch(apiBase() + path, {
    method: method || 'GET',
    headers: { 'Content-Type': 'application/json', ...(state.token ? { Authorization: 'Bearer ' + state.token } : {}) },
    body: body ? JSON.stringify(body) : undefined,
  }).catch(() => { throw { offline: true }; });
  const text = await res.text();
  let json = null; try { json = JSON.parse(text); } catch (_) {}
  if (!res.ok) throw { status: res.status, message: (json && (json.message || json.code)) || ('HTTP ' + res.status) };
  return json;
}
const fmtDZD = (n) => (Number(n) || 0).toLocaleString('en-US') + ' DZD';
const fmtNum = (n) => (Number(n) || 0).toLocaleString('en-US');
const fmtDate = (s) => { try { return new Date(s).toLocaleString(LANG === 'ar' ? 'ar-DZ' : LANG === 'fr' ? 'fr-FR' : 'en-GB', { day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit' }); } catch (_) { return s || ''; } };
const esc = (s) => String(s == null ? '' : s).replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
function statusPill(s) {
  const map = { active: 'green', approved: 'green', completed: 'green', delivered: 'green', paid: 'green', pending_documents: 'amber', under_review: 'amber', placed: 'blue', confirmed: 'blue', preparing: 'amber', ready: 'blue', picked_up: 'blue', in_transit: 'blue', searching: 'blue', created: 'grey', rejected: 'red', cancelled: 'red', suspended: 'red', banned: 'red', failed: 'red' };
  return '<span class="pill ' + (map[s] || 'grey') + '">' + esc(s) + '</span>';
}
function showBanner(kind, msg) {
  const el = kind === 'demo' ? document.getElementById('demoBanner') : document.getElementById('errorBanner');
  if (!el) return;
  el.textContent = msg || '';
  el.classList.toggle('show', !!msg);
}
function setMode(mode) {
  state.mode = mode;
  const live = mode === 'live';
  document.getElementById('modeLabel').textContent = live ? 'Live' : 'Demo';
  document.getElementById('modePill').classList.toggle('demo', !live);
  const sw = document.getElementById('modeToggle');
  sw.setAttribute('aria-checked', String(live));
  showBanner('demo', live ? '' : 'Demo data — the API server is not reachable (or demo mode is on). Numbers shown are the board seed: 12,540 users • 3,320 orders • 6,210 deliveries.');
  loadSection(state.section);
}
function goOffline(msg) {
  if (state.mode !== 'demo') { setMode('demo'); if (msg) toast(msg, true); }
}

/* ---------------- auth ---------------- */
function showLogin() {
  document.getElementById('loginView').hidden = false;
  document.getElementById('appView').hidden = true;
}
function showApp() {
  document.getElementById('loginView').hidden = true;
  document.getElementById('appView').hidden = false;
  const who = document.getElementById('adminWho');
  if (who) who.textContent = state.user ? (state.user.full_name + ' • ' + state.user.role) : 'Demo mode';
  document.getElementById('apiBaseSettings').value = apiBase();
}
async function loginFlow() {
  const phone = document.getElementById('loginPhone').value.trim();
  const otpField = document.getElementById('otpField');
  const otpInput = document.getElementById('loginOtp');
  const btn = document.getElementById('loginBtn');
  try {
    if (otpField.hidden) {
      btn.disabled = true; btn.textContent = '…';
      const r = await api('/auth/phone/send-otp', 'POST', { phone, purpose: 'login' });
      otpField.hidden = false;
      btn.disabled = false; btn.textContent = t('verify');
      const hint = document.getElementById('demoHint');
      if (r && r.demo_otp) { hint.hidden = false; hint.textContent = 'Demo code (local dev only): ' + r.demo_otp; otpInput.value = r.demo_otp; }
      otpInput.focus();
      toast('Code sent');
    } else {
      btn.disabled = true; btn.textContent = '…';
      const r = await api('/auth/phone/verify-otp', 'POST', { phone, otp: otpInput.value.trim() });
      state.token = r.access_token; state.user = r.user;
      localStorage.setItem('bubu_admin_token', state.token);
      localStorage.setItem('bubu_admin_user', JSON.stringify(state.user));
      btn.disabled = false; btn.textContent = t('send_code');
      otpField.hidden = true; otpInput.value = '';
      showApp(); setMode('live');
      toast('Signed in as ' + (state.user.full_name || state.user.phone));
    }
  } catch (e) {
    btn.disabled = false; btn.textContent = otpField.hidden ? t('send_code') : t('verify');
    if (e && e.offline) { toast('API unreachable — check the API base URL, or use demo mode.', true); }
    else toast('Sign-in failed: ' + (e.message || e.status || 'error'), true);
  }
}

/* ---------------- navigation ---------------- */
function switchSection(name) {
  state.section = name;
  document.querySelectorAll('.nav-item').forEach((b) => b.classList.toggle('active', b.dataset.section === name));
  document.querySelectorAll('.section').forEach((s) => s.classList.toggle('active', s.id === 'section-' + name));
  document.getElementById('sidebar').classList.remove('open');
  applyI18n();
  loadSection(name);
}
function loadSection(name) {
  ({ dashboard: loadDashboard, users: loadUsers, drivers: loadDrivers, orders: loadOrders, deliveries: loadDeliveries, analytics: loadAnalytics, settings: loadSettings })[name]();
}

/* ---------------- charts (inline SVG, no dependencies) ---------------- */
function lineChart(el, values, labels) {
  if (!el) return;
  const w = 560, h = 180, pad = 28;
  const max = Math.max(...values, 1);
  const pts = values.map((v, i) => [pad + (i * (w - pad * 2)) / Math.max(values.length - 1, 1), h - pad - (v / max) * (h - pad * 2)]);
  const line = pts.map((p, i) => (i ? 'L' : 'M') + p[0].toFixed(1) + ',' + p[1].toFixed(1)).join(' ');
  const area = line + ' L' + pts[pts.length - 1][0].toFixed(1) + ',' + (h - pad) + ' L' + pts[0][0].toFixed(1) + ',' + (h - pad) + ' Z';
  el.innerHTML = '<svg viewBox="0 0 ' + w + ' ' + h + '" style="width:100%;height:auto" role="img" aria-label="Activity chart">' +
    '<path d="' + area + '" fill="rgba(7,91,255,.08)"/>' +
    '<path d="' + line + '" fill="none" stroke="#075BFF" stroke-width="2.5" stroke-linejoin="round" stroke-linecap="round"/>' +
    pts.map((p) => '<circle cx="' + p[0].toFixed(1) + '" cy="' + p[1].toFixed(1) + '" r="3.5" fill="#075BFF"/>').join('') +
    (labels || []).map((lb, i) => '<text x="' + pts[i][0].toFixed(1) + '" y="' + (h - 8) + '" font-size="11" fill="#667085" text-anchor="middle">' + esc(lb) + '</text>').join('') +
    '</svg>';
}
function barChart(el, values, labels) {
  if (!el) return;
  const w = 560, h = 180, pad = 28;
  const max = Math.max(...values, 1);
  const bw = (w - pad * 2) / values.length * 0.55;
  let bars = '';
  values.forEach((v, i) => {
    const x = pad + (i * (w - pad * 2)) / values.length + ((w - pad * 2) / values.length - bw) / 2;
    const bh = (v / max) * (h - pad * 2);
    bars += '<rect x="' + x.toFixed(1) + '" y="' + (h - pad - bh).toFixed(1) + '" width="' + bw.toFixed(1) + '" height="' + bh.toFixed(1) + '" rx="4" fill="' + (i === values.length - 1 ? '#075BFF' : '#B9CCF5') + '"/>' +
      '<text x="' + (x + bw / 2).toFixed(1) + '" y="' + (h - 8) + '" font-size="11" fill="#667085" text-anchor="middle">' + esc(labels[i]) + '</text>' +
      '<text x="' + (x + bw / 2).toFixed(1) + '" y="' + (h - pad - bh - 6).toFixed(1) + '" font-size="11" font-weight="700" fill="#101828" text-anchor="middle">' + fmtNum(v) + '</text>';
  });
  el.innerHTML = '<svg viewBox="0 0 ' + w + ' ' + h + '" style="width:100%;height:auto" role="img" aria-label="Orders per day">' + bars + '</svg>';
}
function last7Labels() {
  const out = [];
  for (let i = 6; i >= 0; i--) { const d = new Date(Date.now() - i * 864e5); out.push(d.toLocaleDateString('en-GB', { weekday: 'short' })); }
  return out;
}
function bucket7(items) {
  const counts = [0, 0, 0, 0, 0, 0, 0];
  const start = new Date(); start.setHours(0, 0, 0, 0); start.setDate(start.getDate() - 6);
  (items || []).forEach((it) => {
    const d = new Date(it.created_at); if (isNaN(d)) return;
    const day = Math.floor((d - start) / 864e5);
    if (day >= 0 && day < 7) counts[day]++;
  });
  return counts;
}

/* ---------------- dashboard ---------------- */
async function loadDashboard() {
  const setKpi = (id, v) => { const el = document.getElementById(id); if (el) el.textContent = v; };
  if (state.mode === 'demo') {
    const s = DEMO.stats;
    setKpi('kpiUsers', fmtNum(s.total_users)); setKpi('kpiOrders', fmtNum(s.total_orders));
    setKpi('kpiDeliveries', fmtNum(s.total_deliveries)); setKpi('kpiRevenue', fmtDZD(s.revenue_today_dzd));
    setKpi('kpiUsersSub', ''); setKpi('kpiOrdersSub', 'Rides + parcels + food'); setKpi('kpiDeliveriesSub', 'Completed deliveries'); setKpi('kpiRevenueSub', 'Board seed day');
    lineChart(document.getElementById('activityChart'), DEMO.chart7, last7Labels());
    renderActivity(DEMO.activity);
    updateBell(s.pending_driver_approvals, DEMO.activity);
    return;
  }
  try {
    const [stats, finance, rides, parcels, food, goods] = await Promise.all([
      api('/admin/stats'), api('/admin/finance'),
      api('/admin/rides?page_size=100'), api('/admin/parcels?page_size=100'),
      api('/admin/food-orders?page_size=100'), api('/admin/goods-deliveries?page_size=100'),
    ]);
    const totalOrders = stats.total_orders || ((rides.total || 0) + (parcels.total || 0) + (food.total || 0) + (goods.total || 0));
    const delivered = (parcels.data || []).filter((p) => p.status === 'delivered').length
      + (food.data || []).filter((f) => f.status === 'delivered').length
      + (goods.data || []).filter((g) => g.status === 'delivered').length;
    setKpi('kpiUsers', fmtNum(stats.total_users)); setKpi('kpiOrders', fmtNum(totalOrders));
    setKpi('kpiDeliveries', fmtNum(delivered)); setKpi('kpiRevenue', fmtDZD(stats.revenue_today_dzd));
    setKpi('kpiUsersSub', fmtNum(stats.total_drivers) + ' drivers • ' + fmtNum(stats.active_drivers_now) + ' online now');
    setKpi('kpiOrdersSub', fmtNum(stats.rides_today) + ' rides today • ' + fmtNum(stats.food_orders_today) + ' food today');
    setKpi('kpiDeliveriesSub', fmtNum(stats.parcels_in_transit) + ' parcels in transit');
    setKpi('kpiRevenueSub', fmtNum(stats.open_support_tickets) + ' open support tickets');
    const series = bucket7([...(rides.data || []), ...(parcels.data || []), ...(food.data || []), ...(goods.data || [])]);
    lineChart(document.getElementById('activityChart'), series, last7Labels());
    const act = [];
    (rides.data || []).slice(0, 3).forEach((r) => act.push({ title: 'New Ride Request', meta: (r.pickup_address || r.pickup_text || '') + ' → ' + (r.dropoff_address || r.dropoff_text || '') + ' • ' + fmtDZD(r.fare_dzd), when: fmtDate(r.created_at), tone: 'blue' }));
    (food.data || []).slice(0, 3).forEach((f) => act.push({ title: 'Order ' + f.status, meta: (f.restaurant && f.restaurant.name) + ' • ' + fmtDZD(f.total_dzd), when: fmtDate(f.created_at), tone: f.status === 'delivered' ? 'green' : 'amber' }));
    renderActivity(act.slice(0, 5));
    updateBell(stats.pending_driver_approvals, act.slice(0, 5));
  } catch (e) { goOffline(e && e.offline ? 'API unreachable — showing demo data.' : ('Dashboard failed: ' + (e.message || e.status))); }
}
function renderActivity(items) {
  const el = document.getElementById('recentList');
  if (!el) return;
  if (!items || !items.length) { el.innerHTML = '<div class="empty">No recent activity.</div>'; return; }
  const icons = { ride: '🚗', food: '🍔', driver: '🧑‍✈️', parcel: '📦' };
  el.innerHTML = items.map((a) => '<div class="activity-item"><div class="a-ico ' + (a.tone || '') + '">' + (icons[a.kind] || '•') + '</div><div><div class="a-title">' + esc(a.title) + '</div><div class="a-meta">' + esc(a.meta || '') + ' • ' + esc(a.when || '') + '</div></div></div>').join('');
}
function updateBell(pending, activity) {
  const badge = document.getElementById('bellBadge');
  const n = Number(pending) || 0;
  badge.hidden = n === 0; badge.textContent = n > 99 ? '99+' : String(n);
  if (n > 0) bellRing(document.getElementById('bellBtn'));
  const list = document.getElementById('bellList');
  if (list) list.innerHTML = (activity || []).slice(0, 5).map((a) => '<div class="activity-item"><div class="a-ico ' + (a.tone || '') + '">•</div><div><div class="a-title">' + esc(a.title) + '</div><div class="a-meta">' + esc(a.meta || '') + '</div></div></div>').join('') || '<div class="empty">Nothing new.</div>';
  const pb = document.getElementById('pendingBadge');
  if (pb) { pb.hidden = n === 0; pb.textContent = n > 99 ? '99+' : String(n); }
}

/* ---------------- users ---------------- */
async function loadUsers() {
  const body = document.getElementById('usersBody');
  const q = (document.getElementById('userSearch').value || '').trim();
  const role = document.getElementById('userRoleFilter').value;
  if (state.mode === 'demo') {
    renderUsers(DEMO.users.filter((u) => (!role || u.role === role) && (!q || (u.full_name + u.phone).toLowerCase().includes(q.toLowerCase()))));
    return;
  }
  try {
    const params = new URLSearchParams({ page_size: '50' });
    if (role) params.set('role', role);
    if (q) params.set('q', q);
    const r = await api('/admin/users?' + params.toString());
    renderUsers(r.data || []);
  } catch (e) { goOffline('Users failed — showing demo data.'); }
}
function renderUsers(rows) {
  const body = document.getElementById('usersBody');
  if (!rows.length) { body.innerHTML = '<tr><td colspan="7"><div class="empty">No users found.</div></td></tr>'; return; }
  body.innerHTML = rows.map((u) => '<tr><td><strong>' + esc(u.full_name) + '</strong></td><td class="mono" dir="ltr">' + esc(u.phone) + '</td><td><span class="pill ' + (u.role === 'courier' ? 'blue' : u.role === 'driver' ? 'blue' : u.role === 'admin' || u.role === 'super_admin' ? 'red' : 'grey') + '">' + esc(u.role) + '</span></td><td>' + pebbleStars(u.average_rating) + ' <span class="muted small">(' + (u.ratings_count || 0) + ')</span></td><td>' + statusPill(u.status) + '</td><td class="muted">' + fmtDate(u.created_at) + '</td><td>' +
    (state.mode === 'live' && u.status === 'active' ? '<button class="btn sm ghost-danger" data-suspend="' + esc(u.id) + '">Suspend</button>' : '') +
    (state.mode === 'live' && u.status !== 'active' ? '<button class="btn sm" data-reactivate="' + esc(u.id) + '">Reactivate</button>' : '') +
    '</td></tr>').join('');
  body.querySelectorAll('[data-suspend]').forEach((b) => b.onclick = () => setUserStatus(b.dataset.suspend, 'suspended'));
  body.querySelectorAll('[data-reactivate]').forEach((b) => b.onclick = () => setUserStatus(b.dataset.reactivate, 'active'));
}
async function setUserStatus(id, status) {
  try {
    await api('/admin/users/' + id, 'PATCH', { status });
    toast(status === 'active' ? 'Account reactivated.' : 'Account suspended.');
    loadUsers();
  } catch (e) { toast('Failed: ' + (e.message || e.status), true); }
}

/* ---------------- drivers (manual review queue) ---------------- */
const DOC_LABELS = { driving_licence: 'Driving licence', vehicle_registration: 'Vehicle card', insurance: 'Insurance', national_id: 'ID card', profile_photo: 'Profile photo' };
const REQUIRED_DOCS = ['driving_licence', 'vehicle_registration', 'insurance', 'national_id', 'profile_photo'];
async function loadDrivers() {
  const body = document.getElementById('driversBody');
  const filter = document.getElementById('driverStatusFilter').value;
  if (state.mode === 'demo') {
    let rows = [...DEMO.drivers];
    rows.sort((a, b) => (a.approval_status === 'approved' ? 1 : -1) - (b.approval_status === 'approved' ? 1 : -1));
    if (filter && filter !== 'pending') rows = rows.filter((d) => d.approval_status === filter);
    renderDrivers(rows);
    return;
  }
  try {
    const params = new URLSearchParams({ page_size: '50' });
    if (filter && filter !== 'pending') params.set('approval_status', filter);
    const r = await api('/admin/drivers?' + params.toString());
    let rows = r.data || [];
    if (filter === 'pending') rows = rows.filter((d) => d.approval_status === 'pending_documents' || d.approval_status === 'under_review');
    rows.sort((a, b) => (a.approval_status === 'approved' ? 1 : -1) - (b.approval_status === 'approved' ? 1 : -1));
    renderDrivers(rows);
  } catch (e) { goOffline('Drivers failed — showing demo data.'); }
}
function renderDrivers(rows) {
  const body = document.getElementById('driversBody');
  if (!rows.length) { body.innerHTML = '<tr><td colspan="6"><div class="empty">No drivers in this queue.</div></td></tr>'; return; }
  body.innerHTML = rows.map((d) => {
    const u = d.user || {};
    const v = d.vehicle || {};
    const docsDone = d.docs ? d.docs.filter((x) => x.status === 'approved').length : null;
    return '<tr><td><strong>' + esc(u.full_name || '—') + '</strong><div class="muted small" dir="ltr">' + esc(u.phone || '') + '</div>' + (d.rejection_reason ? '<div class="small" style="color:var(--burgundy)">Rejected: ' + esc(d.rejection_reason) + '</div>' : '') + '</td>' +
      '<td><span class="pill ' + (v.type === 'motorcycle' ? 'amber' : 'blue') + '">' + esc(v.type || '?') + '</span><div class="small">' + esc([v.make, v.model].filter(Boolean).join(' ')) + '</div><div class="muted small">' + esc(v.plate_number || '') + '</div></td>' +
      '<td>' + pebbleStars(d.average_rating) + '<div class="muted small">' + (d.total_trips || 0) + ' trips</div></td>' +
      '<td>' + (docsDone == null ? '<span class="muted small">—</span>' : '<div class="tide" style="width:110px"><div class="fill" style="width:' + (docsDone / 5 * 100) + '%"></div></div><div class="small">' + docsDone + ' / 5 approved</div>') + '</td>' +
      '<td>' + statusPill(d.approval_status) + (d.is_online ? '<div class="small" style="color:var(--green)">● online</div>' : '') + '</td>' +
      '<td><button class="btn sm" data-review="' + esc(d.id) + '">Review</button></td></tr>';
  }).join('');
  body.querySelectorAll('[data-review]').forEach((b) => b.onclick = () => openDriverReview(b.dataset.review));
}
async function openDriverReview(driverId) {
  const detail = document.getElementById('driverDetail');
  detail.innerHTML = '<div class="driver-detail">Loading…</div>';
  detail.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
  if (state.mode === 'demo') {
    const d = DEMO.drivers.find((x) => x.id === driverId);
    renderDriverDetail(d, d.docs || []);
    return;
  }
  try {
    const [drivers, docsRes] = await Promise.all([
      api('/admin/drivers?page_size=50'),
      api('/admin/drivers/' + driverId + '/documents'),
    ]);
    const d = (drivers.data || []).find((x) => x.id === driverId);
    if (!d) { detail.innerHTML = '<div class="driver-detail">Driver not found.</div>'; return; }
    renderDriverDetail(d, docsRes.data || []);
  } catch (e) { detail.innerHTML = '<div class="driver-detail">Could not load documents: ' + esc(e.message || e.status) + '</div>'; }
}
function renderDriverDetail(d, docs) {
  const detail = document.getElementById('driverDetail');
  const u = d.user || {};
  const v = d.vehicle || {};
  const byType = Object.fromEntries(docs.map((x) => [x.type, x]));
  const approvedCount = REQUIRED_DOCS.filter((ty) => byType[ty] && byType[ty].status === 'approved').length;
  const missing = REQUIRED_DOCS.filter((ty) => !(byType[ty] && byType[ty].status === 'approved'));
  const canApprove = d.approval_status === 'under_review' && approvedCount === 5;
  detail.innerHTML = '<div class="driver-detail">' +
    '<h3 style="margin:0 0 4px">' + esc(u.full_name || 'Driver') + ' ' + statusPill(d.approval_status) + '</h3>' +
    '<div class="muted small">' + esc(u.phone || '') + ' • ' + esc(v.type || '?') + ' — ' + esc([v.make, v.model, v.year].filter(Boolean).join(' ')) + ' • ' + esc(v.plate_number || '') + ' • ' + esc(d.city || '') + '</div>' +
    '<div style="margin-top:10px"><div class="small"><strong>Documents approved: ' + approvedCount + ' / 5</strong></div><div class="tide"><div class="fill" style="width:' + (approvedCount / 5 * 100) + '%"></div></div></div>' +
    REQUIRED_DOCS.map((ty) => {
      const doc = byType[ty];
      const st = doc ? doc.status : 'missing';
      const checkCls = st === 'approved' ? 'done' : st === 'rejected' ? 'rejected' : '';
      return '<div class="doc-row"><span class="stroke-check ' + checkCls + '"><svg viewBox="0 0 20 20"><rect class="box" x="1.5" y="1.5" width="17" height="17" rx="4"/><path class="tick" d="M5 10.5 L8.5 14 L15 6.5"/></svg></span>' +
        '<span class="doc-name">' + esc(DOC_LABELS[ty]) + '</span>' + statusPill(st) +
        (doc && doc.file_url && !String(doc.file_url).startsWith('seed://') ? '<a href="' + esc(doc.file_url) + '" target="_blank" rel="noopener">View</a>' : '<span class="muted small">' + (doc ? 'on file' : 'not uploaded') + '</span>') +
        (state.mode === 'live' && doc && doc.status !== 'approved' ? '<button class="btn sm" data-doc-approve="' + esc(doc.id) + '">Approve doc</button><button class="btn sm ghost-danger" data-doc-reject="' + esc(doc.id) + '">Reject</button>' : '') +
        '</div>';
    }).join('') +
    (d.rejection_reason ? '<div class="lock-note" style="background:var(--red-bg);color:var(--burgundy)">Rejection reason: ' + esc(d.rejection_reason) + '</div>' : '') +
    (!canApprove && d.approval_status !== 'approved' ? '<div class="lock-note">🔒 Approve is locked until ALL 5 documents are verified' + (missing.length ? ' — still missing: ' + missing.map((m) => DOC_LABELS[m]).join(', ') : '') + (d.approval_status === 'pending_documents' ? ' (driver has not uploaded all documents yet).' : '.') + '</div>' : '') +
    '<div class="review-actions domino-row" id="reviewActions">' +
      '<button class="btn primary" id="approveDriverBtn" ' + (canApprove && state.mode === 'live' ? '' : 'disabled') + '>✓ Approve driver</button>' +
      '<button class="btn danger" id="rejectDriverBtn" ' + (state.mode === 'live' && d.approval_status !== 'approved' && d.approval_status !== 'rejected' ? '' : 'disabled') + '>✕ Reject driver</button>' +
    '</div>' +
    '<div class="reason-box" id="rejectBox" hidden><label class="small" style="font-weight:700">Rejection reason (required — shown to the driver)</label><textarea id="rejectReason" placeholder="e.g. Vehicle card is unreadable"></textarea><div style="margin-top:8px"><button class="btn danger send-btn" id="rejectSubmit">Send rejection <span class="plane">✈</span></button></div></div>' +
    '</div>';
  detail.querySelectorAll('[data-doc-approve]').forEach((b) => b.onclick = () => reviewDoc(d.id, b.dataset.docApprove, 'approved'));
  detail.querySelectorAll('[data-doc-reject]').forEach((b) => b.onclick = () => {
    const reason = window.prompt('Reason for rejecting this document (shown to the driver):');
    if (reason && reason.trim()) reviewDoc(d.id, b.dataset.docReject, 'rejected', reason.trim());
  });
  const approveBtn = document.getElementById('approveDriverBtn');
  if (approveBtn) approveBtn.onclick = async () => {
    dominoTip(document.getElementById('reviewActions'));
    try {
      await api('/admin/drivers/' + d.id + '/approve', 'POST', {});
      likeBurst(approveBtn);
      toast('Driver approved — they can now go online.');
      loadDrivers();
      openDriverReview(d.id);
    } catch (e) { toast('Approve failed: ' + (e.message || e.status), true); }
  };
  const rejectBtn = document.getElementById('rejectDriverBtn');
  if (rejectBtn) rejectBtn.onclick = () => { document.getElementById('rejectBox').hidden = false; document.getElementById('rejectReason').focus(); };
  const rejectSubmit = document.getElementById('rejectSubmit');
  if (rejectSubmit) rejectSubmit.onclick = () => {
    const reason = document.getElementById('rejectReason').value.trim();
    if (!reason) { toast('A reason is required to reject.', true); return; }
    planeFly(rejectSubmit, async () => {
      try {
        await api('/admin/drivers/' + d.id + '/reject', 'POST', { reason });
        toast('Driver rejected with reason.');
        loadDrivers();
        openDriverReview(d.id);
      } catch (e) { toast('Reject failed: ' + (e.message || e.status), true); }
    });
  };
}
async function reviewDoc(driverId, docId, status, reason) {
  try {
    await api('/admin/drivers/' + driverId + '/documents/' + docId + '/review', 'POST', { status, ...(reason ? { reason } : {}) });
    toast('Document ' + status + '.');
    openDriverReview(driverId);
  } catch (e) { toast('Document review failed: ' + (e.message || e.status), true); }
}

/* ---------------- orders ---------------- */
const RIDE_STATUSES = ['searching', 'offered', 'counter_offered', 'accepted', 'matched', 'driver_en_route', 'arrived', 'in_progress', 'completed', 'cancelled', 'no_driver_found'];
const FOOD_STATUSES = ['placed', 'confirmed', 'preparing', 'ready', 'picked_up', 'delivered', 'cancelled'];
async function loadOrders() {
  const body = document.getElementById('ordersBody');
  const tab = state.ordersTab;
  const statusFilter = document.getElementById('orderStatusFilter').value;
  const sel = document.getElementById('orderStatusFilter');
  const opts = tab === 'rides' ? RIDE_STATUSES : tab === 'food' ? FOOD_STATUSES : [...RIDE_STATUSES, ...FOOD_STATUSES];
  sel.innerHTML = '<option value="">' + t('all_status') + '</option>' + opts.map((s) => '<option value="' + s + '"' + (s === statusFilter ? ' selected' : '') + '>' + s + '</option>').join('');
  if (state.mode === 'demo') {
    const rides = tab !== 'food' ? DEMO.rides.map((r) => ({ kind: 'ride', id: r.id, customer: r.rider, detail: r.pickup + ' → ' + r.dropoff + ' • ' + r.vehicle_type, total: r.fare_dzd, status: r.status, created_at: r.created_at })) : [];
    const food = tab !== 'rides' ? DEMO.foodOrders.map((f) => ({ kind: 'food', id: f.id, customer: f.customer, detail: f.restaurant + ' — ' + f.items, total: f.total_dzd, status: f.status, created_at: f.created_at })) : [];
    renderOrders([...rides, ...food].filter((o) => !statusFilter || o.status === statusFilter).sort((a, b) => b.created_at.localeCompare(a.created_at)));
    return;
  }
  try {
    const rows = [];
    if (tab !== 'food') {
      const params = new URLSearchParams({ page_size: '50' });
      if (statusFilter) params.set('status', statusFilter);
      const r = await api('/admin/rides?' + params.toString());
      (r.data || []).forEach((x) => rows.push({ kind: 'ride', id: x.id, customer: x.rider_id, detail: (x.pickup_text || '') + ' → ' + (x.dropoff_text || '') + ' • ' + x.vehicle_type, total: x.fare_dzd, status: x.status, created_at: x.created_at }));
    }
    if (tab !== 'rides') {
      const params = new URLSearchParams({ page_size: '50' });
      if (statusFilter && FOOD_STATUSES.includes(statusFilter)) params.set('status', statusFilter);
      const f = await api('/admin/food-orders?' + params.toString());
      (f.data || []).forEach((x) => rows.push({ kind: 'food', id: x.id, customer: (x.user && x.user.full_name) || x.user_id, detail: ((x.restaurant && x.restaurant.name) || '') + ' — ' + (x.items || []).map((i) => i.name + ' ×' + i.quantity).join(', '), total: x.total_dzd, status: x.status, created_at: x.created_at }));
    }
    rows.sort((a, b) => b.created_at.localeCompare(a.created_at));
    renderOrders(rows.filter((o) => !statusFilter || o.status === statusFilter));
  } catch (e) { goOffline('Orders failed — showing demo data.'); }
}
function renderOrders(rows) {
  const body = document.getElementById('ordersBody');
  if (!rows.length) { body.innerHTML = '<tr><td colspan="6"><div class="empty">No orders found.</div></td></tr>'; return; }
  body.innerHTML = rows.map((o) => '<tr><td><span class="pill ' + (o.kind === 'food' ? 'amber' : 'blue') + '">' + o.kind + '</span><div class="muted small mono">' + esc(String(o.id).slice(0, 8)) + '…</div></td><td>' + esc(o.customer) + '</td><td>' + esc(o.detail) + '</td><td class="mono">' + fmtDZD(o.total) + '</td><td>' + statusPill(o.status) + '</td><td class="muted">' + fmtDate(o.created_at) + '</td></tr>').join('');
}

/* ---------------- deliveries ---------------- */
const PARCEL_STAGES = ['created', 'driver_assigned', 'picked_up', 'in_transit', 'at_hub', 'out_for_delivery', 'delivered'];
const FOOD_STAGES = ['placed', 'confirmed', 'preparing', 'ready', 'picked_up', 'delivered'];
async function loadDeliveries() {
  const tab = state.deliveriesTab;
  if (state.mode === 'demo') {
    const rows = [];
    if (tab === 'all' || tab === 'parcels') DEMO.parcels.forEach((p) => rows.push({ kind: 'parcel', id: p.id, type: 'Parcel', route: p.route, price: p.price_dzd, status: p.status, stage: p.current_stage, created_at: p.created_at }));
    if (tab === 'all' || tab === 'goods') DEMO.goods.forEach((g) => rows.push({ kind: 'goods', id: g.id, type: 'Goods • ' + g.category, route: g.route, price: g.price_dzd, status: g.status, stage: g.status, created_at: g.created_at }));
    if (tab === 'all' || tab === 'food') DEMO.foodOrders.forEach((f) => rows.push({ kind: 'food', id: f.id, type: 'Food • ' + f.restaurant, route: f.items, price: f.total_dzd, status: f.status, stage: f.status, created_at: f.created_at }));
    renderDeliveries(rows.sort((a, b) => b.created_at.localeCompare(a.created_at)));
    return;
  }
  try {
    const rows = [];
    if (tab === 'all' || tab === 'parcels') {
      const r = await api('/admin/parcels?page_size=50');
      (r.data || []).forEach((p) => rows.push({ kind: 'parcel', id: p.id, type: 'Parcel • ' + p.size, route: (p.pickup_text || '') + ' → ' + (p.dropoff_text || ''), price: p.price_dzd, status: p.status, stage: p.current_stage, created_at: p.created_at }));
    }
    if (tab === 'all' || tab === 'goods') {
      const r = await api('/admin/goods-deliveries?page_size=50');
      (r.data || []).forEach((g) => rows.push({ kind: 'goods', id: g.id, type: 'Goods • ' + g.category, route: (g.pickup_text || '') + ' → ' + (g.dropoff_text || ''), price: g.fare_dzd, status: g.status, stage: g.status, created_at: g.created_at }));
    }
    if (tab === 'all' || tab === 'food') {
      const r = await api('/admin/food-orders?page_size=50');
      (r.data || []).forEach((f) => rows.push({ kind: 'food', id: f.id, type: 'Food • ' + ((f.restaurant && f.restaurant.name) || ''), route: (f.items || []).map((i) => i.name + ' ×' + i.quantity).join(', '), price: f.total_dzd, status: f.status, stage: f.status, created_at: f.created_at }));
    }
    rows.sort((a, b) => b.created_at.localeCompare(a.created_at));
    renderDeliveries(rows);
  } catch (e) { goOffline('Deliveries failed — showing demo data.'); }
}
function renderDeliveries(rows) {
  const body = document.getElementById('deliveriesBody');
  if (!rows.length) { body.innerHTML = '<tr><td colspan="6"><div class="empty">No deliveries found.</div></td></tr>'; return; }
  body.innerHTML = rows.map((o) => '<tr data-delivery="' + esc(o.kind + ':' + o.id) + '" style="cursor:pointer"><td><span class="pill ' + (o.kind === 'parcel' ? 'blue' : o.kind === 'food' ? 'amber' : 'grey') + '">' + o.kind + '</span></td><td>' + esc(o.type) + '</td><td>' + esc(o.route) + '</td><td class="mono">' + fmtDZD(o.price) + '</td><td>' + statusPill(o.status) + '</td><td class="muted">' + fmtDate(o.created_at) + '</td></tr>').join('');
  body.querySelectorAll('[data-delivery]').forEach((tr) => tr.onclick = () => {
    const [kind, id] = tr.dataset.delivery.split(':');
    const row = rows.find((r) => r.kind === kind && String(r.id).startsWith(id));
    const detail = document.getElementById('deliveryDetail');
    if (!row) return;
    const stages = kind === 'parcel' ? PARCEL_STAGES : kind === 'food' ? FOOD_STAGES : ['created', 'searching', 'matched', 'picked_up', 'in_transit', 'delivered'];
    detail.innerHTML = '<div class="driver-detail"><strong>' + esc(row.type) + '</strong> ' + statusPill(row.status) + '<div class="muted small">' + esc(row.route) + ' • ' + fmtDZD(row.price) + '</div>' + stepTrack(stages, row.stage) + '<div class="small muted">Delivery confirmed by PIN only — never QR/barcode.</div></div>';
  });
}

/* ---------------- analytics ---------------- */
async function loadAnalytics() {
  if (state.mode === 'demo') {
    const f = DEMO.finance;
    document.getElementById('anGross').textContent = fmtDZD(f.gross_dzd);
    document.getElementById('anCommission').textContent = fmtDZD(f.commission_dzd);
    document.getElementById('anCommissionSub').textContent = '15% of gross';
    document.getElementById('anNet').textContent = fmtDZD(f.net_dzd);
    document.getElementById('anCashDigital').textContent = fmtDZD(f.cash_dzd) + ' / ' + fmtDZD(f.digital_dzd);
    barChart(document.getElementById('analyticsChart'), DEMO.chart7, last7Labels());
    return;
  }
  try {
    const [fin, rides, parcels, food, goods] = await Promise.all([
      api('/admin/finance'), api('/admin/rides?page_size=100'), api('/admin/parcels?page_size=100'),
      api('/admin/food-orders?page_size=100'), api('/admin/goods-deliveries?page_size=100'),
    ]);
    document.getElementById('anGross').textContent = fmtDZD(fin.gross_dzd);
    document.getElementById('anCommission').textContent = fmtDZD(fin.commission_dzd);
    document.getElementById('anCommissionSub').textContent = 'Commission rate in Settings';
    document.getElementById('anNet').textContent = fmtDZD(fin.net_dzd);
    document.getElementById('anCashDigital').textContent = fmtDZD(fin.cash_dzd) + ' / ' + fmtDZD(fin.digital_dzd);
    const series = bucket7([...(rides.data || []), ...(parcels.data || []), ...(food.data || []), ...(goods.data || [])]);
    barChart(document.getElementById('analyticsChart'), series, last7Labels());
  } catch (e) { goOffline('Analytics failed — showing demo data.'); }
}

/* ---------------- settings ---------------- */
async function loadSettings() {
  if (state.mode === 'demo') { fillConfig(DEMO.config); return; }
  try {
    const cfg = await api('/admin/config');
    fillConfig(cfg);
  } catch (e) { goOffline('Settings failed — showing demo data.'); }
}
function fillConfig(cfg) {
  state.cache.config = cfg;
  document.querySelectorAll('[data-cfg]').forEach((el) => {
    const v = cfg[el.dataset.cfg];
    if (v !== undefined) el.value = v;
  });
  document.getElementById('serviceCities').value = (cfg.service_cities || []).join(', ');
  document.getElementById('configMeta').textContent = cfg.updated_at ? ('Last updated ' + fmtDate(cfg.updated_at)) : '';
}
async function saveConfig() {
  const body = {};
  document.querySelectorAll('[data-cfg]').forEach((el) => {
    const raw = el.value.trim();
    if (raw === '') return;
    body[el.dataset.cfg] = el.type === 'number' ? Number(raw) : raw;
  });
  const cities = document.getElementById('serviceCities').value.split(',').map((s) => s.trim()).filter(Boolean);
  if (cities.length) body.service_cities = cities;
  try {
    const cfg = await api('/admin/config', 'PATCH', body);
    fillConfig(cfg);
    toast('Settings saved.');
  } catch (e) {
    if (e.status === 403) toast('Not allowed: pricing/commission changes require super_admin.', true);
    else toast('Save failed: ' + (e.message || e.status), true);
  }
}

/* ---------------- wiring + init ---------------- */
function bindTabs(containerId, get, set) {
  const box = document.getElementById(containerId);
  if (!box) return;
  box.querySelectorAll('button').forEach((b) => b.onclick = () => {
    box.querySelectorAll('button').forEach((x) => x.classList.remove('active'));
    b.classList.add('active');
    set(b.dataset.tab);
    ({ dashboard: loadDashboard, users: loadUsers, drivers: loadDrivers, orders: loadOrders, deliveries: loadDeliveries, analytics: loadAnalytics, settings: loadSettings })[state.section]();
  });
}
function init() {
  applyI18n();
  document.getElementById('apiBase').value = apiBase();
  document.getElementById('loginBtn').onclick = loginFlow;
  document.getElementById('loginOtp').addEventListener('keydown', (e) => { if (e.key === 'Enter') loginFlow(); });
  document.getElementById('loginPhone').addEventListener('keydown', (e) => { if (e.key === 'Enter') loginFlow(); });
  document.getElementById('demoModeBtn').onclick = () => { showApp(); setMode('demo'); };
  document.getElementById('logoutBtn').onclick = () => {
    state.token = null; state.user = null;
    localStorage.removeItem('bubu_admin_token'); localStorage.removeItem('bubu_admin_user');
    showLogin();
  };
  document.querySelectorAll('.nav-item').forEach((b) => b.onclick = () => switchSection(b.dataset.section));
  document.getElementById('hamburger').onclick = () => document.getElementById('sidebar').classList.toggle('open');
  document.getElementById('langSwitch').querySelectorAll('button').forEach((b) => b.onclick = () => {
    LANG = b.dataset.lang; localStorage.setItem('bubu_admin_lang', LANG); applyI18n();
    loadSection(state.section);
  });
  document.getElementById('modeToggle').onclick = () => {
    if (state.mode === 'live') setMode('demo');
    else if (state.token) setMode('live');
    else showLogin();
  };
  document.getElementById('bellBtn').onclick = () => {
    const p = document.getElementById('bellPanel');
    p.hidden = !p.hidden;
    if (!p.hidden) bellRing(document.getElementById('bellBtn'));
  };
  document.addEventListener('click', (e) => {
    const p = document.getElementById('bellPanel');
    if (p && !p.hidden && !e.target.closest('#bellBtn') && !e.target.closest('#bellPanel')) p.hidden = true;
  });
  bindTabs('ordersTabs', null, (v) => { state.ordersTab = v; });
  bindTabs('deliveriesTabs', null, (v) => { state.deliveriesTab = v; });
  document.getElementById('userSearch').addEventListener('input', () => loadUsers());
  document.getElementById('userRoleFilter').onchange = () => loadUsers();
  document.getElementById('userRefresh').onclick = () => loadUsers();
  document.getElementById('driverStatusFilter').onchange = () => loadDrivers();
  document.getElementById('driverRefresh').onclick = () => loadDrivers();
  document.getElementById('orderStatusFilter').onchange = () => loadOrders();
  document.getElementById('orderRefresh').onclick = () => loadOrders();
  document.getElementById('deliveryRefresh').onclick = () => loadDeliveries();
  document.getElementById('saveConfig').onclick = saveConfig;
  document.getElementById('saveApiBase').onclick = () => {
    const v = document.getElementById('apiBaseSettings').value.trim().replace(/\/$/, '');
    if (v) { localStorage.setItem('bubu_admin_api', v); toast('API base saved. Reloading data…'); loadSection(state.section); }
  };
  document.getElementById('apiBase').addEventListener('change', (e) => {
    const v = e.target.value.trim().replace(/\/$/, '');
    if (v) localStorage.setItem('bubu_admin_api', v);
  });
  if (state.token) { showApp(); setMode('live'); }
  else showLogin();
}
document.addEventListener('DOMContentLoaded', init);
