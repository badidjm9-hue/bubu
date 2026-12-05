#!/usr/bin/env python3
"""Generates values/, values-ar/, values-fr/ glass_ride_request.xml (passenger simplified request flows, keys rq_*).
Usage (from kherja-native/): python3 design/tools/gen_pax_ride_strings.py"""
import os
S = {
 # progress
 'rq_step_where': ('Destination', 'الوجهة', 'Destination'),
 'rq_step_confirm': ('Confirm', 'التأكيد', 'Confirmer'),
 'rq_step_driver': ('Driver', 'السائق', 'Chauffeur'),
 'rq_step_of': ('Step %1$d of %2$d', 'الخطوة %1$d من %2$d', 'Étape %1$d sur %2$d'),
 # where to
 'rq_where_to': ('Where to?', 'إلى أين؟', 'Où allez-vous ?'),
 'rq_where_are_you': ('Where are you?', 'أين أنت؟', 'Où êtes-vous ?'),
 'rq_where_hint': ('Type a place or address', 'اكتب مكانًا أو عنوانًا', 'Saisissez un lieu ou une adresse'),
 'rq_pickup_hint': ('Type your pickup place', 'اكتب مكان الانطلاق', 'Saisissez votre point de départ'),
 'rq_home_sub': ('Tap here to order a ride', 'اضغط هنا لطلب رحلة', 'Touchez ici pour commander une course'),
 'rq_clear': ('Clear', 'مسح', 'Effacer'),
 'rq_searching': ('Searching places…', 'جارٍ البحث عن أماكن…', 'Recherche de lieux…'),
 'rq_use_typed': ('Go to “%1$s”', 'اذهب إلى «%1$s»', 'Aller à « %1$s »'),
 'rq_use_typed_sub': ('Use exactly what you typed', 'استخدم ما كتبته كما هو', 'Utiliser exactement ce que vous avez saisi'),
 'rq_no_places': ('No place found. Check the spelling, or use what you typed.', 'لم يتم العثور على مكان. تحقق من الكتابة أو استخدم ما كتبته.', 'Aucun lieu trouvé. Vérifiez l\'orthographe ou utilisez votre saisie.'),
 'rq_search_offline': ('No internet: you can use saved places, recent places, or what you typed.', 'لا يوجد إنترنت: يمكنك استخدام الأماكن المحفوظة أو الأخيرة أو ما كتبته.', 'Pas d\'internet : utilisez vos lieux enregistrés, récents ou votre saisie.'),
 'rq_pick_on_map': ('Choose on the map', 'اختر على الخريطة', 'Choisir sur la carte'),
 'rq_pick_on_map_sub': ('Move the map and tap the pin', 'حرّك الخريطة وحدد الموقع', 'Déplacez la carte et placez le repère'),
 'rq_map_hint': ('Move the map to the exact place', 'حرّك الخريطة إلى المكان المطلوب', 'Déplacez la carte jusqu\'au lieu exact'),
 'rq_map_confirm': ('Use this place', 'استخدم هذا المكان', 'Utiliser ce lieu'),
 'rq_recent': ('Recent places', 'أماكن حديثة', 'Lieux récents'),
 'rq_saved_hint': ('Save Home and Work in your profile to go there with one tap.', 'احفظ المنزل والعمل في ملفك للذهاب إليهما بضغطة واحدة.', 'Enregistrez Domicile et Travail dans votre profil pour y aller en un seul geste.'),
 'rq_from': ('From', 'من', 'De'),
 'rq_to': ('To', 'إلى', 'Vers'),
 'rq_locating': ('Finding where you are…', 'جارٍ تحديد موقعك…', 'Localisation en cours…'),
 'rq_current_location': ('My current location', 'موقعي الحالي', 'Ma position actuelle'),
 'rq_location_off': ('Location is off. Tap to choose where you are.', 'الموقع متوقف. اضغط لاختيار مكانك.', 'Localisation désactivée. Touchez pour choisir où vous êtes.'),
 'rq_location_unavailable': ('We could not find you. Tap to choose where you are.', 'تعذر تحديد موقعك. اضغط لاختيار مكانك.', 'Position introuvable. Touchez pour choisir où vous êtes.'),
 'rq_change': ('Change', 'تغيير', 'Modifier'),
 'rq_use_my_location': ('Use my location', 'استخدم موقعي', 'Utiliser ma position'),
 'rq_choose_pickup': ('Choose where you are', 'اختر مكانك', 'Choisissez où vous êtes'),
 # confirm
 'rq_confirm_title': ('Confirm your ride', 'تأكيد رحلتك', 'Confirmez votre course'),
 'rq_choose_ride': ('Choose your ride', 'اختر وسيلة النقل', 'Choisissez votre véhicule'),
 'rq_from_price': ('From %1$s', 'ابتداءً من %1$s', 'À partir de %1$s'),
 'rq_your_price': ('Your price', 'سعرك', 'Votre prix'),
 'rq_price_hint': ('You can offer your own price. Drivers can accept it or suggest another one.', 'يمكنك اقتراح سعرك. يمكن للسائقين قبوله أو اقتراح سعر آخر.', 'Vous pouvez proposer votre prix. Les chauffeurs peuvent l\'accepter ou en proposer un autre.'),
 'rq_suggested': ('Suggested price: %1$s', 'السعر المقترح: %1$s', 'Prix conseillé : %1$s'),
 'rq_use_suggested': ('Use the suggested price', 'استخدم السعر المقترح', 'Utiliser le prix conseillé'),
 'rq_distance_unknown': ('The exact price depends on the route. Choose a place from the list for a more precise price.', 'السعر الدقيق يعتمد على الطريق. اختر مكانًا من القائمة للحصول على سعر أدق.', 'Le prix exact dépend du trajet. Choisissez un lieu dans la liste pour un prix plus précis.'),
 'rq_pay_cash': ('Pay in cash', 'الدفع نقدًا', 'Paiement en espèces'),
 'rq_pay_cash_sub': ('You pay the driver at the end of the ride', 'تدفع للسائق في نهاية الرحلة', 'Vous payez le chauffeur à la fin de la course'),
 'rq_request_ride': ('Request ride', 'اطلب الرحلة', 'Demander la course'),
 # offers
 'rq_offer_same': ('Your price', 'سعرك', 'Votre prix'),
 'rq_offer_more': ('%1$s more than yours', 'أعلى من سعرك بـ %1$s', '%1$s de plus que vous'),
 'rq_offer_less': ('%1$s less than yours', 'أقل من سعرك بـ %1$s', '%1$s de moins que vous'),
 'rq_accept_for': ('Accept for %1$s', 'قبول بسعر %1$s', 'Accepter pour %1$s'),
 'rq_offer_wait_note': ('You sent a new price. Waiting for the driver to answer.', 'أرسلت سعرًا جديدًا. بانتظار رد السائق.', 'Vous avez proposé un nouveau prix. En attente de la réponse du chauffeur.'),
 'rq_offer_other_price': ('Suggest another price', 'اقترح سعرًا آخر', 'Proposer un autre prix'),
 'rq_offer_no_thanks': ('No thanks', 'لا، شكرًا', 'Non merci'),
 # home banner
 'rq_active_searching': ('Your ride request is open', 'طلب رحلتك مفتوح', 'Votre demande de course est ouverte'),
 'rq_active_trip': ('Your ride is on its way', 'رحلتك جارية', 'Votre course est en cours'),
 # parcel
 'rq_parcel_send': ('Send parcel', 'أرسل الطرد', 'Envoyer le colis'),
 'rq_parcel_content_optional': ('What is inside? (optional)', 'ماذا بداخله؟ (اختياري)', 'Contenu (facultatif)'),
 'rq_size_small_hint': ('Documents, small items', 'وثائق، أشياء صغيرة', 'Documents, petits objets'),
 'rq_size_medium_hint': ('A bag or a shoebox', 'حقيبة أو علبة أحذية', 'Un sac ou une boîte à chaussures'),
 'rq_size_large_hint': ('A big box', 'صندوق كبير', 'Un grand carton'),
 'rq_parcel_sender': ('Sender: %1$s · %2$s', 'المرسل: %1$s · %2$s', 'Expéditeur : %1$s · %2$s'),
 'rq_parcel_pin_note': ('After you send it you get a 6-digit PIN. Give it to the receiver: the courier hands over the parcel only with this PIN.', 'بعد الإرسال تحصل على رمز PIN من 6 أرقام. أعطه للمستلم: لا يسلّم المندوب الطرد إلا بهذا الرمز.', 'Après l\'envoi vous recevez un code PIN à 6 chiffres. Donnez-le au destinataire : le coursier ne remet le colis qu\'avec ce code.'),
 'rq_parcel_price': ('Price', 'السعر', 'Prix'),
 'rq_parcel_price_loading': ('Calculating the price…', 'جارٍ حساب السعر…', 'Calcul du prix…'),
 'rq_parcel_price_error': ('We could not get the price. Check the addresses and try again.', 'تعذر الحصول على السعر. تحقق من العناوين وحاول مجددًا.', 'Impossible d\'obtenir le prix. Vérifiez les adresses et réessayez.'),
 'rq_parcel_price_hint': ('Fill in From and To to see the price.', 'املأ حقلي من وإلى لرؤية السعر.', 'Renseignez De et Vers pour voir le prix.'),
 # goods + food
 'rq_goods_request': ('Request delivery', 'اطلب التوصيل', 'Demander la livraison'),
 'rq_goods_price_note': ('BUBU sets the price from the distance and shows it right after you request. You pay in cash. You get a 6-digit PIN to give to the receiver.', 'تحدد BUBU السعر حسب المسافة وتعرضه فور الطلب. الدفع نقدًا. تحصل على رمز PIN من 6 أرقام لتعطيه للمستلم.', 'BUBU fixe le prix selon la distance et l\'affiche juste après votre demande. Paiement en espèces. Vous recevez un code PIN à 6 chiffres à donner au destinataire.'),
 'rq_fee_loading': ('Calculating delivery fee…', 'جارٍ حساب رسوم التوصيل…', 'Calcul des frais de livraison…'),
 'rq_fee_after_address': ('Choose a delivery address to see the delivery fee.', 'اختر عنوان التوصيل لرؤية رسومه.', 'Choisissez une adresse pour voir les frais de livraison.'),
 'rq_delivery_pin_note': ('After you order you get a 6-digit PIN. Give it to the courier when he arrives.', 'بعد الطلب تحصل على رمز PIN من 6 أرقام. أعطه للمندوب عند وصوله.', 'Après la commande vous recevez un code PIN à 6 chiffres. Donnez-le au coursier à son arrivée.'),
}
HEAD = '<?xml version="1.0" encoding="utf-8"?>\n<!-- GENERATED by design/tools/gen_pax_ride_strings.py - do not edit by hand. -->\n<resources>\n'
def esc(v):
    return v.replace('&', '&amp;').replace('<', '&lt;').replace("'", "\\'").replace('"', '\\"').replace('…', '…')
base = os.path.join(os.path.dirname(__file__), '..', '..', 'android', 'app', 'src', 'main', 'res')
for i, d in enumerate(['values', 'values-ar', 'values-fr']):
    out = HEAD
    for k, v in S.items():
        out += '    <string name="%s">%s</string>\n' % (k, esc(v[i]))
    out += '</resources>\n'
    open(os.path.join(base, d, 'glass_ride_request.xml'), 'w', encoding='utf-8').write(out)
print('wrote', len(S), 'keys x 3 languages')
