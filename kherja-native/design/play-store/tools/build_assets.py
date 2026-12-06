#!/usr/bin/env python3
"""Feature graphics (1024x500) + phone screenshots (1080x1920) for both apps x en/fr/ar, rendered with Playwright.
Screens are REAL Paparazzi renders (android/app/src/test/snapshots/images) placed in a device frame. Run: python3 build_assets.py"""
import os, pathlib, subprocess, json
D = pathlib.Path(__file__).resolve().parents[1]; R = D.parents[1]
IMG = R / "android/app/src/test/snapshots/images"; FONT = R / "android/app/src/main/res/font"
OUT = D / "assets"; TMP = pathlib.Path(os.environ.get("TMPDIR", "/tmp")) / "bubu_store_tmp"; TMP.mkdir(exist_ok=True)
LANGS = {"en": ("En", "ltr"), "fr": ("Fr", "ltr"), "ar": ("Ar", "rtl")}
CSS_FONTS = "".join(f'@font-face{{font-family:"PJS";font-weight:{w};src:url("file://{FONT}/plus_jakarta_sans_{n}.ttf")}}'
                    f'@font-face{{font-family:"IBM";font-weight:{w};src:url("file://{FONT}/ibm_plex_sans_arabic_{n2}.ttf")}}'
                    for w, n, n2 in ((500, "medium", "medium"), (700, "bold", "bold"), (800, "extrabold", "bold")))
# ---------- feature graphics
FG = {
 ("passenger", "en"): ("BUBU", "", "Rides and deliveries.<br>Agree the fare first.", "العربية · Français · English"),
 ("passenger", "fr"): ("BUBU", "", "Courses et livraisons.<br>Le tarif d’abord.", "العربية · Français · English"),
 ("passenger", "ar"): ("BUBU", "", "رحلات وتوصيل.<br>اتفق على السعر أولًا.", "العربية · Français · English"),
 ("driver", "en"): ("BUBU", "Driver", "Receive requests.<br>Track your earnings.", "العربية · Français · English"),
 ("driver", "fr"): ("BUBU", "Driver", "Recevez des demandes.<br>Suivez vos gains.", "العربية · Français · English"),
 ("driver", "ar"): ("BUBU", "Driver", "استقبل الطلبات.<br>وتابع أرباحك.", "العربية · Français · English"),
}
def fg_html(app, lang):
    w, sub, tag, langs = FG[(app, lang)]; rtl = LANGS[lang][1] == "rtl"
    fam = "IBM" if rtl else "PJS"
    icon = OUT / f"icon-512-{app}.png"
    return f'''<!doctype html><html dir="{LANGS[lang][1]}" lang="{lang}"><meta charset="utf-8"><style>{CSS_FONTS}
html,body{{margin:0;width:1024px;height:500px;overflow:hidden}}
body{{background:linear-gradient({"250deg" if rtl else "110deg"},#DBF5FF 0%,#DBF5FF 30%,#00677D 100%);font-family:{fam},sans-serif;color:#001F27;position:relative}}
.row{{position:absolute;inset:0;display:flex;align-items:center;justify-content:space-between;padding:0 72px}}
.t{{max-width:560px}} .w{{font:800 104px/1 PJS;letter-spacing:-2px;color:#004E5F;direction:ltr;unicode-bidi:isolate}} .w i{{font-style:normal;font-weight:700;font-size:64px;letter-spacing:0;color:#001F27;margin-inline-start:14px}}
.g{{font-weight:700;font-size:{44 if not rtl else 42}px;line-height:{1.25 if not rtl else 1.5};margin-top:22px;color:#001F27}}
.l{{font-weight:500;font-size:24px;margin-top:26px;color:#003642;direction:ltr;unicode-bidi:isolate;text-align:start}}
.ic{{width:300px;height:300px;border-radius:68px;box-shadow:0 24px 60px rgba(0,31,39,.45),0 0 0 6px rgba(255,255,255,.35);overflow:hidden;flex:none}} .ic img{{width:300px;height:300px;display:block}}
</style><div class="row"><div class="t"><div class="w">{w}{f"<i>{sub}</i>" if sub else ""}</div><div class="g">{tag}</div><div class="l">{langs}</div></div>
<div class="ic"><img src="file://{icon}"></div></div></html>'''
# ---------- screenshots: (file stem, caption)
def rq(L, l, g, n): return f"glass_PassengerRequestShots{L}_{g}_{l}_{n}"
def simp(L, l, n): return f"glass_DriverSimplify{L}ScreenshotTest_{l}_{l}_{n}"
CAP = {  # key -> (en, fr, ar)
 "home": ("Tell BUBU where you are going", "Dites à BUBU où vous allez", "حدّد وجهتك من الشاشة الرئيسية"),
 "whereto": ("Search or pick a destination", "Cherchez ou choisissez une destination", "ابحث عن وجهتك أو اخترها"),
 "confirm": ("Choose your vehicle and your fare", "Choisissez votre véhicule et votre tarif", "اختر المركبة وحدّد السعر"),
 "offers": ("Compare driver offers", "Comparez les offres des chauffeurs", "قارن عروض السائقين"),
 "waiting": ("Waiting for drivers to answer", "En attente de la réponse des chauffeurs", "بانتظار ردّ السائقين"),
 "track": ("Follow your driver", "Suivez votre chauffeur", "تابع سائقك"),
 "pin": ("Delivery PIN for parcels", "Code PIN de livraison des colis", "رمز PIN لتسليم الطرود"),
 "sos": ("SOS and emergency contacts", "SOS et contacts d’urgence", "نداء SOS وجهات اتصال الطوارئ"),
 "parcel": ("Send a parcel", "Envoyez un colis", "أرسل طردًا"),
 "lang": ("Arabic, French or English", "Arabe, français ou anglais", "العربية أو الفرنسية أو الإنجليزية"),
 "d_welcome": ("Drive with BUBU", "Conduisez avec BUBU", "اعمل سائقًا مع BUBU"),
 "d_home": ("Go online and see waiting requests", "Passez en ligne et voyez les demandes", "ابدأ العمل وشاهد الطلبات المنتظرة"),
 "d_offer": ("Review each request before you accept", "Examinez chaque demande avant d’accepter", "راجع كل طلب قبل أن تقبله"),
 "d_trip": ("Follow the trip step by step", "Suivez la course étape par étape", "تابع الرحلة خطوة بخطوة"),
 "d_pin": ("Confirm delivery with the PIN", "Confirmez la livraison avec le PIN", "أكّد التسليم برمز PIN"),
 "d_earn": ("Track your earnings", "Suivez vos gains", "تابع أرباحك"),
 "d_comm": ("Pay your commission", "Réglez votre commission", "سدّد عمولتك"),
 "d_sched": ("Scheduled rides you can accept", "Courses programmées à accepter", "رحلات مجدولة يمكنك قبولها"),
}
def P(l):
    L = LANGS[l][0]
    s = [("home", rq(L, l, "home", "home")), ("whereto", rq(L, l, "whereTo", "whereto_typing")), ("confirm", rq(L, l, "confirm", "confirm")),
         ("offers", rq(L, l, "waiting", "offers"))]
    if l == "en": s += [("track", "glass_PassengerGlassScreenshotTest_trip_p25_driver_approaching"), ("pin", "v2_V2ScreenshotTest_pinSender_v2_p45_pin_6_digit")]
    if l == "ar": s += [("track", "glass_StitchArabicScreenshotTest_arabic_ar_p25_tracking")]
    s += [("parcel", rq(L, l, "parcel", "parcel_ready")), ("lang", f"i18n_LocaleShots{L}_chooser_chooser_{l}")]
    return s
def Dr(l):
    L = LANGS[l][0]
    return [("d_welcome", simp(L, l, "welcome_vector_hero")), ("d_home", simp(L, l, "home_request_waiting")), ("d_offer", simp(L, l, "offer_ride")),
            ("d_trip", simp(L, l, "trip_in_progress")), ("d_pin", simp(L, l, "pin_offline_pending")), ("d_earn", simp(L, l, "earnings_cash_estimated")),
            ("d_comm", f"glass_DriverWomenOffline{L}ScreenshotTest_{l}_wo_{l}_pay_methods_enabled_only"), ("d_sched", f"glass_DriverScheduled{L}ScreenshotTest_{l}_sd_{l}_proposals")]
def ss_html(l, key, stem):
    rtl = LANGS[l][1] == "rtl"; fam = "IBM" if rtl else "PJS"; f = IMG / f"dz.kherja.app.{stem}.png"
    assert f.exists(), f
    return f'''<!doctype html><html dir="{LANGS[l][1]}" lang="{l}"><meta charset="utf-8"><style>{CSS_FONTS}
html,body{{margin:0;width:1080px;height:1920px;overflow:hidden}}
body{{background:linear-gradient(180deg,#DBF5FF 0%,#F5FAFD 60%);font-family:{fam},sans-serif;position:relative}}
.c{{position:absolute;left:70px;right:70px;top:52px;height:230px;display:flex;align-items:center;justify-content:center;text-align:center;font-weight:700;font-size:{62 if not rtl else 58}px;line-height:{1.2 if not rtl else 1.45};color:#001F27}}
.p{{position:absolute;left:50%;transform:translateX(-50%);top:310px;height:1560px;background:#001F27;border-radius:78px;padding:15px;box-sizing:border-box;box-shadow:0 30px 70px rgba(0,54,66,.35)}}
.p img{{height:100%;display:block;border-radius:64px;background:#fff}}
</style><div class="c">{CAP[key][("en","fr","ar").index(l)]}</div><div class="p"><img src="file://{f}"></div></html>'''
jobs = []
for app in ("passenger", "driver"):
    for l in LANGS:
        (OUT / "feature-graphics").mkdir(exist_ok=True)
        h = TMP / f"fg_{app}_{l}.html"; h.write_text(fg_html(app, l)); jobs.append([str(h), str(OUT / "feature-graphics" / f"{app}_{l}_feature-graphic-1024x500.png"), 1024, 500])
        sset = (P if app == "passenger" else Dr)(l); (OUT / "screenshots" / app / l).mkdir(parents=True, exist_ok=True)
        for i, (k, stem) in enumerate(sset, 1):
            h = TMP / f"ss_{app}_{l}_{i}.html"; h.write_text(ss_html(l, k, stem))
            jobs.append([str(h), str(OUT / "screenshots" / app / l / f"{i:02d}_{k}.png"), 1080, 1920])
(TMP / "jobs.json").write_text(json.dumps(jobs))
js = ("const {chromium}=require('playwright');(async()=>{const J=JSON.parse(require('fs').readFileSync(process.argv[2]));const b=await chromium.launch();"
      "for(const [h,o,w,hh] of J){const p=await b.newPage({viewport:{width:w,height:hh}});await p.goto('file://'+h);await p.evaluate(()=>document.fonts.ready);await p.waitForTimeout(80);await p.screenshot({path:o});await p.close();}await b.close()})()")
(TMP / "r.js").write_text(js)
subprocess.check_call(["node", str(TMP / "r.js"), str(TMP / "jobs.json")], env={**os.environ, "NODE_PATH": subprocess.check_output(["npm", "root", "-g"]).decode().strip()})
print(len(jobs), "images")
