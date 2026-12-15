# Driver pages V3 (from the owner's reference screenshots)

The owner supplied 39 screenshots of another ride-hailing app's driver side as a layout reference. They are NOT in this repository (third-party material; the repository is public). They live only in the session scratchpad. What we reuse is the flow and the information on each page, written in BUBU's own words, with BUBU's style (purple stage, Readex Pro, lime for the chosen thing, see `design/MOTION_STAGE.md` and the board in the scratchpad). No third-party name, logo, artwork or copy appears in the app.

Scope stays: rides by car or motorcycle only. Out of scope even though the references show them: intercity rides, parcel and goods delivery, Comfort / Plus ride classes, the "special mode" banners.

## 1. Vehicle registration wizard (references 3854 to 3874)

Progress shown as "1 sur 3" with a thin bar, a back chevron and a lime "Continuer" button. Closing and help are always available.

1. **Choose vehicle**: Voiture or Moto (large rows with the BUBU side-view drawings).
2. **Engine capacity** (Moto only): "moins de 125 cc" or "125 cc et plus" (bottom sheet list).
3. **Registration certificate type**: "Carte grise permanente" or "Carte grise temporaire" (bottom sheet list).
4. **Vehicle information**: vehicle photo, brand (searchable bottom sheet, A to Z list with letter headers), model, colour (bottom sheet with colour dots: Beige, Noir, Bleu, Bronze, Marron, Bordeaux, Gris foncé, Doré, Gris, Vert, Bleu clair, Orange, Rose, Violet, Rouge, Blanc), production year (4 digits), registration number.
5. **Vehicle photo**: example picture with the plate visible, "Prendre une photo". Camera screen, then confirmation.
6. **Registration certificate photo**: "Prendre une photo" or "Choisir dans la galerie".
7. **Criminal record extract** (optional, "Facultatif" tag): photo, or "Ignorer".
8. **Review**: list "Vérifier les informations" with a status per item (ok or "Corriger les données") and a disabled "Envoyer" until all required items are valid.
9. **Verification status**: timeline "Documents soumis" then "Activer les notifications" then "Vérification terminée", with the sentence "La vérification prend jusqu'à 12 heures" (use the real review time the owner confirms; 12 hours is the reference value), and "Documents facultatifs à importer".

Backend: reuse the existing vehicle and document endpoints and the existing review flow. Brand, colour and certificate type lists are static app data.

## 2. Access to ride requests (references 3875 to 3879)

Page "Paramétrer l'accès aux demandes de courses" with three rows, each with a green tick when done: Notifications, Localisation en permanence, and (Android) battery optimisation exemption so requests arrive with the screen off. Each row has a lime "Paramétrer" button and a bottom sheet with the exact steps (for example Settings, Location, "Toujours", "localisation précise"). Never ask for a permission the app does not need.

## 3. Driver wallet (references 3880 to 3883), prepaid, see `design/WALLET_V3.md`

- **Balance card**: balance in DA, "N courses restantes" (rides left), lime "Recharger" button, link "Modes de paiement".
- **Top-up**: "Comment recharger" with numbered steps for BaridiMob and Flexy (transfer, then upload the receipt photo showing amount, date and reference), packages shown as "625 DA = 20 courses", a custom amount, status "En attente" while staff review, and the history of top-ups.
- **Transactions list**: date, label ("Recharge", "Frais de course"), signed amount. The per-ride fee amount is not written anywhere as a rule; the list shows the movements only.
- **Blocked state**: when the balance is too low the driver cannot go online; the dashboard says "Rechargez votre compte pour recevoir des courses".

## 4. Online screen and requests list (references 3885 to 3888, 3892, 3893)

- **Online toggle** at the top (En ligne / Hors ligne), settings gear.
- **Map** full screen with a "heat" legend only if the server provides demand data (otherwise none).
- **Requests list**: each card shows the passenger name and rating, distance to pickup, proposed price, pickup and drop-off, time since posted; sort chips; a "fair price" tag only if the server computes it (never invent it). New requests slide in.
- **Request detail**: route with the two points on a map, distance and time, large lime "Accepter pour X DA", then price suggestions as three chips plus a free amount (counter offers; this is the existing negotiation system), and "Fermer".
- **Settings, "Demandes de course"**: which vehicle category to receive. BUBU only has the driver's own vehicle, so this page is not needed; keep a simple notification sound and "M'avertir des nouvelles demandes" toggle.

## 5. Profile settings (reference 3891)

First name, last name, e-mail, city, phone (masked), photo, "Enregistrer". Name and photo are verified by BUBU: when the account is verified the fields are read-only with the sentence "Pour les modifier, contactez l'assistance".

## What already exists (do not rebuild, restyle)

Driver welcome and role, vehicle form, document upload, verification, dashboard, requests list, counter offers, earnings, profile, vehicle, support, security, commission pages (to be replaced by the wallet).
