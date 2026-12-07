# BUBU AI + voice: test plan for a REAL phone (nothing here has been run on a device)

## Preconditions (all external to the repo)
1. Backend with the new code reachable over HTTPS (staging or production) and `GEMINI_API_KEY` set on the SERVER (a NEW key: the one pasted in chat on 2026-12-07 must be revoked). `GET /config/capabilities` must show `bubu_ai: true` and `ai_voice: true`.
2. A passenger APK built with that server's API URL (`-Pkherja.api.base.url.release=https://...`), installed on an Android phone with internet and a Google speech engine; Arabic (and French) language packs installed (Settings > System > Languages > Google speech / TTS).
3. A tester passenger account (TESTER_MODE on staging: design/status/tester_accounts.md).

## Voice tests (record: heard text / expected / pass-fail / notes)
| # | Say (push-to-talk) | Expect |
|---|---|---|
| V1 | «احجزلي سيارة غدوة على السابعة صباحا من باب الزوار إلى حيدرة» | transcript shown for editing; after Send a confirm card: tomorrow 07:00, pickup Bab Ezzouar, drop Hydra, server estimate, "driver not guaranteed"; nothing booked until Confirm |
| V2 | «Je voudrais un taxi demain à 8h de Bab Ezzouar à Hydra» | same in French |
| V3 | «نحب طاكسي» | ONE clarifying question, spoken back |
| V4 | mixed «nحتاج نكون f l'aéroport avant 10h غدوة» | asks about pickup/arrival (after the arrival-time rule), no wrong booking |
| V5 | say something while the assistant is speaking | speech stops, mic listens (barge-in); check the speaker echo does not cut the reply by itself |
| V6 | deny microphone permission | clear message, text mode still works |
| V7 | airplane mode, then send | "needs internet", no fake success |
| V8 | live mode: 3 turns in a row, switch to typing and back | same conversation kept |
| V9 | misheard command: edit the transcript before Send | edited text is what is sent; a wrong transcript never books by itself |
| V10 | tap Confirm, then check Scheduled rides | exactly one scheduled ride; repeat Confirm = still one (idempotent) |

## Text/AI tests: the 11 messages in `design/status/ai_live_probe.md` (re-run `node backend/server/ai-live-probe.js --confirm` against any server with the key set).

## What to capture
`adb logcat -s SpeechRecognizer TextToSpeech BubuAI` (or the app's tag), a screen recording per test (`adb shell screenrecord`), the phone model + Android version + speech engine version.

## Known risks to look for
Algerian darija is not an official recogniser locale: expect Modern-Standard-biased transcripts; Android may send audio to Google (declared in the data-safety sheet); the Arabic TTS voice may be missing; Doze/battery killers may stop the live loop; the free Gemini quota can answer 429 (the app shows "assistant unavailable", nothing is booked).
