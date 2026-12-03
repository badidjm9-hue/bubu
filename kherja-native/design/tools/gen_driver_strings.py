#!/usr/bin/env python3
"""Generates android/app/src/main/res/values{,-fr,-ar}/glass_driver_strings.xml (BUBU Driver glass UI).
Run from kherja-native/: python3 design/tools/gen_driver_strings.py   (edit the table below, never the XML)."""
import os, re
T = r"""
gd_nav_home|Home|Accueil|الرئيسية
gd_nav_trips|My Trips|Mes courses|رحلاتي
gd_nav_earnings|Earnings|Gains|الأرباح
gd_nav_profile|Profile|Profil|الملف
gd_dash|—|—|—
gd_back|Back|Retour|رجوع
gd_cancel|Cancel|Annuler|إلغاء
gd_done|Done|Terminé|تم
gd_save|Save|Enregistrer|حفظ
gd_save_continue|Save & Continue|Enregistrer et continuer|حفظ ومتابعة
gd_continue|Continue|Continuer|متابعة
gd_retry|Retry|Réessayer|إعادة المحاولة
gd_refresh|Refresh|Actualiser|تحديث
gd_open|Open|Ouvrir|فتح
gd_remove|Remove|Retirer|إزالة
gd_details|Details|Détails|التفاصيل
gd_see_all|See all|Tout voir|عرض الكل
gd_call|Call|Appeler|اتصال
gd_navigate|Navigate|Naviguer|توجيه
gd_notifications|Notifications|Notifications|الإشعارات
gd_title_driver|BUBU Driver|BUBU Chauffeur|بوبو سائق
gd_err_offline|You are offline. Reconnect and try again.|Vous êtes hors ligne. Reconnectez-vous puis réessayez.|لا يوجد اتصال. أعد الاتصال وحاول مجددًا.
gd_err_network|Network problem. Please try again.|Problème de réseau. Veuillez réessayer.|مشكلة في الشبكة. حاول مرة أخرى.
gd_err_commission_overdue|Your weekly commission is overdue. Settle it to continue.|Votre commission hebdomadaire est en retard. Réglez-la pour continuer.|عمولتك الأسبوعية متأخرة. سدّدها للمتابعة.
gd_err_conflict|This action is no longer possible (already handled or locked).|Cette action n'est plus possible (déjà traitée ou verrouillée).|لم يعد هذا الإجراء ممكنًا (تمت معالجته أو قُفل).
gd_err_forbidden|You are not allowed to do this right now.|Vous n'êtes pas autorisé à le faire pour le moment.|غير مسموح لك بذلك حاليًا.
gd_err_not_found|This item no longer exists.|Cet élément n'existe plus.|لم يعد هذا العنصر موجودًا.
gd_err_generic|Something went wrong. Please try again.|Une erreur est survenue. Veuillez réessayer.|حدث خطأ ما. حاول مرة أخرى.
gd_offline_banner|You are offline. Some actions are unavailable.|Vous êtes hors ligne. Certaines actions sont indisponibles.|أنت غير متصل. بعض الإجراءات غير متاحة.
gd_today_earnings|Today's Earnings|Gains du jour|أرباح اليوم
gd_weekly|Weekly|Semaine|أسبوعي
gd_rides|Rides|Courses|الرحلات
gd_commission|Commission|Commission|العمولة
gd_stats_error|Could not load earnings. Tap to retry.|Impossible de charger les gains. Touchez pour réessayer.|تعذّر تحميل الأرباح. اضغط للمحاولة.
gd_go_online|Go Online|Passer en ligne|ابدأ العمل
gd_go_offline|Go Offline|Passer hors ligne|أوقف العمل
gd_settle_to_go_online|Settle balance to go online|Réglez le solde pour passer en ligne|سدّد الرصيد لبدء العمل
gd_finish_verification|Finish verification to go online|Terminez la vérification pour passer en ligne|أكمل التحقق لبدء العمل
gd_blocked_banner|Weekly commission overdue: %1$s. New requests are paused until you settle.|Commission hebdomadaire en retard : %1$s. Les nouvelles demandes sont suspendues jusqu'au règlement.|العمولة الأسبوعية متأخرة: %1$s. الطلبات الجديدة متوقفة حتى تسدّد.
gd_pay_now|Pay now|Payer|ادفع الآن
gd_banner_pending_docs|Upload your documents to start receiving requests.|Téléversez vos documents pour recevoir des demandes.|ارفع مستنداتك لبدء استقبال الطلبات.
gd_banner_under_review|Your documents are under review. You will be notified once approved.|Vos documents sont en cours de vérification. Vous serez notifié après approbation.|مستنداتك قيد المراجعة. سيتم إشعارك عند الموافقة.
gd_banner_rejected|Documents rejected: %1$s|Documents refusés : %1$s|تم رفض المستندات: %1$s
gd_banner_rejected_plain|Your documents were rejected. Please upload them again.|Vos documents ont été refusés. Veuillez les téléverser à nouveau.|تم رفض مستنداتك. يرجى رفعها مجددًا.
gd_banner_suspended|Your account is suspended. Contact support.|Votre compte est suspendu. Contactez le support.|حسابك موقوف. تواصل مع الدعم.
gd_online_failed|Could not go online. Please try again.|Impossible de passer en ligne. Réessayez.|تعذّر بدء العمل. حاول مجددًا.
gd_online_note|You are online. New requests will appear here.|Vous êtes en ligne. Les nouvelles demandes apparaîtront ici.|أنت متصل. ستظهر الطلبات الجديدة هنا.
gd_tile_requests|Ride Requests|Demandes de course|طلبات الرحلات
gd_tile_requests_nearby|%1$d nearby|%1$d à proximité|%1$d قريبة
gd_tile_requests_none|No requests|Aucune demande|لا طلبات
gd_tile_requests_offline|Go online to receive|Passez en ligne pour recevoir|ابدأ العمل للاستقبال
gd_tile_deliveries|Deliveries|Livraisons|التوصيل
gd_tile_deliveries_sub|Food & Parcels|Repas et colis|الطعام والطرود
gd_tile_balance|My Balance|Mon solde|رصيدي
gd_tile_balance_sub|Settlements|Règlements|التسويات
gd_tile_profile|Profile|Profil|الملف
gd_tile_docs_ok|Docs verified|Documents vérifiés|المستندات موثّقة
gd_tile_docs_todo|Docs to complete|Documents à compléter|المستندات ناقصة
gd_zone_default|Your zone|Votre zone|منطقتك
gd_zone_online|Waiting for requests|En attente de demandes|بانتظار الطلبات
gd_zone_offline|You are offline|Vous êtes hors ligne|أنت غير متصل
gd_open_map|Open Map|Ouvrir la carte|افتح الخريطة
gd_status_online|Online|En ligne|متصل
gd_status_offline|Offline|Hors ligne|غير متصل
gd_map_online_title|You're online|Vous êtes en ligne|أنت متصل
gd_map_online_sub|Stay on this screen — requests arrive here.|Restez sur cet écran, les demandes arrivent ici.|ابقَ في هذه الشاشة، ستصلك الطلبات هنا.
gd_map_offline_title|You're offline|Vous êtes hors ligne|أنت غير متصل
gd_map_offline_sub|Go online to start receiving requests.|Passez en ligne pour recevoir des demandes.|ابدأ العمل لاستقبال الطلبات.
gd_view_requests|View requests|Voir les demandes|عرض الطلبات
gd_req_title_ride|New Ride Request|Nouvelle demande de course|طلب رحلة جديد
gd_req_title_parcel|New Parcel Request|Nouvelle demande de colis|طلب طرد جديد
gd_req_title_food|New Food Delivery|Nouvelle livraison de repas|توصيل طعام جديد
gd_req_title_goods|New Delivery|Nouvelle livraison|توصيل جديد
gd_meta_ride|Sent to nearby drivers|Envoyée aux chauffeurs proches|أُرسل للسائقين القريبين
gd_meta_parcel|4-Digit PIN|Code PIN à 4 chiffres|رمز PIN من 4 أرقام
gd_meta_cash|Cash on Delivery|Paiement à la livraison|الدفع عند التسليم
gd_meta_goods|Cash on Delivery|Paiement à la livraison|الدفع عند التسليم
gd_min_approx|~%1$d min|~%1$d min|~%1$d د
gd_min_left|%1$d min left|%1$d min restantes|متبقي %1$d د
gd_min_short|%1$d min|%1$d min|%1$d د
gd_km_away|%1$s away|à %1$s|على بُعد %1$s
gd_passenger|Passenger|Passager|الراكب
gd_passenger_rating|%1$s ★ passenger|%1$s ★ passager|%1$s ★ راكب
gd_proposed_fare|Proposed Fare|Tarif proposé|السعر المقترح
gd_courier_fee|Courier Fee|Frais de livraison|أجرة التوصيل
gd_delivery_fee|Delivery Fee|Frais de livraison|أجرة التوصيل
gd_pill_moto|Moto Delivery|Livraison moto|توصيل بالدراجة
gd_pill_pin_parcel|PIN Parcel|Colis avec PIN|طرد برمز PIN
gd_pill_pickup|Pickup|Collecte|الاستلام
gd_pill_dropoff|Drop-off|Livraison|التسليم
gd_decline|Decline|Refuser|رفض
gd_accept|Accept|Accepter|قبول
gd_offer_fare|Offer %1$s|Proposer %1$s|اعرض %1$s
gd_propose_price|Propose Different Price|Proposer un autre prix|اقترح سعرًا مختلفًا
gd_req_accepted|Request accepted|Demande acceptée|تم قبول الطلب
gd_req_accepted_body|Head to the pickup point now.|Rendez-vous au point de collecte.|توجّه إلى نقطة الاستلام الآن.
gd_req_declined|Request declined|Demande refusée|تم رفض الطلب
gd_req_declined_body|It was removed from your list.|Elle a été retirée de votre liste.|تمت إزالته من قائمتك.
gd_req_expired|Request expired|Demande expirée|انتهت صلاحية الطلب
gd_req_expired_body|The time to respond has passed.|Le délai de réponse est écoulé.|انتهت مهلة الرد.
gd_req_cancelled|Request cancelled|Demande annulée|تم إلغاء الطلب
gd_req_cancelled_body|The customer cancelled this request.|Le client a annulé cette demande.|ألغى العميل هذا الطلب.
gd_req_taken|Already taken|Déjà prise|تم قبوله مسبقًا
gd_req_taken_body|Another driver accepted this request first.|Un autre chauffeur l'a acceptée en premier.|قبل سائق آخر هذا الطلب أولًا.
gd_req_continue|Start navigation|Démarrer la navigation|ابدأ التوجيه
gd_back_to_requests|Back to requests|Retour aux demandes|العودة إلى الطلبات
gd_queue_title|Requests|Demandes|الطلبات
gd_queue_empty|No requests right now|Aucune demande pour le moment|لا توجد طلبات حاليًا
gd_queue_empty_body|New requests nearby will show up here automatically.|Les nouvelles demandes proches apparaîtront ici.|ستظهر الطلبات القريبة الجديدة هنا تلقائيًا.
gd_queue_offline_title|You're offline|Vous êtes hors ligne|أنت غير متصل
gd_queue_offline_body|Go online to receive ride, parcel and delivery requests.|Passez en ligne pour recevoir des demandes de course, colis et livraison.|ابدأ العمل لاستقبال طلبات الرحلات والطرود والتوصيل.
gd_counter_title|Counteroffer Fare|Contre-offre|عرض مضاد
gd_passenger_offer|Passenger Offer|Offre du passager|عرض الراكب
gd_route|Route|Trajet|المسار
gd_your_counter|Your Counteroffer (DZD)|Votre contre-offre (DA)|عرضك المضاد (دج)
gd_your_counter_short|Your counteroffer|Votre contre-offre|عرضك المضاد
gd_decrease|Decrease|Diminuer|إنقاص
gd_increase|Increase|Augmenter|زيادة
gd_negotiation_history|Negotiation History|Historique de négociation|سجل التفاوض
gd_awaiting_selection|Awaiting Selection|En attente de choix|بانتظار الاختيار
gd_send_counter|Send Counteroffer • %1$s|Envoyer la contre-offre • %1$s|أرسل العرض • %1$s
gd_reject|Reject|Rejeter|رفض
gd_accept_amount|Accept %1$s|Accepter %1$s|قبول %1$s
gd_counter_waiting|Waiting for the passenger|En attente du passager|بانتظار الراكب
gd_counter_waiting_body|Your counteroffer was sent. The passenger is deciding.|Votre contre-offre est envoyée. Le passager décide.|تم إرسال عرضك. الراكب يقرر.
gd_counter_accepted|Counteroffer accepted|Contre-offre acceptée|تم قبول العرض
gd_counter_accepted_body|The passenger accepted your price.|Le passager a accepté votre prix.|وافق الراكب على سعرك.
gd_counter_rejected|Counteroffer declined|Contre-offre refusée|تم رفض العرض
gd_counter_rejected_body|The passenger did not accept your price.|Le passager n'a pas accepté votre prix.|لم يقبل الراكب سعرك.
gd_counter_failed|Could not send|Envoi impossible|تعذّر الإرسال
gd_counter_failed_body|Your counteroffer was not delivered. Try again.|Votre contre-offre n'a pas été envoyée. Réessayez.|لم يصل عرضك. حاول مجددًا.
gd_counter_expired|No answer|Pas de réponse|لا رد
gd_counter_expired_body|The passenger did not answer in time.|Le passager n'a pas répondu à temps.|لم يرد الراكب في الوقت المناسب.
gd_withdraw_offer|Back|Retour|رجوع
gd_nav_to_pickup|Go to pickup|Aller à la collecte|توجّه إلى الاستلام
gd_nav_at_pickup|At pickup point|Au point de collecte|عند نقطة الاستلام
gd_trip_active|Trip Active • %1$s|Course active • %1$s|الرحلة جارية • %1$s
gd_dropoff_destination|Drop-off Destination|Destination de dépose|وجهة التسليم
gd_fare_cash|%1$s Cash|%1$s en espèces|%1$s نقدًا
gd_elapsed|Elapsed|Écoulé|المدة
gd_distance|Distance|Distance|المسافة
gd_heading_pickup|Heading to Pickup|En route vers le passager|في الطريق إلى الراكب
gd_waiting_pickup|Waiting at Pickup|En attente au point de collecte|بانتظار الراكب
gd_cash_fare|Cash Fare|Tarif en espèces|الأجرة نقدًا
gd_arrived_pickup|Arrived at Pickup|Arrivé au point de collecte|وصلت إلى الاستلام
gd_start_ride|Start Ride|Démarrer la course|ابدأ الرحلة
gd_complete_ride|Complete Ride|Terminer la course|أنهِ الرحلة
gd_cancel_ride|Cancel Ride|Annuler la course|إلغاء الرحلة
gd_complete_confirm_title|Complete this ride?|Terminer cette course ?|إنهاء هذه الرحلة؟
gd_complete_confirm_body|Make sure you collected %1$s in cash from the passenger.|Assurez-vous d'avoir encaissé %1$s en espèces.|تأكد من تحصيل %1$s نقدًا من الراكب.
gd_not_yet|Not yet|Pas encore|ليس بعد
gd_cancel_confirm_title|Cancel this ride?|Annuler cette course ?|إلغاء هذه الرحلة؟
gd_cancel_confirm_body|The passenger will be notified.|Le passager sera notifié.|سيتم إشعار الراكب.
gd_keep_ride|Keep ride|Garder la course|إبقاء الرحلة
gd_ride_completed|Ride Completed|Course terminée|اكتملت الرحلة
gd_ride_cancelled|Ride Cancelled|Course annulée|أُلغيت الرحلة
gd_ride_summary|Ride Summary|Résumé de la course|ملخص الرحلة
gd_collect_cash|Collect Cash from Passenger|Encaisser auprès du passager|حصّل النقد من الراكب
gd_agreed_fare|Agreed fare|Tarif convenu|السعر المتفق
gd_gross_cash|Gross Cash Collected|Espèces encaissées|النقد المحصّل
gd_weekly_commission_pct|Weekly Commission (%1$d%%)|Commission hebdomadaire (%1$d%%)|العمولة الأسبوعية (%1$d%%)
gd_net_earnings|Your Net Earnings|Vos gains nets|صافي أرباحك
gd_rate_passenger|Rate %1$s|Noter %1$s|قيّم %1$s
gd_tap_stars|Tap stars to submit|Touchez les étoiles pour envoyer|اضغط النجوم للإرسال
gd_rating_thanks|Thanks for your rating|Merci pour votre note|شكرًا على تقييمك
gd_back_home|Back to Driver Home|Retour à l'accueil|العودة إلى الرئيسية
gd_pickup_at|Pick up at|Collecte à|الاستلام من
gd_delivering_to|Delivering to Customer|Livraison au client|التوصيل إلى العميل
gd_verify_pin_title|Verify Delivery PIN|Vérifier le PIN de livraison|تحقق من رمز التسليم
gd_pin_only|PIN-Only Handover|Remise par PIN uniquement|التسليم برمز PIN فقط
gd_parcel_ref|Parcel #%1$s|Colis #%1$s|الطرد #%1$s
gd_order_ref|Order #%1$s|Commande #%1$s|الطلب #%1$s
gd_recipient|Recipient: %1$s|Destinataire : %1$s|المستلم: %1$s
gd_ask_pin|Ask the recipient for their 4-digit PIN|Demandez au destinataire son PIN à 4 chiffres|اطلب من المستلم رمز PIN المكوّن من 4 أرقام
gd_pin_backend_note|Delivery is confirmed only after the backend validates this PIN.|La livraison n'est confirmée qu'après validation du PIN par le serveur.|لا يتم تأكيد التسليم إلا بعد تحقق الخادم من الرمز.
gd_pin_wrong|Wrong PIN. Check with the recipient and try again.|PIN incorrect. Vérifiez avec le destinataire et réessayez.|رمز خاطئ. تحقق مع المستلم وحاول مجددًا.
gd_pin_locked|Too many wrong attempts. This delivery is locked — contact support.|Trop de tentatives erronées. Cette livraison est verrouillée, contactez le support.|محاولات خاطئة كثيرة. تم قفل هذا التسليم، تواصل مع الدعم.
gd_verify_pin|Verify PIN & Complete|Vérifier le PIN et terminer|تحقق وأكمل
gd_contact_support|Contact Driver Support|Contacter le support chauffeur|تواصل مع دعم السائقين
gd_delivery_done|Delivery completed|Livraison terminée|اكتمل التوصيل
gd_parcel_done|Parcel delivered|Colis livré|تم تسليم الطرد
gd_cash_handover|Hand the cash collected to the customer's order total as agreed.|Les espèces encaissées correspondent au total de la commande.|النقد المحصّل يطابق إجمالي الطلب.
gd_fee_credited|Your courier fee has been recorded.|Vos frais de livraison sont enregistrés.|تم تسجيل أجرة التوصيل.
gd_earnings_title|Earnings|Gains|الأرباح
gd_commission_pct|Commission: %1$d%%|Commission : %1$d%%|العمولة: %1$d%%
gd_daily|Daily|Jour|يومي
gd_monthly|Monthly|Mois|شهري
gd_period_today|Today|Aujourd'hui|اليوم
gd_period_week|This week|Cette semaine|هذا الأسبوع
gd_period_month|This month|Ce mois|هذا الشهر
gd_earnings_for|%1$s Earnings|Gains : %1$s|أرباح %1$s
gd_trips|Trips|Courses|الرحلات
gd_net_cash|Net Cash|Net|الصافي
gd_financial_summary|Financial Summary|Résumé financier|الملخص المالي
gd_gross_cash_collected|Cash Collected|Espèces encaissées|النقد المحصّل
gd_commission_due_label|Commission Due|Commission due|العمولة المستحقة
gd_earnings_empty|No earnings yet|Pas encore de gains|لا أرباح بعد
gd_earnings_empty_body|Completed trips for this period will show up here.|Les courses terminées de cette période apparaîtront ici.|ستظهر هنا الرحلات المكتملة لهذه الفترة.
gd_wallet_withdraw|Wallet & Withdraw|Portefeuille et retrait|المحفظة والسحب
gd_transactions|Transactions|Transactions|المعاملات
gd_commission_balance|Commission Balance|Solde de commission|رصيد العمولة
gd_wallet_title|Wallet|Portefeuille|المحفظة
gd_amount_dzd|Amount (DZD)|Montant (DA)|المبلغ (دج)
gd_amount_invalid|Enter a valid amount.|Saisissez un montant valide.|أدخل مبلغًا صحيحًا.
gd_withdraw_method|Withdrawal method|Mode de retrait|طريقة السحب
gd_wm_bank|Bank transfer|Virement bancaire|تحويل بنكي
gd_wm_ccp|CCP|CCP|بريد (CCP)
gd_wm_cash|Cash pickup|Retrait en espèces|استلام نقدي
gd_account_ref|Account reference|Référence du compte|مرجع الحساب
gd_account_ref_hint|RIB / CCP number|RIB / numéro CCP|رقم RIB / CCP
gd_request_withdrawal|Request withdrawal|Demander le retrait|اطلب السحب
gd_withdraw_ok|Withdrawal requested. We will process it shortly.|Retrait demandé. Nous le traiterons sous peu.|تم طلب السحب. سنعالجه قريبًا.
gd_withdraw_history|Withdrawals|Retraits|عمليات السحب
gd_withdraw_none|No withdrawals yet.|Aucun retrait pour le moment.|لا عمليات سحب بعد.
gd_ws_requested|Requested|Demandé|مطلوب
gd_ws_processing|Processing|En cours|قيد المعالجة
gd_ws_paid|Paid|Payé|مدفوع
gd_ws_rejected|Rejected|Refusé|مرفوض
gd_my_trips|My Trips|Mes courses|رحلاتي
gd_hist_all|All|Tout|الكل
gd_hist_rides|Rides|Courses|رحلات
gd_hist_deliveries|Deliveries|Livraisons|توصيل
gd_hist_parcels|Parcels|Colis|طرود
gd_hist_empty|No trips yet|Aucune course|لا رحلات بعد
gd_hist_empty_body|Your completed work will be listed here.|Votre activité terminée sera listée ici.|ستظهر هنا أعمالك المكتملة.
gd_hs_completed|Completed|Terminée|مكتملة
gd_hs_delivered|Delivered|Livrée|تم التسليم
gd_hs_cancelled|Cancelled|Annulée|ملغاة
gd_hs_failed|Failed|Échouée|فاشلة
gd_hs_active|In progress|En cours|جارية
gd_rate_pct|%1$d%% Rate|Taux %1$d%%|نسبة %1$d%%
gd_outstanding_commission|Outstanding Commission|Commission due|العمولة المستحقة
gd_due_on|Due %1$s|Échéance %1$s|الاستحقاق %1$s
gd_total_due|Total Due|Total dû|إجمالي المستحق
gd_paid_total|Total Paid|Total payé|إجمالي المدفوع
gd_cm_none|No commission due. You're all set.|Aucune commission due. Tout est en ordre.|لا عمولة مستحقة. كل شيء جاهز.
gd_cm_settled|Your last payment was verified. Thank you.|Votre dernier paiement a été vérifié. Merci.|تم التحقق من آخر دفعة. شكرًا لك.
gd_cm_due|Pay your weekly commission by %1$s to avoid a restriction on new requests.|Payez votre commission hebdomadaire avant %1$s pour éviter une restriction des demandes.|ادفع عمولتك الأسبوعية قبل %1$s لتجنّب تقييد الطلبات الجديدة.
gd_cm_pending|Payment of %1$s submitted — waiting for BUBU to verify.|Paiement de %1$s envoyé — en attente de vérification par BUBU.|تم إرسال دفعة %1$s — بانتظار تحقق BUBU.
gd_cm_rejected|Your payment was rejected: %1$s|Votre paiement a été refusé : %1$s|تم رفض دفعتك: %1$s
gd_cm_rejected_plain|Your last payment was rejected. Please pay again with a clear proof.|Votre dernier paiement a été refusé. Payez à nouveau avec une preuve lisible.|تم رفض آخر دفعة. ادفع مجددًا مع إثبات واضح.
gd_cm_overdue|Commission overdue (%1$s). New requests are paused until you settle.|Commission en retard (%1$s). Les nouvelles demandes sont suspendues jusqu'au règlement.|العمولة متأخرة (%1$s). الطلبات الجديدة متوقفة حتى تسدّد.
gd_recent_settlements|Recent Settlements|Règlements récents|التسويات الأخيرة
gd_no_settlements|No payments yet.|Aucun paiement pour le moment.|لا دفعات بعد.
gd_pay_commission_amount|Pay Commission • %1$s|Payer la commission • %1$s|ادفع العمولة • %1$s
gd_pay_verified|Verified|Vérifié|تم التحقق
gd_pay_pending|Pending|En attente|قيد المراجعة
gd_pay_rejected|Rejected|Refusé|مرفوض
gd_pm_baridimob_t|BaridiMob|BaridiMob|بريدي موب
gd_pm_baridimob_s|RIP transfer & receipt upload|Virement RIP et reçu|تحويل RIP ورفع الإيصال
gd_pm_chargily_t|Chargily|Chargily|شارجيلي
gd_pm_chargily_s|Edahabia / CIB instant e-payment|Paiement en ligne Edahabia / CIB|دفع إلكتروني فوري إيداهبيا / CIB
gd_pm_flexy_t|Flexy Agents|Agents Flexy|وكلاء فليكسي
gd_pm_flexy_s|Authorized local agent deposit|Dépôt chez un agent agréé|إيداع لدى وكيل معتمد
gd_overdue_title|Weekly Commission Overdue|Commission hebdomadaire en retard|العمولة الأسبوعية متأخرة
gd_overdue_body|New ride and delivery requests are paused until your outstanding balance is settled.|Les nouvelles demandes de course et de livraison sont suspendues jusqu'au règlement de votre solde.|الطلبات الجديدة متوقفة حتى تسديد رصيدك المستحق.
gd_outstanding_balance|Outstanding Balance|Solde dû|الرصيد المستحق
gd_account_restricted|Account Restricted|Compte restreint|الحساب مقيّد
gd_overdue_hint|Deadline passed: %1$s. Settle via BaridiMob, Chargily, or an authorized Flexy agent to restore online status.|Échéance dépassée : %1$s. Réglez via BaridiMob, Chargily ou un agent Flexy agréé pour revenir en ligne.|انتهى الموعد: %1$s. سدّد عبر بريدي موب أو شارجيلي أو وكيل فليكسي معتمد لاستعادة العمل.
gd_settle_now|Settle Balance Now|Régler le solde maintenant|سدّد الرصيد الآن
gd_view_history|View Settlement History|Voir l'historique des règlements|عرض سجل التسويات
gd_pay_commission|Pay Commission|Payer la commission|دفع العمولة
gd_amount_to_settle|Amount to Settle|Montant à régler|المبلغ المطلوب
gd_select_method|Select Approved Method|Choisissez un mode agréé|اختر طريقة معتمدة
gd_no_methods|No payment method is available right now.|Aucun mode de paiement disponible pour le moment.|لا توجد طريقة دفع متاحة حاليًا.
gd_method_unavailable|Currently unavailable|Indisponible pour le moment|غير متاحة حاليًا
gd_view_instructions|View Payment Instructions|Voir les instructions de paiement|عرض تعليمات الدفع
gd_payment_instructions|Payment Instructions|Instructions de paiement|تعليمات الدفع
gd_instr_baridimob|Send the amount by BaridiMob to the RIP below, then upload the receipt.|Envoyez le montant par BaridiMob au RIP ci-dessous, puis téléversez le reçu.|أرسل المبلغ عبر بريدي موب إلى RIP أدناه ثم ارفع الإيصال.
gd_instr_chargily|Pay online with Edahabia or CIB, then add the reference or a screenshot.|Payez en ligne avec Edahabia ou CIB, puis ajoutez la référence ou une capture.|ادفع إلكترونيًا بإيداهبيا أو CIB ثم أضف المرجع أو لقطة شاشة.
gd_instr_flexy|Deposit the amount with an authorized Flexy agent and upload the receipt.|Déposez le montant chez un agent Flexy agréé et téléversez le reçu.|أودع المبلغ لدى وكيل فليكسي معتمد وارفع الإيصال.
gd_rip_label|RIP|RIP|RIP
gd_account_label|Account number|Numéro de compte|رقم الحساب
gd_holder_label|Account holder|Titulaire du compte|صاحب الحساب
gd_amount_max|The amount cannot exceed %1$s.|Le montant ne peut pas dépasser %1$s.|لا يمكن أن يتجاوز المبلغ %1$s.
gd_reference|Reference|Référence|المرجع
gd_reference_hint|Transfer or receipt number|Numéro de virement ou de reçu|رقم التحويل أو الإيصال
gd_proof_label|Proof of payment|Preuve de paiement|إثبات الدفع
gd_attach_proof|Attach receipt|Joindre le reçu|إرفاق الإيصال
gd_proof_attached|Receipt attached|Reçu joint|تم إرفاق الإيصال
gd_proof_required|A receipt is required for this method.|Un reçu est requis pour ce mode.|الإيصال مطلوب لهذه الطريقة.
gd_submit_payment|Submit payment|Envoyer le paiement|أرسل الدفعة
gd_pay_pending_title|Payment submitted|Paiement envoyé|تم إرسال الدفعة
gd_pay_pending_body|BUBU is verifying your payment. This usually takes a short while.|BUBU vérifie votre paiement. Cela prend généralement peu de temps.|تقوم BUBU بالتحقق من دفعتك. يستغرق ذلك عادةً وقتًا قصيرًا.
gd_pay_confirmed_title|Payment verified|Paiement vérifié|تم التحقق من الدفعة
gd_pay_confirmed_body|Thank you. Your balance was updated.|Merci. Votre solde a été mis à jour.|شكرًا لك. تم تحديث رصيدك.
gd_pay_rejected_title|Payment rejected|Paiement refusé|تم رفض الدفعة
gd_pay_rejected_body|Please pay again and attach a clear receipt.|Veuillez payer à nouveau et joindre un reçu lisible.|يرجى الدفع مجددًا وإرفاق إيصال واضح.
gd_method|Method|Mode|الطريقة
gd_settlement_history|Settlement History|Historique des règlements|سجل التسويات
gd_payments|Payments|Paiements|الدفعات
gd_weeks|Weeks|Semaines|الأسابيع
gd_no_weeks|No weekly settlements yet.|Aucun règlement hebdomadaire.|لا تسويات أسبوعية بعد.
gd_due_outstanding|Due %1$s • Outstanding %2$s|Dû %1$s • Restant %2$s|المستحق %1$s • المتبقي %2$s
gd_wk_due|Due|À payer|مستحق
gd_wk_overdue|Overdue|En retard|متأخر
gd_wk_paid|Paid|Payé|مدفوع
gd_wk_partial|Partly paid|Payé en partie|مدفوع جزئيًا
gd_wk_waived|Waived|Annulé|معفى
gd_welcome_title|Drive with BUBU|Conduisez avec BUBU|اعمل مع بوبو
gd_welcome_body|Choose how you want to earn. You can complete your documents next.|Choisissez comment gagner de l'argent. Vous complèterez vos documents ensuite.|اختر طريقة عملك. ستكمل مستنداتك بعد ذلك.
gd_role_ride|Ride & delivery driver|Chauffeur course et livraison|سائق رحلات وتوصيل
gd_role_ride_sub|Car rides, parcels and deliveries|Courses, colis et livraisons|رحلات بالسيارة وطرود وتوصيل
gd_role_courier|Courier|Livreur|موصّل
gd_role_courier_sub|Motorcycle parcels and food|Colis et repas à moto|طرود وطعام بالدراجة
gd_vehicle_info|Vehicle Information|Informations du véhicule|معلومات المركبة
gd_moto_info|Motorcycle Information|Informations de la moto|معلومات الدراجة
gd_update_vehicle|Update Vehicle Info|Mettre à jour le véhicule|تحديث معلومات المركبة
gd_vehicle_car|Car|Voiture|سيارة
gd_vehicle_moto|Motorcycle|Moto|دراجة نارية
gd_licence|Driving licence number|Numéro du permis|رقم رخصة السياقة
gd_licence_moto|Motorcycle licence number|Numéro du permis moto|رقم رخصة الدراجة
gd_make|Make|Marque|الماركة
gd_model|Model|Modèle|الطراز
gd_moto_make|Motorcycle make|Marque de la moto|ماركة الدراجة
gd_moto_model|Motorcycle model|Modèle de la moto|طراز الدراجة
gd_year|Year|Année|السنة
gd_color|Color|Couleur|اللون
gd_plate|Plate number|Immatriculation|رقم اللوحة
gd_required|Required|Obligatoire|مطلوب
gd_doc_licence|Driver's License|Permis de conduire|رخصة السياقة
gd_doc_licence_body|Upload a clear photo of your valid driving license.|Téléversez une photo nette de votre permis valide.|ارفع صورة واضحة لرخصة السياقة السارية.
gd_doc_hint|JPG or PNG, max 10 MB. Make sure all details are readable.|JPG ou PNG, 10 Mo max. Tous les détails doivent être lisibles.|JPG أو PNG بحد أقصى 10 ميغابايت. تأكد من وضوح التفاصيل.
gd_doc_upload|Upload photo|Téléverser la photo|ارفع الصورة
gd_doc_uploading|Uploading…|Téléversement…|جارٍ الرفع…
gd_doc_uploaded|Uploaded — waiting for review|Téléversé — en attente de vérification|تم الرفع — بانتظار المراجعة
gd_doc_approved|Approved|Approuvé|تمت الموافقة
gd_doc_rejected|Rejected — upload again|Refusé — téléversez à nouveau|مرفوض — ارفع مجددًا
gd_doc_error|Upload failed — try again|Échec du téléversement — réessayez|فشل الرفع — حاول مجددًا
gd_take_photo|Take photo|Prendre une photo|التقاط صورة
gd_choose_file|Choose file|Choisir un fichier|اختر ملفًا
gd_doc_st_approved|Approved|Approuvé|موافق عليه
gd_doc_st_rejected|Rejected|Refusé|مرفوض
gd_doc_st_review|In Review|En vérification|قيد المراجعة
gd_doc_st_missing|Missing|Manquant|ناقص
gd_ver_docs|Complete your documents|Complétez vos documents|أكمل مستنداتك
gd_ver_docs_body|Upload every required document, then submit for review.|Téléversez chaque document requis puis envoyez pour vérification.|ارفع كل المستندات المطلوبة ثم أرسلها للمراجعة.
gd_ver_review|Verification Under Review|Vérification en cours|التحقق قيد المراجعة
gd_ver_review_body|Our team is manually reviewing your documents. You will receive a notification once approved.|Notre équipe vérifie vos documents manuellement. Vous serez notifié après approbation.|يراجع فريقنا مستنداتك يدويًا. سيصلك إشعار عند الموافقة.
gd_ver_approved|You're verified|Vous êtes vérifié|تم التحقق منك
gd_ver_approved_body|Your documents were approved. You can go online now.|Vos documents sont approuvés. Vous pouvez passer en ligne.|تمت الموافقة على مستنداتك. يمكنك بدء العمل الآن.
gd_ver_rejected|Verification rejected|Vérification refusée|تم رفض التحقق
gd_ver_rejected_body|Some documents need to be uploaded again.|Certains documents doivent être téléversés à nouveau.|يجب إعادة رفع بعض المستندات.
gd_start_driving|Start driving|Commencer à conduire|ابدأ القيادة
gd_refresh_status|Refresh Status|Actualiser le statut|تحديث الحالة
gd_submit_review|Submit for review|Envoyer pour vérification|إرسال للمراجعة
gd_driver_documents|Driver Documents|Documents du chauffeur|مستندات السائق
gd_vehicle_details|Vehicle Details|Détails du véhicule|تفاصيل المركبة
gd_no_vehicle|No vehicle added yet|Aucun véhicule ajouté|لم تتم إضافة مركبة
gd_commission_settlements|Commission & Settlements|Commission et règlements|العمولة والتسويات
gd_commission_methods|BaridiMob, Chargily & Flexy|BaridiMob, Chargily et Flexy|بريدي موب وشارجيلي وفليكسي
gd_language_support|Language & Support|Langue et support|اللغة والدعم
gd_account_security|Account Security|Sécurité du compte|أمان الحساب
gd_settings|Settings|Paramètres|الإعدادات
gd_sign_out|Sign Out|Se déconnecter|تسجيل الخروج
gd_sign_out_q|Sign out?|Se déconnecter ?|تسجيل الخروج؟
gd_sign_out_body|You will need to verify your phone number to sign in again.|Vous devrez vérifier votre numéro pour vous reconnecter.|ستحتاج إلى التحقق من رقم هاتفك لتسجيل الدخول مجددًا.
gd_trips_count|(%1$d trips)|(%1$d courses)|(%1$d رحلة)
gd_vehicle_docs|Vehicle Documents|Documents du véhicule|مستندات المركبة
gd_service_modes|Active Service Modes|Services actifs|أنماط الخدمة
gd_mode_car_rides|Car Rides|Courses en voiture|رحلات بالسيارة
gd_mode_pin_parcels|PIN Parcels|Colis avec PIN|طرود برمز PIN
gd_mode_moto_food|Moto Food (Scooter Only)|Repas à moto (scooter uniquement)|طعام بالدراجة (سكوتر فقط)
gd_app_language|Driver App Language|Langue de l'application|لغة تطبيق السائق
gd_topic_commission|Weekly Commission & BaridiMob|Commission hebdomadaire et BaridiMob|العمولة الأسبوعية وبريدي موب
gd_topic_pin|Parcel PIN Handover Issue|Problème de remise de colis par PIN|مشكلة تسليم الطرد برمز PIN
gd_topic_docs|Renewing Carte Grise or Insurance|Renouveler carte grise ou assurance|تجديد البطاقة الرمادية أو التأمين
gd_chat_support|Chat with Driver Support|Discuter avec le support|محادثة دعم السائقين
gd_my_tickets|My support tickets|Mes tickets de support|تذاكر الدعم الخاصة بي
gd_sec_login|Sign-in phone number|Numéro de connexion|رقم الدخول
gd_sec_login_body|You sign in with a one-time code sent to this number. BUBU never asks for your code.|Vous vous connectez avec un code à usage unique envoyé à ce numéro. BUBU ne demande jamais votre code.|تدخل برمز لمرة واحدة يُرسل إلى هذا الرقم. لا تطلب BUBU رمزك أبدًا.
gd_privacy|Privacy & Terms|Confidentialité et conditions|الخصوصية والشروط
gd_delete_account|Delete account|Supprimer le compte|حذف الحساب
gd_delete_account_sub|Opens settings|Ouvre les paramètres|يفتح الإعدادات
gd_doc_title_licence|Driver's License|Permis de conduire|رخصة السياقة
gd_doc_title_licence_moto|Motorcycle License|Permis moto|رخصة الدراجة
gd_doc_title_registration|Carte Grise|Carte grise|البطاقة الرمادية
gd_doc_title_registration_moto|Motorcycle Registration|Carte grise de la moto|بطاقة تسجيل الدراجة
gd_doc_title_insurance|Vehicle Insurance|Assurance du véhicule|تأمين المركبة
gd_doc_title_id|National ID|Carte d'identité|بطاقة الهوية
gd_doc_title_photo|Profile Photo|Photo de profil|الصورة الشخصية
gd_doc_body_registration|Upload a clear photo of the vehicle registration (carte grise).|Téléversez une photo nette de la carte grise.|ارفع صورة واضحة للبطاقة الرمادية.
gd_doc_body_registration_moto|Upload a clear photo of the motorcycle registration.|Téléversez une photo nette de la carte grise de la moto.|ارفع صورة واضحة لبطاقة تسجيل الدراجة.
gd_doc_body_licence_moto|Upload a clear photo of your valid motorcycle licence.|Téléversez une photo nette de votre permis moto valide.|ارفع صورة واضحة لرخصة الدراجة السارية.
gd_doc_body_insurance|Upload your valid vehicle insurance certificate.|Téléversez votre attestation d'assurance valide.|ارفع شهادة التأمين السارية.
gd_doc_body_id|Upload a clear photo of your national ID card.|Téléversez une photo nette de votre carte d'identité.|ارفع صورة واضحة لبطاقة الهوية.
gd_doc_body_photo|Upload a clear photo of your face.|Téléversez une photo nette de votre visage.|ارفع صورة واضحة لوجهك.
gd_step_of|Step %1$d of %2$d|Étape %1$d sur %2$d|الخطوة %1$d من %2$d
gd_active_job_banner|You have a job in progress.|Vous avez une mission en cours.|لديك مهمة جارية.
gd_resume|Resume|Reprendre|متابعة
gd_counter_closed|Closed|Clôturée|أُغلق العرض
gd_counter_closed_body|The passenger chose another driver for this ride.|Le passager a choisi un autre chauffeur pour cette course.|اختار الراكب سائقًا آخر لهذه الرحلة.
gd_mark_picked_up|Mark as picked up|Marquer comme collecté|تأكيد الاستلام
gd_mark_in_transit|Start delivery|Démarrer la livraison|ابدأ التوصيل
gd_mark_preparing|Order is being prepared|Commande en préparation|الطلب قيد التحضير
gd_mark_ready|Order is ready|Commande prête|الطلب جاهز
gd_mark_out_for_delivery|Out for delivery|En cours de livraison|في الطريق للتسليم
gd_mark_assigned|Confirm assignment|Confirmer l'affectation|تأكيد التكليف
gd_enter_pin|Enter delivery PIN|Saisir le PIN de livraison|أدخل رمز التسليم
gd_st_created|Created|Créée|تم الإنشاء
gd_st_assigned|Assigned|Affectée|تم التكليف
gd_st_confirmed|Confirmed|Confirmée|مؤكد
gd_st_preparing|Preparing|En préparation|قيد التحضير
gd_st_ready|Ready|Prête|جاهز
gd_st_picked_up|Picked Up|Collectée|تم الاستلام
gd_st_in_transit|In transit|En transit|في الطريق
gd_st_out_for_delivery|Out for delivery|En livraison|خرج للتسليم
gd_st_matched|Matched|Affectée|تم الإسناد
gd_no_active_trip|No active trip|Aucune course active|لا توجد رحلة نشطة
gd_no_active_trip_body|Accepted rides appear here.|Les courses acceptées apparaissent ici.|تظهر هنا الرحلات المقبولة.
gd_no_active_job|No active delivery|Aucune livraison active|لا يوجد توصيل نشط
gd_proof_pick_failed|Could not read this file.|Impossible de lire ce fichier.|تعذّرت قراءة هذا الملف.
gd_pay_no_settlement|No unpaid week to settle right now.|Aucune semaine impayée à régler.|لا يوجد أسبوع غير مدفوع للتسديد حاليًا.
gd_kind_ride|Ride|Course|رحلة
gd_kind_parcel|Parcel|Colis|طرد
gd_kind_goods|Delivery|Livraison|توصيل
gd_kind_food|Food|Repas|طعام
gd_ride_fare_error|Could not complete. Check your connection and try again.|Impossible de terminer. Vérifiez votre connexion et réessayez.|تعذّر الإكمال. تحقق من الاتصال وحاول مجددًا.
gd_doc_back_note|One photo per document is supported.|Une photo par document est prise en charge.|يُدعم رفع صورة واحدة لكل مستند.
gd_counter_waiting_confirm|Waiting for passenger to confirm|En attente de la confirmation du passager|بانتظار تأكيد الراكب
gd_counter_waiting_confirm_body|You agreed to the price. The ride is not confirmed until the passenger chooses you.|Vous avez accepté le prix. La course n'est confirmée que lorsque le passager vous choisit.|وافقت على السعر. لا تُؤكَّد الرحلة حتى يختارك الراكب.
gd_counter_ride_cancelled|Request cancelled|Demande annulée|أُلغي الطلب
gd_counter_ride_cancelled_body|The passenger cancelled this ride.|Le passager a annulé cette course.|ألغى الراكب هذه الرحلة.
gd_passenger_countered|Passenger countered|Le passager a contre-proposé|الراكب قدّم عرضًا مضادًا
gd_nego_badge_pending|Waiting for passenger|En attente du passager|بانتظار الراكب
gd_nego_badge_countered|Passenger countered|Contre-offre reçue|عرض مضاد من الراكب
gd_nego_badge_confirm|Awaiting confirmation|En attente de confirmation|بانتظار التأكيد
gd_ev_you_offered|You offered %1$s|Vous avez proposé %1$s|عرضتَ %1$s
gd_ev_passenger_countered|Passenger countered %1$s|Le passager a proposé %1$s|الراكب اقترح %1$s
gd_ev_you_countered|You countered %1$s|Vous avez proposé %1$s|اقترحتَ %1$s
gd_ev_you_agreed|You agreed to %1$s|Vous avez accepté %1$s|وافقتَ على %1$s
gd_ev_chosen|Passenger chose you at %1$s|Le passager vous a choisi à %1$s|اختارك الراكب بسعر %1$s
gd_ev_rejected_you|You declined|Vous avez refusé|رفضتَ
gd_ev_rejected_passenger|Passenger declined|Le passager a refusé|رفض الراكب
gd_ev_expired|Offer expired|Offre expirée|انتهى العرض
gd_ev_closed|Closed|Clôturée|أُغلق
gd_req_unknown_place|Unknown place|Lieu inconnu|مكان غير معروف
"""
LANGS = {'': 1, '-fr': 2, '-ar': 3}
rows = []
for ln in T.strip().splitlines():
    p = ln.split('|')
    assert len(p) == 4, ln
    rows.append(p)
def esc(s):
    s = s.replace('&', '&amp;').replace('<', '&lt;').replace("'", "\\'")
    return s
base = os.path.join(os.path.dirname(__file__), '..', '..', 'android', 'app', 'src', 'main', 'res')
for suf, idx in LANGS.items():
    d = os.path.join(base, 'values' + suf); os.makedirs(d, exist_ok=True)
    out = ['<?xml version="1.0" encoding="utf-8"?>', '<!-- GENERATED by design/tools/gen_driver_strings.py - do not edit by hand -->', '<resources>']
    for r in rows:
        v = esc(r[idx]).replace('%%', '%%')
        out.append(f'    <string name="{r[0]}">{v}</string>')
    out.append('</resources>')
    open(os.path.join(d, 'glass_driver_strings.xml'), 'w', encoding='utf-8').write('\n'.join(out) + '\n')
print(len(rows), 'strings')
