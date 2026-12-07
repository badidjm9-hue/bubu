# Content rating (IARC questionnaire in Play Console): draft answers

Same answers for both apps. Category to pick in the questionnaire: **"Utility, Productivity, Communication, or Other"** (the closest to a ride/delivery service; not a game, not social media). Questions and wording change: read each question in the Console and keep the intent below. Expected result: low rating (e.g. PEGI 3 / Everyone) with the interaction notices; the owner must confirm the actual outcome.

| Topic | Answer | Basis |
|---|---|---|
| Violence (cartoon, fantasy, realistic, against people/animals) | No | Transport/delivery UI, no media content |
| Blood / gore | No | |
| Sexual content, nudity | No | |
| Profanity / crude humour | No (no user-generated public content; support tickets are private) | |
| Controlled substances (drugs, alcohol, tobacco): depiction or encouragement | No. Note: users can order goods/food where the service is enabled; the apps do not sell or promote age-restricted goods. If the owner later allows alcohol/tobacco orders, revisit | **NEEDS-OWNER-CONFIRMATION** (merchant catalogue not defined in the repo) |
| Gambling / simulated gambling / real-money gambling | No | |
| Horror / fear | No | |
| Discrimination or hate | No. Gender is used only for the optional women-driver matching, never to deny a service | `privacy.en.md` sec. 4 |
| Users can communicate or exchange content with each other | **Yes, limited**: passenger and driver see each other's first name, vehicle and phone for an accepted request and can call or SMS through the phone's own apps (intents). There is no in-app public chat, feed or media sharing. Private support tickets to BUBU staff | code: `ACTION_DIAL`/`ACTION_SENDTO` only |
| Shares the user's physical location with other users | **Yes**: pickup position and live driver position are visible to the other party of a ride; SOS shares position with chosen contacts and BUBU | |
| Shares personal info (name/phone) with other users | **Yes** (as above, only for an accepted request) | |
| Digital purchases / real-money spending inside the app | No in-app purchases. Ride fares are paid to the driver in the real world; commission settlement is manual (proof upload). Not Google Play Billing items | see policy-checklist.md |
| Unrestricted web access / browser | No | |
| Generative AI chatbot (if the questionnaire asks) | Passenger app only, optional, behind consent, where the server enables it: answers come from a server-side model (Gemini), it cannot book without confirmation, moderation is by prompt rules and server caps (`test-ai-security.js` ran against a double only) | **NEEDS-OWNER-CONFIRMATION**: real-model safety not tested; answer after reading the questionnaire |
| Ads | No ads | no ads SDK |

Also set in Console: "App contains ads": No. "Government app": No. "News app": No. "Health app / COVID-19": No.
