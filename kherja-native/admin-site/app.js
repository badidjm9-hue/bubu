/* BUBU Admin — standalone admin site (separate from the Android/iOS apps
   and from backend/admin/admin.html, which is untouched).
   Reads live data from the BUBU API when the server runs; falls back to
   seeded demo data (board numbers) when offline. Official colours, DZD,
   AR/FR/EN chrome. Micro-interactions: see moments.css / moments.js
   (UI Moments, MIT — original implementations, see the header there). */
'use strict';

/* ---------------- i18n (chrome strings; data stays as stored) ---------------- */
const I18N = {
  en: { login_title: 'BuBu Admin', login_sub: 'Sign in with your admin phone number.', phone: 'Phone number', otp: '4-digit code', send_code: 'Send code', verify: 'Verify & sign in', view_demo: 'View demo data without signing in', api_base: 'API base URL', api_base_hint: 'Local dev default. Production: https://bubu-api.onrender.com/api/v1 — the API must be started with CORS_ORIGINS set to this site’s origin.', nav_dashboard: 'Dashboard', nav_users: 'Users', nav_drivers: 'Drivers', nav_rides: 'Rides', nav_deliveries: 'Deliveries', nav_parcels: 'Parcels', nav_finance: 'Finance', nav_commissions: 'Commissions', nav_pricing: 'Pricing', nav_staff: 'Staff', nav_analytics: 'Analytics', nav_audit: 'Audit Logs', nav_offline: 'Offline Mesh', nav_sos: 'SOS Incidents', nav_settings: 'Settings', logout: 'Log out', recent_activity: 'Recent Activity', kpi_rides: 'Total Rides', kpi_deliveries: 'Total Deliveries', kpi_active_drivers: 'Active Drivers', kpi_commission: 'Commission Earned', activity_overview: 'Activity Overview', activity_hint: 'Orders per day, last 7 days (rides + parcels + food).', recent_hint: 'Latest rides, orders and driver events.', users_hint: 'Search by name or phone. Suspend or reactivate an account.', search_users: 'Search name or phone…', all_roles: 'All roles', refresh: 'Refresh', th_name: 'Name', th_phone: 'Phone', th_role: 'Role', th_rating: 'Rating', th_status: 'Status', th_joined: 'Joined', drivers_review: 'Drivers review queue', drivers_hint: 'Manual review: a driver stays pending until ALL 5 documents are verified, then an admin approves or rejects (reject needs a reason). Approved drivers can go online.', pending_first: 'Pending first', all: 'All', th_driver: 'Driver', th_drivers: 'Drivers', th_vehicle: 'Vehicle', th_docs: 'Documents', tab_all: 'All', tab_rides: 'Rides', tab_food: 'Food', tab_parcels: 'Parcels', tab_goods: 'Goods', all_status: 'All statuses', rides_hint: 'Live & historical rides. Details opens the negotiation audit (initial offer vs final agreed fare, all driver offers). Cancel is the real ride-cancel endpoint.', th_order: 'Order', th_customer: 'Customer', th_detail: 'Detail', th_total: 'Total', th_date: 'Date', deliveries_hint: 'Food and goods deliveries. Delivery is confirmed by PIN only — never QR/barcode.', th_delivery: 'Delivery', th_type: 'Type', th_route: 'Route', th_price: 'Price', an_gross: 'Gross revenue', an_gross_sub: 'Paid payments (DZD)', an_commission: 'Commission', an_net: 'Net', an_net_sub: 'Gross − commission', an_cash: 'Cash / Digital', an_cash_sub: 'Paid payments split', an_chart: 'Orders per day', an_chart_hint: 'Last 7 days, all order types.', pricing: 'Pricing & commission', pricing_hint: 'Pricing, fees and commission require super_admin. Other fields need config.edit.', save: 'Save settings', api_settings: 'API connection', api_settings_hint: 'Change the API base URL. The API must be started with CORS_ORIGINS set to this site’s origin.' , see_all: 'See all', export_csv: 'Export CSV',
  tab_active: 'Active', tab_cancelled: 'Cancelled', tab_online: 'Online now', tab_doc_review: 'Doc review',
  tab_pin_pending: 'Awaiting PIN', tab_pin_verified: 'PIN Verified',
  th_ride: 'Ride', th_parcel: 'Parcel',
  th_sender_recipient: 'Sender \u2192 Recipient', th_destination: 'Destination', th_pin_status: 'PIN Status',
  th_fare: 'Fare', th_user: 'User', th_kind: 'Type', th_amount: 'Amount',
  th_description: 'Description', th_ledger: 'Ledger', th_setting: 'Setting', th_value: 'Value',
  th_actor: 'Actor', th_action: 'Action', th_target: 'Target', th_details: 'Details',
  th_hub: 'Hub', th_online: 'Online now', th_tier: 'Tier', th_where: 'Where it lives',
  th_permissions: 'Permissions', all_targets: 'All targets',
  parcels_hint: 'Parcel tracking with PIN-only recipient verification. PIN Verified means the recipient confirmed with the 4-digit PIN; anything not delivered is still PIN Pending.',
  fin_gross: 'Gross revenue', fin_gross_sub: 'Paid payments (DZD)', fin_commission: 'Commission Earned',
  fin_settled: 'Driver Payouts', fin_payouts_sub: 'Paid withdrawals (DZD)', fin_net: 'Net', fin_net_sub: 'Gross \u2212 commission',
  fin_ledger: 'Financial ledger', fin_ledger_hint: 'Real ledger rows from the server (transactions). Filter by date; export downloads exactly the rows shown.',
  com_earned: 'Commission Earned', com_gross: 'Gross revenue', com_gross_sub: 'Paid payments (DZD)',
  com_payouts: 'Driver Payouts', com_payouts_sub: 'Paid withdrawals (DZD)', com_cash_digital: 'Cash / Digital', com_cash_digital_sub: 'Paid payments split',
  com_verify: 'Verify a digital payment', com_verify_hint: 'There is no automatic receipt queue: an admin verifies the transfer off-system (BaridiMob, Chargily or Flexy) and then confirms it here by payment ID. Only digital payments use this \u2014 cash is confirmed by the driver in the app. Super_admin only.',
  com_confirm: 'Confirm payment', com_history: 'Commission ledger',
  com_history_hint: 'Commission rows from the real financial ledger (kind = commission). A driver whose commission is settled appears here as a ledger row, not as a receipt in a queue.',
  pricing_reference: 'Passenger-app reference fares (read-only)',
  pricing_reference_hint: 'These are the negotiation starting fares shown in the passenger app \u2014 they are set in the apps, not in the server config above, so they cannot be edited here. The server enforces the base + per-km rates above for estimates.',
  staff_hint: 'Super_admin only. Staff are admin-role accounts with explicit permission rows (22 real permissions). A staff member sees only what their permissions allow \u2014 the server enforces it too.',
  staff_new: 'Add staff member', staff_perms: 'Permissions', staff_create: 'Create staff account', staff_list: 'Staff accounts',
  audit_hint: 'Real staff-activity log from the server (audit_log + admin_actions). The backend stores no IP addresses, so none are shown.',
  off_pending: 'Pending SMS', off_pending_sub: 'Awaiting dispatch', off_dispatched: 'Dispatched', off_dispatched_sub: 'Sent to drivers',
  off_matched: 'Matched', off_matched_sub: 'Driver accepted \u2192 ride created', off_expired: 'Expired', off_expired_sub: '30-minute TTL, then expired',
  offline_hint: 'Honest scope: there is no BLE mesh backend \u2014 no relay devices, hop counts or signal telemetry exist. This monitors the real SMS offline requests (passenger without internet \u2192 SMS \u2192 driver must be online \u2192 confirmation returns by SMS). A request expires after 30 minutes if no driver accepts.',
  sos_hint: 'Honest scope: there is no SOS incident backend \u2014 no SOS reports, live locations or dispatch actions are stored by the server. Nothing below is an incident. If a passenger or driver reports an emergency, use the real support phone.',
  platform_settings: 'Platform settings', platform_settings_hint: 'Settlement accounts, enabled wilayas & safety policy. Pricing lives under Pricing; this page only shows real platform values.',
  open_audit: 'Review staff security events \u2014 open Audit Logs',
  an_hubs: 'Regional hubs', an_hubs_hint: 'Service cities from the live config, with real driver counts per city. Per-city order volume and GMV are not stored by the backend, so they are not shown here.' },
  fr: { login_title: 'BuBu Admin', login_sub: 'Connectez-vous avec votre numéro admin.', phone: 'Numéro de téléphone', otp: 'Code à 4 chiffres', send_code: 'Envoyer le code', verify: 'Vérifier et se connecter', view_demo: 'Voir les données démo sans connexion', api_base: 'URL de base de l’API', api_base_hint: 'Défaut local. Production : https://bubu-api.onrender.com/api/v1 — l’API doit démarrer avec CORS_ORIGINS réglé sur l’origine de ce site.', nav_dashboard: 'Tableau de bord', nav_users: 'Utilisateurs', nav_drivers: 'Chauffeurs', nav_rides: 'Courses', nav_deliveries: 'Livraisons', nav_parcels: 'Colis', nav_finance: 'Finances', nav_commissions: 'Commissions', nav_pricing: 'Tarifs', nav_staff: 'Équipe', nav_analytics: 'Analyses', nav_audit: 'Journal d’audit', nav_offline: 'Mesh hors ligne', nav_sos: 'Incidents SOS', nav_settings: 'Réglages', logout: 'Déconnexion', recent_activity: 'Activité récente', kpi_rides: 'Courses totales', kpi_deliveries: 'Livraisons totales', kpi_active_drivers: 'Chauffeurs actifs', kpi_commission: 'Commission gagnée', activity_overview: 'Aperçu de l’activité', activity_hint: 'Commandes par jour, 7 derniers jours (courses + colis + repas).', recent_hint: 'Dernières courses, commandes et événements chauffeurs.', users_hint: 'Recherche par nom ou téléphone. Suspendre ou réactiver un compte.', search_users: 'Rechercher nom ou téléphone…', all_roles: 'Tous les rôles', refresh: 'Actualiser', th_name: 'Nom', th_phone: 'Téléphone', th_role: 'Rôle', th_rating: 'Note', th_status: 'Statut', th_joined: 'Inscrit', drivers_review: 'File d’examen des chauffeurs', drivers_hint: 'Examen manuel : un chauffeur reste en attente jusqu’à ce que les 5 documents soient vérifiés, puis un admin accepte ou refuse (un motif est requis pour refuser). Les chauffeurs approuvés peuvent se mettre en ligne.', pending_first: 'En attente d’abord', all: 'Tous', th_driver: 'Chauffeur', th_drivers: 'Chauffeurs', th_vehicle: 'Véhicule', th_docs: 'Documents', tab_all: 'Tous', tab_rides: 'Courses', tab_food: 'Repas', tab_parcels: 'Colis', tab_goods: 'Marchandises', all_status: 'Tous les statuts', rides_hint: 'Courses en direct & historiques. Détails ouvre l’audit de négociation (offre initiale vs tarif final, toutes les offres). Annuler utilise le vrai endpoint.', th_order: 'Commande', th_customer: 'Client', th_detail: 'Détail', th_total: 'Total', th_date: 'Date', deliveries_hint: 'Livraisons de repas et de marchandises. Livraison confirmée par PIN uniquement — jamais par QR/code-barres.', th_delivery: 'Livraison', th_type: 'Type', th_route: 'Trajet', th_price: 'Prix', an_gross: 'Revenu brut', an_gross_sub: 'Paiements payés (DZD)', an_commission: 'Commission', an_net: 'Net', an_net_sub: 'Brut − commission', an_cash: 'Cash / Digital', an_cash_sub: 'Répartition des paiements payés', an_chart: 'Commandes par jour', an_chart_hint: '7 derniers jours, tous types de commandes.', pricing: 'Tarifs & commission', pricing_hint: 'Tarifs, frais et commission exigent super_admin. Les autres champs exigent config.edit.', save: 'Enregistrer', api_settings: 'Connexion API', api_settings_hint: 'Changer l’URL de base de l’API. L’API doit démarrer avec CORS_ORIGINS réglé sur l’origine de ce site.' },
  ar: { login_title: 'BuBu Admin', login_sub: 'سجّل الدخول برقم هاتف المشرف.', phone: 'رقم الهاتف', otp: 'الرمز المكوّن من 4 أرقام', send_code: 'إرسال الرمز', verify: 'تحقّق وسجّل الدخول', view_demo: 'عرض البيانات التجريبية بدون تسجيل', api_base: 'رابط API', api_base_hint: 'الافتراضي للتطوير المحلي. للإنتاج: https://bubu-api.onrender.com/api/v1 — يجب تشغيل API مع CORS_ORIGINS مضبوط على مصدر هذا الموقع.', nav_dashboard: 'لوحة التحكم', nav_users: 'المستخدمون', nav_drivers: 'السائقون', nav_rides: 'الرحلات', nav_deliveries: 'التوصيل', nav_parcels: 'الطرود', nav_finance: 'المالية', nav_commissions: 'العمولات', nav_pricing: 'الأسعار', nav_staff: 'الموظفون', nav_analytics: 'التحليلات', nav_audit: 'سجل التدقيق', nav_offline: 'شبكة دون اتصال', nav_sos: 'حوادث SOS', nav_settings: 'الإعدادات', logout: 'تسجيل الخروج', recent_activity: 'النشاط الأخير', kpi_rides: 'مجموع الرحلات', kpi_deliveries: 'مجموع التوصيلات', kpi_active_drivers: 'السائقون النشطون', kpi_commission: 'العمولة المكتسبة', activity_overview: 'نظرة على النشاط', activity_hint: 'الطلبات في اليوم، آخر 7 أيام (رحلات + طرود + طعام).', recent_hint: 'أحدث الرحلات والطلبات وأحداث السائقين.', users_hint: 'ابحث بالاسم أو الهاتف. أوقف الحساب أو أعد تفعيله.', search_users: 'ابحث بالاسم أو الهاتف…', all_roles: 'كل الأدوار', refresh: 'تحديث', th_name: 'الاسم', th_phone: 'الهاتف', th_role: 'الدور', th_rating: 'التقييم', th_status: 'الحالة', th_joined: 'انضم', drivers_review: 'قائمة مراجعة السائقين', drivers_hint: 'مراجعة يدوية: يبقى السائق قيد الانتظار حتى يتم التحقق من كل الوثائق الخمس، ثم يقبل المشرف أو يرفض (الرفض يحتاج سبباً). السائقون المقبولون يمكنهم الاتصال.', pending_first: 'قيد الانتظار أولاً', all: 'الكل', th_driver: 'السائق', th_drivers: 'السائقون', th_vehicle: 'المركبة', th_docs: 'الوثائق', tab_all: 'الكل', tab_rides: 'الرحلات', tab_food: 'الطعام', tab_parcels: 'الطرود', tab_goods: 'البضائع', all_status: 'كل الحالات', rides_hint: 'رحلات مباشرة وتاريخية. التفاصيل تفتح تدقيق التفاوض (العرض الأول مقابل السعر النهائي، كل عروض السائقين). الإلغاء يستخدم نقطة النهاية الحقيقية.', th_order: 'الطلب', th_customer: 'الزبون', th_detail: 'التفاصيل', th_total: 'المجموع', th_date: 'التاريخ', deliveries_hint: 'توصيل الطعام والبضائع. يتم تأكيد التوصيل بالرمز PIN فقط — وليس QR أو باركود.', th_delivery: 'التوصيل', th_type: 'النوع', th_route: 'المسار', th_price: 'السعر', an_gross: 'الإيراد الإجمالي', an_gross_sub: 'المدفوعات المدفوعة (دج)', an_commission: 'العمولة', an_net: 'الصافي', an_net_sub: 'الإجمالي − العمولة', an_cash: 'نقدي / رقمي', an_cash_sub: 'تقسيم المدفوعات المدفوعة', an_chart: 'الطلبات في اليوم', an_chart_hint: 'آخر 7 أيام، كل أنواع الطلبات.', pricing: 'الأسعار والعمولة', pricing_hint: 'الأسعار والرسوم والعمولة تتطلب super_admin. الحقول الأخرى تتطلب config.edit.', save: 'حفظ الإعدادات', api_settings: 'اتصال API', api_settings_hint: 'غيّر رابط API. يجب تشغيل API مع CORS_ORIGINS مضبوط على مصدر هذا الموقع.' },
};
let LANG = localStorage.getItem('bubu_admin_lang') || 'en';
function t(key) { return (I18N[LANG] && I18N[LANG][key]) || I18N.en[key] || key; }
function applyI18n() {
  document.documentElement.lang = LANG;
  document.documentElement.dir = LANG === 'ar' ? 'rtl' : 'ltr';
  document.querySelectorAll('[data-i18n]').forEach((el) => { el.textContent = t(el.dataset.i18n); });
  document.querySelectorAll('[data-i18n-ph]').forEach((el) => { el.placeholder = t(el.dataset.i18nPh); });
  document.querySelectorAll('#langSwitch button').forEach((b) => b.classList.toggle('active', b.dataset.lang === LANG));
  const titles = { dashboard: t('nav_dashboard'), users: t('nav_users'), drivers: t('nav_drivers'), rides: t('nav_rides'), deliveries: t('nav_deliveries'), parcels: t('nav_parcels'), finance: t('nav_finance'), commissions: t('nav_commissions'), pricing: t('nav_pricing'), staff: t('nav_staff'), analytics: t('nav_analytics'), audit: t('nav_audit'), offline: t('nav_offline'), sos: t('nav_sos'), settings: t('nav_settings') };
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
    { id: 'u3', phone: '+213555111222', full_name: 'Mohamed S.', role: 'driver', status: 'active', language: 'ar', average_rating: 4.9, ratings_count: 18, created_at: '2026-11-30T09:00:00Z' },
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
    { id: 'r1', rider: 'Samira', driver: 'Ahmed B.', pickup: 'Hay Hydra, Algiers', dropoff: 'Grande Poste, Algiers', vehicle_type: 'car', status: 'completed', fare_dzd: 320, created_at: new Date(Date.now() - 2 * 3600e3).toISOString() },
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
    { kind: 'driver', title: 'New Driver', meta: 'Mohamed S. • Toyota Corolla • awaiting document review', when: '1 h ago', tone: 'amber' },
    { kind: 'parcel', title: 'Parcel Delivered', meta: 'Hay Hydra → Grande Poste • 450 DZD • PIN confirmed', when: '2 h ago', tone: 'green' },
  ],
  chart7: [1820, 2310, 1980, 2740, 3120, 2890, 3320],
  /* Demo offline requests (labelled demo seed, same names/fares as above).
     Live mode replaces these with GET /admin/offline-requests. */
  offline: [
    { id: 'off-demo-1', phone: '+213555123456', pickup: 'Hay Hydra, Algiers', dropoff: 'Grande Poste, Algiers', pickup_address: 'Hay Hydra, Algiers', dropoff_address: 'Grande Poste, Algiers', vehicle_type: 'car', proposed_fare: 320, channel: 'sms', status: 'matched', ride_id: 'r1', created_at: new Date(Date.now() - 2 * 3600e3).toISOString() },
    { id: 'off-demo-2', phone: '+213555333444', pickup: 'Bab Ezzouar, Algiers', dropoff: 'Kouba, Algiers', pickup_address: 'Bab Ezzouar, Algiers', dropoff_address: 'Kouba, Algiers', vehicle_type: 'motorcycle', proposed_fare: 250, channel: 'sms', status: 'pending_sms', ride_id: null, created_at: new Date(Date.now() - 12 * 60e3).toISOString() },
  ],
};
DEMO.drivers[0].user = DEMO.users[1];
DEMO.drivers[1].user = DEMO.users[2];

/* ---------------- state + API ---------------- */
const state = { token: localStorage.getItem('bubu_admin_token') || null, user: JSON.parse(localStorage.getItem('bubu_admin_user') || 'null'), mode: 'live', section: 'dashboard', ridesTab: 'all', deliveriesTab: 'all', parcelTab: 'all', driversQuick: 'all', cache: {} };
/* The 22 real staff permissions (server.js PERMISSIONS, same order). Used by
   the Staff matrix — never invent a permission here. */
const ALL_PERMISSIONS = ['stats.view', 'users.view', 'users.manage', 'drivers.view', 'drivers.approve', 'rides.view', 'rides.manage', 'parcels.view', 'parcels.manage', 'goods.view', 'goods.manage', 'finance.view', 'finance.manage', 'config.view', 'config.edit', 'tickets.view', 'tickets.manage', 'staff.manage', 'audit.view', 'offline.view', 'offline.manage', 'payments.confirm'];
const PERM_GROUPS = [['Users & drivers', ['users.view', 'users.manage', 'drivers.view', 'drivers.approve']], ['Rides, deliveries & parcels', ['rides.view', 'rides.manage', 'parcels.view', 'parcels.manage', 'goods.view', 'goods.manage']], ['Finance, commissions & settlements', ['finance.view', 'finance.manage', 'payments.confirm']], ['Pricing & configuration', ['config.view', 'config.edit']], ['Support, audit & offline', ['tickets.view', 'tickets.manage', 'audit.view', 'offline.view', 'offline.manage']], ['Staff & analytics', ['staff.manage', 'stats.view']]];
function downloadCsv(filename, header, rows) {
  const q = (v) => '"' + String(v == null ? '' : v).replace(/"/g, '""') + '"';
  const csv = [header.map(q).join(',')].concat(rows.map((r) => r.map(q).join(','))).join('\n');
  const a = document.createElement('a');
  a.href = URL.createObjectURL(new Blob([csv], { type: 'text/csv' }));
  a.download = filename;
  a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 1000);
}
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
/* Live API place objects are {address_text, latitude, longitude, place_name}.
   Defensive: never crash on a missing nested object; a plain string passes through. */
function placeText(p) {
  if (!p) return '';
  if (typeof p === 'string') return p;
  return p.address_text || p.place_name || '';
}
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
  ({ dashboard: loadDashboard, users: loadUsers, drivers: loadDrivers, rides: loadRides, deliveries: loadDeliveries, parcels: loadParcels, finance: loadFinance, commissions: loadCommissions, pricing: loadSettings, staff: loadStaff, analytics: loadAnalytics, audit: loadAudit, offline: loadOffline, sos: loadSos, settings: loadSettings })[name]();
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

/* ---------------- dashboard (A04 Admin Main Overview) ---------------- */
async function loadDashboard() {
  const setKpi = (id, v) => { const el = document.getElementById(id); if (el) el.textContent = v; };
  if (state.mode === 'demo') {
    const s = DEMO.stats, f = DEMO.finance;
    setKpi('kpiRides', fmtNum(s.total_orders));
    setKpi('kpiRidesSub', fmtNum(s.rides_today) + ' rides today');
    setKpi('kpiDeliveries', fmtNum(s.total_deliveries));
    setKpi('kpiDeliveriesSub', fmtNum(s.parcels_in_transit) + ' parcels in transit');
    setKpi('kpiActiveDrivers', fmtNum(s.active_drivers_now));
    setKpi('kpiActiveDriversSub', fmtNum(s.pending_driver_approvals) + ' pending document review');
    setKpi('kpiCommission', fmtDZD(f.commission_dzd));
    setKpi('kpiCommissionSub', '15% of paid gross (demo)');
    lineChart(document.getElementById('activityChart'), DEMO.chart7, last7Labels());
    renderActivity(DEMO.activity);
    updateBell(s.pending_driver_approvals, DEMO.activity);
    return;
  }
  try {
    const [stats, finance, rides, parcels, food, goods] = await Promise.all([
      api('/admin/stats'), api('/admin/finance'),
      api('/admin/rides?page_size=1'), api('/admin/parcels?page_size=1'),
      api('/admin/food-orders?page_size=1'), api('/admin/goods-deliveries?page_size=1'),
    ]);
    /* Totals come from the paginated list responses (their `total` fields),
       not from invented numbers. */
    const totalRides = rides.total || 0;
    const totalDeliveries = (parcels.total || 0) + (food.total || 0) + (goods.total || 0);
    setKpi('kpiRides', fmtNum(totalRides));
    setKpi('kpiRidesSub', fmtNum(stats.rides_today) + ' rides today');
    setKpi('kpiDeliveries', fmtNum(totalDeliveries));
    setKpi('kpiDeliveriesSub', fmtNum(stats.parcels_in_transit) + ' parcels in transit');
    setKpi('kpiActiveDrivers', fmtNum(stats.active_drivers_now));
    setKpi('kpiActiveDriversSub', fmtNum(stats.pending_driver_approvals) + ' pending document review • ' + fmtNum(stats.total_drivers) + ' drivers total');
    setKpi('kpiCommission', fmtDZD(finance.commission_dzd));
    setKpi('kpiCommissionSub', '15% of paid gross • ' + fmtNum(stats.open_support_tickets) + ' open support tickets');
    const [r100, p100, f100, g100] = await Promise.all([
      api('/admin/rides?page_size=100'), api('/admin/parcels?page_size=100'),
      api('/admin/food-orders?page_size=100'), api('/admin/goods-deliveries?page_size=100'),
    ]);
    const series = bucket7([...(r100.data || []), ...(p100.data || []), ...(f100.data || []), ...(g100.data || [])]);
    lineChart(document.getElementById('activityChart'), series, last7Labels());
    const act = [];
    (r100.data || []).slice(0, 3).forEach((r) => act.push({ kind: 'ride', title: 'Ride ' + r.status, meta: (placeText(r.pickup) || '') + ' \u2192 ' + (placeText(r.dropoff) || '') + ' \u2022 ' + fmtDZD(r.fare_dzd), when: fmtDate(r.created_at), tone: 'blue' }));
    (f100.data || []).slice(0, 3).forEach((f) => act.push({ kind: 'food', title: 'Order ' + f.status, meta: (f.restaurant && f.restaurant.name) + ' \u2022 ' + fmtDZD(f.total_dzd), when: fmtDate(f.created_at), tone: f.status === 'delivered' ? 'green' : 'amber' }));
    renderActivity(act.slice(0, 5));
    updateBell(stats.pending_driver_approvals, act.slice(0, 5));
  } catch (e) { goOffline(e && e.offline ? 'API unreachable \u2014 showing demo data.' : ('Dashboard failed: ' + (e.message || e.status))); }
}
function renderActivity(items) {
  const el = document.getElementById('recentList');
  if (!el) return;
  if (!items || !items.length) { el.innerHTML = '<div class="empty">No recent activity.</div>'; return; }
  const icons = { ride: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M4 12l1.6-4.2A2 2 0 0 1 7.5 6.5h9a2 2 0 0 1 1.9 1.3L20 12"/><rect x="3" y="12" width="18" height="5" rx="2"/><circle cx="7.5" cy="17" r="1.8"/><circle cx="16.5" cy="17" r="1.8"/></svg>', food: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M4 17.5h16"/><path d="M5 17.5a7 7 0 0 1 14 0"/><path d="M12 10.5V8.5"/><circle cx="12" cy="7" r="1"/></svg>', driver: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="8" r="3.5"/><path d="M5 20a7 7 0 0 1 14 0"/></svg>', parcel: '<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M3 8l9-4 9 4v8l-9 4-9-4V8z"/><path d="M3 8l9 4 9-4"/><path d="M12 12v8"/></svg>' };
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
    const rows = DEMO.users.filter((u) => (!role || u.role === role) && (!q || (u.full_name + u.phone).toLowerCase().includes(q.toLowerCase())));
    state.cache.users = rows;
    renderUsers(rows);
    return;
  }
  try {
    const params = new URLSearchParams({ page_size: '50' });
    if (role) params.set('role', role);
    if (q) params.set('q', q);
    const r = await api('/admin/users?' + params.toString());
    state.cache.users = r.data || [];
    renderUsers(state.cache.users);
  } catch (e) { goOffline('Users failed — showing demo data.'); }
}
function renderUsers(rows) {
  const body = document.getElementById('usersBody');
  if (!rows.length) { body.innerHTML = '<tr><td colspan="7"><div class="empty">No users found.</div></td></tr>'; return; }
  body.innerHTML = rows.map((u) => '<tr><td><strong>' + esc(u.full_name) + '</strong></td><td class="mono" dir="ltr">' + esc(u.phone) + '</td><td><span class="pill ' + (u.role === 'courier' ? 'blue' : u.role === 'driver' ? 'blue' : u.role === 'admin' || u.role === 'super_admin' ? 'red' : 'grey') + '">' + esc(u.role) + '</span></td><td>' + pebbleStars(u.average_rating) + ' <span class="muted small">(' + (u.ratings_count || 0) + ')</span></td><td>' + statusPill(u.status) + '</td><td class="muted">' + fmtDate(u.created_at) + '</td><td style="white-space:nowrap">' +
    '<button class="btn sm" data-view-user="' + esc(u.id) + '">View</button> ' +
    (state.mode === 'live' && u.status === 'active' ? '<button class="btn sm ghost-danger" data-suspend="' + esc(u.id) + '">Suspend</button>' : '') +
    (state.mode === 'live' && u.status !== 'active' ? '<button class="btn sm" data-reactivate="' + esc(u.id) + '">Reactivate</button>' : '') +
    '</td></tr>').join('');
  body.querySelectorAll('[data-view-user]').forEach((b) => b.onclick = () => openUserDetail(b.dataset.viewUser));
  body.querySelectorAll('[data-suspend]').forEach((b) => b.onclick = () => setUserStatus(b.dataset.suspend, 'suspended'));
  body.querySelectorAll('[data-reactivate]').forEach((b) => b.onclick = () => setUserStatus(b.dataset.reactivate, 'active'));
}
/* A08 detail: real user record only (GET /admin/users/:id live, cached row in demo).
   No wilaya / activity-tier / cash-volume columns — the backend stores none of those. */
async function openUserDetail(userId) {
  const detail = document.getElementById('userDetail');
  detail.innerHTML = '<div class="driver-detail">Loading…</div>';
  let u = (state.cache.users || []).find((x) => x.id === userId) || null;
  if (state.mode === 'live') {
    try { u = await api('/admin/users/' + userId); }
    catch (e) { detail.innerHTML = '<div class="driver-detail">Could not load user: ' + esc(e.message || e.status) + '</div>'; return; }
  }
  if (!u) { detail.innerHTML = '<div class="driver-detail">User not found.</div>'; return; }
  detail.innerHTML = '<div class="driver-detail"><h3 style="margin:0 0 4px">' + esc(u.full_name) + ' ' + statusPill(u.status) + '</h3>' +
    '<div class="muted small" dir="ltr">' + esc(u.phone) + '</div>' +
    '<div class="table-wrap" style="margin-top:10px"><table class="table-premium"><tbody>' +
    '<tr><td class="muted">Role</td><td>' + esc(u.role) + '</td></tr>' +
    '<tr><td class="muted">Rating</td><td>' + pebbleStars(u.average_rating) + ' (' + (u.ratings_count || 0) + ' ratings)</td></tr>' +
    '<tr><td class="muted">Language</td><td>' + esc(u.language || '—') + '</td></tr>' +
    '<tr><td class="muted">Joined</td><td>' + fmtDate(u.created_at) + '</td></tr>' +
    '<tr><td class="muted">User ID</td><td class="mono" dir="ltr">' + esc(u.id) + '</td></tr>' +
    '</tbody></table></div></div>';
  detail.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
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
    rows = applyDriverQuick(rows);
    state.cache.drivers = rows;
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
    rows = applyDriverQuick(rows);
    state.cache.drivers = rows;
    renderDrivers(rows);
  } catch (e) { goOffline('Drivers failed — showing demo data.'); }
}
/* A12 quick tabs: client-side filter over the loaded page. "Doc review" =
   pending_documents + under_review (the real review queue). No per-driver
   commission-due column exists — the backend has no per-driver commission
   balance — so none is shown. */
function applyDriverQuick(rows) {
  if (state.driversQuick === 'online') return rows.filter((d) => d.is_online);
  if (state.driversQuick === 'review') return rows.filter((d) => d.approval_status === 'pending_documents' || d.approval_status === 'under_review');
  return rows;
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
    (!canApprove && d.approval_status !== 'approved' ? '<div class="lock-note"><svg class="ico-svg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="5" y="11" width="14" height="9" rx="2"/><path d="M8 11V8a4 4 0 0 1 8 0v3"/></svg> Approve is locked until ALL 5 documents are verified' + (missing.length ? ' — still missing: ' + missing.map((m) => DOC_LABELS[m]).join(', ') : '') + (d.approval_status === 'pending_documents' ? ' (driver has not uploaded all documents yet).' : '.') + '</div>' : '') +
    '<div class="review-actions domino-row" id="reviewActions">' +
      '<button class="btn btn-gradient" id="approveDriverBtn" ' + (canApprove && state.mode === 'live' ? '' : 'disabled') + '><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M4 12.5l5 5L20 6.5"/></svg> Approve driver</button>' +
      '<button class="btn btn-destructive" id="rejectDriverBtn" ' + (state.mode === 'live' && d.approval_status !== 'approved' && d.approval_status !== 'rejected' ? '' : 'disabled') + '><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M6 6l12 12"/><path d="M18 6L6 18"/></svg> Reject driver</button>' +
    '</div>' +
    '<div class="reason-box" id="rejectBox" hidden><label class="small" style="font-weight:700">Rejection reason (required — shown to the driver)</label><textarea id="rejectReason" placeholder="e.g. Vehicle card is unreadable"></textarea><div style="margin-top:8px"><button class="btn btn-destructive send-btn" id="rejectSubmit">Send rejection <span class="plane"><svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M22 2 11 13"/><path d="M22 2 15 22l-4-9-9-4 20-7z"/></svg></span></button></div></div>' +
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

/* ---------------- rides (A18 All Rides) ---------------- */
const RIDE_STATUSES = ['searching', 'offered', 'counter_offered', 'accepted', 'matched', 'driver_en_route', 'arrived', 'in_progress', 'completed', 'cancelled', 'no_driver_found'];
const ACTIVE_RIDE_STATUSES = ['searching', 'offered', 'counter_offered', 'accepted', 'matched', 'driver_en_route', 'arrived', 'in_progress'];
const CANCEL_REASONS = ['changed_plans', 'driver_too_far', 'wrong_pickup', 'other'];
async function loadRides() {
  const tab = state.ridesTab;
  const statusFilter = document.getElementById('rideStatusFilter').value;
  const sel = document.getElementById('rideStatusFilter');
  sel.innerHTML = '<option value="">' + t('all_status') + '</option>' + RIDE_STATUSES.map((s) => '<option value="' + s + '"' + (s === statusFilter ? ' selected' : '') + '>' + s + '</option>').join('');
  if (state.mode === 'demo') {
    let rows = DEMO.rides.map((r) => ({ id: r.id, rider: { full_name: r.rider }, driver: r.driver ? { user: { full_name: r.driver } } : null, pickup: { address_text: r.pickup }, dropoff: { address_text: r.dropoff }, vehicle_type: r.vehicle_type, status: r.status, fare_dzd: r.fare_dzd, proposed_fare: r.fare_dzd, created_at: r.created_at }));
    if (tab === 'active') rows = rows.filter((x) => ACTIVE_RIDE_STATUSES.includes(x.status));
    if (tab === 'cancelled') rows = rows.filter((x) => x.status === 'cancelled');
    if (statusFilter) rows = rows.filter((x) => x.status === statusFilter);
    state.cache.rides = rows;
    renderRides(rows);
    return;
  }
  try {
    const params = new URLSearchParams({ page_size: '50' });
    if (statusFilter) params.set('status', statusFilter);
    const r = await api('/admin/rides?' + params.toString());
    let rows = r.data || [];
    if (tab === 'active') rows = rows.filter((x) => ACTIVE_RIDE_STATUSES.includes(x.status));
    if (tab === 'cancelled') rows = rows.filter((x) => x.status === 'cancelled');
    state.cache.rides = rows;
    renderRides(rows);
  } catch (e) { goOffline('Rides failed \u2014 showing demo data.'); }
}
function renderRides(rows) {
  const body = document.getElementById('ridesBody');
  if (!rows.length) { body.innerHTML = '<tr><td colspan="7"><div class="empty">No rides found.</div></td></tr>'; return; }
  body.innerHTML = rows.map((r) => {
    const rider = (r.rider && r.rider.full_name) || '—';
    const driver = (r.driver && r.driver.user && r.driver.user.full_name) || 'Unassigned';
    const cancellable = !['completed', 'cancelled'].includes(r.status);
    return '<tr><td><span class="pill blue">Ride</span><div class="muted small mono">' + esc(String(r.id).slice(0, 8)) + '\u2026</div></td>' +
      '<td>' + esc(rider) + '</td><td>' + esc(driver) + '</td>' +
      '<td>' + esc(placeText(r.pickup)) + ' \u2192 ' + esc(placeText(r.dropoff)) + '<div class="muted small">' + esc(r.vehicle_type || '') + '</div></td>' +
      '<td class="mono">' + fmtDZD(r.fare_dzd) + '</td><td>' + statusPill(r.status) + '</td>' +
      '<td style="white-space:nowrap"><button class="btn sm" data-ride-detail="' + esc(r.id) + '">Details</button>' +
      (cancellable && state.mode === 'live' ? ' <button class="btn sm ghost-danger" data-ride-cancel="' + esc(r.id) + '">Cancel Ride</button>' : '') +
      '</td></tr>';
  }).join('');
  body.querySelectorAll('[data-ride-detail]').forEach((b) => b.onclick = () => openRideDetail(b.dataset.rideDetail));
  body.querySelectorAll('[data-ride-cancel]').forEach((b) => b.onclick = () => cancelRide(b.dataset.rideCancel));
}
/* A18 negotiation audit: initial passenger offer (proposed_fare) vs final
   agreed fare (fare_dzd) from the ride row, plus every driver offer from
   GET /rides/:id/offers (admin access allowed server-side). Offer rows show
   the offering user id only — the backend stores no driver display name on
   offers — so names are resolved from the loaded ride where possible. */
async function openRideDetail(rideId) {
  const detail = document.getElementById('rideDetail');
  detail.innerHTML = '<div class="driver-detail">Loading\u2026</div>';
  const ride = (state.cache.rides || []).find((x) => x.id === rideId) || null;
  if (state.mode === 'demo' || !ride) {
    if (!ride) { detail.innerHTML = '<div class="driver-detail">Ride not found in the loaded list \u2014 refresh and try again.</div>'; return; }
    renderRideDetail(ride, []);
    return;
  }
  try {
    const offers = await api('/rides/' + rideId + '/offers');
    renderRideDetail(ride, offers.data || []);
  } catch (e) {
    /* Offers are a bonus detail: the ride row itself still renders. */
    renderRideDetail(ride, null);
    toast('Offers could not be loaded: ' + (e.message || e.status), true);
  }
}
function renderRideDetail(ride, offers) {
  const detail = document.getElementById('rideDetail');
  const rider = (ride.rider && ride.rider.full_name) || '—';
  const driver = (ride.driver && ride.driver.user && ride.driver.user.full_name) || 'Unassigned';
  const driverId = ride.driver_id || (ride.driver && ride.driver.id) || null;
  let html = '<div class="driver-detail"><h3 style="margin:0 0 4px">Negotiation Audit \u2022 #' + esc(String(ride.id).slice(0, 8)) + ' ' + statusPill(ride.status) + '</h3>' +
    '<div class="muted small">' + esc(rider) + ' \u2192 ' + esc(driver) + ' \u2022 ' + esc(placeText(ride.pickup)) + ' \u2192 ' + esc(placeText(ride.dropoff)) + '</div>' +
    '<div style="margin-top:10px"><strong>Initial Passenger Offer: ' + fmtDZD(ride.proposed_fare != null ? ride.proposed_fare : ride.fare_dzd) + ' \u2022 Final Agreed: ' + fmtDZD(ride.fare_dzd) + '</strong>' +
    (ride.proposed_fare != null && ride.proposed_fare !== ride.fare_dzd ? ' <span class="muted small">(negotiated)</span>' : ' <span class="muted small">(no counter-offer \u2014 agreed at the proposed fare)</span>') + '</div>';
  if (offers === null) {
    html += '<p class="muted small">Driver offers could not be loaded for this ride.</p>';
  } else if (!offers.length) {
    html += '<p class="muted small">No driver offers logged for this ride yet.</p>';
  } else {
    html += '<div class="small" style="margin-top:8px"><strong>' + offers.length + ' Driver Offer' + (offers.length === 1 ? '' : 's') + ' Logged</strong></div>' +
      '<div class="table-wrap"><table class="table-premium"><thead><tr><th>Offer</th><th>Kind</th><th>Fare</th><th>Status</th><th>Date</th></tr></thead><tbody>' +
      offers.map((o) => '<tr><td class="mono">' + esc(String(o.id).slice(0, 8)) + '\u2026' + (o.driver_id === driverId && driverId ? ' <span class="pill green">Selected driver</span>' : '') + '</td><td>' + esc(o.kind) + '</td><td class="mono">' + fmtDZD(o.fare_dzd) + '</td><td>' + statusPill(o.status) + '</td><td class="muted">' + fmtDate(o.created_at) + '</td></tr>').join('') +
      '</tbody></table></div>';
  }
  if (ride.cancel_reason) html += '<div class="small" style="margin-top:8px">Cancel reason: ' + esc(ride.cancel_reason) + '</div>';
  html += '</div>';
  detail.innerHTML = html;
  detail.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
}
async function cancelRide(rideId) {
  const reason = window.prompt('Cancel reason (changed_plans, driver_too_far, wrong_pickup, other):', 'other');
  if (reason === null) return;
  if (!CANCEL_REASONS.includes(reason.trim())) { toast('Reason must be one of: ' + CANCEL_REASONS.join(', '), true); return; }
  try {
    await api('/rides/' + rideId + '/cancel', 'POST', { reason: reason.trim() });
    toast('Ride cancelled.');
    loadRides();
  } catch (e) { toast('Cancel failed: ' + (e.message || e.status), true); }
}

/* ---------------- deliveries (A23 All Deliveries: food + goods) ---------------- */
const FOOD_STATUSES = ['placed', 'confirmed', 'preparing', 'ready', 'picked_up', 'delivered', 'cancelled'];
async function loadDeliveries() {
  const tab = state.deliveriesTab;
  if (state.mode === 'demo') {
    const rows = [];
    if (tab === 'all' || tab === 'goods') DEMO.goods.forEach((g) => rows.push({ kind: 'goods', id: g.id, type: 'Goods \u2022 ' + g.category, route: g.route, price: g.price_dzd, status: g.status, stage: g.status, created_at: g.created_at }));
    if (tab === 'all' || tab === 'food') DEMO.foodOrders.forEach((f) => rows.push({ kind: 'food', id: f.id, type: 'Food \u2022 ' + f.restaurant, route: f.items, price: f.total_dzd, status: f.status, stage: f.status, created_at: f.created_at }));
    state.cache.deliveries = rows.sort((a, b) => b.created_at.localeCompare(a.created_at));
    renderDeliveries(state.cache.deliveries);
    return;
  }
  try {
    const rows = [];
    if (tab === 'all' || tab === 'goods') {
      const r = await api('/admin/goods-deliveries?page_size=50');
      (r.data || []).forEach((g) => rows.push({ kind: 'goods', id: g.id, type: 'Goods \u2022 ' + g.category, route: (g.pickup_address || placeText(g.pickup) || '') + ' \u2192 ' + (g.dropoff_address || placeText(g.dropoff) || ''), price: g.fare_dzd, status: g.status, stage: g.status, created_at: g.created_at }));
    }
    if (tab === 'all' || tab === 'food') {
      const r = await api('/admin/food-orders?page_size=50');
      (r.data || []).forEach((f) => rows.push({ kind: 'food', id: f.id, type: 'Food \u2022 ' + ((f.restaurant && f.restaurant.name) || ''), route: (f.items || []).map((i) => i.name + ' \u00d7' + i.quantity).join(', '), price: f.total_dzd, status: f.status, stage: f.status, created_at: f.created_at }));
    }
    rows.sort((a, b) => b.created_at.localeCompare(a.created_at));
    state.cache.deliveries = rows;
    renderDeliveries(rows);
  } catch (e) { goOffline('Deliveries failed \u2014 showing demo data.'); }
}
function renderDeliveries(rows) {
  const body = document.getElementById('deliveriesBody');
  if (!rows.length) { body.innerHTML = '<tr><td colspan="7"><div class="empty">No deliveries found.</div></td></tr>'; return; }
  body.innerHTML = rows.map((o) => {
    const cancellable = !['delivered', 'cancelled'].includes(o.status);
    return '<tr><td><span class="pill ' + (o.kind === 'food' ? 'amber' : 'grey') + '">' + o.kind + '</span></td><td>' + esc(o.type) + '</td><td>' + esc(o.route) + '</td><td class="mono">' + fmtDZD(o.price) + '</td><td>' + statusPill(o.status) + '</td><td class="muted">' + fmtDate(o.created_at) + '</td>' +
      '<td style="white-space:nowrap"><button class="btn sm" data-delivery="' + esc(o.kind + ':' + o.id) + '">Details</button>' +
      (cancellable && state.mode === 'live' ? ' <button class="btn sm ghost-danger" data-delivery-cancel="' + esc(o.kind + ':' + o.id) + '">Cancel</button>' : '') +
      '</td></tr>';
  }).join('');
  body.querySelectorAll('[data-delivery]').forEach((tr) => tr.onclick = () => {
    const [kind, id] = tr.dataset.delivery.split(':');
    const row = rows.find((r) => r.kind === kind && String(r.id) === id);
    const detail = document.getElementById('deliveryDetail');
    if (!row) return;
    const stages = kind === 'food' ? FOOD_STATUSES : ['created', 'searching', 'matched', 'picked_up', 'in_transit', 'delivered'];
    detail.innerHTML = '<div class="driver-detail"><strong>' + esc(row.type) + '</strong> ' + statusPill(row.status) + '<div class="muted small">' + esc(row.route) + ' \u2022 ' + fmtDZD(row.price) + '</div>' + stepTrack(stages, row.stage) + '<div class="small muted">Delivery confirmed by PIN only \u2014 never QR/barcode. Food fee is the flat 150 DZD from the server config; the goods price is the server estimate.</div></div>';
  });
  body.querySelectorAll('[data-delivery-cancel]').forEach((b) => b.onclick = async (e) => {
    e.stopPropagation();
    const [kind, id] = b.dataset.deliveryCancel.split(':');
    const path = kind === 'food' ? '/food-orders/' + id + '/cancel' : '/goods-deliveries/' + id + '/cancel';
    try {
      await api(path, 'POST', {});
      toast('Delivery cancelled.');
      loadDeliveries();
    } catch (err) { toast('Cancel failed: ' + (err.message || err.status), true); }
  });
}

/* ---------------- parcels (A28 All Parcels) ---------------- */
const PARCEL_STAGES = ['created', 'driver_assigned', 'picked_up', 'in_transit', 'at_hub', 'out_for_delivery', 'delivered'];
async function loadParcels() {
  const tab = state.parcelTab;
  if (state.mode === 'demo') {
    let rows = DEMO.parcels.map((p) => ({ id: p.id, sender: { full_name: p.sender }, recipient_name: 'Amine K.', driver: null, pickup: { address_text: 'Hay Hydra' }, dropoff: { address_text: 'Grande Poste' }, price_dzd: p.price_dzd, status: p.status, current_stage: p.current_stage, created_at: p.created_at }));
    rows = filterParcels(rows, tab);
    state.cache.parcels = rows;
    renderParcels(rows);
    return;
  }
  try {
    const r = await api('/admin/parcels?page_size=50');
    const rows = filterParcels(r.data || [], tab);
    state.cache.parcels = rows;
    renderParcels(rows);
  } catch (e) { goOffline('Parcels failed \u2014 showing demo data.'); }
}
/* PIN status is derived, honestly: only a delivered parcel can have had its
   PIN confirmed (delivery closes only via POST /parcels/:id/confirm-delivery
   with the PIN). Everything else is PIN Pending. */
function pinStatus(p) { return p.status === 'delivered' ? 'PIN Verified' : 'PIN Pending'; }
function filterParcels(rows, tab) {
  if (tab === 'pin_pending') return rows.filter((p) => pinStatus(p) === 'PIN Pending');
  if (tab === 'pin_verified') return rows.filter((p) => pinStatus(p) === 'PIN Verified');
  return rows;
}
function renderParcels(rows) {
  const body = document.getElementById('parcelsBody');
  if (!rows.length) { body.innerHTML = '<tr><td colspan="7"><div class="empty">No parcels found.</div></td></tr>'; return; }
  body.innerHTML = rows.map((p) => {
    const sender = (p.sender && p.sender.full_name) || '—';
    const driver = (p.driver && p.driver.user && p.driver.user.full_name) || 'Unassigned';
    const pin = pinStatus(p);
    const cancellable = !['delivered', 'cancelled'].includes(p.status);
    return '<tr><td><span class="pill blue">Parcel</span><div class="muted small mono">' + esc(String(p.id).slice(0, 8)) + '\u2026</div></td>' +
      '<td>' + esc(sender) + ' \u2192 ' + esc(p.recipient_name || '—') + '</td><td>' + esc(driver) + '</td>' +
      '<td>' + esc(placeText(p.dropoff)) + ' (' + fmtDZD(p.price_dzd) + ')</td>' +
      '<td><span class="pill ' + (pin === 'PIN Verified' ? 'green' : 'amber') + '">' + pin + '</span></td>' +
      '<td>' + statusPill(p.status) + '</td>' +
      '<td style="white-space:nowrap"><button class="btn sm" data-parcel-detail="' + esc(p.id) + '">Audit</button>' +
      (cancellable && state.mode === 'live' ? ' <button class="btn sm ghost-danger" data-parcel-cancel="' + esc(p.id) + '">Cancel</button>' : '') +
      '</td></tr>';
  }).join('');
  body.querySelectorAll('[data-parcel-detail]').forEach((b) => b.onclick = () => openParcelDetail(b.dataset.parcelDetail));
  body.querySelectorAll('[data-parcel-cancel]').forEach((b) => b.onclick = async () => {
    try {
      await api('/parcels/' + b.dataset.parcelCancel + '/cancel', 'POST', {});
      toast('Parcel cancelled.');
      loadParcels();
    } catch (e) { toast('Cancel failed: ' + (e.message || e.status), true); }
  });
}
async function openParcelDetail(parcelId) {
  const detail = document.getElementById('parcelDetail');
  detail.innerHTML = '<div class="driver-detail">Loading\u2026</div>';
  const p = (state.cache.parcels || []).find((x) => x.id === parcelId) || null;
  if (!p) { detail.innerHTML = '<div class="driver-detail">Parcel not found in the loaded list \u2014 refresh and try again.</div>'; return; }
  let events = null;
  if (state.mode === 'live') {
    try {
      const tr = await api('/parcels/' + parcelId + '/tracking');
      events = tr.events || [];
    } catch (e) { /* tracking events are a bonus; the 7-stage stepper below still renders from current_stage */ }
  }
  const sender = (p.sender && p.sender.full_name) || '—';
  let html = '<div class="driver-detail"><strong>Parcel \u2022 ' + esc(sender) + ' \u2192 ' + esc(p.recipient_name || '—') + '</strong> ' + statusPill(p.status) +
    ' <span class="pill ' + (pinStatus(p) === 'PIN Verified' ? 'green' : 'amber') + '">' + pinStatus(p) + '</span>' +
    '<div class="muted small">' + esc(placeText(p.pickup)) + ' \u2192 ' + esc(placeText(p.dropoff)) + ' \u2022 ' + fmtDZD(p.price_dzd) + ' \u2022 ' + esc(p.size || '') + '</div>' +
    stepTrack(PARCEL_STAGES, p.current_stage) +
    '<div class="small muted">7-stage tracking. Delivery is confirmed by PIN only \u2014 never QR/barcode.</div>';
  if (events && events.length) {
    html += '<div class="table-wrap" style="margin-top:10px"><table class="table-premium"><thead><tr><th>Stage</th><th>Note</th><th>Date</th></tr></thead><tbody>' +
      events.map((ev) => '<tr><td>' + esc(ev.stage) + '</td><td>' + esc(ev.note || '') + '</td><td class="muted">' + fmtDate(ev.created_at) + '</td></tr>').join('') +
      '</tbody></table></div>';
  } else if (events !== null) {
    html += '<p class="muted small">No tracking events recorded yet for this parcel.</p>';
  }
  html += '</div>';
  detail.innerHTML = html;
  detail.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
}

/* ---------------- finance (A33 Financial Overview) ---------------- */
async function loadFinance() {
  const from = document.getElementById('finFrom').value;
  const to = document.getElementById('finTo').value;
  if (state.mode === 'demo') {
    const f = DEMO.finance;
    document.getElementById('finGross').textContent = fmtDZD(f.gross_dzd);
    document.getElementById('finCommission').textContent = fmtDZD(f.commission_dzd);
    document.getElementById('finCommissionSub').textContent = '15% of gross (demo)';
    document.getElementById('finPayouts').textContent = fmtDZD(0);
    document.getElementById('finNet').textContent = fmtDZD(f.net_dzd);
    /* Demo ledger: commission rows computed at 15% from the demo orders —
       labelled demo, never presented as a server ledger. */
    const tx = [...DEMO.rides, ...DEMO.foodOrders].map((o, i) => ({ id: 'demo-tx-' + i, user_id: 'demo', kind: 'commission', amount_dzd: -Math.round((o.fare_dzd || o.total_dzd) * 0.15), description: 'Demo commission \u00b7 ' + (o.rider || o.customer), created_at: o.created_at }));
    state.cache.financeTx = tx;
    renderFinanceTx(tx);
    return;
  }
  try {
    const params = new URLSearchParams();
    if (from) params.set('from', from);
    if (to) params.set('to', to);
    const qs = params.toString() ? '?' + params.toString() : '';
    const [fin, tx] = await Promise.all([api('/admin/finance' + qs), api('/admin/finance/transactions?page_size=50')]);
    document.getElementById('finGross').textContent = fmtDZD(fin.gross_dzd);
    document.getElementById('finCommission').textContent = fmtDZD(fin.commission_dzd);
    document.getElementById('finCommissionSub').textContent = '15% of paid gross \u2022 cash ' + fmtDZD(fin.cash_dzd) + ' / digital ' + fmtDZD(fin.digital_dzd);
    document.getElementById('finPayouts').textContent = fmtDZD(fin.driver_payouts_dzd);
    document.getElementById('finNet').textContent = fmtDZD(fin.net_dzd);
    state.cache.financeTx = tx.data || [];
    renderFinanceTx(state.cache.financeTx);
  } catch (e) { goOffline('Finance failed \u2014 showing demo data.'); }
}
function renderFinanceTx(rows) {
  const body = document.getElementById('finBody');
  if (!rows.length) { body.innerHTML = '<tr><td colspan="6"><div class="empty">No ledger rows yet.</div></td></tr>'; return; }
  body.innerHTML = rows.map((x) => '<tr><td class="mono">' + esc(String(x.id).slice(0, 8)) + '\u2026</td><td class="mono">' + esc(String(x.user_id || '').slice(0, 8)) + '\u2026</td><td>' + esc(x.kind) + '</td><td class="mono">' + fmtDZD(x.amount_dzd) + '</td><td>' + esc(x.description || '') + '</td><td class="muted">' + fmtDate(x.created_at) + '</td></tr>').join('');
}

/* ---------------- commissions (A39 Commission Payment Verification) ---------------- */
/* No receipt queue exists on the server: GET /payments is user-scoped (an
   admin would only see their own transactions) and there is no admin
   payments list. So this screen shows the real computed commission figures
   + the real manual confirm-by-ID flow (POST /admin/payments/:id/confirm,
   super_admin, digital only, after off-system verification) + the real
   commission ledger rows. It never invents a pending-receipt queue. */
async function loadCommissions() {
  if (state.mode === 'demo') {
    const f = DEMO.finance;
    document.getElementById('comEarned').textContent = fmtDZD(f.commission_dzd);
    document.getElementById('comEarnedSub').textContent = '15% of paid gross (demo)';
    document.getElementById('comGross').textContent = fmtDZD(f.gross_dzd);
    document.getElementById('comPayouts').textContent = fmtDZD(0);
    document.getElementById('comCashDigital').textContent = fmtDZD(f.cash_dzd) + ' / ' + fmtDZD(f.digital_dzd);
    document.getElementById('comResult').textContent = 'Demo mode \u2014 payment confirmation needs a live super_admin session.';
    const rows = [...DEMO.rides, ...DEMO.foodOrders].map((o, i) => ({ id: 'demo-tx-' + i, user_id: 'demo', kind: 'commission', amount_dzd: -Math.round((o.fare_dzd || o.total_dzd) * 0.15), description: 'Demo commission \u00b7 ' + (o.rider || o.customer), created_at: o.created_at }));
    renderCommissionTx(rows);
    return;
  }
  try {
    const [fin, tx] = await Promise.all([api('/admin/finance'), api('/admin/finance/transactions?page_size=100')]);
    document.getElementById('comEarned').textContent = fmtDZD(fin.commission_dzd);
    document.getElementById('comEarnedSub').textContent = '15% of paid gross \u2022 net ' + fmtDZD(fin.net_dzd);
    document.getElementById('comGross').textContent = fmtDZD(fin.gross_dzd);
    document.getElementById('comPayouts').textContent = fmtDZD(fin.driver_payouts_dzd);
    document.getElementById('comCashDigital').textContent = fmtDZD(fin.cash_dzd) + ' / ' + fmtDZD(fin.digital_dzd);
    renderCommissionTx((tx.data || []).filter((x) => x.kind === 'commission'));
  } catch (e) { goOffline('Commissions failed \u2014 showing demo data.'); }
}
function renderCommissionTx(rows) {
  const body = document.getElementById('comBody');
  if (!rows.length) { body.innerHTML = '<tr><td colspan="5"><div class="empty">No commission ledger rows yet.</div></td></tr>'; return; }
  body.innerHTML = rows.map((x) => '<tr><td class="mono">' + esc(String(x.id).slice(0, 8)) + '\u2026</td><td class="mono">' + esc(String(x.user_id || '').slice(0, 8)) + '\u2026</td><td class="mono">' + fmtDZD(x.amount_dzd) + '</td><td>' + esc(x.description || '') + '</td><td class="muted">' + fmtDate(x.created_at) + '</td></tr>').join('');
}
async function confirmPayment() {
  const id = document.getElementById('payConfirmId').value.trim();
  const ref = document.getElementById('payConfirmRef').value.trim();
  const out = document.getElementById('comResult');
  if (!id) { toast('Enter a payment ID.', true); return; }
  if (state.mode !== 'live') { toast('Payment confirmation needs a live super_admin session.', true); return; }
  try {
    const p = await api('/admin/payments/' + id + '/confirm', 'POST', { ...(ref ? { provider_reference: ref } : {}) });
    out.textContent = 'Confirmed: payment ' + String(p.id).slice(0, 8) + '\u2026 is now ' + p.status + '. Only confirm after verifying the transfer off-system.';
    toast('Payment confirmed.');
    loadCommissions();
  } catch (e) {
    out.textContent = '';
    if (e.status === 403) toast('Not allowed: payment confirmation requires super_admin.', true);
    else toast('Confirm failed: ' + (e.message || e.status), true);
  }
}

/* ---------------- staff (A51 Staff Permission Matrix) ---------------- */
async function loadStaff() {
  const gate = document.getElementById('staffGate');
  const body = document.getElementById('staffBody');
  const isSuper = state.user && state.user.role === 'super_admin';
  if (state.mode === 'demo' || !isSuper) {
    body.hidden = true;
    gate.innerHTML = '<div class="lock-note">Staff management needs a live super_admin session. ' +
      (state.mode === 'demo' ? 'Demo mode has no staff backend.' : 'Your account (' + esc(state.user ? state.user.role : 'unknown') + ') is not super_admin \u2014 the server returns 403 for staff actions.') + '</div>';
    return;
  }
  gate.innerHTML = '';
  body.hidden = false;
  document.getElementById('staffNewPerms').innerHTML = PERM_GROUPS.map(([g, perms]) =>
    '<div style="margin-bottom:8px"><div class="small" style="font-weight:800">' + esc(g) + '</div>' +
    perms.map((p) => '<label style="display:inline-block;margin:2px 10px 2px 0"><input type="checkbox" value="' + p + '"> <span dir="ltr">' + p + '</span></label>').join('') + '</div>').join('');
  try {
    const r = await api('/admin/staff?page_size=50');
    renderStaff(r.data || []);
  } catch (e) { toast('Staff failed: ' + (e.message || e.status), true); }
}
function renderStaff(rows) {
  const body = document.getElementById('staffRows');
  if (!rows.length) { body.innerHTML = '<tr><td colspan="5"><div class="empty">No staff accounts yet. Create one above.</div></td></tr>'; return; }
  body.innerHTML = rows.map((u) => {
    const perms = u.permissions || [];
    return '<tr><td><strong>' + esc(u.full_name) + '</strong></td><td class="mono" dir="ltr">' + esc(u.phone) + '</td><td>' + statusPill(u.status) + '</td>' +
      '<td><div class="small">' + (perms.length ? perms.map((p) => '<span class="pill blue">' + esc(p) + '</span>').join(' ') : '<span class="muted">legacy full access (no explicit rows)</span>') + '</div>' +
      '<div class="perm-grid" id="perms-' + esc(u.id) + '" style="margin-top:8px">' +
      PERM_GROUPS.map(([g, ps]) => '<div><div class="small" style="font-weight:800">' + esc(g) + '</div>' +
        ps.map((p) => '<label style="display:inline-block;margin:2px 10px 2px 0"><input type="checkbox" value="' + p + '"' + (perms.includes(p) ? ' checked' : '') + '> <span dir="ltr">' + p + '</span></label>').join('') + '</div>').join('') +
      '</div></td>' +
      '<td style="white-space:nowrap"><button class="btn sm" data-staff-save="' + esc(u.id) + '">Save permissions</button> ' +
      (u.status === 'active' ? '<button class="btn sm ghost-danger" data-staff-suspend="' + esc(u.id) + '">Suspend</button>' : '<button class="btn sm" data-staff-reactivate="' + esc(u.id) + '">Reactivate</button>') +
      '</td></tr>';
  }).join('');
  body.querySelectorAll('[data-staff-save]').forEach((b) => b.onclick = async () => {
    const perms = [...document.querySelectorAll('#perms-' + b.dataset.staffSave + ' input:checked')].map((c) => c.value);
    try {
      await api('/admin/staff/' + b.dataset.staffSave + '/permissions', 'PATCH', { permissions: perms });
      toast('Permissions saved.');
      loadStaff();
    } catch (e) { toast('Save failed: ' + (e.message || e.status), true); }
  });
  body.querySelectorAll('[data-staff-suspend]').forEach((b) => b.onclick = async () => {
    try { await api('/admin/staff/' + b.dataset.staffSuspend + '/suspend', 'PATCH', {}); toast('Staff suspended.'); loadStaff(); }
    catch (e) { toast('Suspend failed: ' + (e.message || e.status), true); }
  });
  body.querySelectorAll('[data-staff-reactivate]').forEach((b) => b.onclick = async () => {
    try { await api('/admin/staff/' + b.dataset.staffReactivate + '/reactivate', 'PATCH', {}); toast('Staff reactivated.'); loadStaff(); }
    catch (e) { toast('Reactivate failed: ' + (e.message || e.status), true); }
  });
}
async function createStaff() {
  const phone = document.getElementById('staffPhone').value.trim();
  const name = document.getElementById('staffName').value.trim();
  const perms = [...document.querySelectorAll('#staffNewPerms input:checked')].map((c) => c.value);
  if (!phone || !name) { toast('Phone and full name are required.', true); return; }
  try {
    await api('/admin/staff', 'POST', { phone, full_name: name, permissions: perms });
    toast('Staff account created.');
    document.getElementById('staffPhone').value = '';
    document.getElementById('staffName').value = '';
    loadStaff();
  } catch (e) { toast('Create failed: ' + (e.message || e.status), true); }
}

/* ---------------- audit (A59 Audit Logs) ---------------- */
async function loadAudit() {
  const action = document.getElementById('auditActionFilter').value.trim();
  const actor = document.getElementById('auditActorFilter').value.trim();
  const target = document.getElementById('auditTargetFilter').value;
  if (state.mode === 'demo') {
    document.getElementById('auditBody').innerHTML = '<tr><td colspan="5"><div class="empty">No audit entries in demo mode \u2014 sign in live to see the real log.</div></td></tr>';
    state.cache.audit = [];
    return;
  }
  try {
    const params = new URLSearchParams({ page_size: '50' });
    if (action) params.set('action', action);
    if (actor) params.set('actor_id', actor);
    if (target) params.set('target_type', target);
    const r = await api('/admin/audit?' + params.toString());
    const rows = (r.data || []).map((a) => ({ created_at: a.created_at, actor: (a.actor_id ? String(a.actor_id).slice(0, 8) + '\u2026' : '—') + (a.actor_role ? ' (' + a.actor_role + ')' : ''), action: a.action, target: (a.target_type || '') + (a.target_id ? ' ' + String(a.target_id).slice(0, 8) + '\u2026' : ''), details: a.details }));
    /* admin_actions (Phase 3 table) are a second real log the endpoint
       returns alongside audit_log — append them, newest first. */
    (r.admin_actions || []).forEach((a) => rows.push({ created_at: a.created_at, actor: String(a.admin_id).slice(0, 8) + '\u2026', action: a.action, target: (a.target_type || '') + (a.target_id ? ' ' + String(a.target_id).slice(0, 8) + '\u2026' : ''), details: a.details }));
    rows.sort((a, b) => b.created_at.localeCompare(a.created_at));
    state.cache.audit = rows;
    const body = document.getElementById('auditBody');
    if (!rows.length) { body.innerHTML = '<tr><td colspan="5"><div class="empty">No audit entries match these filters.</div></td></tr>'; return; }
    body.innerHTML = rows.map((a) => '<tr><td class="muted">' + esc(String(a.created_at).slice(0, 19).replace('T', ' ')) + '</td><td class="mono">' + esc(a.actor) + '</td><td><span class="pill blue">' + esc(a.action) + '</span></td><td>' + esc(a.target) + '</td><td class="small">' + esc(typeof a.details === 'string' ? a.details.slice(0, 120) : JSON.stringify(a.details || '').slice(0, 120)) + '</td></tr>').join('');
  } catch (e) { goOffline('Audit failed \u2014 showing demo data.'); }
}

/* ---------------- offline mesh (A61) ---------------- */
async function loadOffline() {
  const filter = document.getElementById('offlineStatusFilter').value;
  const setKpi = (id, v) => { const el = document.getElementById(id); if (el) el.textContent = v; };
  let rows;
  let all = DEMO.offline;
  if (state.mode === 'demo') {
    rows = DEMO.offline.filter((r) => !filter || r.status === filter);
  } else {
    try {
      /* One unfiltered fetch: KPI counts are over the full loaded set,
         the table filters client-side below. */
      const r = await api('/admin/offline-requests?page_size=50');
      all = r.data || [];
      rows = filter ? all.filter((x) => x.status === filter) : all;
    } catch (e) { goOffline('Offline requests failed \u2014 showing demo data.'); return; }
  }
  /* KPI counts are over the full loaded set, not the filtered view. */
  const count = (s) => all.filter((r) => r.status === s).length;
  setKpi('offPending', fmtNum(count('pending_sms')));
  setKpi('offDispatched', fmtNum(count('dispatched')));
  setKpi('offMatched', fmtNum(count('matched')));
  setKpi('offExpired', fmtNum(count('expired')));
  state.cache.offline = rows;
  const body = document.getElementById('offlineBody');
  if (!rows.length) { body.innerHTML = '<tr><td colspan="8"><div class="empty">No offline requests' + (filter ? ' with this status' : '') + '.</div></td></tr>'; return; }
  body.innerHTML = rows.map((r) => {
    const canDispatch = r.status === 'pending_sms';
    const canExpire = r.status === 'pending_sms' || r.status === 'dispatched';
    return '<tr><td class="mono" dir="ltr">' + esc(r.phone) + '</td>' +
      '<td>' + esc(r.pickup_text || r.pickup || '') + ' \u2192 ' + esc(r.dropoff_text || r.dropoff || '') + '<div class="muted small">SMS: ' + esc(r.sms_text || ('KHERJA ' + (r.pickup_text || r.pickup || '') + ' > ' + (r.dropoff_text || r.dropoff || ''))) + '</div></td>' +
      '<td class="mono">' + (r.proposed_fare != null ? fmtDZD(r.proposed_fare) : '—') + '</td>' +
      '<td>' + esc(r.vehicle_type || '') + '</td><td>' + statusPill(r.status) + '</td>' +
      '<td class="mono">' + (r.ride_id ? esc(String(r.ride_id).slice(0, 8)) + '\u2026' : '—') + '</td>' +
      '<td class="muted">' + fmtDate(r.created_at) + '</td>' +
      '<td style="white-space:nowrap">' +
      (canDispatch && state.mode === 'live' ? '<button class="btn sm" data-off-dispatch="' + esc(r.id) + '">Dispatch</button> ' : '') +
      (canExpire && state.mode === 'live' ? '<button class="btn sm ghost-danger" data-off-expire="' + esc(r.id) + '">Expire</button>' : '') +
      '</td></tr>';
  }).join('');
  body.querySelectorAll('[data-off-dispatch]').forEach((b) => b.onclick = async () => {
    try { await api('/offline-requests/' + b.dataset.offDispatch + '/dispatch', 'POST', {}); toast('Offline request dispatched.'); loadOffline(); }
    catch (e) { toast('Dispatch failed: ' + (e.message || e.status), true); }
  });
  body.querySelectorAll('[data-off-expire]').forEach((b) => b.onclick = async () => {
    try { await api('/offline-requests/' + b.dataset.offExpire + '/expire', 'POST', {}); toast('Offline request expired.'); loadOffline(); }
    catch (e) { toast('Expire failed: ' + (e.message || e.status), true); }
  });
}

/* ---------------- SOS (A62) ---------------- */
/* No SOS backend exists: no table, no endpoint, no incident feed. This
   section therefore shows an honest empty state plus the real emergency
   contact (support_phone from the live config). It never invents incidents. */
async function loadSos() {
  const body = document.getElementById('sosBody');
  let phone = '+21323000000';
  if (state.mode === 'live') {
    try { const cfg = await api('/admin/config'); if (cfg.support_phone) phone = cfg.support_phone; }
    catch (e) { /* keep the documented default; the number is shown as the config value when live */ }
  } else if (state.cache.config && state.cache.config.support_phone) {
    phone = state.cache.config.support_phone;
  }
  body.innerHTML = '<div class="empty" style="text-align:start">' +
    '<strong>No SOS incidents recorded.</strong><br>' +
    'The server stores no SOS reports, live locations or dispatch records, so there is no incident queue to show. ' +
    'If a passenger or driver reports an emergency, call support directly:' +
    '</div>' +
    '<div style="margin-top:12px;display:flex;gap:10px;flex-wrap:wrap;align-items:center">' +
    '<a class="btn btn-gradient" href="tel:' + esc(phone.replace(/\s/g, '')) + '" style="text-decoration:none">Call support ' + esc(phone) + '</a>' +
    '<span class="small muted">Support phone comes from the live server config (Settings \u2192 Pricing).</span>' +
    '</div>';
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
    renderHubs(DEMO.config.service_cities, DEMO.drivers);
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
    try {
      const [cfg, drivers] = await Promise.all([api('/admin/config'), api('/admin/drivers?page_size=100')]);
      renderHubs(cfg.service_cities || [], drivers.data || []);
    } catch (_) { renderHubs([], []); }
  } catch (e) { goOffline('Analytics failed — showing demo data.'); }
}
/* A54 regional hubs: service cities from the live config × real driver
   counts per city (driver_profiles.city). No per-city orders/GMV/avg-fare
   columns — the backend does not attribute orders to a city. */
function renderHubs(cities, drivers) {
  const body = document.getElementById('hubsBody');
  if (!cities.length) { body.innerHTML = '<tr><td colspan="3"><div class="empty">No service cities configured.</div></td></tr>'; return; }
  body.innerHTML = cities.map((c) => {
    const inCity = drivers.filter((d) => (d.city || '').toLowerCase() === String(c).toLowerCase());
    const online = inCity.filter((d) => d.is_online).length;
    return '<tr><td><strong>' + esc(c) + '</strong></td><td>' + fmtNum(inCity.length) + ' drivers</td><td>' + fmtNum(online) + ' online</td></tr>';
  }).join('');
}

/* ---------------- settings (A44 pricing form + A60 platform settings) ---------------- */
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
  /* A44 read-only reference card mirrors the live config values. */
  const fee = document.getElementById('refFoodFee');
  if (fee) fee.textContent = fmtDZD(cfg.food_delivery_fee_dzd != null ? cfg.food_delivery_fee_dzd : 150);
  const com = document.getElementById('refCommission');
  if (com) com.textContent = Math.round((cfg.commission_rate != null ? cfg.commission_rate : 0.15) * 100) + '%';
  /* A60 platform table: only real config values. No settlement deadline is
     shown — the backend has no settlement-deadline field or auto-restrict. */
  const pb = document.getElementById('platformBody');
  if (pb) {
    const rows = [
      ['Support phone', cfg.support_phone || '—'],
      ['Enabled wilayas / service cities', (cfg.service_cities || []).join(', ') || '—'],
      ['Food delivery fee', fmtDZD(cfg.food_delivery_fee_dzd != null ? cfg.food_delivery_fee_dzd : 150)],
      ['Commission rate', Math.round((cfg.commission_rate != null ? cfg.commission_rate : 0.15) * 100) + '%'],
      ['PIN-only handover', 'Enforced — parcel and food delivery close only with the recipient 4-digit PIN (server-enforced; no QR/barcode)'],
      ['Last updated', cfg.updated_at ? fmtDate(cfg.updated_at) : '—'],
    ];
    pb.innerHTML = rows.map(([k, v]) => '<tr><td class="muted">' + esc(k) + '</td><td>' + esc(v) + '</td></tr>').join('');
  }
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
    ({ dashboard: loadDashboard, users: loadUsers, drivers: loadDrivers, rides: loadRides, deliveries: loadDeliveries, parcels: loadParcels, finance: loadFinance, commissions: loadCommissions, pricing: loadSettings, staff: loadStaff, analytics: loadAnalytics, audit: loadAudit, offline: loadOffline, sos: loadSos, settings: loadSettings })[state.section]();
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
  bindTabs('ridesTabs', null, (v) => { state.ridesTab = v; });
  bindTabs('deliveriesTabs', null, (v) => { state.deliveriesTab = v; });
  bindTabs('parcelTabs', null, (v) => { state.parcelTab = v; });
  bindTabs('driverQuickTabs', null, (v) => { state.driversQuick = v; });
  document.getElementById('recentSeeAll').onclick = () => switchSection('rides');
  document.getElementById('userSearch').addEventListener('input', () => loadUsers());
  document.getElementById('userRoleFilter').onchange = () => loadUsers();
  document.getElementById('userRefresh').onclick = () => loadUsers();
  document.getElementById('userExport').onclick = () => downloadCsv('bubu-users.csv', ['Name', 'Phone', 'Role', 'Rating', 'Status', 'Joined'], (state.cache.users || []).map((u) => [u.full_name, u.phone, u.role, u.average_rating, u.status, u.created_at]));
  document.getElementById('driverStatusFilter').onchange = () => loadDrivers();
  document.getElementById('driverRefresh').onclick = () => loadDrivers();
  document.getElementById('rideStatusFilter').onchange = () => loadRides();
  document.getElementById('rideRefresh').onclick = () => loadRides();
  document.getElementById('rideExport').onclick = () => downloadCsv('bubu-rides.csv', ['Ride', 'Rider', 'Driver', 'Pickup', 'Dropoff', 'Vehicle', 'Fare (DZD)', 'Status', 'Created'], (state.cache.rides || []).map((r) => [r.id, (r.rider && r.rider.full_name) || '', (r.driver && r.driver.user && r.driver.user.full_name) || '', placeText(r.pickup), placeText(r.dropoff), r.vehicle_type, r.fare_dzd, r.status, r.created_at]));
  document.getElementById('deliveryRefresh').onclick = () => loadDeliveries();
  document.getElementById('parcelRefresh').onclick = () => loadParcels();
  document.getElementById('finRefresh').onclick = () => loadFinance();
  document.getElementById('finFrom').onchange = () => loadFinance();
  document.getElementById('finTo').onchange = () => loadFinance();
  document.getElementById('finExport').onclick = () => downloadCsv('bubu-ledger.csv', ['Ledger', 'User', 'Type', 'Amount (DZD)', 'Description', 'Created'], (state.cache.financeTx || []).map((x) => [x.id, x.user_id, x.kind, x.amount_dzd, x.description, x.created_at]));
  document.getElementById('comRefresh').onclick = () => loadCommissions();
  document.getElementById('payConfirmBtn').onclick = confirmPayment;
  document.getElementById('staffCreateBtn').onclick = createStaff;
  document.getElementById('auditRefresh').onclick = () => loadAudit();
  document.getElementById('auditActionFilter').addEventListener('input', () => loadAudit());
  document.getElementById('auditActorFilter').addEventListener('input', () => loadAudit());
  document.getElementById('auditTargetFilter').onchange = () => loadAudit();
  document.getElementById('auditExport').onclick = () => downloadCsv('bubu-audit.csv', ['Date', 'Actor', 'Action', 'Target', 'Details'], (state.cache.audit || []).map((a) => [a.created_at, a.actor, a.action, a.target, typeof a.details === 'string' ? a.details : JSON.stringify(a.details || '')]));
  document.getElementById('offlineStatusFilter').onchange = () => loadOffline();
  document.getElementById('offlineRefresh').onclick = () => loadOffline();
  document.getElementById('openAuditBtn').onclick = () => switchSection('audit');
  document.getElementById('settingsRefresh').onclick = () => loadSettings();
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
