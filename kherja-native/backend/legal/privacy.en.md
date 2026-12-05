# Privacy Policy — BUBU
version: 2026-12-05-draft1
updated: 2026-12-05

> DRAFT: needs legal review before launch. This text describes what the BUBU software actually does today. It has not been reviewed by a lawyer or by the Algerian data protection authority (ANPDP). Items marked [TO CONFIRM] need a legal or business decision.

## 1. Who we are
BUBU is an Algerian platform for passenger transport (car and motorcycle) and delivery of parcels, goods and food. The operator (data controller) is [TO CONFIRM: legal entity name, address, commercial register number]. This policy follows Algerian Law No. 18-07 of 10 June 2018 on the protection of natural persons in the processing of personal data.

## 2. Data we collect
- Account: phone number (used to sign in with a one-time code, OTP), full name, preferred language, optional email, avatar link, saved addresses.
- Gender: optional, self-declared (female, male or unspecified). It is sensitive data. It is used only for the women-driver option and is never shown to other users.
- Location: pickup and drop-off places and coordinates for each request; a driver's live position while online; the position you attach to an SOS alert.
- Ride, parcel and delivery history: requests, offers and counter-offers, prices, status, ratings, support tickets and chat with the BUBU assistant.
- Driver documents: driving licence, vehicle registration, insurance, national ID, profile photo, and vehicle data (make, model, plate).
- Payments: cash/digital method, amounts, ledger entries, commission settlements, and payment proofs you send us. We do not store card numbers.
- Safety: emergency contacts (name, phone, relation) that you add, SOS alerts, and delivery PIN events.
- Offline and mesh: signed offline confirmations and BLE mesh messages relayed through other phones, with the public key of your device (device keys). We never store the private key.
- Technical: push notification tokens, app version, IP address for security limits, server logs (no message bodies).
- Consent records: the version of this policy you accepted and when.

## 3. Why we use it (purposes and legal basis)
- To run the service (contract): match riders with drivers, negotiate prices, track requests, confirm deliveries with a PIN, calculate commission.
- To keep people safe (legitimate interest, vital interest): SOS alerts, driver verification, fraud and abuse prevention, rate limits.
- To meet legal duties: accounting and tax records, answering authorities.
- With your consent: gender-based women-driver matching, optional location sharing with emergency contacts, BLE mesh relaying, push notifications. You can withdraw consent at any time in the app.
- We do not sell personal data and we do not use it for advertising.

## 4. Women-driver option
A passenger whose profile gender is female may ask that a request be shown only to women drivers. A driver can receive these requests only if staff have verified the driver's gender against the driver's documents. The driver sees that the request is women-only; other drivers cannot see it. Your gender is not shown to drivers or other users. Changing a driver's gender removes the verification until staff review it again.

## 5. Who sees your data
- The driver sees your name, phone and pickup/drop-off during an accepted request; you see the driver's name, vehicle and rating.
- The recipient of a parcel sees the sender name; the delivery PIN is shown only to the sender.
- BUBU staff see only what their permission needs; every admin action is recorded in an audit log.
- Service providers acting for us: SMS delivery, push notifications (Apple, Google), maps/routing, hosting and database, file storage [TO CONFIRM: provider names and countries].
- Emergency contacts you choose receive an SOS message only when you trigger it and a messaging channel is configured.
- Authorities, when the law requires it.
- Data may be hosted outside Algeria [TO CONFIRM: hosting region and ANPDP authorisation for transfers].

## 6. How long we keep it
- One-time codes (OTP) expire after 5 minutes and are purged periodically (every 10 minutes) and when an account is deleted.
- Account data is kept while the account is active.
- Financial records (payments, ledger, commissions) are kept in anonymised form after deletion for accounting duties [TO CONFIRM: legal retention period].
- Mesh events, delivery PIN events and similar technical logs are kept for a limited period [TO CONFIRM: 90 days proposed].
- Rate-limit counters are removed after 25 hours.
- When you delete your account we anonymise your name and phone, revoke your sessions and delete your addresses, devices and emergency contacts.

## 7. Your rights (Law 18-07)
You may access your data, correct it, object to processing, withdraw consent and ask for deletion.
- Export: GET /users/me/export returns your data as JSON.
- Deletion: DELETE /users/me with an OTP, or POST /users/me/data-requests if you cannot receive a code.
- Consent: POST /users/me/consents records acceptance of this policy version.
- Complaints: to BUBU first, then to the ANPDP.

## 8. Children
BUBU is for people aged 18 and over. We do not knowingly collect data from children. If you think a child has an account, contact us and we will delete it.

## 9. Security
PINs and OTPs are stored hashed; delivery PIN copies are encrypted; access tokens are signed and short-lived; transport uses HTTPS; staff access is permission-based and logged; uploads are type- and size-checked. No system is perfectly secure; report problems to the contact below.

## 10. Changes
When this policy changes we raise its version and ask you to accept the new version in the app.

## 11. Contact
Privacy questions and requests: [TO CONFIRM: privacy contact email], in-app support tickets, or phone +21323000000.
