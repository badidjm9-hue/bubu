// BUBU — Privacy Policy and Terms of Service text (AR / FR / EN).
// Served by GET /privacy and GET /terms (?lang= or Accept-Language, default ar).
'use strict';

const LEGAL = {
  privacy: {
    ar: {
      title: 'سياسة الخصوصية — BUBU',
      updated_at: '2026-11-29',
      body: [
        ['1. من نحن', 'BUBU هي منصة جزائرية للنقل (سيارة ودراجة نارية) وتوصيل البضائع والطرود، بما في ذلك الطعام والملابس والوثائق. هذه السياسة توضح البيانات التي نجمعها، ولماذا، وكيف نحميها.'],
        ['2. البيانات التي نجمعها', 'نجمع: رقم الهاتف (للمصادقة عبر رمز OTP)، الاسم الكامل، اللغة المفضلة، العناوين المحفوظة، مواقع الانطلاق والوصول (نصاً وإحداثيات عند توفرها)، بيانات الرحلات والطرود، المدفوعات (نقداً أو رقمياً)، التقييمات، تذاكر الدعم، ومعرّفات أجهزة الإشعارات. بالنسبة للسائقين: وثائق التحقق (رخصة السياقة، بطاقة الترقيم، التأمين، بطاقة الهوية، صورة شخصية) وبيانات المركبة.'],
        ['3. الغرض من المعالجة', 'نستخدم البيانات لتشغيل الخدمة: مطابقة الركاب بالسائقين، تتبع الرحلات والطرود، معالجة المدفوعات، منع الاحتيال، دعم المستخدمين، وتحسين الخدمة. لا نبيع بياناتك الشخصية لأي طرف.'],
        ['4. المشاركة', 'نشارك فقط ما هو ضروري: السائق يرى اسمك ورقم هاتفك ونقطتي الانطلاق والوصول أثناء الرحلة؛ والمستلم يرى اسم المرسل؛ والإدارة ترى البيانات اللازمة للدعم والمراقبة. لا نشارك بياناتك مع المعلنين. قد نشارك بيانات مع السلطات عند وجود التزام قانوني.'],
        ['5. الاحتفاظ', 'نحتفظ ببيانات الحساب طالما الحساب نشط. السجلات المالية (المعاملات والمدفوعات) تُحفظ بصيغة مجهولة المصدر بعد حذف الحساب لأغراض المحاسبة والقانون. رموز OTP تنتهي صلاحيتها بعد 5 دقائق ولا يمكن استخدامها بعد ذلك، وتُحذف دورياً (كل 10 دقائق) وعند حذف الحساب.'],
        ['6. حقوقك', 'لك الحق في الوصول إلى بياناتك وتصحيحها وحذف حسابك (من التطبيق: حذف الحساب يتطلب تأكيداً برمز OTP). عند حذف الحساب، نجهّل بياناتك الشخصية (الاسم والهاتف) ونلغي جلساتك ونحذف عناوينك وأجهزتك، مع الاحتفاظ بالسجلات المالية مجهولة المصدر.'],
        ['7. الأمان', 'نخزن رموز OTP ورموز PIN مجزأة (hash) ولا نخزنها كنص صريح. الرموز المميزة (tokens) موقعة ومحدودة الصلاحية. الوصول الإداري مقيد ومسجل في سجل التدقيق.'],
        ['8. الاتصال', 'لأي سؤال حول الخصوصية: الدعم عبر التطبيق (تذاكر الدعم) أو الهاتف +21323000000.'],
      ].map(([h, b]) => h + '\n' + b).join('\n\n'),
    },
    fr: {
      title: 'Politique de confidentialité — BUBU',
      updated_at: '2026-11-29',
      body: [
        ['1. Qui sommes-nous', 'BUBU est une plateforme algérienne de transport (voiture et moto) et de livraison de biens et colis, y compris la nourriture, les vêtements et les documents. Cette politique explique les données que nous collectons, pourquoi, et comment nous les protégeons.'],
        ['2. Données collectées', 'Nous collectons : le numéro de téléphone (authentification par code OTP), le nom complet, la langue préférée, les adresses enregistrées, les lieux de départ et d’arrivée (texte et coordonnées si disponibles), les données des courses et colis, les paiements (espèces ou numériques), les évaluations, les tickets de support et les identifiants des appareils de notification. Pour les chauffeurs : documents de vérification (permis de conduire, carte grise, assurance, carte d’identité, photo) et données du véhicule.'],
        ['3. Finalités', 'Nous utilisons les données pour faire fonctionner le service : mettre en relation passagers et chauffeurs, suivre les courses et colis, traiter les paiements, prévenir la fraude, assister les utilisateurs et améliorer le service. Nous ne vendons pas vos données personnelles.'],
        ['4. Partage', 'Nous partageons uniquement le nécessaire : le chauffeur voit votre nom, votre téléphone et vos points de départ et d’arrivée pendant la course ; le destinataire voit le nom de l’expéditeur ; l’administration voit les données nécessaires au support et au contrôle. Aucun partage avec des annonceurs. Les données peuvent être communiquées aux autorités en cas d’obligation légale.'],
        ['5. Conservation', 'Les données du compte sont conservées tant que le compte est actif. Les registres financiers (transactions, paiements) sont conservés sous forme anonymisée après la suppression du compte, pour la comptabilité et les obligations légales. Les codes OTP expirent après 5 minutes et ne peuvent plus être utilisés ensuite ; ils sont supprimés périodiquement (toutes les 10 minutes) et lors de la suppression du compte.'],
        ['6. Vos droits', 'Vous avez le droit d’accéder à vos données, de les corriger et de supprimer votre compte (dans l’application : la suppression exige une confirmation par code OTP). Lors de la suppression, vos données personnelles (nom, téléphone) sont anonymisées, vos sessions révoquées, vos adresses et appareils supprimés, et les registres financiers conservés anonymisés.'],
        ['7. Sécurité', 'Les codes PIN et OTP sont stockés sous forme hachée, jamais en clair. Les jetons d’accès sont signés et à durée limitée. L’accès administrateur est restreint et journalisé.'],
        ['8. Contact', 'Pour toute question : support via l’application (tickets) ou téléphone +21323000000.'],
      ].map(([h, b]) => h + '\n' + b).join('\n\n'),
    },
    en: {
      title: 'Privacy Policy — BUBU',
      updated_at: '2026-11-29',
      body: [
        ['1. Who we are', 'BUBU is an Algerian platform for transport (car and motorcycle) and goods/parcel delivery, including food, clothes and documents. This policy explains the data we collect, why, and how we protect it.'],
        ['2. Data we collect', 'We collect: phone number (OTP authentication), full name, preferred language, saved addresses, pickup and dropoff locations (text and coordinates when available), ride and parcel data, payments (cash or digital), ratings, support tickets, and push-device identifiers. For drivers: verification documents (driving licence, vehicle registration, insurance, national ID, photo) and vehicle data.'],
        ['3. Purpose', 'We use data to operate the service: matching riders with drivers, tracking rides and parcels, processing payments, preventing fraud, supporting users, and improving the service. We never sell your personal data.'],
        ['4. Sharing', 'We share only what is necessary: the driver sees your name, phone and pickup/dropoff points during the ride; the recipient sees the sender name; administrators see the data needed for support and oversight. No sharing with advertisers. Data may be shared with authorities when legally required.'],
        ['5. Retention', 'Account data is kept while the account is active. Financial records (transactions, payments) are kept in anonymised form after account deletion, for accounting and legal purposes. OTP codes expire after 5 minutes and cannot be used after that; they are purged periodically (every 10 minutes) and on account deletion.'],
        ['6. Your rights', 'You have the right to access and correct your data and to delete your account (in the app: deletion requires OTP confirmation). On deletion we anonymise your personal data (name, phone), revoke your sessions, delete your addresses and devices, and keep financial records anonymised.'],
        ['7. Security', 'PINs and OTP codes are stored hashed, never in plaintext. Access tokens are signed and short-lived. Admin access is restricted and logged in the audit log.'],
        ['8. Contact', 'Questions: in-app support (tickets) or phone +21323000000.'],
      ].map(([h, b]) => h + '\n' + b).join('\n\n'),
    },
  },
  terms: {
    ar: {
      title: 'شروط الاستخدام — BUBU',
      updated_at: '2026-11-29',
      body: [
        ['1. الخدمة', 'توفر BUBU خدمة النقل بالسيارة والدراجة النارية وتوصيل البضائع (بما في ذلك الطعام والطرود والملابس والوثائق) في الجزائر. الأسعار بالدينار الجزائري (DZD). يمكن للراكب اقتراح سعر، ويمكن للسائق قبوله أو تقديم سعر مضاد.'],
        ['2. الحساب', 'التسجيل برقم هاتف جزائري ورمز OTP. أنت مسؤول عن الحفاظ على سرية حسابك وعن دقة بياناتك. يحق لـ BUBU تعليق أو حظر حساب يخالف هذه الشروط أو يسيء استخدام الخدمة.'],
        ['3. الرحلات والتوصيل', 'السعر المتفق عليه نهائي بعد قبول العرض. الدفع نقداً افتراضياً؛ الدفع الرقمي متاح عند توفره. تأكيد تسليم الطرود والبضائع يتم برمز PIN من 4 أرقام يقدمه المستلم. لا يوجد أي مسح لرمز QR في الخدمة.'],
        ['4. وضع عدم الاتصال (BUBU Offline)', 'يمكن إرسال طلب رحلة عبر رسالة نصية (SMS) دون إنترنت. الطلب يبقى «قيد الانتظار عبر SMS» ولا يُعتبر محجوزاً أو مؤكداً إلا بعد قبول سائق متصل بالإنترنت ووصول تأكيد عبر SMS. لا تعرض BUBU أبداً رحلة على أنها محجوزة قبل التأكيد.'],
        ['5. السائقون', 'يجب على السائقين تقديم وثائق صالحة والحصول على موافقة الإدارة قبل العمل، والحفاظ على مركبة آمنة، واحترام الركاب. العمولة 15% من الأجرة ما لم تُحدّث في إعدادات المنصة.'],
        ['6. المسؤولية', 'BUBU وسيط بين الركاب والسائقين. لا تتحمل BUBU مسؤولية التأخير الناتج عن حركة المرور أو الطقس أو القوة القاهرة. في حال النزاع، استخدم تذاكر الدعم داخل التطبيق.'],
        ['7. الإلغاء والاسترداد', 'يمكن إلغاء الرحلة قبل وصول السائق. المدفوعات النقدية تُسوَّى مباشرة مع السائق؛ والمدفوعات الرقمية تُسترد وفق سياسة مزود الدفع عند توفرها.'],
        ['8. التعديلات', 'قد تُحدَّث هذه الشروط؛ وسيتم إشعار المستخدمين بالتغييرات الجوهرية داخل التطبيق. استمرار استخدام الخدمة يعني قبول الشروط المحدثة.'],
      ].map(([h, b]) => h + '\n' + b).join('\n\n'),
    },
    fr: {
      title: 'Conditions d’utilisation — BUBU',
      updated_at: '2026-11-29',
      body: [
        ['1. Le service', 'BUBU fournit un service de transport (voiture et moto) et de livraison de biens (y compris nourriture, colis, vêtements et documents) en Algérie. Les prix sont en dinars algériens (DZD). Le passager peut proposer un prix ; le chauffeur peut l’accepter ou faire une contre-offre.'],
        ['2. Compte', 'L’inscription se fait avec un numéro algérien et un code OTP. Vous êtes responsable de la confidentialité de votre compte et de l’exactitude de vos données. BUBU peut suspendre ou bannir un compte qui viole ces conditions ou abuse du service.'],
        ['3. Courses et livraisons', 'Le prix convenu est définitif après acceptation de l’offre. Le paiement en espèces est le mode par défaut ; le paiement numérique est disponible lorsqu’il est activé. La livraison des colis et biens est confirmée par un code PIN à 4 chiffres fourni par le destinataire. Aucune lecture de code QR n’existe dans le service.'],
        ['4. Mode hors-ligne (BUBU Offline)', 'Une course peut être demandée par SMS sans internet. La demande reste « en attente par SMS » et n’est jamais considérée comme réservée ou confirmée tant qu’un chauffeur en ligne ne l’a pas acceptée et qu’une confirmation par SMS n’a pas été reçue. BUBU n’affiche jamais une course comme réservée avant confirmation.'],
        ['5. Chauffeurs', 'Les chauffeurs doivent fournir des documents valides et être approuvés par l’administration avant de travailler, maintenir un véhicule sûr et respecter les passagers. La commission est de 15 % du tarif, sauf mise à jour dans la configuration de la plateforme.'],
        ['6. Responsabilité', 'BUBU est un intermédiaire entre passagers et chauffeurs. BUBU n’est pas responsable des retards dus au trafic, à la météo ou à un cas de force majeure. En cas de litige, utilisez les tickets de support dans l’application.'],
        ['7. Annulation et remboursement', 'Une course peut être annulée avant l’arrivée du chauffeur. Les paiements en espèces se règlent directement avec le chauffeur ; les paiements numériques sont remboursés selon la politique du prestataire lorsqu’il est disponible.'],
        ['8. Modifications', 'Ces conditions peuvent être mises à jour ; les utilisateurs sont informés des changements importants dans l’application. Continuer à utiliser le service vaut acceptation des conditions mises à jour.'],
      ].map(([h, b]) => h + '\n' + b).join('\n\n'),
    },
    en: {
      title: 'Terms of Service — BUBU',
      updated_at: '2026-11-29',
      body: [
        ['1. The service', 'BUBU provides car and motorcycle transport and goods delivery (including food, parcels, clothes and documents) in Algeria. Prices are in Algerian Dinar (DZD). A passenger may propose a fare; a driver may accept it or make a counter-offer.'],
        ['2. Account', 'Registration uses an Algerian phone number and an OTP code. You are responsible for keeping your account confidential and your data accurate. BUBU may suspend or ban an account that breaches these terms or abuses the service.'],
        ['3. Rides and deliveries', 'The agreed fare is final once an offer is accepted. Cash is the default payment method; digital payment is available when enabled. Parcel and goods delivery is confirmed with a 4-digit PIN given by the recipient. There is no QR-code scanning anywhere in the service.'],
        ['4. Offline mode (BUBU Offline)', 'A ride can be requested by SMS without internet. The request stays "pending via SMS" and is never treated as booked or confirmed until an online driver accepts it and a confirmation SMS arrives. BUBU never shows a ride as booked before confirmation.'],
        ['5. Drivers', 'Drivers must provide valid documents and be approved by administration before working, keep a safe vehicle, and respect passengers. Commission is 15% of the fare unless updated in platform configuration.'],
        ['6. Liability', 'BUBU is an intermediary between riders and drivers. BUBU is not liable for delays caused by traffic, weather or force majeure. For disputes, use in-app support tickets.'],
        ['7. Cancellation and refunds', 'A ride can be cancelled before the driver arrives. Cash payments are settled directly with the driver; digital payments are refunded under the payment provider policy when available.'],
        ['8. Changes', 'These terms may be updated; users are notified of material changes in the app. Continued use of the service means acceptance of the updated terms.'],
      ].map(([h, b]) => h + '\n' + b).join('\n\n'),
    },
  },
};

function pickLang(req) {
  const url = new URL(req.url, 'http://localhost');
  const q = (url.searchParams.get('lang') || '').toLowerCase();
  // 'dz' (Algerian Darija) has no separate legal text: it falls back to
  // Arabic ('ar'), the closest written form. Documented in openapi.yaml.
  if (q === 'dz') return 'ar';
  if (['ar', 'fr', 'en'].includes(q)) return q;
  const al = String(req.headers['accept-language'] || '').toLowerCase();
  for (const lang of ['ar', 'fr', 'en']) if (al.includes(lang)) return lang;
  return 'ar';
}


// ---- Privacy policy sources live in backend/legal/privacy.<lang>.md (DRAFT: needs legal review before launch).
// They replace the older inline text above at startup; a missing/unreadable file keeps the old text (never crashes the server).
const fs = require('node:fs');
const nodePath = require('node:path');
const LEGAL_DIR = nodePath.join(__dirname, '..', 'legal');
let PRIVACY_VERSION = 'unversioned';
const PRIVACY_SECTIONS = {};
function parsePolicy(md) {
  const lines = md.split(/\r?\n/);
  const out = { title: '', version: '', updated: '', draft_notice: '', sections: [] };
  let cur = null;
  for (const ln of lines) {
    if (ln.startsWith('# ')) out.title = ln.slice(2).trim();
    else if (/^version:/.test(ln)) out.version = ln.slice(8).trim();
    else if (/^updated:/.test(ln)) out.updated = ln.slice(8).trim();
    else if (ln.startsWith('> ')) out.draft_notice += (out.draft_notice ? ' ' : '') + ln.slice(2).trim();
    else if (ln.startsWith('## ')) { cur = { h: ln.slice(3).trim(), lines: [] }; out.sections.push(cur); }
    else if (cur && ln.trim()) cur.lines.push(ln.trim());
  }
  return out;
}
for (const lang of ['ar', 'fr', 'en']) {
  try {
    const d = parsePolicy(fs.readFileSync(nodePath.join(LEGAL_DIR, 'privacy.' + lang + '.md'), 'utf8'));
    if (!d.sections.length || !d.version) throw new Error('empty policy');
    PRIVACY_VERSION = d.version;
    PRIVACY_SECTIONS[lang] = d;
    LEGAL.privacy[lang] = { title: d.title, updated_at: d.updated, version: d.version, status: 'DRAFT: needs legal review before launch',
      body: d.draft_notice + '\n\n' + d.sections.map((x) => x.h + '\n' + x.lines.map((l) => l.replace(/^- /, '• ')).join('\n')).join('\n\n') };
  } catch (e) { console.error('[legal] privacy.' + lang + '.md not loaded (' + e.message + ') — using the built-in text'); }
}
const esc = (t) => String(t).replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
// Self-contained HTML page (no scripts, no external assets) for GET /privacy.
function privacyHtml(lang) {
  const d = PRIVACY_SECTIONS[lang] || PRIVACY_SECTIONS.en;
  if (!d) return null;
  const dir = lang === 'ar' ? 'rtl' : 'ltr';
  const secs = d.sections.map((x) => {
    let html = '', list = false;
    for (const l of x.lines) {
      if (l.startsWith('- ')) { if (!list) { html += '<ul>'; list = true; } html += '<li>' + esc(l.slice(2)) + '</li>'; }
      else { if (list) { html += '</ul>'; list = false; } html += '<p>' + esc(l) + '</p>'; }
    }
    if (list) html += '</ul>';
    return '<h2>' + esc(x.h) + '</h2>' + html;
  }).join('');
  return '<!doctype html><html lang="' + lang + '" dir="' + dir + '"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">'
    + '<title>' + esc(d.title) + '</title><style>body{font:16px/1.6 system-ui,sans-serif;max-width:760px;margin:0 auto;padding:16px;color:#14213d}'
    + 'h1{font-size:1.5rem}h2{font-size:1.15rem;margin-top:1.6rem}.draft{background:#fff3cd;border:1px solid #e0b100;padding:10px 12px;border-radius:8px}'
    + 'nav a{margin-inline-end:12px}</style></head><body><nav><a href="?lang=ar">العربية</a><a href="?lang=fr">Français</a><a href="?lang=en">English</a></nav>'
    + '<h1>' + esc(d.title) + '</h1><p><small>' + esc(d.version) + ' · ' + esc(d.updated) + '</small></p><p class="draft">' + esc(d.draft_notice) + '</p>' + secs + '</body></html>';
}

module.exports = { LEGAL, pickLang, privacyHtml, get PRIVACY_VERSION() { return PRIVACY_VERSION; } };

