// BUBU icon library generator. Writes design/assets/icons/ic_<name>.svg
// 48x48 viewBox, 2px round stroke, navy #101A3C + ONE accent (blue #075BFF / burgundy #85003F).
const fs = require('fs'), path = require('path');
const OUT = path.join(__dirname, '..', 'assets', 'icons');
fs.mkdirSync(OUT, { recursive: true });
const NAVY = '#101A3C', BLUE = '#075BFF', BURG = '#85003F';

const dot = (x, y, r = 1.8) => `<circle cx="${x}" cy="${y}" r="${r}" fill="@A" stroke="none"/>`;
const ndot = (x, y, r = 1.8) => `<circle cx="${x}" cy="${y}" r="${r}" fill="${NAVY}" stroke="none"/>`;
const ticks = (cx, cy, r1, r2, n, off = 0) => {
  let s = '';
  for (let i = 0; i < n; i++) {
    const a = (off + (360 / n) * i) * Math.PI / 180;
    s += `M${(cx + r1 * Math.cos(a)).toFixed(2)} ${(cy + r1 * Math.sin(a)).toFixed(2)}L${(cx + r2 * Math.cos(a)).toFixed(2)} ${(cy + r2 * Math.sin(a)).toFixed(2)}`;
  }
  return `<path d="${s}"/>`;
};
const CAR = `<path d="M12 33H9v-8l3.6-9.2A2.5 2.5 0 0 1 14.9 13h18.2a2.5 2.5 0 0 1 2.3 1.8L39 25v8h-3M20 33h8"/><circle cx="16" cy="33" r="4"/><circle cx="32" cy="33" r="4"/>`;
const SCOOTER_NAVY = `<circle cx="11" cy="34" r="5"/><circle cx="37" cy="34" r="5"/><path d="M37 29L32.500 12h-5"/><path d="M8 23h13l4 8h8"/>`;
const CUBE = `<path d="M24 9l14 6v16l-14 6-14-6V15z"/><path d="M10 15l14 6 14-6M24 21v16"/>`;
const BELL = `<path d="M13 31V21a10 10 0 0 1 20 0v10l3 3H10z"/><path d="M20 39h6"/>`;
const PERSON = `<circle cx="24" cy="15" r="6.5"/><path d="M10 40c0-8 6-12 14-12s14 4 14 12"/>`;
const DOC = `<path d="M13 6h14l9 9v24a3 3 0 0 1-3 3H13a3 3 0 0 1-3-3V9a3 3 0 0 1 3-3z"/><path d="M27 6v9h9"/>`;
const CARD = `<rect x="6" y="12" width="36" height="24" rx="5"/>`;
const PIN = `<path d="M24 6a11 11 0 0 1 11 11c0 8-11 21-11 21S13 25 13 17A11 11 0 0 1 24 6z"/>`;
const PHONE = `<rect x="13" y="6" width="22" height="36" rx="5"/><path d="M21 37h6"/>`;
const FUNNEL = `<path d="M8 10h32L28 26v12l-8 4V26z"/>`;
const CAL = `<rect x="8" y="10" width="32" height="30" rx="5"/><path d="M8 19h32M16 6v7M32 6v7"/>`;
const HEART = `<path d="M24 40S8 30 8 19a8 8 0 0 1 16-2 8 8 0 0 1 16 2c0 11-16 21-16 21z"/>`;
const SHIELD = `<path d="M24 6l15 5v11c0 9-6 15-15 19C15 37 9 31 9 22V11z"/>`;

// name: [navy, accent, accentColor]
const I = {
  // ---------- Passenger ----------
  car: [CAR, `<path d="M14 23h20"/>`],
  motorcycle: [SCOOTER_NAVY, `<path d="M26 12h-5"/><path d="M13 29h5"/>`],
  pickup_location: [`<circle cx="24" cy="24" r="10"/>` + ticks(24, 24, 15, 20, 4, 0), dot(24, 24, 4)],
  destination: [`<path d="M13 41V8"/>`, `<path d="M13 10h21l-4.5 6.5L34 23H13"/>`],
  navigation: [`<path d="M39 9L9 21.5l13 4.5 4.5 13z"/>`, `<path d="M22 26l8-8"/>`],
  driver: [`<circle cx="24" cy="24" r="15"/>`, `<circle cx="24" cy="24" r="3.5"/><path d="M24 27.5V39M21 22.3L9.5 19.5M27 22.3l11.5-2.8"/>`],
  passenger: [PERSON, `<path d="M19 29l9 11"/>`],
  ride: [`<path d="M24 5a9 9 0 0 1 9 9c0 6.5-9 15-9 15s-9-8.5-9-15a9 9 0 0 1 9-9z"/>`, dot(24, 14, 3.2) + `<path d="M9 41c8-4 17-2 30-7"/>`],
  delivery: [SCOOTER_NAVY, `<rect x="5" y="9" width="15" height="11" rx="2.5"/>`],
  food_delivery: [`<path d="M8 18h17l-1.5 21h-14z"/><path d="M12 18v-2a4 4 0 0 1 8 0v2"/>`, `<path d="M30 24h10l-1.5 15h-7z"/><path d="M35 24v-6l3-3"/>`],
  goods_delivery: [`<path d="M6 10h5l4 20h20l3.5-14H13"/><circle cx="18" cy="38" r="2.5"/><circle cx="32" cy="38" r="2.5"/>`, `<path d="M20 23h10"/>`],
  parcel: [CUBE, `<path d="M31 12L17 18v16"/>`],
  wallet: [`<path d="M9 14a4 4 0 0 1 4-4h20v6"/><rect x="8" y="14" width="32" height="26" rx="5"/>`, `<path d="M30 25h10v8H30a4 4 0 0 1 0-8z"/>` + dot(33.5, 29, 1.2)],
  cash: [`<rect x="5" y="13" width="38" height="22" rx="4"/>` + ndot(11, 24, 1.5) + ndot(37, 24, 1.5), `<circle cx="24" cy="24" r="5"/>`],
  notifications: [BELL, dot(35, 11, 3.2)],
  support: [`<path d="M10 27v-3a14 14 0 0 1 28 0v3"/><rect x="7" y="26" width="7" height="11" rx="3.5"/><rect x="34" y="26" width="7" height="11" rx="3.5"/>`, `<path d="M38 37c0 3.5-3.5 5-9 5"/>`],
  profile: [`<circle cx="24" cy="15" r="6.5"/>`, `<path d="M10 40c0-8 6-12 14-12s14 4 14 12"/>`],
  settings: [`<circle cx="24" cy="24" r="10"/>` + ticks(24, 24, 10, 15, 8, 22.5), `<circle cx="24" cy="24" r="3.5"/>`],
  offers: [`<path d="M8 9h15l17 17-14 14L8 23z"/>`, `<circle cx="16" cy="17" r="2.2"/><path d="M21 31l9-9"/>`],
  favorites: [HEART, `<path d="M14 19a5 5 0 0 1 5-5"/>`],
  tracking: [PIN.replace('M24 6a11 11 0 0 1 11 11c0 8-11 21-11 21S13 25 13 17A11 11 0 0 1 24 6z', 'M24 5a9 9 0 0 1 9 9c0 6.5-9 15-9 15s-9-8.5-9-15a9 9 0 0 1 9-9z'), dot(24, 14, 3) + `<path d="M8 41c5-6 9-1 14-4s10-5 18-1" stroke-dasharray="1 5"/>`],
  history: [`<path d="M24 15v9l6 4"/>`, `<path d="M10 19A15 15 0 1 1 9 25"/><path d="M8 11v8h8"/>`],
  cancellation: [`<circle cx="24" cy="24" r="15"/>`, `<path d="M14 14l20 20"/>`, BURG],
  payment: [CARD + `<path d="M12 30h8"/>`, `<path d="M6 20h36"/>`],
  home: [`<path d="M8 22L24 8l16 14v15a3 3 0 0 1-3 3H11a3 3 0 0 1-3-3z"/>`, `<path d="M20 40V29h8v11"/>`],
  trips: [`<path d="M19 6L8 42M29 6l11 36"/>`, `<path d="M24 9v6M24 21v6M24 33v6"/>`],
  search: [`<circle cx="21" cy="21" r="12"/>`, `<path d="M30.5 30.5L40 40"/>`],
  back: [`<path d="M40 24H10"/>`, `<path d="M20 14L10 24l10 10"/>`],
  close: [`<path d="M13 13l22 22"/>`, `<path d="M35 13L13 35"/>`],
  check: [`<path d="M9 25l9 9"/>`, `<path d="M18 34L39 13"/>`],
  chevron_right: [`<path d="M17 9l15 15"/>`, `<path d="M32 24L17 39"/>`],
  chevron_left: [`<path d="M31 9L16 24"/>`, `<path d="M16 24l15 15"/>`],
  share: [`<circle cx="35" cy="11" r="4.5"/><circle cx="13" cy="24" r="4.5"/><circle cx="35" cy="37" r="4.5"/>`, `<path d="M17 22l14-9M17 26l14 9"/>`],
  phone: [`<path d="M12 7h7l3.5 9-4.5 3.5a24 24 0 0 0 10.5 10.5l3.5-4.5 9 3.5v7a3 3 0 0 1-3 3A31 31 0 0 1 9 10a3 3 0 0 1 3-3z"/>`, `<path d="M30 9a10 10 0 0 1 9 9M30 15a4 4 0 0 1 3 3"/>`],
  chat: [`<path d="M10 9h28a3 3 0 0 1 3 3v17a3 3 0 0 1-3 3H23l-9 8v-8h-4a3 3 0 0 1-3-3V12a3 3 0 0 1 3-3z"/>`, dot(16.5, 20.5, 1.6) + dot(24, 20.5, 1.6) + dot(31.5, 20.5, 1.6)],
  star: [`<path d="M23 7l5.2 11 12 1.5-8.8 8.3 2.3 12L23 33.9 12.3 39.8l2.3-12-8.8-8.3 12-1.5z" transform="translate(1 -1)"/>`, `<path d="M39 5v5M36.5 7.5h5" />`],
  plus: [`<circle cx="24" cy="24" r="16"/>`, `<path d="M24 16v16M16 24h16"/>`],
  minus: [`<circle cx="24" cy="24" r="16"/>`, `<path d="M16 24h16"/>`],
  edit: [`<path d="M8 40l2-9L32 9a3.5 3.5 0 0 1 5 0l2 2a3.5 3.5 0 0 1 0 5L17 38z"/>`, `<path d="M28 13l7 7"/>`],
  trash: [`<path d="M9 14h30M18 14V9h12v5M13 14l2 25h18l2-25"/>`, `<path d="M20 22v12M28 22v12"/>`, BURG],
  lock: [`<rect x="10" y="21" width="28" height="19" rx="5"/><path d="M16 21v-5a8 8 0 0 1 16 0v5"/>`, `<circle cx="24" cy="29.5" r="2.5"/><path d="M24 32v3"/>`],
  language: [`<circle cx="24" cy="24" r="16"/><path d="M8 24h32"/>`, `<ellipse cx="24" cy="24" rx="7" ry="16"/>`],
  privacy: [`<path d="M4 24s7-12 20-12 20 12 20 12-7 12-20 12S4 24 4 24z"/>`, `<circle cx="24" cy="24" r="4.5"/><path d="M9 40L39 8"/>`],
  document: [DOC, `<path d="M17 25h14M17 32h9"/>`],
  camera: [`<path d="M7 15h8l3-5h12l3 5h8a2 2 0 0 1 2 2v20a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V17a2 2 0 0 1 2-2z"/>`, `<circle cx="24" cy="26" r="6.5"/>`],
  upload: [`<path d="M8 30v7a3 3 0 0 0 3 3h26a3 3 0 0 0 3-3v-7"/>`, `<path d="M24 31V9M15 18l9-9 9 9"/>`],
  location_permission: [PIN, `<path d="M18 17l4.5 4.5L31 12"/>`],
  bell_permission: [BELL, `<circle cx="35" cy="34" r="6.5"/><path d="M32 34l2.2 2.2 3.8-4.4"/>`],
  business: [`<rect x="6" y="15" width="36" height="24" rx="5"/><path d="M17 15v-3a3 3 0 0 1 3-3h8a3 3 0 0 1 3 3v3"/>`, `<path d="M6 26h36"/><rect x="20.5" y="23" width="7" height="6" rx="1.5"/>`],
  filter: [FUNNEL, `<path d="M16 16h16"/>`],
  shield: [SHIELD, `<path d="M17 24l5 5 9-10"/>`],
  info: [`<circle cx="24" cy="24" r="16"/>`, `<path d="M24 22v10"/>` + dot(24, 16, 1.8)],
  warning: [`<path d="M24 7L43 40H5z"/>`, `<path d="M24 19v9"/>` + dot(24, 34, 1.8)],
  success_circle: [`<circle cx="24" cy="24" r="16"/>`, `<path d="M16 24.5l5.5 5.5L33 18"/>`],
  error_circle: [`<circle cx="24" cy="24" r="16"/>`, `<path d="M18 18l12 12M30 18L18 30"/>`, BURG],
  clock: [`<circle cx="24" cy="24" r="16"/>`, `<path d="M24 14v10l7 4"/>`],
  map_pin: [PIN, dot(24, 17, 4)],
  route: [`<circle cx="12" cy="36" r="4.5"/><rect x="31" y="8" width="9" height="9" rx="2.5"/>`, `<path d="M17 36h13a6 6 0 0 0 0-12H19a6 6 0 0 1 0-7h9"/>`],
  receipt: [`<path d="M11 6h26v36l-4.3-3-4.3 3-4.4-3-4.4 3-4.3-3-4.3 3z"/>`, `<path d="M17 16h14M17 23h14M17 30h8"/>`],
  pin_code: [`<rect x="5" y="14" width="38" height="20" rx="7"/>`, dot(14, 24, 2.2) + dot(21.3, 24, 2.2) + dot(28.7, 24, 2.2) + dot(36, 24, 2.2)],
  // ---------- Driver ----------
  online: [`<circle cx="24" cy="24" r="16"/>`, dot(24, 24, 6)],
  offline: [`<path d="M15 13.5a16 16 0 1 0 18 0"/>`, `<path d="M24 7v16"/>`],
  incoming_request: [CARD, `<path d="M32 17L18 31M18 21v10h10"/>`],
  accept: [`<rect x="7" y="7" width="34" height="34" rx="11"/>`, `<path d="M16 24.5l6 6L33 18"/>`],
  reject: [`<rect x="7" y="7" width="34" height="34" rx="11"/>`, `<path d="M17 17l14 14M31 17L17 31"/>`, BURG],
  counteroffer: [`<path d="M9 17h28M31 10l7 7-7 7"/>`, `<path d="M39 31H11M17 24l-7 7 7 7"/>`],
  earnings: [`<ellipse cx="21" cy="12" rx="11" ry="4.5"/><path d="M10 12v8c0 2.5 5 4.5 11 4.5s11-2 11-4.5v-8"/><path d="M10 20v8c0 2.5 5 4.5 11 4.5"/>`, `<circle cx="34" cy="33" r="7"/><path d="M34 29.5v7"/>`],
  commission: [`<circle cx="24" cy="24" r="16"/>`, `<path d="M17 31L31 17"/><circle cx="18" cy="18.5" r="2.3"/><circle cx="30" cy="29.5" r="2.3"/>`],
  weekly_settlement: [CAL, `<path d="M17 29.5l4.5 4.5L31 25"/>`],
  documents: [`<path d="M12 12h14l8 8v20H12z"/><path d="M26 12v8h8"/>`, `<path d="M17 8h14l8 8v18"/>`],
  driver_license: [`<rect x="5" y="11" width="38" height="26" rx="5"/><path d="M28 20h9M28 26h7"/>`, `<circle cx="16.5" cy="21" r="3.5"/><path d="M10.5 31c0-3 2.5-4.5 6-4.5s6 1.5 6 4.5"/>`],
  vehicle: [`<rect x="7" y="22" width="34" height="14" rx="4"/><path d="M11 22l3-9a2 2 0 0 1 2-1.4h16a2 2 0 0 1 2 1.4l3 9M12 36v4M36 36v4"/>`, dot(14, 29, 2.2) + dot(34, 29, 2.2)],
  motorcycle_vehicle: [`<circle cx="11" cy="33" r="5.5"/><circle cx="37" cy="33" r="5.5"/><path d="M11 33l7-11h9l4 4M26 24l6 9M32 14h5l-3 12"/>`, `<path d="M17 22h10"/>`],
  completed_ride: [`<g transform="translate(0 5)">${CAR}</g>`, `<circle cx="34" cy="11" r="6.5"/><path d="M31 11l2.2 2.2 3.8-4.4"/>`],
  parcel_pin: [`<path d="M24 5l12 5v12l-12 5-12-5V10z"/><path d="M12 10l12 5 12-5M24 15v12"/>`, dot(14, 37.5, 2) + dot(21.3, 37.5, 2) + dot(28.7, 37.5, 2) + dot(36, 37.5, 2)],
  flexy: [PHONE, `<path d="M24 17v11M18.5 22.5h11"/>`],
  baridimob: [PHONE, `<rect x="18" y="15" width="12" height="9" rx="2"/><path d="M18 19h12"/>`],
  chargily: [CARD, `<path d="M26 15l-7 10h9l-7 10"/>`],
  proof_upload: [DOC, `<path d="M24 36V22M18 27l6-6 6 6"/>`],
  balance: [`<path d="M24 8v31M14 39h20M9 15h30"/>`, `<path d="M9 15l-5 11a5.5 5.5 0 0 0 10 0zM39 15l-5 11a5.5 5.5 0 0 0 10 0z"/>`],
  deliveries: [CUBE, `<path d="M31 12L17 18v16"/>`],
  ride_requests: [`<g transform="translate(0 5)">${CAR}</g>`, `<path d="M24 4a6 6 0 0 1 6 6c0 4.3-6 10-6 10s-6-5.700-6-10a6 6 0 0 1 6-6z"/>` + dot(24, 10, 1.8)],
  speed: [`<path d="M8 34a16 16 0 1 1 32 0z" stroke-linejoin="round"/>`, `<path d="M24 34l7-11"/><circle cx="24" cy="34" r="1.5"/>`],
  verified: [`<rect x="10" y="10" width="28" height="28" rx="7"/><rect x="10" y="10" width="28" height="28" rx="7" transform="rotate(45 24 24)"/>`, `<path d="M17 24.5l5 5L31 19"/>`],
  pending_review: [`<path d="M14 6h20M14 42h20M16 6c0 9 8 11 8 18s-8 9-8 18M32 6c0 9-8 11-8 18s8 9 8 18"/>`, `<path d="M20 37h8"/>`],
  rejected_doc: [DOC, `<path d="M19 22l10 10M29 22L19 32"/>`, BURG],
  payment_due: [CARD.replace('width="36"', 'width="32"').replace('x="6"', 'x="5"') + `<path d="M5 20h32"/>`, `<circle cx="36" cy="34" r="7.5"/><path d="M36 30v4.5l2.8 1.5"/>`, BURG],
  payment_confirmed: [CARD.replace('width="36"', 'width="32"').replace('x="6"', 'x="5"') + `<path d="M5 20h32"/>`, `<circle cx="36" cy="34" r="7.5"/><path d="M32.5 34l2.5 2.5 4-4.7"/>`],
  // ---------- Admin ----------
  dashboard: [`<rect x="7" y="7" width="14" height="14" rx="4"/><rect x="27" y="27" width="14" height="14" rx="4"/><rect x="7" y="27" width="14" height="14" rx="4"/>`, `<rect x="27" y="7" width="14" height="14" rx="4"/>`],
  users: [`<circle cx="18" cy="16" r="5.5"/><path d="M7 38c0-7 4-10 11-10s11 3 11 10"/>`, `<circle cx="33" cy="15" r="4.5"/><path d="M33 26c5 0 8 3 8 9"/>`],
  drivers: [`<circle cx="19" cy="14" r="6"/><path d="M7 40c0-8 5-12 12-12"/>`, `<circle cx="35" cy="33" r="7"/><circle cx="35" cy="33" r="1.5"/><path d="M28 33h5M37 33h5M35 35v5"/>`],
  staff: [`<rect x="9" y="7" width="30" height="35" rx="5"/><path d="M19 7v3h10V7"/>`, `<circle cx="24" cy="21" r="4.5"/><path d="M16 35c0-4 3.5-5.500 8-5.500s8 1.500 8 5.500"/>`],
  permissions: [`<circle cx="15" cy="24" r="8"/>`, `<path d="M23 24h18M35 24v6M41 24v5"/>`],
  rides: [CAR, `<path d="M9 40h30" stroke-dasharray="4 4"/>`],
  parcels: [CUBE, `<path d="M31 12L17 18v16"/>`],
  finance: [`<path d="M7 41h34M10 19h28M14 21v14M22 21v14M30 21v14M38 21v14" />`, `<path d="M24 7l16 9H8z"/>`],
  commissions: [`<circle cx="24" cy="24" r="16"/>`, `<path d="M17 31L31 17"/><circle cx="18" cy="18.5" r="2.3"/><circle cx="30" cy="29.5" r="2.3"/>`],
  settlements: [`<path d="M38 21A14 14 0 0 0 12 16M10 27a14 14 0 0 0 26 5"/>`, `<path d="M10 8v9h9M38 40v-9h-9"/>`],
  analytics: [`<path d="M8 8v32h32"/>`, `<path d="M16 33V24M24 33V15M32 33V21"/>`],
  reports: [DOC, `<path d="M17 36V30M23 36V24M29 36V28"/>`],
  pricing: [`<rect x="10" y="6" width="28" height="36" rx="5"/><rect x="15" y="11" width="18" height="8" rx="2"/>`, dot(17, 27, 1.7) + dot(24, 27, 1.7) + dot(31, 27, 1.7) + dot(17, 35, 1.7) + dot(24, 35, 1.7) + dot(31, 35, 1.7)],
  configuration: [`<path d="M8 14h18M34 14h6M8 24h6M22 24h18M8 34h16M32 34h8"/>`, `<circle cx="30" cy="14" r="4"/><circle cx="18" cy="24" r="4"/><circle cx="28" cy="34" r="4"/>`],
  security: [SHIELD, `<rect x="17.500" y="21" width="13" height="10" rx="2.500"/><path d="M20.500 21v-2.500a3.500 3.500 0 0 1 7 0V21"/>`],
  audit_log: [`<path d="M16 10h-3a3 3 0 0 0-3 3v26a3 3 0 0 0 3 3h22a3 3 0 0 0 3-3V13a3 3 0 0 0-3-3h-3"/><rect x="17" y="6" width="14" height="8" rx="3"/>`, `<path d="M17 25h14M17 33h8"/>`],
  roles: [`<path d="M24 7l16 8-16 8-16-8zM8 24l16 8 16-8"/>`, `<path d="M8 33l16 8 16-8"/>`],
  notifications_admin: [BELL, `<circle cx="35" cy="11" r="5"/>`],
  logout: [`<path d="M19 7H10a3 3 0 0 0-3 3v28a3 3 0 0 0 3 3h9"/>`, `<path d="M19 24h22M33 16l8 8-8 8"/>`],
  menu: [`<path d="M8 14h32M8 34h32"/>`, `<path d="M8 24h20"/>`],
  filter_admin: [FUNNEL, `<circle cx="37" cy="36" r="4.500" fill="@A"/>`],
  export: [`<path d="M23 9H11a3 3 0 0 0-3 3v26a3 3 0 0 0 3 3h26a3 3 0 0 0 3-3V26"/>`, `<path d="M25 23L40 8M30 8h10v10"/>`],
  calendar: [CAL, dot(17, 27, 1.8) + dot(24, 27, 1.8) + dot(31, 27, 1.8) + dot(17, 34, 1.8) + dot(24, 34, 1.8)],
  trend_up: [`<path d="M8 36l11-11 7 7 14-16"/>`, `<path d="M30 16h10v10"/>`],
  trend_down: [`<path d="M8 12l11 11 7-7 14 16"/>`, `<path d="M30 32h10V22"/>`, BURG],
  live_monitor: [`<rect x="6" y="8" width="36" height="25" rx="5"/><path d="M17 41h14M24 33v8"/>`, `<path d="M11 21h6l3-6 5 12 3-6h7"/>`],
};

let n = 0;
for (const [name, v] of Object.entries(I)) {
  const [navy, acc, ac = BLUE] = v;
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 48 48" width="48" height="48" fill="none">
<g stroke="${NAVY}" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">${navy.replace(/@A/g, ac)}</g>
<g stroke="${ac}" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">${acc.replace(/@A/g, ac)}</g>
</svg>
`;
  fs.writeFileSync(path.join(OUT, `ic_${name}.svg`), svg);
  n++;
}
console.log('icons written:', n);
