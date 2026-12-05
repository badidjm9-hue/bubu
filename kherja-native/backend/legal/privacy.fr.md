# Politique de confidentialité — BUBU
version: 2026-12-05-draft1
updated: 2026-12-05

> BROUILLON (DRAFT) : doit être validé juridiquement avant le lancement. Ce texte décrit ce que le logiciel BUBU fait réellement aujourd’hui. Il n’a pas été relu par un juriste ni par l’autorité algérienne de protection des données (ANPDP). Les points marqués [À CONFIRMER] nécessitent une décision juridique ou commerciale.

## 1. Qui sommes-nous
BUBU est une plateforme algérienne de transport de personnes (voiture et moto) et de livraison de colis, de marchandises et de repas. L’exploitant (responsable du traitement) est [À CONFIRMER : raison sociale, adresse, registre du commerce]. Cette politique s’appuie sur la loi algérienne n° 18-07 du 10 juin 2018 relative à la protection des personnes physiques dans le traitement des données à caractère personnel.

## 2. Données collectées
- Compte : numéro de téléphone (connexion par code à usage unique, OTP), nom complet, langue, e-mail facultatif, lien d’avatar, adresses enregistrées.
- Genre : facultatif, déclaré par vous (féminin, masculin ou non précisé). Donnée sensible, utilisée uniquement pour l’option chauffeuse et jamais montrée aux autres utilisateurs.
- Localisation : lieux et coordonnées de départ et d’arrivée de chaque demande ; position en direct d’un chauffeur en ligne ; position jointe à une alerte SOS.
- Historique des courses, colis et livraisons : demandes, offres et contre-offres, prix, statuts, évaluations, tickets de support et échanges avec l’assistant BUBU.
- Documents des chauffeurs : permis de conduire, carte grise, assurance, carte d’identité, photo, données du véhicule (marque, modèle, plaque).
- Paiements : mode espèces ou numérique, montants, écritures, règlements de commission et justificatifs que vous envoyez. Nous ne stockons pas de numéros de carte.
- Sécurité : contacts d’urgence (nom, téléphone, lien) que vous ajoutez, alertes SOS, événements de code PIN de livraison.
- Hors ligne et mesh : confirmations hors ligne signées et messages mesh BLE relayés par d’autres téléphones, avec la clé publique de votre appareil. La clé privée n’est jamais stockée.
- Technique : jetons de notification push, version de l’application, adresse IP pour les limites de sécurité, journaux serveur (sans contenu des messages).
- Consentement : la version de cette politique acceptée et la date.

## 3. Finalités et base légale
- Fournir le service (contrat) : mise en relation, négociation du prix, suivi, confirmation de livraison par PIN, calcul de la commission.
- Sécurité (intérêt légitime, intérêt vital) : alertes SOS, vérification des chauffeurs, lutte contre la fraude et les abus, limites de débit.
- Obligations légales : comptabilité, fiscalité, réponses aux autorités.
- Avec votre consentement : option chauffeuse basée sur le genre, partage de position avec les contacts d’urgence, relais mesh BLE, notifications push. Vous pouvez retirer votre consentement à tout moment dans l’application.
- Nous ne vendons pas les données personnelles et ne les utilisons pas pour la publicité.

## 4. Option chauffeuse
Une passagère dont le profil indique le genre féminin peut demander qu’une demande ne soit visible que par des chauffeuses. Une chauffeuse ne reçoit ces demandes que si le personnel a vérifié son genre à partir de ses documents. La chauffeuse voit que la demande est réservée aux femmes ; les autres chauffeurs ne la voient pas. Votre genre n’est montré ni aux chauffeurs ni aux autres utilisateurs. Modifier le genre d’un chauffeur supprime la vérification jusqu’à un nouvel examen.

## 5. Qui voit vos données
- Le chauffeur voit votre nom, votre téléphone et les points de départ et d’arrivée pendant une demande acceptée ; vous voyez son nom, son véhicule et sa note.
- Le destinataire d’un colis voit le nom de l’expéditeur ; le PIN de livraison n’est montré qu’à l’expéditeur.
- Le personnel BUBU ne voit que ce que sa permission exige ; chaque action d’administration est journalisée.
- Prestataires agissant pour nous : envoi de SMS, notifications push (Apple, Google), cartes et itinéraires, hébergement et base de données, stockage de fichiers [À CONFIRMER : noms et pays].
- Les contacts d’urgence que vous choisissez ne reçoivent un message SOS que si vous le déclenchez et si un canal d’envoi est configuré.
- Les autorités, lorsque la loi l’exige.
- Les données peuvent être hébergées hors d’Algérie [À CONFIRMER : région d’hébergement et autorisation ANPDP pour les transferts].

## 6. Durée de conservation
- Les codes OTP expirent après 5 minutes et sont supprimés périodiquement (toutes les 10 minutes) et lors de la suppression du compte.
- Les données du compte sont conservées tant que le compte est actif.
- Les registres financiers (paiements, écritures, commissions) sont conservés sous forme anonymisée après suppression pour les obligations comptables [À CONFIRMER : durée légale].
- Les événements mesh, événements de PIN et journaux techniques similaires sont conservés pour une durée limitée [À CONFIRMER : 90 jours proposés].
- Les compteurs de limitation sont supprimés après 25 heures.
- À la suppression du compte, nous anonymisons votre nom et votre téléphone, révoquons vos sessions et supprimons vos adresses, appareils et contacts d’urgence.

## 7. Vos droits (loi 18-07)
Vous pouvez accéder à vos données, les rectifier, vous opposer au traitement, retirer votre consentement et demander la suppression.
- Export : GET /users/me/export renvoie vos données en JSON.
- Suppression : DELETE /users/me avec un OTP, ou POST /users/me/data-requests si vous ne pouvez pas recevoir de code.
- Consentement : POST /users/me/consents enregistre l’acceptation de cette version.
- Réclamation : auprès de BUBU d’abord, puis de l’ANPDP.

## 8. Enfants
BUBU s’adresse aux personnes de 18 ans et plus. Nous ne collectons pas sciemment de données d’enfants. Si vous pensez qu’un enfant a un compte, contactez-nous et nous le supprimerons.

## 9. Sécurité
Les codes PIN et OTP sont stockés hachés ; les copies des PIN de livraison sont chiffrées ; les jetons d’accès sont signés et de courte durée ; les échanges utilisent HTTPS ; l’accès du personnel est basé sur des permissions et journalisé ; les fichiers envoyés sont contrôlés (type et taille). Aucun système n’est parfaitement sûr ; signalez tout problème au contact ci-dessous.

## 10. Modifications
Quand cette politique change, sa version augmente et l’application vous demande d’accepter la nouvelle version.

## 11. Contact
Questions et demandes : [À CONFIRMER : e-mail du contact vie privée], tickets de support dans l’application, ou téléphone +21323000000.
