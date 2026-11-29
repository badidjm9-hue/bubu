// BUBU AI agent — rule-based, offline engine for BUBU.
// No external LLM call, no API key, no network: every answer is computed
// from the message plus real reads from the local SQLite database.
// A hosted LLM may later replace `answerBubu` behind the same
// POST /bubu/chat endpoint (see server README: BUBU_LLM_* — NOT wired yet);
// until then this rule engine is the agent, with the rule engine as fallback.
//
// Language: explicit `language` param wins; otherwise the message itself is
// detected (Arabic script -> ar, Darija markers -> dz, French vs English
// word scores -> fr/en, tie or no signal -> the user's stored language,
// else en). Replies are short, playful and shy, in the detected language;
// "BUBU!" appears in some replies.
//
// Ticket ids: the reply text always shows the SHORT 8-char ticket id
// (id.slice(0, 8)); the full UUID stays in `data.ticket_id` for API calls.
// Clients MUST display the short id to users and use the full id only for
// API calls (e.g. POST /admin/support-tickets/:id/reply).
//
// Admin notification on handoff: `notify()` lives in server.js, outside
// this module's scope, so answerBubu returns
// `data.admin_notification = { type, title, body, ticket_id }` and the
// server MUST call notify(adminUserId, ...) for each admin after a
// support_handoff result (see the server.js note in the Phase 2 report).
// Likewise the two bubu_chats inserts in POST /bubu/chat (server.js)
// should be wrapped in a transaction there — this module can only wrap
// the writes it controls (the handoff ticket + message, below).
// Rate limiting is enforced by the HTTP layer in server.js (POST
// /bubu/chat calls checkBubuRateLimit and returns 429 RATE_LIMITED when the
// limit trips). It lives here, not in answerBubu, so one message consumes
// exactly one allowance — a check in both places would halve the limit.
// The 'rate_limited' reply template below is kept for direct (non-HTTP)
// callers that still want a friendly reply instead of an error.
'use strict';
const { uuid, nowIso } = require('./db');

// Per-user per-minute rate limit for POST /bubu/chat (G8). In-memory only:
// a server restart clears it, which is acceptable for a chat throttle.
const BUBU_RATE_LIMIT_PER_MINUTE = 20;
const BUBU_RATE_WINDOW_MS = 60 * 1000;
const bubuRateBuckets = new Map(); // userId -> [epochMs, ...]
function checkBubuRateLimit(userId) {
  const now = Date.now();
  const key = String(userId);
  const stamps = (bubuRateBuckets.get(key) || []).filter((s) => now - s < BUBU_RATE_WINDOW_MS);
  if (stamps.length >= BUBU_RATE_LIMIT_PER_MINUTE) {
    bubuRateBuckets.set(key, stamps);
    const retryAfterSeconds = Math.ceil((BUBU_RATE_WINDOW_MS - (now - stamps[0])) / 1000);
    return { limited: true, retryAfterSeconds };
  }
  stamps.push(now);
  bubuRateBuckets.set(key, stamps);
  return { limited: false, retryAfterSeconds: 0 };
}
function resetBubuRateLimit() { bubuRateBuckets.clear(); }

// Run fn() inside a single SQLite transaction when the db handle supports
// it (node:sqlite DatabaseSync has exec). If a transaction is already open
// (e.g. the caller wrapped the call) BEGIN fails and fn() simply runs
// inside the caller's transaction; if exec is unavailable fn() runs bare.
function runInTransaction(db, fn) {
  let inTx = false;
  if (db && typeof db.exec === 'function') {
    try { db.exec('BEGIN IMMEDIATE'); inTx = true; } catch (_) { inTx = false; }
  }
  try {
    fn();
    if (inTx) db.exec('COMMIT');
  } catch (e) {
    if (inTx) { try { db.exec('ROLLBACK'); } catch (_) { /* already rolled back */ } }
    throw e;
  }
}

const PARCEL_STAGES = ['created', 'driver_assigned', 'picked_up', 'in_transit', 'at_hub', 'out_for_delivery', 'delivered'];
const UUID_RE = /[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/i;
const ARABIC_RE = /[\u0600-\u06FF]/;
// Darija (Algerian dialect) markers — when these appear in an Arabic-script
// message, BUBU answers in Darija ('dz') instead of MSA Arabic ('ar').
const DARIJA_RE = /(واش|باش|شحال|كيفاش|كيفاه|راني|رانا|راك|بزاف|ديال|علاش|وين|دير|نحب|عندك|مليح|غادي|سمحلي|واخا|قداش|تعاوني|ديالي)/;
// Latin-script Darija ("Arabizi") markers — a message typed in Latin letters
// with these words is Darija ('dz'), not English/French. Words that are also
// common English words ('win', 'car', 'much'...) are deliberately excluded.
const DARIJA_LATIN_RE = /\b(chhal|ch7al|wach|wesh|wsh|rak|raki|rani|bzf|bzaf|kifach|kifech|kifah|3lach|alach|ghadi|mlih|mli7|n7eb|nhab|khoya|sahbi|3andi|kayen|makach|diali|dyali|wella|labass|hamdoulah|yallah)\b/i;
// French vs English: scored word counts, so a message in one language is
// answered in that language. Words shared by both languages ('support',
// 'agent', 'internet', 'offline', 'sms', 'pizza'...) are in NEITHER list,
// so they cannot tip the score. An English message must no longer fall
// through to the user's stored language (e.g. 'ar') or match as French.
const FRENCH_WORDS = ['bonjour', 'salut', 'merci', 'prix', 'course', 'colis', 'livraison', 'chauffeur', 'comment', 'combien', 'annuler', 'aide', 'humain', 'suivre', 'suivi', 'réserver', 'proposer', 'compte', 'supprimer', 'moto', 'voiture', 'trajet', 'commande', 'fonctionne', 'sans', 'avec', 'pour', 'une', 'est', 'je', 'tu', 'vous', 'nous', 'les', 'des', 'être', 'faire', 'aller', 'votre', 'notre', 'chez', 'plus', 'moins', 'aussi', 'très', 'bien'];
const ENGLISH_WORDS = ['hello', 'hi', 'thanks', 'thank', 'what', 'how', 'much', 'fair', 'price', 'ride', 'book', 'booking', 'track', 'parcel', 'payment', 'pay', 'cash', 'driver', 'accept', 'counter', 'offer', 'proposed', 'propose', 'want', 'talk', 'human', 'about', 'my', 'your', 'can', 'you', 'help', 'me', 'please', 'show', 'tell', 'explain', 'works', 'work', 'without', 'motorcycle', 'car', 'food', 'clothes', 'documents', 'account', 'delete', 'privacy', 'give', 'get', 'find', 'need', 'should', 'would', 'could', 'there', 'this', 'that', 'from', 'when', 'where'];
function scoreWords(message, words) {
  const lower = message.toLowerCase();
  let n = 0;
  for (const w of words) {
    const re = new RegExp('\\b' + w.replace(/[.*+?^${}()|[\]\\]/g, '\\$&') + '\\b', 'i');
    if (re.test(lower)) n++;
  }
  return n;
}

const LANGUAGES = ['ar', 'dz', 'fr', 'en'];
function detectLanguage(message, user) {
  if (ARABIC_RE.test(message)) return DARIJA_RE.test(message) ? 'dz' : 'ar';
  if (DARIJA_LATIN_RE.test(message)) return 'dz';
  const fr = scoreWords(message, FRENCH_WORDS);
  const en = scoreWords(message, ENGLISH_WORDS);
  if (fr > en) return 'fr';
  if (en > fr) return 'en';
  if (user && LANGUAGES.includes(user.language)) return user.language;
  return 'en';
}
function resolveLanguage(message, explicit, user) {
  if (explicit && LANGUAGES.includes(explicit)) return explicit;
  return detectLanguage(message, user);
}

// Reference fares for the canonical route Hay Hydra -> Grande Poste.
const REF_FARES = { car: 850, motorcycle: 400 };
const FAIR_RANGE = { car: [700, 900], motorcycle: [350, 450] };

// ------------------------------------------------------------------ replies
// t(lang, key, vars) — short, playful/shy replies. {x} placeholders are
// replaced from vars. Keep every reply to 1-3 short sentences.
const T = {
  greeting: {
    ar: 'أهلاً بك! أنا بوبو، مساعدك الخجول في BUBU. كيف يمكنني مساعدتك اليوم؟',
    dz: 'سلام! أنا بوبو، راني هنا باش نعاونك. واش تحب ندير؟ BUBU!',
    fr: "Salut ! Moi c'est BUBU, ton petit assistant BUBU. Comment je peux t'aider ?",
    en: "Hi! I'm BUBU, your shy little BUBU helper. How can I help today?",
  },
  book_ride: {
    ar: 'تمام! رحلة بالسيارة من Hay Hydra إلى Grande Poste حوالي 850 دج، وبالدراجة النارية حوالي 400 دج. السعر النهائي يُتفق عليه مع السائق — أنت تقترح السعر وهو يقبل أو يعرض سعراً آخر.',
    dz: 'واخا! بالسيارة من Hay Hydra لـ Grande Poste تقريباً 850 دج، وبالموتو 400 دج. السومة النهائية تتفاوض عليها مع الشوفور — نتا تقترح وهو يقبل ولا يعرض سومة أخرى. BUBU!',
    fr: "Bien sûr ! En voiture de Hay Hydra à Grande Poste, environ 850 DA, et en moto environ 400 DA. Le prix final se négocie avec le chauffeur — tu proposes, il accepte ou contre-propose.",
    en: 'Sure! A car from Hay Hydra to Grande Poste is about 850 DA, and a motorcycle about 400 DA. The final price is negotiated with the driver — you propose, they accept or counter.',
  },
  book_moto: {
    ar: 'رحلة بالدراجة النارية من Hay Hydra إلى Grande Poste حوالي 400 دج (السعر العادل بين 350 و450 دج). السعر النهائي يُتفق عليه مع السائق.',
    dz: 'بالموتو من Hay Hydra لـ Grande Poste تقريباً 400 دج (السومة العادلة بين 350 و450 دج). السومة النهائية تتفاوض عليها مع الشوفور. BUBU!',
    fr: 'En moto de Hay Hydra à Grande Poste, environ 400 DA (prix juste : 350 à 450 DA). Le prix final se négocie avec le chauffeur.',
    en: 'By motorcycle from Hay Hydra to Grande Poste, about 400 DA (fair range 350–450 DA). The final price is negotiated with the driver.',
  },
  // Booking help with real context (route/fare from the caller's ride or
  // from pickup/dropoff/fare passed in opts) instead of the reference route.
  book_ride_ctx: {
    ar: 'تمام! رحلة بالسيارة {route} حوالي {fare} دج. السعر النهائي يُتفق عليه مع السائق — أنت تقترح السعر وهو يقبل أو يعرض سعراً آخر.',
    dz: 'واخا! بالسيارة {route} تقريباً {fare} دج. السومة النهائية تتفاوض عليها مع الشوفور — نتا تقترح وهو يقبل ولا يعرض سومة أخرى. BUBU!',
    fr: "Bien sûr ! En voiture {route}, environ {fare} DA. Le prix final se négocie avec le chauffeur — tu proposes, il accepte ou contre-propose.",
    en: 'Sure! A car {route} is about {fare} DA. The final price is negotiated with the driver — you propose, they accept or counter.',
  },
  book_moto_ctx: {
    ar: 'رحلة بالدراجة النارية {route} حوالي {fare} دج. السعر النهائي يُتفق عليه مع السائق.',
    dz: 'بالموتو {route} تقريباً {fare} دج. السومة النهائية تتفاوض عليها مع الشوفور. BUBU!',
    fr: 'En moto {route}, environ {fare} DA. Le prix final se négocie avec le chauffeur.',
    en: 'By motorcycle {route}, about {fare} DA. The final price is negotiated with the driver.',
  },
  // Status of the caller's latest BUBU Offline (SMS) request, looked up
  // by their phone number. Never claims the ride is booked: pending_sms
  // means "waiting for an online driver to accept".
  offline_status: {
    ar: 'طلبك عبر BUBU Offline {route} ({fare} دج) حالته الآن «{status}». إذا كانت الحالة pending_sms فالطلب ما زال بانتظار سائق متصل — الرحلة لا تُعتبر محجوزة قبل رسالة التأكيد!',
    dz: 'الطلب ديالك عبر BUBU Offline {route} ({fare} دج) راه في حالة «{status}». إذا كانت pending_sms راه مازال يستنى شوفور متصل — الرحلة ما تتحسبش محجوزة حتى توصلك رسالة التأكيد! BUBU!',
    fr: 'Ta demande BUBU Offline {route} ({fare} DA) est au statut « {status} ». Si le statut est pending_sms, elle attend encore un chauffeur en ligne — la course n\'est JAMAIS réservée avant le SMS de confirmation !',
    en: 'Your BUBU Offline request {route} ({fare} DA) is now “{status}”. If the status is pending_sms it is still waiting for an online driver — the ride is NEVER booked before the confirmation SMS!',
  },
  rate_limited: {
    ar: 'أرسلت رسائل كثيرة بسرعة! انتظر {seconds} ثانية ثم حاول مجدداً. BUBU!',
    dz: 'صيفطت بزاف ديال الرسائل! استنى {seconds} ثانية ومبعد عاود. BUBU!',
    fr: "Tu m'envoies beaucoup de messages d'un coup ! Attends {seconds} secondes puis réessaie.",
    en: "You're sending messages very fast! Wait {seconds} seconds, then try again.",
  },
  price_range: {
    ar: 'السعر العادل لطريق Hay Hydra ← Grande Poste بالسيارة بين 700 و900 دج (حوالي 850 دج)، وبالدراجة بين 350 و450 دج (حوالي 400 دج). اقترح سعراً في هذا النطاق وسيقبل السائق أو يعرض سعراً آخر.',
    dz: 'السومة العادلة لطريق Hay Hydra ← Grande Poste بالسيارة بين 700 و900 دج (تقريباً 850 دج)، وبالموتو بين 350 و450 دج (تقريباً 400 دج). اقترح سومة في هاد النطاق والشوفور يقبل ولا يعرض سومة أخرى.',
    fr: 'Le prix juste pour Hay Hydra ← Grande Poste est de 700 à 900 DA en voiture (environ 850 DA), et de 350 à 450 DA en moto (environ 400 DA). Propose un prix dans cette fourchette : le chauffeur accepte ou contre-propose.',
    en: 'The fair price for Hay Hydra ← Grande Poste is 700–900 DA by car (about 850 DA), and 350–450 DA by motorcycle (about 400 DA). Propose a price in that range — the driver accepts or counters.',
  },
  negotiate_accept: {
    ar: 'عرض السائق {fare} دج، وهو ضمن النطاق العادل ({min}–{max} دج) لطريق {route}. سعر جيد — يمكنك قبوله! BUBU!',
    dz: 'الشوفور عرض {fare} دج، وهي سومة عادلة ({min}–{max} دج) لطريق {route}. سومة مليحة — تقدر تقبلها! BUBU!',
    fr: "Le chauffeur propose {fare} DA, dans la fourchette juste ({min}–{max} DA) pour {route}. Bon prix — tu peux l'accepter !",
    en: 'The driver offered {fare} DA, inside the fair range ({min}–{max} DA) for {route}. Good price — you can accept it!',
  },
  negotiate_counter: {
    ar: 'عرض السائق {fare} دج، وهو أعلى من النطاق العادل ({min}–{max} دج) لطريق {route}. اقترح عليه {suggested} دج — سعر عادل لكليكما.',
    dz: 'الشوفور عرض {fare} دج، وهي فوق السومة العادلة ({min}–{max} دج) لطريق {route}. اقترح عليه {suggested} دج — سومة عادلة للطرفين.',
    fr: 'Le chauffeur propose {fare} DA, au-dessus de la fourchette juste ({min}–{max} DA) pour {route}. Contre-propose {suggested} DA — un prix juste pour vous deux.',
    en: 'The driver offered {fare} DA, above the fair range ({min}–{max} DA) for {route}. Counter with {suggested} DA — a fair price for both of you.',
  },
  negotiate_waiting: {
    ar: 'عرضك {fare} دج لطريق {route} ما زال بانتظار السائقين. السعر العادل بين {min} و{max} دج، فإذا لم يقبل أحد قريباً جرّب رفع العرض قليلاً.',
    dz: 'العرض ديالك {fare} دج لطريق {route} مازال يستنى الشوفور. السومة العادلة بين {min} و{max} دج، إذا ما قبل حتى واحد جرّب ترفع العرض شوية.',
    fr: "Ton offre de {fare} DA pour {route} attend encore un chauffeur. Le prix juste est entre {min} et {max} DA — si personne n'accepte, essaie de monter un peu.",
    en: 'Your offer of {fare} DA for {route} is still waiting for drivers. The fair range is {min}–{max} DA — if nobody accepts soon, try raising it a little.',
  },
  negotiate_agreed: {
    ar: 'تم الاتفاق على رحلتك {route} بسعر {fare} دج. السائق في الطريق إليك!',
    dz: 'تّفقتو على رحلة {route} بسومة {fare} دج. الشوفور جاي ليك! BUBU!',
    fr: 'Ta course {route} est confirmée à {fare} DA. Le chauffeur est en route !',
    en: 'Your ride {route} is agreed at {fare} DA. The driver is on the way!',
  },
  negotiate_none: {
    ar: 'لا توجد لديك رحلة قيد التفاوض حالياً. السعر العادل لطريق Hay Hydra ← Grande Poste بالسيارة بين 700 و900 دج، وبالدراجة بين 350 و450 دج. هل تحب أن تحجز رحلة؟',
    dz: 'ما عندكش رحلة قيد التفاوض دابا. السومة العادلة لطريق Hay Hydra ← Grande Poste بالسيارة بين 700 و900 دج، وبالموتو بين 350 و450 دج. تحب تحجز رحلة؟',
    fr: "Tu n'as pas de course en négociation pour le moment. Le prix juste pour Hay Hydra ← Grande Poste est de 700 à 900 DA en voiture, 350 à 450 DA en moto. Tu veux réserver une course ?",
    en: "You don't have a ride being negotiated right now. The fair price for Hay Hydra ← Grande Poste is 700–900 DA by car, 350–450 DA by motorcycle. Want to book a ride?",
  },
  track_parcel: {
    ar: 'طردك الآن في مرحلة «{stage}» ({n}/7): {route}. آخر تحديث: {updated}.',
    dz: 'الطرد ديالك راه في مرحلة «{stage}» ({n}/7): {route}. آخر تحديث: {updated}. BUBU!',
    fr: 'Ton colis est à l\'étape « {stage} » ({n}/7) : {route}. Dernière mise à jour : {updated}.',
    en: 'Your parcel is at stage “{stage}” ({n}/7): {route}. Last update: {updated}.',
  },
  track_parcel_none: {
    ar: 'لم أجد طرداً بهذا الرقم، أو ليس لديك طرد بعد. تحقق من الرقم أو أخبرني برقم الطرد.',
    dz: 'ما لقيتش طرد بهاد الرقم، ولا ما عندكش طرد. تأكد من الرقم ولا عطيني رقم الطرد.',
    fr: "Je ne trouve pas de colis avec cet identifiant, ou tu n'as pas encore de colis. Vérifie l'identifiant ou donne-moi le numéro du colis.",
    en: "I can't find a parcel with that id, or you don't have a parcel yet. Check the id or give me the parcel number.",
  },
  track_ride: {
    ar: 'رحلتك {route}: الحالة «{status}»، السعر {fare} دج ({vehicle}).',
    dz: 'الرحلة ديالك {route}: الحالة «{status}»، السومة {fare} دج ({vehicle}). BUBU!',
    fr: 'Ta course {route} : statut « {status} », prix {fare} DA ({vehicle}).',
    en: 'Your ride {route}: status “{status}”, fare {fare} DA ({vehicle}).',
  },
  track_ride_none: {
    ar: 'لم أجد رحلة بهذا الرقم، أو ليس لديك رحلة بعد. تحقق من الرقم أو احجز رحلة جديدة.',
    dz: 'ما لقيتش رحلة بهاد الرقم، ولا ما عندكش رحلة. تأكد من الرقم ولا احجز رحلة جديدة.',
    fr: "Je ne trouve pas de course avec cet identifiant, ou tu n'as pas encore de course. Vérifie l'identifiant ou réserve une nouvelle course.",
    en: "I can't find a ride with that id, or you don't have a ride yet. Check the id or book a new ride.",
  },
  offline: {
    ar: 'BUBU Offline: بدون إنترنت، أرسل رسالة SMS بهذا الشكل: «KHERJA <pickup> > <dropoff> <fare> DA» — مثال: KHERJA Hay Hydra > Grande Poste 700 DA. يجب أن يكون السائق متصلاً بالإنترنت، وستصلك رسالة تأكيد. مهم: الرحلة لا تُعتبر محجوزة أبداً قبل رسالة التأكيد!',
    dz: 'BUBU Offline: بلا أنترنت، صيفط SMS بهاد الشكل: «KHERJA <pickup> > <dropoff> <fare> DA» — مثال: KHERJA Hay Hydra > Grande Poste 700 DA. لازم الشوفور يكون متصل بالأنترنت، وغادي توصلك رسالة تأكيد. مهم: الرحلة ما تتحسبش محجوزة حتى توصلك رسالة التأكيد!',
    fr: 'BUBU Offline : sans internet, envoie un SMS comme ceci : « KHERJA <pickup> > <dropoff> <fare> DA » — exemple : KHERJA Hay Hydra > Grande Poste 700 DA. Le chauffeur doit être en ligne et tu recevras un SMS de confirmation. Important : la course n\'est JAMAIS réservée avant ce SMS de confirmation !',
    en: 'BUBU Offline: without internet, send an SMS like this: “KHERJA <pickup> > <dropoff> <fare> DA” — example: KHERJA Hay Hydra > Grande Poste 700 DA. The driver must be online, and you will get a confirmation SMS. Important: the ride is NEVER booked before that confirmation SMS!',
  },
  payments: {
    ar: 'الدفع نقداً (كاش) يعمل الآن عند نهاية الرحلة. الدفع الرقمي قادم قريباً — ولن يتم خصم أي مبلغ حقيقي قبل إطلاقه. مثال: رحلة Hay Hydra ← Grande Poste حوالي 850 دج بالسيارة و400 دج بالدراجة.',
    dz: 'الدفع كاش يخدم دابا عند نهاية الرحلة. الدفع الرقمي جاي قريب — وما غادي يتخصم حتى مبلغ حقيقي قبل ما يطلقوه. مثال: رحلة Hay Hydra ← Grande Poste تقريباً 850 دج بالسيارة و400 دج بالموتو.',
    fr: "Le paiement en espèces (cash) fonctionne à la fin de la course. Le paiement numérique arrive bientôt — aucun montant réel ne sera débité avant son lancement. Exemple : Hay Hydra ← Grande Poste, environ 850 DA en voiture et 400 DA en moto.",
    en: 'Cash works now, paid at the end of the ride. Digital payment is coming soon — no real money will ever be charged before it launches. Example: Hay Hydra ← Grande Poste is about 850 DA by car and 400 DA by motorcycle.',
  },
  goods: {
    ar: 'نوصل كل شيء: الطعام، الطرود، الملابس والوثائق. تأكيد الاستلام برقم سري (PIN) فقط — لا يوجد مسح رمز. أخبرني ماذا تريد أن ترسل ومن أين إلى أين!',
    dz: 'نوصّلو كلش: الماكلة، الطرود، الحوايج والوثائق. تأكيد الاستلام بالكود السري (PIN) برك — ما كاينش مسح رمز. قولي واش تحب تبعث ومنين لوين! BUBU!',
    fr: 'On livre de tout : nourriture, colis, vêtements et documents. La livraison se confirme avec un code PIN uniquement — pas de scan. Dis-moi ce que tu veux envoyer, et d\'où vers où !',
    en: 'We deliver everything: food, parcels, clothes and documents. Delivery is confirmed with a PIN only — no scanning. Tell me what you want to send, and from where to where!',
  },
  privacy: {
    ar: 'خصوصيتك مهمة. لحذف حسابك: الإعدادات ← حذف الحساب، ثم أكّد برمز OTP — وسنقوم بإخفاء بياناتك الشخصية مع الاحتفاظ بالسجلات المالية مجهولة الهوية. يمكنك قراءة سياسة الخصوصية والشروط في التطبيق.',
    dz: 'الخصوصية ديالك مهمة. باش تحذف الحساب ديالك: الإعدادات ← حذف الحساب، ومبعد أكّد بكود OTP — وغادي نخفيو المعلومات ديالك. تقدر تقرا سياسة الخصوصية والشروط في التطبيق.',
    fr: "Ta vie privée compte. Pour supprimer ton compte : Réglages ← Supprimer le compte, puis confirme avec un code OTP — tes données personnelles seront anonymisées. Tu peux lire la politique de confidentialité et les conditions dans l'app.",
    en: 'Your privacy matters. To delete your account: Settings ← Delete account, then confirm with an OTP code — your personal data will be anonymised. You can read the privacy policy and terms in the app.',
  },
  handoff: {
    ar: 'حاضر! سأحوّل طلبك إلى فريق الدعم البشري. رقم التذكرة: {ticket} — سيرد عليك إنسان قريباً. BUBU!',
    dz: 'واخا! راني نحوّل الطلب ديالك لفريق الدعم. رقم التذكرة: {ticket} — إنسان غادي يرد عليك قريباً. BUBU!',
    fr: "Bien sûr ! Je transmets ta demande à l'équipe support. Ticket n° {ticket} — un humain te répondra vite.",
    en: "Of course! I'll hand your request to the human support team. Ticket {ticket} — a human will reply soon.",
  },
  fallback: {
    ar: 'عذراً، لم أفهم تماماً. أستطيع مساعدتك في: حجز رحلة، اقتراح سعر عادل، تتبع طرد أو رحلة، BUBU Offline بدون إنترنت، الدفع، أو التحدث مع الدعم البشري. جرّب أن تسألني عن أحدها!',
    dz: 'سمحلي، ما فهمتش مليح. نقدر نعاونك في: حجز رحلة، اقتراح سومة عادلة، تتبع طرد ولا رحلة، BUBU Offline بلا أنترنت، الدفع، ولا نهدر مع الدعم. جرّب تسقسيني على وحدة منهم! BUBU!',
    fr: "Pardon, je n'ai pas bien compris. Je peux t'aider à : réserver une course, proposer un prix juste, suivre un colis ou une course, BUBU Offline sans internet, payer, ou parler au support humain. Essaie de me demander l'un de ces sujets !",
    en: "Sorry, I didn't quite get that. I can help with: booking a ride, suggesting a fair price, tracking a parcel or ride, BUBU Offline without internet, payments, or talking to human support. Try asking me about one of those!",
  },
};
const STAGE_LABEL = {
  created: { ar: 'تم الإنشاء', dz: 'تخلق', fr: 'Créé', en: 'Created' },
  driver_assigned: { ar: 'تم تعيين السائق', dz: 'تعيّن الشوفور', fr: 'Chauffeur assigné', en: 'Driver assigned' },
  picked_up: { ar: 'تم الاستلام', dz: 'تجمع', fr: 'Ramassé', en: 'Picked up' },
  in_transit: { ar: 'في الطريق', dz: 'في الطريق', fr: 'En transit', en: 'In transit' },
  at_hub: { ar: 'في المركز', dz: 'في المركز', fr: 'Au hub', en: 'At the hub' },
  out_for_delivery: { ar: 'خرج للتوصيل', dz: 'خرج للتوصيل', fr: 'En livraison', en: 'Out for delivery' },
  delivered: { ar: 'تم التوصيل', dz: 'توصل', fr: 'Livré', en: 'Delivered' },
};
const RIDE_STATUS_LABEL = {
  searching: { ar: 'يبحث عن سائق', dz: 'يقلب على شوفور', fr: 'Recherche de chauffeur', en: 'Searching for a driver' },
  offered: { ar: 'عرضك بانتظار السائقين', dz: 'العرض ديالك يستنى الشوفور', fr: 'Offre en attente', en: 'Offer waiting for drivers' },
  counter_offered: { ar: 'السائق عرض سعراً آخر', dz: 'الشوفور عرض سومة أخرى', fr: 'Contre-offre du chauffeur', en: 'Driver counter-offered' },
  accepted: { ar: 'تم قبول العرض', dz: 'تقبل العرض', fr: 'Offre acceptée', en: 'Offer accepted' },
  matched: { ar: 'تم العثور على سائق', dz: 'لقينا شوفور', fr: 'Chauffeur trouvé', en: 'Driver found' },
  driver_en_route: { ar: 'السائق في الطريق إليك', dz: 'الشوفور جاي ليك', fr: 'Chauffeur en route', en: 'Driver en route' },
  arrived: { ar: 'وصل السائق', dz: 'وصل الشوفور', fr: 'Chauffeur arrivé', en: 'Driver arrived' },
  in_progress: { ar: 'الرحلة جارية', dz: 'الرحلة راهي جارية', fr: 'Course en cours', en: 'Trip in progress' },
  completed: { ar: 'اكتملت', dz: 'كملت', fr: 'Terminée', en: 'Completed' },
  cancelled: { ar: 'ملغاة', dz: 'تلغات', fr: 'Annulée', en: 'Cancelled' },
  no_driver_found: { ar: 'لم يتم العثور على سائق', dz: 'ما لقيناش شوفور', fr: 'Aucun chauffeur trouvé', en: 'No driver found' },
};
const ACTION_LABEL = {
  book_ride: { ar: 'احجز رحلة', dz: 'احجز رحلة', fr: 'Réserver une course', en: 'Book a ride' },
  negotiate: { ar: 'تفاوض على السعر', dz: 'تفاوض على السومة', fr: 'Négocier le prix', en: 'Negotiate the price' },
  track_parcel: { ar: 'تتبع طردي', dz: 'تبّع الطرد ديالي', fr: 'Suivre mon colis', en: 'Track my parcel' },
  track_ride: { ar: 'تتبع رحلتي', dz: 'تبّع الرحلة ديالي', fr: 'Suivre ma course', en: 'Track my ride' },
  offline_help: { ar: 'BUBU بدون إنترنت', dz: 'بلا أنترنت', fr: 'BUBU hors-ligne', en: 'BUBU Offline' },
  support: { ar: 'التحدث مع الدعم', dz: 'اهدر مع الدعم', fr: 'Parler au support', en: 'Talk to support' },
};
function t(lang, key, vars) {
  let s = (T[key] && T[key][lang]) || T[key].en;
  if (vars) for (const [k, v] of Object.entries(vars)) s = s.split('{' + k + '}').join(String(v));
  return s;
}
function action(lang, type, extra) {
  return { type, label: (ACTION_LABEL[type] && ACTION_LABEL[type][lang]) || ACTION_LABEL[type].en, ...(extra || {}) };
}
function routeText(pickup, dropoff) { return pickup + ' → ' + dropoff; }
function round50(n) { return Math.round(n / 50) * 50; }

// ------------------------------------------------------------------ matching
const RE = {
  // Human support handoff — ONLY on explicit human/escalation phrasing.
  // The bare word "support" (or "دعم" alone) must NOT open a ticket: a
  // message like "support tracking my parcel" is a tracking question.
  // Track and price intents are also checked before this branch (see the
  // guard on the handoff branch in answerBubu).
  handoff: /(talk to (a |an )?(human|agent|person)|speak to (a |an )?(human|agent|person)|parler (à|a) un (humain|conseiller|agent)|human|agent|conseiller|réclamation|plainte|escalat|open a ticket|create a ticket|بشري|إنسان|موظف|مشرف|شكوى|أريد التحدث|أتكلم مع|تكلم مع|can'?t help|cannot help|don'?t understand|you don'?t|ما تقدرش|ما فهمتش|tu ne comprends|tu ne peux pas)/i,
  greeting: /^\s*(salam|salut|hello|hi+|hey|bonjour|صباح|مساء|أهلا|اهلا|سلام|صحا|azul|cc|yo)\b/i,
  track: /(track|suivi|suivre|تتبع|تبع|وين|where is|where'?s|status|حالة|وصل|وين راه)/i,
  parcelWord: /(parcel|colis|طرد|باكي|paquet)/i,
  rideWord: /(ride|course|رحلة|trajet|trip|سائق|chauffeur|driver)/i,
  price: /(price|prix|سعر|ثمن|شحال|chhal|combien|how much|much|كم|negotiat|négoci|counter|عرض|اقترح|propose|offer|سومة|غالي|رخيص|fair)/i,
  book: /(book|réserver|réserve|احجز|حجز|booking|ride|course|رحلة|موتو|motorcycle|سيارة|car|voiture|taxi|نروح|نوصل)/i,
  // A booking verb (not just the word "ride"): used so that a booking
  // question sent with a ride_id context reaches the book branch (G7)
  // instead of being swallowed by the track branch's ride_id trigger.
  bookVerb: /(book|booking|réserver|réserve|احجز|حجز)/i,
  moto: /(moto|motorcycle|دراجة|موتو|scooter)/i,
  offline: /(offline|hors[- ]ligne|sans internet|بلا انترنت|بدون إنترنت|بدون انترنت|انترنت|sms|kherja offline|no internet)/i,
  payment: /(pay|payment|paiement|دفع|كاش|cash|card|بطاقة|digital|رقمي|wallet|محفظة)/i,
  goods: /(food|طعام|ماكلة|أكل|clothes|ملابس|حوايج|documents|وثائق|أوراق|parcel|colis|طرد|delivery|توصيل|livraison|goods|بضائع|send|ابعث|أرسل)/i,
  privacy: /(privacy|خصوصية|delete|حذف|supprimer|account|حساب|compte|terms|شروط|policy|سياسة)/i,
};

// ------------------------------------------------------------------ DB reads
function latestNegotiatingRide(db, userId) {
  return db.prepare("SELECT * FROM rides WHERE rider_id = ? AND status IN ('searching','offered','counter_offered') ORDER BY created_at DESC LIMIT 1").get(userId) || null;
}
// Latest ride whose price is already agreed (accepted/matched/en route/...).
// The price branch must reach negotiate_agreed in natural chat, not only
// when a ride_id is passed: a negotiating ride alone never has an agreed
// status, so without this lookup negotiate_agreed was unreachable.
function latestAgreedRide(db, userId) {
  return db.prepare("SELECT * FROM rides WHERE rider_id = ? AND status IN ('accepted','matched','driver_en_route','arrived','in_progress','completed') ORDER BY created_at DESC LIMIT 1").get(userId) || null;
}
// Latest BUBU Offline (SMS) request for a phone number, so BUBU can
// report an offline request's status instead of only reciting the format.
function latestOfflineRequest(db, phone) {
  if (!phone) return null;
  return db.prepare('SELECT * FROM offline_requests WHERE phone = ? ORDER BY created_at DESC LIMIT 1').get(phone) || null;
}
function latestRide(db, userId) {
  return db.prepare('SELECT * FROM rides WHERE rider_id = ? ORDER BY created_at DESC LIMIT 1').get(userId) || null;
}
function latestParcel(db, userId) {
  return db.prepare('SELECT * FROM parcels WHERE sender_id = ? ORDER BY created_at DESC LIMIT 1').get(userId) || null;
}
function findParcel(db, userId, id) {
  return db.prepare('SELECT * FROM parcels WHERE id = ? AND sender_id = ?').get(id, userId) || null;
}
function findRide(db, userId, id) {
  return db.prepare('SELECT * FROM rides WHERE id = ? AND rider_id = ?').get(id, userId) || null;
}

// ------------------------------------------------------------------ engine
function answerBubu(db, user, opts) {
  const message = String((opts && opts.message) || '').trim();
  const language = resolveLanguage(message, opts && opts.language, user);
  const lower = message.toLowerCase();
  const intents = [];
  let reply = null;
  let actions = [];
  let ticketId = null;
  let data = null;
  const uuidInMsg = (message.match(UUID_RE) || [])[0] || null;
  const isGreeting = RE.greeting.test(message);

  // 1) Human support handoff — creates a REAL support ticket (category 'other').
  // Track and price intents are checked BEFORE handoff (U5): a message that
  // is really about tracking/pricing must not open a ticket just because it
  // mentions support, a human, or an agent. The handoff regex itself only
  // matches explicit human/escalation phrasing (never the bare word
  // "support"). The ticket + first message are written in one transaction
  // (N2); reference_id carries the ride/parcel the user named, if any (N1).
  // notify() lives in server.js, so the admin notification is returned in
  // data.admin_notification for the server to send (see header comment).
  if (RE.handoff.test(message) && !RE.track.test(message) && !RE.price.test(message) && !uuidInMsg && !(opts && (opts.parcel_id || opts.ride_id))) {
    const id = uuid(), now = nowIso();
    const refId = (opts && opts.ride_id) || (opts && opts.parcel_id) || uuidInMsg || null;
    runInTransaction(db, () => {
      db.prepare('INSERT INTO support_tickets (id, user_id, subject, category, status, reference_id, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?)')
        .run(id, user.id, 'BUBU handoff: ' + message.slice(0, 80), 'other', 'open', refId, now, now);
      db.prepare('INSERT INTO support_messages (id, ticket_id, author, message, created_at) VALUES (?,?,?,?,?)')
        .run(uuid(), id, 'user', message, now);
    });
    ticketId = id;
    // Short 8-char id in the reply text (M1/M4); full UUID in data for API calls.
    data = { ticket_id: id, ticket_short_id: id.slice(0, 8), reference_id: refId,
      admin_notification: { type: 'bubu_support_handoff', title: 'BUBU handoff — new support ticket',
        body: 'BUBU created ticket ' + id.slice(0, 8) + ' for user ' + user.id + ': ' + message.slice(0, 80),
        ticket_id: id } };
    reply = t(language, 'handoff', { ticket: id.slice(0, 8) });
    actions = [action(language, 'support')];
    intents.push('support_handoff');
  }
  // 2) Track a parcel or ride by id (UUID in the message, explicit params,
  //    or the user's latest parcel/ride), with the real 7-stage state.
  // G7: a message about an *offline* request ("my offline request status")
  // is not a parcel/ride tracking question — it falls through to the
  // offline branch, which looks the request up by the user's phone.
  // A ride_id/parcel_id passed as context does NOT by itself mean tracking:
  // a booking question ("book a ride") sent with a ride_id context must
  // reach the book branch so it can use that ride's route/fare.
  else if ((RE.track.test(message) || uuidInMsg || ((opts && (opts.parcel_id || opts.ride_id)) && !RE.bookVerb.test(message))) && !(RE.offline.test(message) && !uuidInMsg && !(opts && (opts.parcel_id || opts.ride_id)))) {
    const wantParcel = RE.parcelWord.test(message) || !!(opts && opts.parcel_id);
    const wantRide = RE.rideWord.test(message) || !!(opts && opts.ride_id);
    const id = (opts && opts.parcel_id) || (opts && opts.ride_id) || uuidInMsg;
    let parcel = null, ride = null;
    if (id) {
      parcel = wantRide ? null : findParcel(db, user.id, id);
      ride = parcel ? null : findRide(db, user.id, id);
    }
    // U4: an explicit id that misses NEVER falls back to the caller's
    // latest parcel/ride — that would report someone else's trip as theirs.
    // Only when no id was given at all do we fall back to the latest.
    if (!parcel && !ride && !id) {
      if (wantParcel || (!wantRide && !id)) parcel = latestParcel(db, user.id);
      if (!parcel && (wantRide || (!wantParcel && !id))) ride = latestRide(db, user.id);
      if (!parcel && !ride && !wantParcel && !wantRide) { parcel = latestParcel(db, user.id); ride = parcel ? null : latestRide(db, user.id); }
    }
    if (parcel) {
      const events = db.prepare('SELECT stage, created_at FROM parcel_events WHERE parcel_id = ? ORDER BY created_at ASC').all(parcel.id);
      const idx = PARCEL_STAGES.indexOf(parcel.current_stage);
      reply = t(language, 'track_parcel', {
        stage: (STAGE_LABEL[parcel.current_stage] || {})[language] || parcel.current_stage,
        n: idx + 1, route: routeText(parcel.pickup_text, parcel.dropoff_text), updated: parcel.updated_at.slice(0, 10),
      });
      data = { parcel_id: parcel.id, current_stage: parcel.current_stage, status: parcel.status,
        price_dzd: parcel.price_dzd, events: events.map((e) => ({ stage: e.stage, created_at: e.created_at })) };
      actions = [action(language, 'track_parcel', { parcel_id: parcel.id })];
      intents.push('track_parcel');
    } else if (ride) {
      reply = t(language, 'track_ride', {
        route: routeText(ride.pickup_text, ride.dropoff_text),
        status: (RIDE_STATUS_LABEL[ride.status] || {})[language] || ride.status,
        fare: ride.fare_dzd, vehicle: ride.vehicle_type === 'motorcycle' ? 'motorcycle' : 'car',
      });
      data = { ride_id: ride.id, status: ride.status, fare_dzd: ride.fare_dzd,
        vehicle_type: ride.vehicle_type, pickup: ride.pickup_text, dropoff: ride.dropoff_text };
      actions = [action(language, 'track_ride', { ride_id: ride.id })];
      intents.push('track_ride');
    } else if (wantParcel || (!wantRide && RE.parcelWord.test(message))) {
      reply = t(language, 'track_parcel_none');
      intents.push('track_parcel');
    } else {
      reply = t(language, 'track_ride_none');
      intents.push('track_ride');
    }
  }
  // 3) Price suggestion + negotiation help, using the real offers on the
  //    user's latest negotiating ride (or the ride_id param). A ride_id
  //    passed as context does not by itself mean a price question: a
  //    booking question ("book a ride") with a ride_id must reach the book
  //    branch so it can quote that ride's route/fare (G7).
  else if (RE.price.test(message) || ((opts && opts.ride_id) && !RE.bookVerb.test(message))) {
    let ride = null;
    const explicitRide = !!(opts && opts.ride_id);
    if (explicitRide) ride = findRide(db, user.id, opts.ride_id);
    // U4 (price side): an explicit ride_id that misses must not fall back
    // to some other ride's negotiation.
    if (!ride && !explicitRide) ride = latestNegotiatingRide(db, user.id);
    // U3: also look up the latest agreed/matched ride, so negotiate_agreed
    // is reachable in natural chat (a negotiating ride can never be agreed).
    if (!ride && !explicitRide) ride = latestAgreedRide(db, user.id);
    if (!ride) {
      reply = t(language, 'negotiate_none');
      actions = [action(language, 'book_ride')];
      intents.push('price_advice');
    } else {
      const vt = ride.vehicle_type;
      const [min, max] = FAIR_RANGE[vt];
      const route = routeText(ride.pickup_text, ride.dropoff_text);
      const offers = db.prepare("SELECT * FROM ride_offers WHERE ride_id = ? AND status = 'pending' ORDER BY created_at DESC LIMIT 1").all(ride.id);
      const latestOffer = offers[0] || null;
      data = { ride_id: ride.id, vehicle_type: vt, status: ride.status, fare_dzd: ride.fare_dzd,
        fair_min_dzd: min, fair_max_dzd: max };
      if (['accepted', 'matched', 'driver_en_route', 'arrived', 'in_progress', 'completed'].includes(ride.status)) {
        reply = t(language, 'negotiate_agreed', { route, fare: ride.fare_dzd });
        actions = [action(language, 'track_ride', { ride_id: ride.id })];
        intents.push('price_advice');
      } else if (latestOffer && latestOffer.kind === 'counter_offer') {
        const fare = latestOffer.fare_dzd;
        data.counter_fare_dzd = fare;
        data.offer_id = latestOffer.id;
        if (fare <= max) {
          reply = t(language, 'negotiate_accept', { fare, min, max, route });
          actions = [action(language, 'negotiate', { ride_id: ride.id })];
        } else {
          const suggested = round50(Math.min(max, Math.round((fare + (ride.proposed_fare || min)) / 2)));
          data.suggested_fare_dzd = suggested;
          reply = t(language, 'negotiate_counter', { fare, min, max, route, suggested });
          actions = [action(language, 'negotiate', { ride_id: ride.id })];
        }
        intents.push('negotiation');
      } else if (latestOffer && latestOffer.kind === 'offer') {
        reply = t(language, 'negotiate_waiting', { fare: latestOffer.fare_dzd, min, max, route });
        actions = [action(language, 'negotiate', { ride_id: ride.id })];
        intents.push('negotiation');
      } else {
        reply = t(language, 'price_range');
        actions = [action(language, 'negotiate', { ride_id: ride.id })];
        intents.push('price_advice');
      }
    }
  }
  // 4) Book a ride (car / motorcycle). U7: payment/goods/privacy intents
  // are checked BEFORE book (their branches below), so a question like
  // "how do I pay for my ride?" is answered as a payment question, not as
  // a booking prompt — the guard here keeps book from swallowing them.
  // G7: when the caller passed a ride (ride_id/parcel_id) or pickup/
  // dropoff/fare context in opts, quote that route/fare instead of always
  // quoting the Hay Hydra → Grande Poste 850/400 reference.
  else if (RE.book.test(message) && !RE.payment.test(message) && !RE.goods.test(message) && !RE.privacy.test(message)) {
    const isMoto = RE.moto.test(message);
    const ctxRide = (opts && opts.ride_id) ? findRide(db, user.id, opts.ride_id) : null;
    const ctxPickup = (opts && opts.pickup) || (ctxRide && ctxRide.pickup_text) || null;
    const ctxDropoff = (opts && opts.dropoff) || (ctxRide && ctxRide.dropoff_text) || null;
    const ctxFare = (opts && opts.fare) || (opts && opts.proposed_fare) || (ctxRide && ctxRide.fare_dzd) || null;
    if (ctxPickup && ctxDropoff) {
      reply = t(language, isMoto ? 'book_moto_ctx' : 'book_ride_ctx', {
        route: routeText(ctxPickup, ctxDropoff), fare: ctxFare || (isMoto ? REF_FARES.motorcycle : REF_FARES.car) });
      data = { vehicle_type: isMoto ? 'motorcycle' : 'car',
        reference_fare_dzd: ctxFare || (isMoto ? REF_FARES.motorcycle : REF_FARES.car),
        pickup: ctxPickup, dropoff: ctxDropoff,
        ...(ctxRide ? { ride_id: ctxRide.id } : {}) };
    } else {
      reply = isMoto ? t(language, 'book_moto') : t(language, 'book_ride');
      data = { vehicle_type: isMoto ? 'motorcycle' : 'car',
        reference_fare_dzd: isMoto ? REF_FARES.motorcycle : REF_FARES.car,
        pickup: 'Hay Hydra, Algiers', dropoff: 'Grande Poste, Algiers' };
    }
    actions = [action(language, 'book_ride'), action(language, 'negotiate')];
    intents.push('book_ride');
  }
  // 5) BUBU Offline (SMS ride requests). G7: if the user has an offline
  // request (looked up by their phone), report its real status; otherwise
  // explain the SMS format. Never claims a ride is booked before the
  // confirmation SMS.
  else if (RE.offline.test(message)) {
    const off = latestOfflineRequest(db, user.phone);
    if (off) {
      reply = t(language, 'offline_status', { route: routeText(off.pickup_text, off.dropoff_text),
        fare: off.proposed_fare != null ? off.proposed_fare : '—', status: off.status });
      data = { sms_format: 'KHERJA <pickup> > <dropoff> <fare> DA',
        sms_example: 'KHERJA Hay Hydra > Grande Poste 700 DA',
        offline_request_id: off.id, status: off.status,
        pickup: off.pickup_text, dropoff: off.dropoff_text,
        proposed_fare: off.proposed_fare, ride_id: off.ride_id || null };
    } else {
      reply = t(language, 'offline');
      data = { sms_format: 'KHERJA <pickup> > <dropoff> <fare> DA',
        sms_example: 'KHERJA Hay Hydra > Grande Poste 700 DA', status: 'pending_sms' };
    }
    actions = [action(language, 'offline_help')];
    intents.push('offline_help');
  }
  // 6) Prices / payments.
  else if (RE.payment.test(message)) {
    reply = t(language, 'payments');
    data = { cash: true, digital: 'coming_soon', reference_fare_car_dzd: REF_FARES.car, reference_fare_motorcycle_dzd: REF_FARES.motorcycle };
    actions = [action(language, 'book_ride')];
    intents.push('payments');
  }
  // 7) Goods delivery (food / parcel / clothes / documents).
  else if (RE.goods.test(message)) {
    reply = t(language, 'goods');
    data = { categories: ['food', 'parcel', 'clothes', 'documents'], confirmation: 'pin_only' };
    actions = [action(language, 'book_ride')];
    intents.push('goods_delivery');
  }
  // 8) Privacy + account deletion.
  else if (RE.privacy.test(message)) {
    reply = t(language, 'privacy');
    data = { delete_path: 'Settings > Delete account', otp_required: true };
    actions = [action(language, 'support')];
    intents.push('privacy');
  }
  // 9) Pure greeting.
  else if (isGreeting) {
    reply = t(language, 'greeting');
    actions = [action(language, 'book_ride'), action(language, 'track_parcel'), action(language, 'offline_help')];
    intents.push('greeting');
  }
  // 10) Fallback: short apology + menu of what BUBU can do.
  else {
    reply = t(language, 'fallback');
    actions = [action(language, 'book_ride'), action(language, 'track_parcel'), action(language, 'track_ride'), action(language, 'offline_help'), action(language, 'support')];
    intents.push('fallback');
  }
  if (isGreeting && !intents.includes('greeting')) intents.push('greeting');
  return { reply, language, intents, actions, ticket_id: ticketId, data };
}

module.exports = { answerBubu, detectLanguage, resolveLanguage, REF_FARES, FAIR_RANGE, resetBubuRateLimit, checkBubuRateLimit, BUBU_RATE_LIMIT_PER_MINUTE };
