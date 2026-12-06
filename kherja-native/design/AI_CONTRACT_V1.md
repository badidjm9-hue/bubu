# BUBU AI — API contract v1 (backend, 2026-12-06)

Status: **implemented in `backend/server` (ai.js, gemini.js, sched.js), tested with a deterministic Gemini double only.** Real Gemini, device push delivery and live traffic/ETA are NOT verified. Base path `/api/v1`, bearer auth as everywhere else, JSON, errors `{ code, message, details? }`.

Principles (binding for all clients):
1. **Gemini is server-only** (`GEMINI_API_KEY`, `GEMINI_MODEL`, default `gemini-2.5-flash` — NOT VERIFIED). Apps never hold a key. Speech is on-device (STT/TTS); the backend receives **text only**.
2. Gemini never touches the DB. Every model "function call" is a **registry entry** executed by the backend as the authenticated user (same handlers, validation, idempotency, audit as the REST API). Unknown functions / unknown args are dropped.
3. **Prices never come from the model.** Fares are the server estimate (`fare_estimate_dzd`, always `fare_is_estimate: true`). Commission is untouched.
4. **Every new booking from chat needs an explicit confirm** (`pending_action` → `confirm`), except occurrences of a routine the user already approved. Confirmation texts come from the backend result, never from the model. A driver is "assigned" only when the backend recorded it.
5. Capabilities are honest: `GET /config/capabilities` -> `features.bubu_ai` is `false` when `GEMINI_API_KEY` is unset (endpoints answer `503 AI_NOT_CONFIGURED`).

## 1. Capability flags (`GET /config/capabilities` → `features`)
| flag | meaning |
|---|---|
| `bubu_ai` | `true` only if a Gemini key is configured server-side (chat endpoints usable). Else `false` and chat returns `503 AI_NOT_CONFIGURED` |
| `ai_voice` | same truth value as `bubu_ai`; the voice (STT/TTS) itself is on-device and only needs the text endpoint |
| `routines` | `true` — recurring programs (works without Gemini, via REST) |
| `scheduled_rides` | `true` — future bookings (works without Gemini) |
| `night_dispatch` | `true` — next-day pre-assignment proposals to drivers |
| `bubu_assistant` | now `"gemini"` when `bubu_ai`, else stays `"rule_based"` (old `/bubu/chat` support bot is unchanged) |

## 2. Consent (required before first AI use)
- `GET /ai/consent` → `{ required_version, accepted: bool, accepted_at? , current_privacy_version }`
- `POST /ai/consent` `{ version }` (must equal `required_version`, else 409 `CONSENT_VERSION_MISMATCH`) → 201/200 `{accepted:true,...}`
- `DELETE /ai/consent` → withdraws (204-like 200 `{accepted:false}`); conversations are kept until the user deletes them, AI endpoints answer 403 again.
- All `/ai/conversations*` and `/ai/pending-actions*` return `403 AI_CONSENT_REQUIRED` without consent.
- The privacy policy (EN/AR/FR) has a new section "BUBU AI assistant" (what is sent to Gemini: the text of your message, no phone number, no ID/documents; retention; deletion).

## 3. Conversations
- `GET /ai/status` → `{ configured, consent_accepted, memory_enabled, limits:{messages_per_minute,model_calls_per_day,used_today} }` (never exposes keys/model id) — apps use it to show/hide the assistant together with `features.bubu_ai`.
- `POST /ai/conversations` `{ lang?: "ar"|"dz"|"fr"|"en" }` → 201 `{ id, lang, title:null, created_at, updated_at }`
- `GET /ai/conversations?limit=` → `{ data:[{id,lang,title,created_at,updated_at}] }` (own only, newest first)
- `GET /ai/conversations/{id}` → `{ ...conversation, messages:[{id,role:"user"|"assistant",content,pending_action_id|null,created_at}] }`
- `DELETE /ai/conversations/{id}` → `{deleted:true}` (messages + pending actions removed). `DELETE /ai/conversations` → deletes all own.
- **`POST /ai/conversations/{id}/messages`** `{ text: string(1..1000), lang?, client_message_id?: string(8..64) }`
  - 200:
```json
{ "user_message": {"id","role":"user","content","created_at"},
  "assistant_message": {"id","role":"assistant","content":"...","lang":"dz","created_at"},
  "pending_action": null,
  "data": { }
}
```
  - when the model asked for a **write**: `pending_action` =
```json
{ "id":"uuid","function":"schedule_ride","status":"pending","expires_at":"ISO (10 min)",
  "summary": { "kind":"scheduled_ride","pickup":{"address_text":"..."},"dropoff":{"address_text":"..."},
               "vehicle_type":"car","payment_method":"cash","scheduled_at":"2026-12-07T07:30:00.000Z",
               "when_local":"2026-12-08 08:30","tz":"Africa/Algiers",
               "fare_estimate_dzd":640,"fare_is_estimate":true,"distance_unknown":false,
               "text":"server-generated, localized confirmation question" } }
```
  `assistant_message.content` is then the server-generated `summary.text`.
  - read functions (estimate, upcoming, status, prefs) are executed immediately; their real data is in `data` (e.g. `data.upcoming`, `data.estimates`).
  - errors: 400 validation; 403 `AI_CONSENT_REQUIRED`; 429 `RATE_LIMITED` (10 msgs/min/user, `retry_after_seconds`) or `AI_DAILY_CAP` (default 100 model calls/user/day); 503 `AI_NOT_CONFIGURED`; 502 `AI_UPSTREAM_ERROR` (nothing was changed). A `client_message_id` replayed returns the stored reply (no second model call, no second action).
- `POST /ai/pending-actions/{id}/confirm` → 200 `{ pending_action:{id,status:"confirmed"}, result:{kind, ride|scheduled_ride|routine|...}, assistant_message:{content: server text from the REAL result} }`. Idempotent (second call returns the same result, `replayed:true`). 409 `PENDING_ACTION_EXPIRED` / `...CANCELLED`; domain errors keep their own codes (e.g. 409 `SCHEDULE_IN_PAST`).
- `POST /ai/pending-actions/{id}/cancel` → `{ pending_action:{status:"cancelled"} , assistant_message }`
- Only the owner can read/confirm (others get 404).

### Function registry (what the model may call; everything else is dropped)
| name | kind | notes |
|---|---|---|
| `get_saved_places {query?}` | read | the caller's saved addresses/home/work only |
| `estimate_ride {pickup,dropoff,vehicle_type?}` | read | server estimate, `fare_is_estimate:true` |
| `list_upcoming {}` | read | own scheduled rides + routines + open rides |
| `explain_status {booking_id}` | read | honest status text inputs (assigned? searching? no driver?) |
| `get_prefs {}` | read | memory (only if memory enabled) |
| `book_ride_now {pickup,dropoff,vehicle_type,payment_method?,prefer_female_driver?}` | write→confirm | creates a normal ride (existing negotiation/dispatch) |
| `schedule_ride {pickup,dropoff,vehicle_type,payment_method?,date,time,prefer_female_driver?}` | write→confirm | `date` `YYYY-MM-DD`, `time` `HH:MM`, Algiers time |
| `modify_scheduled_ride {booking_id,date?,time?,pickup?,dropoff?,vehicle_type?}` | write→confirm | |
| `cancel_booking {booking_id}` | write→confirm | scheduled ride or live ride |
| `create_routine {name?,pickup,dropoff,vehicle_type,payment_method?,frequency,weekdays?,day_of_month?,time,start_date,end_date?}` | write→confirm | frequency `daily|weekly|monthly`; weekdays ISO 1=Mon..7=Sun |
| `modify_routine`, `pause_routine`, `resume_routine`, `skip_routine_day {routine_id,date}`, `delete_routine` | write→confirm | |
| `set_pref {key,value}`, `delete_pref {key}` | write→confirm | only if memory enabled; allow-listed keys |
Args not in a function's schema (`fare`, `price`, `commission`, `user_id`, `driver_id` …) are **stripped**; type/length/enum violations make the call invalid (the user is told to rephrase).

## 4. Memory / preferences (consented, visible, editable, deletable)
- `GET /ai/prefs` → `{ memory_enabled, data:{ key: value }, allowed_keys:[...] }`
- `PUT /ai/prefs/{key}` `{ value }` ; `DELETE /ai/prefs/{key}` ; `DELETE /ai/prefs` (all)
- Allowed keys: `memory_enabled`(bool, default false), `home`,`work` (`{address_text,latitude?,longitude?}`), `preferred_vehicle`(car|motorcycle), `preferred_payment`(cash|digital), `preferred_language`, `usual_destinations`(≤5 `{label,address_text}`), `proactive_notifications`(bool), `quiet_hours`(`{start:"22:00",end:"07:00"}`, Algiers time). Anything else → 400 `PREF_KEY_NOT_ALLOWED` (no health/religion/etc., no inference). The model can only write via a confirmed `set_pref` and only when `memory_enabled`.

## 5. Scheduled rides (passenger)
Statuses: `scheduled` (no driver yet) → `assigned` (a driver accepted, recorded by backend) → `active` (live ride created ~15 min before; `ride_id` set) → `completed`/ `cancelled` / `no_driver` (nobody accepted and live search found none).
- `POST /scheduled-rides` `{ pickup:{address_text,latitude?,longitude?}, dropoff, vehicle_type, payment_method, scheduled_at?: ISO-8601 with offset | local:{date:"YYYY-MM-DD",time:"HH:MM"}, prefer_female_driver?, client_event_id? }` → 201 (200 on replay). Lead time ≥ 30 min, ≤ 60 days. Fare = server estimate (`fare_estimate_dzd`).
- `GET /scheduled-rides?status=&from=&to=`; `GET /scheduled-rides/{id}`; `PATCH /scheduled-rides/{id}` (`date`/`time`/`scheduled_at`, `pickup`, `dropoff`, `vehicle_type`; an assigned driver is re-checked, released if he now conflicts, and notified); `POST /scheduled-rides/{id}/cancel` `{reason?}` (assignment released, driver notified).
- Object: `{id,status,pickup,dropoff,vehicle_type,payment_method,scheduled_at(UTC),when_local,tz,fare_estimate_dzd,fare_is_estimate:true,driver:{id,name,rating,vehicle}|null,assignment:"none"|"proposed"|"assigned",routine_id|null,ride_id|null,prefer_female_driver,created_at,updated_at}`.

## 6. Routines ("BUBU ROUTINE")
- `POST /routines` `{ name?, pickup, dropoff, vehicle_type, payment_method, frequency:"daily"|"weekly"|"monthly", weekdays?:[1..7], day_of_month?:1..31 (31 on a short month = last day), time:"HH:MM", start_date:"YYYY-MM-DD", end_date?:"YYYY-MM-DD", tz? (default Africa/Algiers; any IANA zone, DST-safe), prefer_female_driver?, preferred_driver_id? }` → 201 routine
- `GET /routines`; `GET /routines/{id}` (with next occurrences + exceptions); `PATCH /routines/{id}` (future occurrences are re-planned, past/active untouched); `DELETE /routines/{id}` (future unassigned occurrences cancelled, drivers notified); `POST /routines/{id}/pause`; `POST /routines/{id}/resume`; `POST /routines/{id}/skip` `{date, skip?:true}` (exception day; cancels that occurrence if already generated; `skip:false` restores it).
- Generation is idempotent (UNIQUE routine+date): a rolling horizon of 7 days, run by the scheduler and at create/resume/edit. No duplicates, ever.

## 7. Driver side (pre-assignment, night dispatch)
- `GET /drivers/scheduled-proposals` → `{ data:[{id,kind:"night"|"direct"|"replacement",status:"proposed",expires_at,scheduled_ride:{id,pickup,dropoff,vehicle_type,scheduled_at,when_local,fare_estimate_dzd,distance_km,prefer_female_driver},conflicts:[ids]}] , guaranteed:false }` (no passenger phone/name; fare is the server estimate, not a guarantee).
- `POST /drivers/scheduled-proposals/{id}/accept` → 200 assigned (backend recorded) | 409 `SCHEDULED_RIDE_TAKEN` | 409 `SCHEDULE_CONFLICT` | 403 `COMMISSION_OVERDUE`…
- `POST /drivers/scheduled-proposals/{id}/decline`
- `POST /drivers/scheduled-proposals/accept-bundle` `{ proposal_ids:[…], allow_partial?:false }` — all-or-nothing by default; the set must be conflict-free and reachable (travel time + 15 min buffer between consecutive rides, haversine/25 km/h); 409 with `details.lost`/`details.conflicts`.
- `GET /drivers/scheduled-rides?from=` accepted programme; `POST /drivers/scheduled-rides/{id}/cancel` `{reason?}` → ride returns to search, replacement proposals sent, passenger told honestly; `POST /drivers/scheduled-rides/{id}/ready` (ready-check answer).
- Night dispatch job: at `AI_NIGHT_DISPATCH_HOUR` (default 20, Algiers time) for next-day rides still unassigned (once per service date; up to 5 candidate drivers per ride; rides < `AI_URGENT_HOURS`=6 h away, or whose date already ran, get proposals immediately). Admin trigger: `POST /admin/scheduling/night-dispatch/run` `{service_date?}` (perm `rides.manage`), `POST /admin/scheduling/tick` (admin; `now` override only when `AI_TEST_CLOCK=true`).

## 8. Notifications (reuse `GET /notifications`, push if configured; `data` always has ids)
Passenger: `ai_booking_confirmed`, `scheduled_ride_reminder`, `scheduled_driver_assigned`, `scheduled_driver_lost`, `scheduled_no_replacement`, `scheduled_searching`, `scheduled_no_driver`, `routine_generated`.
Driver: `scheduled_direct_request` (routine's preferred driver), `night_dispatch_available`, `scheduled_programme_accepted`, `scheduled_ride_reminder`, `scheduled_ready_check`, `scheduled_passenger_cancelled`, `scheduled_rescheduled`, `scheduled_assignment_lost`, `scheduled_replacement_needed`, `scheduled_proposal_lost`.
Rules: priority `high|normal|low` (`high` = booking confirmation, driver assigned/lost, ride reminders/ready-check, cancellations: never deferred or capped); dedupe by key; quiet hours (default 22:00–07:00 Algiers) defer non-high; max 12 proactive/day/user; `proactive_notifications=false` suppresses low/normal. Text is localized by `users.language`; acceptance is only ever announced after the backend recorded it.

## 9. Tables (db.js, additive, Postgres generated from it)
`ai_conversations, ai_messages, ai_pending_actions, ai_function_calls, user_mobility_prefs, scheduled_rides, scheduled_ride_events, routines, routine_occurrences, scheduled_proposals, night_dispatch_runs, proactive_notifications`. New env: `GEMINI_API_KEY`, `GEMINI_MODEL`, `AI_DAILY_CALL_CAP`(100), `AI_MSG_PER_MIN`(10), `AI_RETENTION_DAYS`(30), `AI_NIGHT_DISPATCH_HOUR`(20), `AI_PROVIDER`(`gemini`|`double`, double refused in production), `AI_TEST_CLOCK`.
