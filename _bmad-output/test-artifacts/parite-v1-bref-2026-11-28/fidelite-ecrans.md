# Fidélité écran par écran — Keevo V1 → app Bref

Audit en lecture seule du 29/11/2026. Référence : Keevo V1 `origin2/release/2.0.x:keevo/app/lib` (≈ 65 écrans, 21 dossiers de fonctionnalités, plus les feuilles et dialogues). App Bref : `/var/tmp/keevo-e2e/bref-parite`, branche `feat/parite-keevo-v1`, HEAD `0992002`. Backend : `keevo/backend`, branche `refonte/modulaire`. Base consultée en SELECT seulement : `keevo_e2e`, schéma `kv_6s0qob`.

Cet audit complète `RAPPORT.md` et les lots A–D, qui vérifiaient les fonctions. Ici, on vérifie **la présentation** : chaque champ, libellé et format, chaque lien liste → détail, et les valeurs techniques (codes, identifiants, anglais, JSON, XAF).

Verdicts : IDENTIQUE/MIEUX · MANQUE · TECHNIQUE · FAUX. Priorités : **bloquant** · **gênant** · **mineur**.

## 1. Synthèse

| Domaine | Écrans V1 comparés | IDENTIQUE/MIEUX | non OK | bloquant | gênant | mineur |
|---|---|---|---|---|---|---|
| Journal d'audit (« qui a fait quoi ») | 2 | 0 | 2 | 0 | 5 | 2 |
| Caisse et contacts | 18 | 11 | 7 | 0 | 2 | 10 |
| Stock, catalogue, inventaire, transferts | 23 | 11 | 12 | 0 | 2 | 9 |
| Pilotage (accueil, boutiques, rentabilité, rapports, exports, notifications, réglages) | 22 | 13 | 9 | 0 | 8 | 4 |
| Compte, équipe, synchronisation, erreurs | 26 (+2 écrans propres à Bref) | 17 | 9 | 1 | 2 | 6 |
| **Total** | **91** | **52** | **39** | **1** | **19** | **31** |

Les colonnes de priorité comptent les **points** (51 sections ci-dessous), pas les écrans : un même écran peut porter plusieurs points.

**Ce qui va bien**
- Tous les liens liste → détail de V1 existent dans Bref : vente, vente à valider, facture, produit, mouvement, transfert, inventaire, rapport d'écarts, client, fournisseur, employé et son activité, notification, entrée de l'historique des rapports, entrée d'audit, export, opération bloquée, conflit, appareil, clôture.
- Les 106 actions d'audit, les 26 types d'objet et les 232 codes d'erreur serveur ont un libellé français.
- Les statuts de vente, de facture, de transfert et d'inventaire, les modes de paiement, les types de mouvement, les types d'opération de synchro, les conflits, les forfaits et les modules sont traduits.

**Ce qui ne va pas**
- **Journal d'audit.** Il n'affiche plus de code brut, mais il a perdu beaucoup par rapport au détail de V1 :
  - la phrase « Awa a vendu Huile Mayor 1L » ;
  - les rubriques Rôle, Appareil et Source ;
  - le verbe du mouvement de stock dans la liste ;
  - « Voir la vente » dès que la vente n'est pas sur le téléphone.
  Quelques clés sortent aussi en anglais ou brutes : `cash`, `mobile_money`, « Due date », « Kind : Bundle ».
- **Opérations bloquées, seul bloquant.** Le contenu de l'opération et le motif sont perdus, et un motif peut s'afficher en anglais.

**Points communs à plusieurs domaines**
- La clôture du jour (C-10 = PIL-07) et la devise « XAF » / « F » (PIL-02, C-10, S-VT, Caisse VT) sont relevées dans plusieurs domaines : à traiter **une seule fois**.
- `fallbackLng: 'en'` : toute clé i18n absente du français s'affiche en anglais (voir Valeurs techniques).

## 2. Tableau écran par écran

### 2.1 Journal d'audit
| V1 fichier | Bref route/fichier | verdict | priorité |
|---|---|---|---|
| `features/audit/presentation/page/audit_log_page.dart` (Historique des actions) | `app/audit/index.tsx` → `features/governance/screens/audit-screen.tsx` | MANQUE (phrase « qui a fait quoi », regroupement par jour, type de mouvement de stock dans la liste) | gênant |
| `features/audit/presentation/page/audit_entry_detail_page.dart` (Détail de l'action) | `app/audit/[id].tsx` → `features/governance/screens/audit-detail-screen.tsx` | MANQUE (Rôle, Appareil, Source, phrase) + TECHNIQUE (quelques clés et valeurs) | gênant |

### 2.2 Caisse et contacts
| V1 fichier | Bref route/fichier | verdict | priorité |
|---|---|---|---|
| `pos/page/pos_page.dart` (catalogue, recherche, catégories, « Créer '…' à la volée ») | `app/pos/index.tsx` → `features/pos/screens/pos-screen.tsx` (étape produits) | IDENTIQUE/MIEUX | — |
| `pos/page/pos_placeholder_page.dart` + état vide de `pos_page.dart:616-637` | `pos-screen.tsx:646-676` | MANQUE + FAUX (C-7) | mineur |
| `pos/widget/product_card.dart` (« Rupture », « N en stock ») | `pos-screen.tsx:805-825` | IDENTIQUE | — |
| `pos/widget/pos_speed_dial.dart` (Clôturer / Produit) | Accueil `dashboard-screen.tsx:487-495` + Modules › Clôture `use-module-items.ts:168-176` | IDENTIQUE (le vendeur y a accès) | — |
| `pos/widget/cart_pill.dart` | `pos-screen.tsx:738` (barre panier) | IDENTIQUE | — |
| `pos/widget/cart_bottom_sheet.dart` (lignes, prix négocié « modifié », stock initial d'un brouillon) | `pos-screen.tsx:406-440, 556-577, 744-790` | IDENTIQUE | — |
| `pos/widget/discount_sheet.dart` (% ou montant, « Supprimer la réduction ») | `pos-screen.tsx:476-506, 547-548` | IDENTIQUE | — |
| `pos/page/checkout_page.dart` (mode, montant reçu, monnaie, réf. MoMo, client) | `pos-screen.tsx:442-553` | IDENTIQUE | — |
| `pos/page/sale_success_page.dart` | `pos-screen.tsx:370-395` | MIEUX | — |
| `pos/page/sales_history_page.dart` (+ carte `_SaleHistoryCard`) | `app/(tabs)/invoices.tsx` → `features/invoice/screens/invoices-screen.tsx`, `components/invoice-card.tsx` | MANQUE (C-6) | mineur |
| `pos/page/sale_detail_page.dart` | `app/invoice/[id]/index.tsx` → `features/invoice/screens/invoice-detail-screen.tsx` | FAUX (C-1, C-2, C-4), MANQUE (C-3, C-5), TECHNIQUE (C-8) | gênant |
| `pos/page/pending_sales_page.dart` | Ventes › filtre « À valider » (`card-labels.ts:63-73`) | IDENTIQUE (filtre au lieu d'une page) | — |
| `pos/page/pending_sale_detail_page.dart` (valider / annuler) | `invoice-detail-screen.tsx:216-221, 432-452, 609-611, 686-693` | IDENTIQUE, sauf C-9 | mineur |
| `pos/widget/day_summary_bottom_sheet.dart` + `day_close_success_overlay.dart` | `app/day-closure/index.tsx` → `features/governance/screens/day-closure-screen.tsx` | IDENTIQUE/MIEUX, sauf C-10 | mineur |
| `contact/page/client_list_page.dart` | `app/customer/index.tsx` → `features/customer/screens/customer-list-screen.tsx` | MIEUX, sauf C-11 | mineur |
| `contact/page/client_form_page.dart` (ouvert aussi au toucher d'une ligne) | `customer-edit-screen.tsx` + fiche `customer-detail-screen.tsx` (nouvelle) | MIEUX | — |
| `contact/page/supplier_list_page.dart` | `app/suppliers/index.tsx` → `features/supplier/screens/suppliers-screen.tsx` + fiche `supplier-detail-screen.tsx` | IDENTIQUE/MIEUX, sauf C-11 | mineur |
| `contact/page/supplier_form_page.dart` (+ choix des produits) | `supplier-form-screen.tsx` + `components/product-picker.tsx` | MANQUE (C-12) | mineur |


Liens liste → détail vérifiés :
- vente → détail (`invoices-screen` → `/invoice/[id]`) : OK ;
- vente à valider → détail avec Valider / Annuler : OK ;
- client → fiche, puis achats → vente : OK ;
- fournisseur → fiche, puis produit → `/product/[id]` : OK ;
- clôture : écran du jour, plus l'ouverture depuis la notification (`deep-link.ts:221`) : OK.

### 2.3 Stock, catalogue, inventaire, transferts
| V1 fichier | Bref route/fichier | verdict | priorité |
|---|---|---|---|
| catalog/page/catalog_page.dart (onglets Actifs/Archivés/Rupture/Stock bas, brouillons, recherche, menu Importer/Modèle/Catégories) | `app/(tabs)/products.tsx`, `app/product/index.tsx` → `features/product/screens/product-list-screen.tsx` | IDENTIQUE/MIEUX (compteurs par puce, tri, filtre par boutique) | — |
| catalog/widget/product_card.dart (REF, prix, stock, badges Jamais stocké/Archivé/Brouillon/Stock bas ; appui long : Valider, Modifier, Dispo cross-boutique, Archiver/Désarchiver) | ligne de `product-list-screen.tsx:296-330` + actions de `product-detail-screen.tsx:235-244` | IDENTIQUE (actions déplacées sur la fiche, ce qui est assumé) | — |
| catalog/widget/draft_validation_banner.dart | `product-list-screen.tsx:165-175` | IDENTIQUE | — |
| catalog/page/categories_page.dart | `app/categories` → `categories-screen.tsx` | MIEUX (nombre de produits, réactivation, catégories inactives) | — |
| catalog/page/csv_import_page.dart (choix du fichier, modèle, correspondance des colonnes, aperçu, rapport) | `app/product/import` → `product-import-screen.tsx` | TECHNIQUE (erreurs renvoyées par le serveur : nom de colonne brut) | mineur |
| catalog/page/product_form_page.dart + widget/pricing_calculator_widget.dart | `app/product/form` → `product-form-screen.tsx` | MANQUE (ligne « Coût total », alerte « vous vendez à perte » en toutes lettres) | mineur |
| catalog/page/stock_history_page.dart | `app/product/[id]/history.tsx` → `stock-movements-screen.tsx` (avec `productId`) | MANQUE (période libre, « avant → après ») | mineur |
| catalog/widget/stock_level_widget.dart (stock par boutique, seuil, badge Stock bas, raccourcis) | `product-detail-screen.tsx:363-436` | IDENTIQUE (le badge « Stock bas » par boutique n'est rendu que par une couleur) | — |
| catalog/widget/stock_entry_bottom_sheet.dart | `components/stock-modal.tsx` (mode `entry`) | IDENTIQUE | — |
| catalog/widget/stock_adjust_bottom_sheet.dart (raison obligatoire) | `components/stock-modal.tsx` (mode `adjust`, note obligatoire) | IDENTIQUE | — |
| catalog/widget/stock_threshold_bottom_sheet.dart | champ « Seuil d'alerte » de `product-detail-screen.tsx:407-421` | IDENTIQUE (l'aide « 0 = pas d'alerte » n'y est pas) | — |
| catalog/widget/cross_store_availability_bottom_sheet.dart | stock par boutique de la fiche + `stock-screen.tsx` `AvailabilityList` (l.485-545) | IDENTIQUE pour le propriétaire ; pour l'employé, écart assumé (décision du 10/11) | mineur |
| catalog/widget/create_draft_product_bottom_sheet.dart (vente avec produit inconnu) | fenêtre brouillon de `features/pos/screens/pos-screen.tsx:230-260` | MANQUE (les « Produit(s) existant(s) » ne sont pas proposés) | mineur |
| inventory/page/global_stock_overview_page.dart + store_stock_card + store_product_stock_tile | `app/stock` → `stock-screen.tsx` | MIEUX (valeur au prix d'achat, à racheter, recherche toutes boutiques, export, mouvements) | — |
| inventory/page/inventory_launch_page.dart + session_history_card + active_session_banner | `app/inventory` → `inventories-screen.tsx` | MANQUE (heure absente de l'historique) | mineur |
| inventory/widget/inventory_config_bottom_sheet.dart | `components/start-session-modal.tsx` + puces de boutique | IDENTIQUE | — |
| inventory/page/inventory_counting_page.dart + inventory_row | `app/inventory/[id]` → `inventory-session-screen.tsx` + `count-modal.tsx` | IDENTIQUE | — |
| inventory/widget/quick_add_product_sheet.dart | `components/quick-add-modal.tsx` (+ doublon « Compter l'existant ») | IDENTIQUE | — |
| inventory/page/inventory_gap_report_page.dart + gap_report_summary_header, gap_row_tile, concordant_collapse_section, apply_adjustments_button, inventory_validation_success_overlay | `app/inventory/[id]/report.tsx` → `inventory-report-screen.tsx` | FAUX (partage signé « Utilisateur ») + MANQUE (rapport détaillé, périmètre) | gênant |
| inventory/widget/product_detail_bottom_sheet.dart (détail d'une ligne d'écart) | — (lignes non cliquables) | MANQUE | mineur |
| inventory/page/transfer_history_page.dart | `app/transfers` → `features/transfer/screens/transfers-screen.tsx` | MANQUE (heure ; produit inconnu affiché « — ») | mineur |
| inventory/widget/transfer_form_bottom_sheet.dart | `features/transfer/components/new-transfer-modal.tsx` | IDENTIQUE (le message d'erreur « stock insuffisant » ne donne pas la quantité disponible) | mineur |
| audit/page/stock_movements_page.dart + widget/stock_history_widget.dart | `app/stock-movements` → `stock-movements-screen.tsx` + `components/movement-row.tsx` | MIEUX (produit, boutique, auteur, filtres) sauf la boutique d'en face d'un transfert | gênant |
| debug/category_debug_page.dart | — | sans objet (écran de débogage, pas à rapatrier) | — |
| (pas d'écran V1) | `app/purchases` = « Bientôt disponible » | sans objet (pas un écran V1) | — |

Totaux pour ce domaine (23 écrans V1 utiles) :
- verdicts : 11 IDENTIQUE/MIEUX, 9 MANQUE, 1 TECHNIQUE, 1 FAUX ; l'écart employé de la disponibilité entre boutiques est assumé ;
- priorités des points non OK : 0 bloquant, 2 gênants (rapport d'écarts, boutique d'en face d'un transfert), 9 mineurs.


### 2.4 Pilotage
| V1 fichier | Bref route/fichier | verdict | priorité |
|---|---|---|---|
| dashboard/page/dashboard_page.dart (propriétaire) | app/(tabs)/index.tsx → features/dashboard/screens/dashboard-screen.tsx + components/owner-overview.tsx | MANQUE (Top produits 7 j, Transactions du mois, Panier moyen, tendances mois) — PIL-01 | gênant |
| dashboard/page/dashboard_page.dart (employé) | dashboard-screen.tsx « Mes ventes du jour » | IDENTIQUE/MIEUX | — |
| dashboard/page/store_dashboard_page.dart | app/shop/[id]/index.tsx → features/shop/screens/shop-detail-screen.tsx | MANQUE + TECHNIQUE (« XAF », employés, moins vendus, graphique Jour/Semaine/Mois/Année, liens Rapports/Ventes de la boutique, seuil) — PIL-02, PIL-03 | gênant |
| profitability/page/product_profitability_list_page.dart | app/profitability/index.tsx → insights/screens/profitability-screen.tsx | IDENTIQUE (tri, période, boutique, ligne cliquable) ; badge « PERTE » remplacé par la couleur — PIL-12 | mineur |
| profitability/page/product_profitability_detail_page.dart | app/profitability/[productId].tsx → insights/screens/product-profitability-screen.tsx | IDENTIQUE (prix catalogue/achat/transport, unités, CA, coût, marge, min/max/moyen, 7 jours, meilleure boutique) | — |
| profitability/page/store_performance_page.dart | profitability-screen.tsx onglet Boutiques | IDENTIQUE (rang, CA, ventes, panier, écart, produit phare, critère) ; « Pas de comparaison possible » absent — PIL-12 | mineur |
| profitability/page/seller_leaderboard_page.dart | app/leaderboard/index.tsx → insights/screens/leaderboard-screen.tsx | IDENTIQUE (périodes, critère, rang, « Propriétaire », panier, partage employés) | — |
| reports/page/owner_reports_page.dart | Éclaté : app/reports, app/profitability, app/leaderboard, app/day-closure ; export pré-rempli présent (reports-screen.tsx, report-detail-screen.tsx) | IDENTIQUE (organisation différente) | — |
| reports/page/reports_page.dart (onglet Jour) | app/day-closure → governance/screens/day-closure-screen.tsx | MANQUE + TECHNIQUE (montants « F », bandeau ventes en attente non cliquable, top produit unique) — PIL-07 | gênant |
| reports/page/report_history_page.dart + widget/report_history_card.dart | app/reports/history/index.tsx → insights/screens/report-history-screen.tsx | IDENTIQUE/MIEUX (Tous/Journalier/Hebdo, boutique, employé, pastilles, CA, ventes, auteur, tirer pour rafraîchir, export) | — |
| reports/page/report_detail_page.dart | app/reports/history/[id].tsx → insights/screens/report-history-detail-screen.tsx | IDENTIQUE/MIEUX (infos d'envoi, texte intégral copiable, renvoi WhatsApp) | — |
| export/page/export_page.dart | app/exports/index.tsx → insights/screens/exports-screen.tsx | IDENTIQUE (jeux + « Tout », CSV gratuit, Excel/PDF + modèle, période dont Aujourd'hui/plage, boutique, critères, hors ligne) | — |
| export/page/local_export_page.dart | exports-screen.tsx bloc hors ligne + insights/utils/local-csv.ts | MANQUE (5 jeux au lieu de 16, un seul à la fois, pas de filtres boutique/période ni de compte de lignes) — PIL-05 | gênant |
| export/page/my_exports_page.dart | exports-screen.tsx section « Récents » | MANQUE (heure de création/expiration, période, boutique, lignes, taille) — PIL-04 | gênant |
| notifications/page/notifications_page.dart + widget/notification_card.dart | app/notification → notification/screens/notification-screen.tsx + utils/deep-link.ts | IDENTIQUE/MIEUX (tous les types du serveur routés, suppression, annonces) ; FAUX sur 2 liens groupés et icônes — PIL-06, PIL-09 | gênant / mineur |
| settings/page/settings_page.dart | app/(tabs)/modules.tsx + app/settings/index.tsx + profile-screen.tsx | IDENTIQUE (entrées réparties dans Modules/Profil) | — |
| settings/page/account_page.dart | app/profile, app/profile/edit, app/profile/password, suppression dans settings-screen.tsx | IDENTIQUE | — |
| settings/page/report_preferences_page.dart | app/advanced-reports + app/alerts (insights/screens/advanced-reports-screen.tsx, alerts-screen.tsx) | IDENTIQUE (fin de journée, hebdo + jour + heure, inventaire, canaux WhatsApp/App, alertes PUSH/WhatsApp/Les deux, tendances, rapport test, aperçu hebdo) | — |
| settings/page/subscription_page.dart | app/plan/current.tsx → user/screens/current-plan-screen.tsx | IDENTIQUE/MIEUX (forfait, dates, jauges boutiques/produits/membres) ; accroche vide — PIL-10 | mineur |
| settings/widget/plan_limit_bottom_sheet.dart | lib/plan-limit-alert.ts + shop-form-screen.tsx:159-181 | IDENTIQUE | — |
| stores/page/stores_list_page.dart + widget/store_card.dart | app/(tabs)/shops.tsx → shop/screens/shops-screen.tsx | IDENTIQUE (badge Entrepôt, actif/inactif) ; mot « Désactivée » remplacé par une pastille grise — PIL-12 | mineur |
| stores/widget/store_form_bottom_sheet.dart | app/shop/add, app/shop/[id]/edit → shop/screens/shop-form-screen.tsx | FAUX (adresse obligatoire alors qu'elle est facultative en V1) — PIL-08 | gênant |
| (réglages) Mes modules | app/settings/modules.tsx → dashboard/screens/my-modules-screen.tsx | TECHNIQUE mineur (« Accès IA externe (MCP) ») — PIL-11 | mineur |

Totaux pour ce domaine (22 lignes) : 13 IDENTIQUE/MIEUX ; 9 non conformes (MANQUE 5, FAUX 2, TECHNIQUE 2). En comptant les points détaillés plus bas (12) : gênant 7, mineur 5, aucun bloquant.


### 2.5 Compte, équipe, synchronisation, erreurs
| V1 fichier | Bref route/fichier | verdict | priorité |
|---|---|---|---|
| auth/…/auth_page.dart | app/auth/login/* (by-credentials, by-phone, owner, verify-otp), register/* | IDENTIQUE/MIEUX (OTP, Google/Apple, messages serveur FR) | — |
| auth/…/forgot_password_page.dart | app/auth/login/forgot-password → features/authentication/screens/forgot-password-screen.tsx (étape 1) | IDENTIQUE | — |
| auth/…/reset_password_page.dart | même écran (étape 2 : code 6 chiffres, nouveau + confirmation, 8 car. dont 1 chiffre) | IDENTIQUE | — |
| auth/…/password_change_page.dart (mot de passe temporaire) | app/auth/login/change-password → change-password-screen.tsx | IDENTIQUE | — |
| auth/…/user_password_change_page.dart | app/profile/password → change-password-screen.tsx (voluntary) | IDENTIQUE | — |
| auth/…/tenant_picker_page.dart | components/company-picker-host.tsx | MIEUX (V1 affichait le `tenantCode` technique « kv_… » sous le nom ; Bref affiche le rôle) | — |
| auth/…/previous_account_data_dialog.dart | lib/previous-account-dialog.ts | IDENTIQUE | — |
| account/…/delete_account_page.dart | features/profile/screens/settings-screen.tsx:279-350 (dialogue) + bandeau « Suppression prévue » | MANQUE (cas employé) | mineur |
| account/…/delete_account_warning_dialog.dart | même dialogue | MANQUE (liste des données supprimées) | mineur |
| onboarding/…/onboarding_page.dart | app/auth/onboarding | IDENTIQUE | — |
| onboarding/…/sector_selection_page.dart | features/authentication/screens/company-profile-form.tsx:114-128 (catégorie → secteur côté serveur, `CompanySetupService`) | IDENTIQUE | — |
| onboarding/…/shop_name_page.dart | app/auth/register/organization, register/store | IDENTIQUE | — |
| onboarding/…/terms_page.dart | components/terms-acceptance (inscription) + help-screen.tsx:48-51 (CGU, confidentialité) | IDENTIQUE | — |
| team/…/team_page.dart | app/(tabs)/users.tsx → features/user/screens/users-screen.tsx | IDENTIQUE (filtres rôle, recherche, vide) | — |
| team/…/employee_card.dart (ligne de liste) | features/user/components/user-card.tsx | MANQUE (badges, activité du jour) | gênant |
| team/…/employee_activity_sheet.dart | features/user/screens/user-detail-screen.tsx:298-340 | MANQUE (dernière activité, alerte 48 h, relance) | gênant |
| team/…/create_employee_page.dart | app/user/add → user-form-screen.tsx | IDENTIQUE (le propriétaire choisit le mot de passe : plus de mot de passe temporaire à recopier) | — |
| team/…/edit_employee_page.dart | app/user/[id]/edit → user-form-screen.tsx | MANQUE (avertissement changement de rôle / boutique) | mineur |
| team/…/set_password_bottom_sheet.dart | user-detail-screen.tsx:383-451 (fenêtre « Réinitialiser ») | FAUX (règle affichée 6 car., pas de confirmation) | mineur |
| team/…/temp_password_bottom_sheet.dart | remplacé par le mot de passe choisi + « Envoyer l'invitation » (user-detail-screen.tsx:361-370) | IDENTIQUE (adapté) | — |
| sync_indicator/…/blocked_operations_page.dart + widget/quarantined_operations_section.dart | app/blocked-operations → features/sync/screens/blocked-operations-screen.tsx | MANQUE + TECHNIQUE + FAUX | bloquant |
| sync_indicator/…/sync_conflict_log_page.dart (+ onglet Conflits de sync_settings) | app/sync-conflicts → sync-conflicts-screen.tsx + utils/sync-presenters.ts | MANQUE (détails chiffrés) | mineur |
| sync_indicator/…/sync_settings_page.dart (Historique / File d'attente / Appareils) | app/sync-history, app/devices | MANQUE (liste des appareils, tentatives) / MIEUX (sessions fermables, noms) | mineur |
| sync_indicator/…/sync_detail_bottom_sheet.dart | components/sync/sync-status-banner.tsx, freshness-notice.tsx, profile-screen.tsx:189-203 | IDENTIQUE (bandeaux + liens, synchro par tirer-pour-actualiser) | — |
| help/…/help_tutorials_page.dart | app/help → features/help/screens/help-screen.tsx | IDENTIQUE | — |
| feedback/…/feedback_form_page.dart | app/feedback → features/help/screens/feedback-screen.tsx | MANQUE (capture d'écran) | mineur |
| (pas de V1) rôles personnalisés | app/roles → features/governance/screens/roles-screen.tsx, user/components/custom-role-card.tsx | IDENTIQUE (libellés FR servis par `PermissionCatalog`) + 1 repli technique | mineur |
| (pas de V1) appareils connectés | app/devices → features/sync/screens/devices-screen.tsx | MIEUX + 1 valeur technique héritée | mineur |

Totaux du domaine (26 écrans V1 + 2 sans équivalent V1) : IDENTIQUE/MIEUX 17 ; MANQUE 8 ; FAUX 1 (set password) ; écran mixte MANQUE+TECHNIQUE+FAUX 1 (opérations bloquées). Par priorité : bloquant 1, gênant 2, mineur 9 (dont 2 écrans sans V1).


## 3. Points non OK

Les points sont classés par domaine, le journal d'audit en premier. Chaque point donne le comportement de V1 (fichier:ligne), celui de Bref (fichier:ligne), ce qui manque ou ce qui est technique, le correctif (dans l'app, ou dans le backend en ajout seulement, compatible V1) et la priorité.

### 3.1 Journal d'audit (AUD)
#### AUD-1 — Détail d'une action : la phrase « qui a fait quoi » et les rubriques Qui / Quoi / Sur quoi / Quand et où ont disparu (gênant)
- **V1** `audit_entry_detail_page.dart:111-192` : en tête une phrase complète (`AuditPresenter.sentence`, `audit_presenter.dart:421-463`), par exemple « **Awa** a vendu **Huile Mayor 1L** », « **Vous** avez transféré du stock de **Riz 5 kg** vers **Ma Boutique** » ou « **Paul** a annulé une **vente de 4 500 XAF** ». Viennent ensuite cinq cartes titrées :
  - **Qui** : Nom (« Vous » pour soi), **Rôle** (Propriétaire / Employé / Non renseigné), **Appareil** (« Appareil de Awa » quand l'action vient d'un téléphone) ;
  - **Quoi** : Action ;
  - **Sur quoi** : Objet, avec « Voir la vente » ;
  - **Quand et où** : Date, **Boutique** (« Boutique inconnue » ou « Non renseignée » quand elle manque), **Source** (« En ligne », « Synchronisé depuis l'appareil de Awa », « Automatique (système) ») ;
  - **Changements** (tableau Champ / Avant / Après), puis **Contexte**.
- **Bref** `audit-detail-screen.tsx:59-64,73-78` : l'en-tête ne montre que le titre court de l'action (« Mouvement de stock »). Suit une seule carte à quatre lignes : Objet, Par, Boutique (seulement si elle est connue), Date. Le Rôle, l'Appareil et la Source n'apparaissent nulle part, et rien ne dit « Vous ». Pourtant le serveur envoie bien `source` et `deviceId` (`AuditEntryResponse.java`) : 194 lignes SYNC (toutes avec un appareil), 120 SYSTEM et 355 ONLINE dans `kv_6s0qob`.
- **Correctif (app)** : porter `sentence()` / `stockMovementPhrase()` / `transferCounterpart()` de V1 dans `audit-presenter.ts` et afficher la phrase en tête. Ajouter les lignes Rôle (le propriétaire est `user.id` ; un employé connu de `useUsers` est « Employé », sinon « Non renseigné »), Appareil et Source, avec les libellés exacts de V1 (`audit_presenter.dart:562-591`). Afficher « Vous » quand `userId` est l'utilisateur connecté, et « Boutique inconnue » / « Non renseignée » quand la boutique manque. Le backend n'a rien à changer.

#### AUD-2 — Liste du journal : 133 mouvements de stock affichés pareil, sans dire « vendu », « réapprovisionné », « transféré vers… » (gênant)
- **V1** `audit_log_page.dart:681-742` + `audit_presenter.dart:430-450,486-494` : chaque ligne est une phrase. Pour `STOCK_ADJUSTED`, le verbe dépend de `valueAfter.movementType` : « a vendu », « a remis en stock », « a réapprovisionné », « a transféré du stock de X **vers B** », « a reçu par transfert du stock de X **depuis A** ». Le nom de l'auteur et l'objet sont en gras. Les lignes sont groupées sous des en-têtes de jour (« Aujourd'hui », « Hier », « 12 novembre 2026 ») (`audit_presenter.dart:626-634`), et l'heure est affichée en HH:mm.
- **Bref** `audit-screen.tsx:198-206` : la ligne 1 donne le titre (« Mouvement de stock » pour chacune des 133 lignes STOCK_ADJUSTED, qu'il s'agisse d'une vente, d'une entrée ou d'un transfert). La ligne 2 donne « Mouvement de stock · Riz 5 kg ». La ligne 3 donne « auteur · boutique · 28 novembre 2026 14:05:33 ». Rien n'indique le type de mouvement ni l'autre boutique d'un transfert : il faut ouvrir le détail pour le voir (Changements « Type de mouvement » et Contexte « Vers » / « Depuis »). Il n'y a pas d'en-tête de jour, et l'heure garde les secondes (`hooks/use-date-formatter.ts:36`).
- **Correctif (app)** : réutiliser la phrase d'AUD-1 dans la ligne, ou à défaut remplacer le titre de `STOCK_ADJUSTED` par le libellé du `movementType` (« Vente », « Entrée de stock », « Transfert (sortie) vers B »…). Grouper par jour, et afficher l'heure sans les secondes.

#### AUD-3 — « Voir la vente » absent dès que la vente n'est pas sur le téléphone ; aucun lien vers la facture (gênant)
- **V1** `audit_entry_detail_page.dart:152-162` : le bouton « Voir la vente » s'affiche pour toute entrée `Sale` et ouvre `/pos/sales-history/:id`, qui relit la vente au serveur.
- **Bref** `audit-detail-screen.tsx:122-128` : le bouton n'apparaît que si la vente est dans la base locale (`useLocalInvoice`). Sinon l'écran affiche « Vente non disponible sur ce téléphone » : c'est le cas d'une vente d'une autre boutique ou d'un autre appareil, ou d'une vente ancienne. Les 191 entrées `Invoice` (INVOICE_CREATED/ISSUED/PAID/PAYMENT_RECEIVED) et les entrées `Quote`/`CreditNote` n'ont aucun lien.
- **Correctif (app)** : quand la vente n'est pas en local, ouvrir le détail en la lisant au serveur (le même écran `/invoice/[id]` relu en ligne). Ajouter « Voir la facture » / « Voir le devis » pour `Invoice` / `Quote` (entityId).

#### AUD-4 — Mode de paiement brut « cash » / « mobile_money » dans les changements d'une facture (TECHNIQUE, gênant)
- **DB** : `INVOICE_PAID` / `INVOICE_PAYMENT_RECEIVED`, `valueAfter.paymentMethod`. On y trouve 11 « cash » et 1 « mobile_money », à côté de 44 « Espèces », 5 « Mobile Money » et 14 vides. Le serveur recopie ce que le client envoie (`AuditEventListener.java:1049,1092`).
- **Bref** `audit-presenter.ts:181` : `paymentMethod` n'est pas une clé de code et la valeur est en minuscules. `formatValue` renvoie donc « cash » / « mobile_money » tels quels.
- **Correctif** : côté backend, traduire `event.method()` / `event.paymentMethod()` avant l'écriture (cash → Espèces, mobile_money → Mobile Money, etc.). C'est additif : un libellé déjà français reste tel quel. Côté app, en filet : ajouter `paymentMethod` aux clés de code et les valeurs minuscules (`cash`, `mobile_money`, `card`, `bank_transfer`, `cheque`, `credit`…) à `AUDIT_VALUES`, et faire de même dans `AuditLabels.VALUES`.

#### AUD-5 — Clés sans libellé, rendues « humanisées » en anglais (TECHNIQUE, gênant)
Une clé absente des tables passe par `humanize()`, qui ne fait que découper le nom de la clé :
- `dueDate` (avant d'une échéance modifiée, `INVOICE_INSTALMENT_UPDATED`, `AuditEventListener.java:1088`) donne la ligne « **Due date** ». Elle manque aussi côté serveur (`AuditLabels.FIELDS`), donc l'export l'écrit de la même façon. Libellé à ajouter : « Échéance ».
- `kind` (metadata des activations / désactivations de module par l'admin, `ModuleLifecycleService.java:928-931`, valeurs `BUNDLE` / `FORCED`) donne le Contexte « **Kind : Bundle** » ou « **Kind : Forced** ». Il faut ajouter `kind` aux clés cachées, ou le traduire par « Type : Pack appliqué / Désactivation forcée », et ajouter `BUNDLE` / `FORCED` à VALUES.
- `modulesActives` (`ModuleLifecycleService.java:806`) donne « Modules actives » (faute d'accord) : libellé à ajouter, « Modules activés ». `pack` donne « Pack », ce qui reste acceptable mais doit être ajouté à la table.
- `counts` (`TENANT_IMPORTED`, `FinalizeStep.java:101`) est un objet imbriqué, donc ignoré : l'écran n'affiche pas le nombre de clients, produits ou ventes importés depuis Bref Point. Il faudrait aplatir l'objet côté serveur (par exemple `clientsImportes: 12`), ou que l'app le rende ligne à ligne.
- **Correctif** : ajouter ces clés à `AuditLabels.java` (FIELDS / CONTEXT / VALUES / HIDDEN) puis régénérer `audit-labels.ts` (contrat partagé). C'est additif.

#### AUD-6 — Objet manquant sur certaines actions : « Produit » / « Employé » sans nom (mineur, parité V1)
- **DB** : 122 lignes sans `entity_label` (`USER_AUTHENTICATED` 81, `EMPLOYEE_PASSWORD_SET_BY_OWNER` 13, `INVENTORY_COUNT_SAVED` 8, `EMPLOYEE_UPDATED` 4, `PRODUCT_ACTIVATED` 3, `STOCK_FORCED_ZERO` 1…).
- **V1** affiche « un employé » / « un produit », sans nom non plus. Bref affiche « Employé » / « Produit ». Aucune régression par rapport à V1, mais on ne sait pas qui ou quoi est concerné.
- Autres points de parité imparfaite : `forcedProducts` s'affiche « 1 élément(s) » au lieu des noms des produits, et les articles d'une vente (`itemsSnapshot`, une chaîne JSON) ne sont pas montrés. V1 se comportait de la même façon.
- **Correctif (backend, additif)** : renseigner `entityLabel` pour ces actions (le nom de l'employé, du produit, ou la boutique de l'inventaire), et écrire `forcedProductNames` en plus de `forcedProducts`.

#### AUD-7 — Filtres et états (mineur)
- **V1** `audit_log_page.dart:140-147,486-487` : la période propose « Toutes les dates », et hors ligne la liste s'affiche depuis le dernier état connu sur l'appareil, avec le bandeau « Hors ligne — dernier état connu ». La liste vide dit « Aucune action pour ces filtres ».
- **Bref** `audit-screen.tsx:56,140,181-186` : la période vaut 7 jours par défaut et n'a pas d'option « Toutes les dates ». Hors ligne sans cache, l'écran affiche « le journal sera lu au retour du réseau ». La liste vide dit « Aucune action sur la période. », y compris quand ce sont les filtres (employé, objet) qui la vident.

### 3.2 Caisse et contacts (C)
#### C-1 — Détail d'une vente annulée ou à valider : « Payé = total, Restant 0, 100 % réglé » — FAUX, **gênant**
- **V1** : `sale_detail_page.dart:155-175` n'affiche qu'un « Résumé » : Sous-total, Remise, Total. Le statut figure dans une pastille (« En attente », « Annulée », « Complétée », l.374-418). Aucun montant n'est présenté comme encaissé.
- **Bref** : `lib/database/sale-mirror.ts:166` met `initialPayment: sale.totalAmount` pour toute vente de caisse, quel que soit son statut. Or `invoice-detail-screen.tsx:167-171` calcule `totalPaid` à partir de cette valeur. Résultat :
  - l'en-tête (l.598-601) affiche « Payé » = total et « Restant 0 » ;
  - la carte « Paiement » (l.660-677) affiche une barre à 100 % et « 100 % réglé » ;
  - c'est le cas même pour une vente **annulée** (5 en base) et pour une vente **à valider**. Pour cette dernière, l'écran dit en même temps « elle n'est pas comptée dans le chiffre d'affaires » (l.686-693).
- **Correction app** : pour une vente de caisse (`source === 'pos'`), ne pas afficher Payé / Restant / % réglé, ou ne les afficher que si `saleStatus === 'COMPLETED'`. Montrer à la place, comme la V1, Sous-total / Remise / Total. Mettre aussi `initialPayment = 0` quand le statut n'est pas `COMPLETED`.

#### C-2 — Client enregistré inconnu du téléphone affiché « Client de passage » — FAUX, **gênant**
- **V1** : `sale_detail_page.dart:139-149` affiche la section « Client » dès que `clientId != null`. Le nom est lu par `saleClientNameProvider`, avec « Client » à défaut, et le sous-titre « Client enregistré ». La carte de l'historique affiche « Client: … » ou « Client: enregistré » (`sales_history_page.dart:470-480`).
- **Bref** : `sale-mirror.ts:147,156` va chercher le client dans les clients du téléphone (`ctx.customers`). S'il n'y est pas, la valeur devient `'Client comptoir'`, que `invoice.model.ts:77` affiche « Client de passage ». Le `clientId` n'est pas gardé sur la ligne. C'est le cas d'un ancien client d'une autre boutique, d'un client archivé ou d'un client pas encore synchronisé. Conséquences :
  - la vente apparaît sans client sur la carte, l'avatar et le détail ;
  - elle manque dans l'« Historique d'achats » de la fiche client, filtré par téléphone (`customer-detail-screen.tsx:47-48`, `invoice.api.ts:176`).
- **Correction** :
  - backend (additif) : ajouter `clientName` (et `clientPhone`) à `SaleHistoryItemDto` (`commerce/sale/adapter/in/rest/dto/SaleHistoryItemDto.java`) et au flux de synchro `sales` ;
  - app : garder `clientId` sur la ligne miroir, et afficher « Client enregistré » plutôt que « Client de passage » quand le nom est inconnu.

#### C-3 — Prix du catalogue barré sur une ligne vendue moins cher — MANQUE, mineur
- **V1** : `sale_detail_page.dart:450-495`. Si le prix appliqué est inférieur au prix du catalogue, l'écran montre le prix du catalogue barré, puis le prix appliqué en orange. Sinon, il montre « N FCFA / unité ».
- **Bref** : `sale-mirror.ts:136-145` ne garde que `unitPrice = appliedUnitPrice` et perd `catalogueUnitPrice`, que le serveur envoie pourtant. Le détail (`invoice-detail-screen.tsx:824`) affiche « qté × prix » sans indice de prix négocié. La caisse, elle, marque bien « modifié » (`pos-screen.tsx:426`).
- **Correction app** : garder `catalogueUnitPrice` dans `MirrorItem`. Dans le détail, afficher le prix du catalogue barré ou « Prix du catalogue : … » (la clé `pos.cataloguePrice` existe) quand il diffère.

#### C-4 — Date d'annulation fausse pour une vente annulée lue du serveur — FAUX, mineur
- **V1** : pas de date d'annulation affichée. Seule la pastille « Annulée » apparaît.
- **Bref** : `invoice-detail-screen.tsx:623` affiche « Vente annulée le {date} ». Pour une vente reçue par la synchro, `lib/database/sync.ts:393-395` met `cancelledAt = row.updatedAt`. Or `updatedAt` est l'heure **de la vente** (`sale-mirror.ts:170-171`, `updatedAt: occurred`). Sur un autre téléphone ou après réinstallation, la date affichée est donc celle de la vente, pas celle de l'annulation. Le motif d'annulation n'est jamais affiché non plus (pas dans le DTO).
- **Correction** :
  - backend (additif) : exposer `updatedAt`, ou mieux `cancelledAt` et `cancellationJustification`, dans `SaleHistoryItemDto` (la colonne `sales.updated_at` existe ; la justification est dans l'audit) ;
  - app : sans cette donnée, afficher « Vente annulée » sans date.

#### C-5 — Avertissement « journée déjà clôturée » absent avant Annuler / Corriger — MANQUE, mineur
- **V1** : `sale_detail_page.dart:178-199`. Pour le propriétaire, si la vente date d'avant la dernière clôture de la boutique, l'écran affiche : « Cette vente fait partie d'une journée déjà clôturée : le rapport déjà envoyé ne sera pas modifié. »
- **Bref** : les feuilles Annuler et Corriger (`invoice-detail-screen.tsx:988-1046`) ne montrent que `posSale.cancelMessage` et `posSale.correctHint`. Rien n'indique la clôture.
- **Correction app** : lire la clôture du jour de la vente (`GET /day-closures?storeId&date`, déjà utilisé par `day-closure-screen.tsx:77`) et afficher le même avertissement.

#### C-6 — Carte de vente : mode de paiement et remise absents — MANQUE, mineur
- **V1** : `sales_history_page.dart:438-445, 491-512, 559-577`. Chaque carte porte une icône du mode de paiement (Espèces en vert, Mobile Money en orange). Sous le total, elle montre la remise « -N FCFA ».
- **Bref** : `invoice-card.tsx:92-97` ne montre le mode que par la réf. MoMo, et seulement si elle existe. Une vente en espèces n'a aucun indice. La remise n'est pas sur la carte.
- **Correction app** : ajouter à la ligne vendeur le mode (`pos.cash` / `pos.mobileMoney`), et la remise si `discount > 0`.

#### C-7 — Caisse vide : pas de bouton « Ajouter un produit », texte qui renvoie vers la facture — MANQUE + FAUX, mineur
- **V1** : `pos_page.dart:616-637` et `pos_placeholder_page.dart:102-124` affichent « Votre boutique est prête ! ». Le propriétaire a un bouton « Ajouter un produit » (vers Produits). L'employé voit « Aucun produit configuré. Contactez votre responsable. »
- **Bref** : `pos-screen.tsx:646-656` affiche `pos.emptyCatalogue` : « Aucun produit dans cette boutique. Ajoutez des produits, ou vendez un service ou un article libre par une facture. » Le seul bouton est « Synchroniser le catalogue ». Ce texte parle de facture même pour une entreprise V1 sans facturation, et il est le même pour le vendeur.
- **Correction app** :
  - propriétaire ou gérant : bouton « Ajouter un produit » vers `/product/form` ;
  - vendeur : texte « Contactez votre responsable » ;
  - mention de la facture seulement si `invoicingActive`.

#### C-8 — Identifiant technique dans le partage du ticket — TECHNIQUE, mineur
- `invoice-detail-screen.tsx:540` : `dialogTitle: t('invoice.detail.number', { id: invoice.id })` donne « Vente #3f2a9b1c-… » (UUID complet) comme titre de la feuille de partage Android.
- `utils/pdf-file-name.ts:23` : le nom de fichier par défaut contient `No#3F2A9B`, soit les 6 premiers caractères de l'UUID, par exemple « Vente_Client_de_passage_No#3F2A9B.pdf ».
- **Correction app** : utiliser `formatInvoiceRef(invoice)` (« Vente du 28/11/2026 à 14:05 ») pour le titre et pour le nom du fichier.

#### C-9 — Vente à valider ouverte par un vendeur : montants visibles — mineur
- **V1** : `pending_sale_detail_page.dart:97-104, 143-157`. Pour l'employé, l'écran masque le total et les prix (« Qté: N » seulement).
- **Bref** : `invoice-detail-screen.tsx` affiche tous les montants à tout rôle.
- **À trancher par le propriétaire du produit** : la caisse Bref montre de toute façon les prix au vendeur. Écart de règle mineur.

#### C-10 — Clôture : libellés codés en dur et devise « F » — mineur
- `day-closure-screen.tsx:162,196` : `'Mobile money'` est codé en dur, hors i18n, avec une casse différente de « Mobile Money » ailleurs (`invoice.add.payment.mobileMoney`). En caisse, `pos.mobileMoney` vaut lui aussi « Mobile money ».
- Les montants sont suffixés « F » (l.158, 162, 164, 192-199) et non « FCFA » comme partout ailleurs. La V1 utilisait aussi « Cash » / « MoMo » : ce n'est pas une régression, mais c'est incohérent.
- **Correction app** : clé i18n « Mobile Money » unique, et montants au format commun FCFA.

#### C-11 — Lignes client / fournisseur : e-mail absent — mineur
- **V1** : `client_list_page.dart:424-445` et `supplier_list_page.dart:440-460` affichent le téléphone **et l'e-mail** sur la ligne.
- **Bref** :
  - `customer-list-screen.tsx:44-48` affiche le téléphone et la date du dernier achat ;
  - `suppliers-screen.tsx:107` affiche le téléphone et le nombre de produits.
  L'e-mail n'est visible que sur la fiche. Les deux listes ajoutent le total dépensé ou le nombre de produits : globalement au moins équivalent.
- **Correction app** (facultative) : e-mail en 2ᵉ ligne quand il existe.

#### C-12 — Choix des produits d'un fournisseur : produits déjà pris masqués, prix absent — mineur
- **V1** : `supplier_form_page.dart:660-700`. Un produit d'un autre fournisseur reste affiché, grisé, avec « Déjà associé à un autre fournisseur ». Chaque produit montre son prix.
- **Bref** : `product-picker.tsx:32,66-82` et `supplier-rules.ts:29-40` **retirent** ces produits de la liste, sans explication. La ligne ne montre que la vignette et le nom. L'utilisateur qui cherche un produit ne comprend pas pourquoi il « n'existe pas ».
- **Correction app** : garder ces produits dans la liste, désactivés, avec le motif ; ajouter le prix de vente sur la ligne.

### 3.3 Stock, catalogue, inventaire, transferts (S)
#### S1. Rapport d'écarts d'inventaire : partage signé « Utilisateur », rapport détaillé absent (FAUX + MANQUE, gênant)
- **V1** : `inventory/presentation/page/inventory_gap_report_page.dart:76-90` propose deux boutons, « Partager sur WhatsApp » et, pour le propriétaire, « Télécharger le rapport ». Le second (`_downloadReport`, l.240-245) partage `formatDetailedTextReport` : détail de chaque manquant et de chaque surplus, « Keevo X → Réel Y (écart) — −N FCFA ». Le texte est signé du prénom de l'utilisateur (`_getActorName`, l.250-263, « jamais son numéro »). L'en-tête affiche « Boutique — Complet/Partiel » (l.63).
- **Bref** : `features/inventory/screens/inventory-report-screen.tsx:79-85` n'a qu'un bouton « Partager », qui lit `GET /inventory/sessions/{id}/gap-report/text`. Le serveur écrit en dur `textFormatter.formatWhatsApp(report, "Utilisateur")` (`InventoryReportController.java:80`), donc le message envoyé porte « 👤 Utilisateur ». Le format détaillé (`InventoryReportTextFormatter.formatDetailedText`, l.76) n'est jamais servi : seuls les « Top manques » partent. L'en-tête (l.118) affiche « Boutique · Validé » sans le périmètre.
- **Correction** :
  - backend, ajouts seulement : signer avec le nom de l'acteur, résolu comme ailleurs (employé, sinon « Propriétaire »). La signature actuelle reste en repli.
  - backend, ajouts seulement : un paramètre facultatif `?format=detailed` qui renvoie `formatDetailedText`. Sans paramètre, le comportement V1 ne change pas.
  - app : une action « Rapport détaillé » pour le propriétaire, et `t('inventory.scope_'+scope)` dans l'en-tête.

#### S2. Journal des mouvements : la boutique d'en face d'un transfert est perdue (MANQUE, gênant)
- **V1** : `audit/presentation/widget/stock_history_widget.dart:303-316` affiche « Stock transféré (sortie) vers Boutique X : −3 unité(s) · total : 7 ». Le texte vient de `AuditPresenter.transferCounterpart(entry)`, lu dans les métadonnées d'audit `STOCK_ADJUSTED`.
- **Bref** : `components/movement-row.tsx:26-53` affiche « Produit · Transfert envoyé », puis la boutique du mouvement, l'auteur et la date, et la note libre (« Ressort Bonapriso »). La boutique de destination ou d'origine n'est indiquée nulle part. `StockMovementJournalPort.JournalRow` ne la porte pas, et la table `stock_movements` n'a aucun lien vers `stock_transfers`.
- **Correction** : backend, ajout seulement, de préférence un champ `counterpartStoreName` dans `JournalRow` et `StockMovementResponseDto`, rempli pour `TRANSFER_IN` et `TRANSFER_OUT`. Deux sources possibles : les métadonnées d'audit `STOCK_ADJUSTED` du même mouvement, déjà lues par la V1, ou une référence au transfert écrite à la création (nouvelle colonne nullable). Ensuite, côté app : « Transfert envoyé → Boutique X », « Transfert reçu ← Boutique Y ».

#### S3. Historique du stock d'un produit : pas de période libre, pas de « avant → après » (MANQUE, mineur)
- **V1** : `catalog/presentation/page/stock_history_page.dart:112-137` ouvre un sélecteur de dates (`showDateRangePicker`, « Sélectionner une période »). La ligne 312 affiche « quantité avant → quantité après ».
- **Bref** : `utils/stock-movements.ts:73` ne propose que les périodes fixes Tout, Aujourd'hui, 7 jours et 30 jours. `movement-row.tsx:53` affiche seulement « Stock après : N ». Pourtant `quantityBefore` est envoyé par le serveur.
- **Correction** : app. Ajouter une puce « Période… » qui ouvre un sélecteur de dates (les paramètres `from` et `to` existent déjà), et afficher `quantityBefore → quantityAfter`.

#### S4. Import CSV : erreurs du serveur avec le nom de colonne brut (TECHNIQUE, mineur)
- **V1** : `catalog/presentation/page/csv_import_page.dart:19-42` transforme `prix_vente` en « Prix de vente », `seuil_min` en « Seuil minimum », etc., dans la colonne comme dans le texte. Avec la colonne `-`, la ligne devient « Ligne N — message ».
- **Bref** : `product-import-screen.tsx:352` affiche `colonne {{name}}` avec `e.column` tel quel, ce qui donne par exemple « Ligne 3 (colonne prix_vente) : prix_vente doit être un entier, reçu : 'abc' ». Ces messages viennent de `PositiveIntegerValidator.java:12-23` et des validateurs voisins, et Bref envoie ses en-têtes `nom`, `prix_vente`, etc. Une colonne `-` produit « (colonne -) ». La pré-validation locale évite la plupart de ces cas, mais pas tous.
- **Correction** : app. Faire correspondre `e.column` aux clés `product.import.field_*` déjà présentes, remplacer les clés dans `e.message` comme le fait la V1, et ignorer `-`.

#### S5. Formulaire produit : coût total et alerte de perte (MANQUE, mineur)
- **V1** : `catalog/presentation/widget/pricing_calculator_widget.dart:80-135` affiche « Calcul de marge » avec « Coût total », « Marge brute », « Taux de marge », un badge PERTE/FAIBLE/MODÉRÉE/RENTABLE et la phrase « Prix de vente inférieur au coût — vous vendez à perte ».
- **Bref** : `product-form-screen.tsx:412-445` affiche « Marge : N FCFA · x % », le badge et un prix conseillé. Ni le coût total ni la phrase de perte n'apparaissent : seuls le montant en rouge et le badge « Perte » signalent la vente à perte.
- **Correction** : app. Ajouter une ligne « Coût total (achat + transport) » et la phrase de perte quand `margin.amount < 0`.

#### S6. Historique des inventaires : sans heure (MANQUE, mineur)
- **V1** : `inventory/presentation/widget/session_history_card.dart:52` affiche « Inventaire complet ». Les lignes 149-152 affichent la date au format `jj/mm/aaaa hh:mm`, et la bannière en cours dit « Démarrée le … à hh:mm ».
- **Bref** : `inventories-screen.tsx:146-147` affiche « Complet · Validé » et `formatDate(...)`, qui ne donne que le jour.
- **Correction** : app. Ajouter `formatLocalTime(...)` après la date.

#### S7. Détail d'une ligne d'écart (MANQUE, mineur)
- **V1** : `inventory/presentation/widget/product_detail_bottom_sheet.dart:110-137` s'ouvre au toucher d'une ligne du rapport. Il montre la photo, Keevo / Réel / Écart et le calcul « 3 × 1 500 FCFA = −4 500 FCFA ».
- **Bref** : les lignes de `inventory-report-screen.tsx:160-205` ne sont pas cliquables. Elles montrent la valeur de l'écart mais jamais le prix unitaire, alors que le serveur envoie `unitPriceXaf` dans la ligne.
- **Correction** : app. Une fenêtre au toucher, ou une ligne secondaire « 3 × 1 500 FCFA ».

#### S8. Transferts : sans heure, produit inconnu affiché « — » (MANQUE, mineur)
- **V1** : `inventory/presentation/page/transfer_history_page.dart:599-611` affiche la date au format `jj/mm/aaaa · hh:mm`. Un produit ou une boutique sans nom devient « Produit » ou « Boutique d'origine », jamais un tiret.
- **Bref** : `transfers-screen.tsx:168` n'affiche que la date. La ligne 91 donne `'—'` quand le produit n'est pas dans le catalogue chargé (produit archivé, catalogue pas encore lu, hors ligne). `StockTransferResponseDto` ne porte que des identifiants.
- **Correction** :
  - app : ajouter l'heure, et un repli « Produit » via une clé i18n ;
  - backend, ajout seulement et facultatif : `productName`, `sourceStoreName` et `destinationStoreName` dans `StockTransferResponseDto`, par jointure dans la lecture paginée.

#### S9. Nouveau transfert : stock insuffisant sans la quantité disponible (mineur)
- **V1** : `inventory/presentation/widget/transfer_form_bottom_sheet.dart:111-115` lit `details.available` et affiche « Stock insuffisant — disponible : N unité(s) ».
- **Bref** : `getErrorMessage` donne « Stock insuffisant pour cette opération » (`ErrorMessages.java:53`). Le risque est faible, car la fenêtre affiche déjà « N en stock » pour chaque produit.
- **Correction** : app. Pour `domainCode === 'INSUFFICIENT_STOCK'`, lire `details.available` dans l'erreur.

#### S10. Brouillon créé depuis la caisse : pas de « Produit(s) existant(s) » (MANQUE, mineur)
- **V1** : `catalog/presentation/widget/create_draft_product_bottom_sheet.dart:244-269` affiche, pendant la saisie du nom, les produits qui ressemblent (« nom — prix », bouton « Sélectionner ») pour éviter les doublons.
- **Bref** : `features/pos/screens/pos-screen.tsx:230-260` préremplit le nom avec la recherche, sans proposition. Le hook `use-product-suggestions.ts` existe pourtant.
- **Correction** : app. Brancher `useProductSuggestions` dans la fenêtre du brouillon.

#### S11. Disponibilité entre boutiques pour l'employé (écart assumé, mineur)
- **V1** : `catalog/presentation/widget/cross_store_availability_bottom_sheet.dart:399-490` montre à l'employé le stock des autres boutiques et un bouton « Contacter via WhatsApp » vers le propriétaire.
- **Bref** : un membre ne voit que le stock de sa boutique, conformément à la décision du 10/11 (« membre = stock de sa boutique »).
- **Correction** : aucune si la décision tient. Sinon, à trancher par le propriétaire du produit : faut-il un bouton « Demander au propriétaire » ? Le test sur appareil ne doit pas ouvrir de vrai partage.

### 3.4 Pilotage (PIL)
#### PIL-01 — Accueil propriétaire : indicateurs et Top produits absents (MANQUE, gênant)
- V1 : `dashboard/presentation/page/dashboard_page.dart:~160-250`. Le héros « AUJOURD'HUI » montre la tendance % (`morning_summary_hero_card.dart:74-142`) et « Mis à jour à HH:mm ». Les cartes `metric_badge_card.dart:49-89` affichent « Stock Bas », « Transactions Ce Mois » et « Panier Moyen », chacune avec ↑/↓ % contre le mois précédent. Viennent ensuite « Top Produits — toutes boutiques (7j) » (`top_products_section.dart:17-108` : rang, nom, unités, CA), avec « Voir Tout » vers Rapports, puis « Moins vendus », la carte motivante et `total_revenue_card.dart` (« Données de cet appareil » hors ligne).
- Bref : `features/dashboard/components/owner-overview.tsx:75-150` montre Aujourd'hui/Hier + tendance, 7 jours, produits à racheter, boutiques et moins vendus (unités sans CA, l.143-149). Le type `DashboardSummary` de `features/dashboard/utils/dashboard-series.ts:24-36` lit `weeklyTopProducts` sans jamais l'afficher, et ignore `totalTransactionsMonth`, `prevMonthTransactions`, `averageBasketMonth` et `prevMonthAverageBasket`. Le serveur les envoie pourtant : `reporting/dashboard/domain/model/DashboardSummary.java:14-20`.
- Fix (app seule) : ajouter la carte « Plus vendus (7 jours) » (la clé `dashboard.owner.topSold` existe déjà) avec rang, unités et CA, plus deux tuiles « Ventes du mois » et « Panier moyen » avec leur écart au mois précédent. Ajouter le CA sur les lignes « Moins vendus ».

#### PIL-02 — Fiche boutique : montants suffixés « XAF » (TECHNIQUE, gênant)
- V1 : `store_dashboard_page.dart:27-28` (V1 utilisait aussi le symbole XAF, mais la règle produit actuelle impose FCFA).
- Bref : `features/shop/screens/shop-detail-screen.tsx:46` définit `formatCurrency = … + ' XAF'`, utilisé l.366, 376-378 et 471 (CA total, payé, en attente, en retard, dépenses du mois).
- Fix (app) : passer par `formatFcfa` (`features/insights/utils/reporting.ts`). Même défaut hors domaine : `features/find-invoice/screens/my-invoices-screen.tsx:17` et `features/invoice/screens/invoice-create-screen.tsx:327,377`.

#### PIL-03 — Fiche boutique : informations et liens de V1 absents (MANQUE, gênant)
- V1 `store_dashboard_page.dart` :
  - l.142-149 : « CA Aujourd'hui », « CA Hier », « Employés » (nombre) ;
  - l.161-180 : `SalesEvolutionChart`, avec les granularités Jour/Semaine/Mois/Année (`sales_evolution_chart.dart:279-285`) et une plage de jours ;
  - l.19-20 et 97-110 : Top **et** Moins vendus de la boutique (7 j) ;
  - l.220-231 : « Rapports de la boutique » (`/reports/history?storeId=`) et « Ventes de la boutique — filtrer par employé » ;
  - l.258-289 : « Stock Bas (n) », chaque ligne au format « quantité / seuil ».
- Bref `shop-detail-screen.tsx` :
  - l.237-243 : aujourd'hui, hier, statut et 7 jours seulement ;
  - pas de nombre d'employés, alors que `overview.employeeCount` est disponible et déjà affiché à l'accueil ;
  - pas de « Moins vendus » ;
  - pas de lien vers l'historique des rapports filtré sur la boutique ;
  - l.258-266 : stock bas avec la quantité seule ;
  - l.272 : Top calculé sur les factures du téléphone.
- Fix (app) :
  - afficher `employeeCount` et ajouter la carte « Moins vendus » de la boutique ;
  - ajouter un lien vers `/reports/history` avec le paramètre `storeId`. L'écran historique doit lire ce paramètre : aujourd'hui il ne lit que `weekEnd`, voir `report-history-screen.tsx:47` ;
  - afficher « quantité / seuil » ;
  - graphique : ajouter les vues semaine, mois et année. Le serveur envoie `weeklyCA`, `monthlyCA` et `yearlyCA` globaux. Pour une boutique, vérifier ce que `storeOverviews[].dailyCA` contient ; sinon ajout backend additif d'une série par boutique.

#### PIL-04 — Mes exports : ligne appauvrie (MANQUE, gênant)
- V1 : `export/presentation/page/my_exports_page.dart:305-370` :
  - titre = libellés des jeux ;
  - « format · période · boutique » (« Toutes les boutiques » / nom) ;
  - « Créé le jj/mm/aaaa HH:mm » ;
  - pour un export prêt : « n lignes · taille », puis « Expire le jj/mm/aaaa HH:mm ».
  - l.421-427 : statuts En attente/En cours/Prêt/Échec/Expiré/Inconnu.
- Bref : `features/insights/screens/exports-screen.tsx:411`, `subtitle = formatDate(createdAt) · statut · Expire le <date>`. `formatDate` (`hooks/use-date-formatter.ts:18-20`) ne donne que le jour, **sans l'heure**. Or un export n'est gardé que 24 h : « Expire le 29 novembre 2026 » ne dit pas quand. Ni la période, ni la boutique, ni `rowCount` (pourtant dans `ExportJob`, `utils/exports.ts:37`), ni la taille ne sont affichés. Un statut inconnu s'affiche « En attente » (`exports.ts:67`), là où V1 disait « Inconnu ».
- Fix (app) : ajouter l'heure (`formatTime`), la ligne « format · période · boutique » (nom de la boutique via `useShops`) et « n lignes ». Si `fileSize` manque dans le DTO, l'ajouter côté serveur (`ExportJobDto`, champ additif ; la colonne `file_size` existe).

#### PIL-05 — Export local hors ligne réduit (MANQUE, gênant)
- V1 : `export/domain/local/local_export_schema.dart:135-429` propose 16 jeux : produits, catégories, stocks, mouvements, transferts, ventes, lignes de vente, clôtures, inventaires, comptages, clients, fournisseurs, équipe, boutiques, rapports, journal. `local_export_page.dart:271-393` permet d'en choisir plusieurs (« Tout »), de filtrer par boutique et par période, affiche le compte « n lignes / Aucune donnée sur cet appareil » et porte la note de périmètre (l.250-254).
- Bref : `features/insights/utils/local-csv.ts:11` ne propose que 5 jeux (produits, stocks, ventes, clients, dépenses), choisis un par un (`exports-screen.tsx:307`), sans filtre ni compte.
- Fix (app) : ajouter les jeux dont les données sont sur le téléphone (catégories, fournisseurs, boutiques, lignes de vente, mouvements et transferts si gardés en local), puis le multi-choix, le filtre boutique/période et le compte de lignes. Dire clairement quels jeux ne sont pas disponibles hors ligne.

#### PIL-06 — Notifications groupées « modifications de stock » et « prix modifiés » : mauvais écran (FAUX, gênant)
- Backend : `StockModificationNotificationListener.java:206-210` (`EMPLOYEE_STOCK_MODIFIED_BATCH`) et `PriceChangeNotificationListener.java:235-239` (`EMPLOYEE_PRICE_CHANGED_BATCH`) posent le lien `/stock/overview`.
- V1 : `core/router/deep_link_navigation.dart` (`normalizeDeepLink`) ouvre `/stock/overview`, la vue stock **non filtrée**.
- Bref : `features/notification/utils/deep-link.ts:43` traduit tout `/stock/overview` en `/stock?filter=restock` (« À racheter »), et `defaultLinkFor` (l.94) fait de même pour tout `_BATCH`. Une notification « 3 modifications de stock par Paul » ouvre donc la liste des produits à racheter, qui peut être vide ou sans rapport.
- Fix : côté app, distinguer selon le type : seul `STOCK_ALERT_BATCH` va vers `restock` ; les deux autres vont vers `/stock` sans filtre, ou vers `/stock-movements` filtré sur l'employé (`actorId` si présent dans `metadata`). Si l'app doit montrer les produits touchés, ajout backend additif : la liste des `productIds` dans `metadata`.

#### PIL-07 — Clôture / résumé du jour (onglet « Jour » de V1) (MANQUE + TECHNIQUE, gênant)
- V1 : `reports/presentation/page/reports_page.dart:166-374` :
  - « Résumé de votre journée », « VENTES TOTAL », « ESPÈCES » / « MOBILE MONEY » ;
  - « Top Produits Vendus » (liste) ;
  - le bandeau « n vente(s) en attente — montant » **ouvre** `/pos/pending` (l.287-313) ;
  - les liens « Historique des rapports » et « Voir l'historique des ventes ».
- Bref : `features/governance/screens/day-closure-screen.tsx` :
  - l.162 et l.195 : montants au format `${fmt(x)} F` au lieu de FCFA ;
  - l.162 : « Mobile money » écrit en dur hors i18n ;
  - l.198-199 : ligne « en attente » non cliquable ;
  - l.201-205 : un seul produit en tête.
- Fix (app) : `formatFcfa` ; clé i18n pour Mobile money ; rendre la ligne « en attente » cliquable vers la liste des ventes en attente ; garder le top 3 si le serveur l'envoie. Recouvre en partie le domaine caisse, à dédoublonner avec ce lot.

#### PIL-08 — Formulaire boutique : adresse rendue obligatoire (FAUX, gênant)
- V1 : `stores/presentation/widget/store_form_bottom_sheet.dart:126-194` : « Nom * » (2 à 100 caractères), « Adresse (optionnel) », « Téléphone (optionnel) ».
- Bref : `features/shop/screens/shop-form-screen.tsx:115`, `address: z.string().min(1, 'validation.addressRequired')`. Une boutique V1 migrée sans adresse ne peut plus être renommée tant qu'on n'invente pas une adresse. Le nom accepte 1 caractère et jusqu'à 255 (V1 : 2 à 100).
- Fix (app) : adresse facultative ; nom de 2 à 100 caractères, comme V1 et le serveur.

#### PIL-09 — Icônes des notifications trompeuses (FAUX, mineur)
- V1 : `notifications/presentation/widget/notification_card.dart` (`_typeVisual`) : ambre pour les alertes de stock et les brouillons ; tendance en baisse en rouge ; hausse en vert ; rapport (graphique) ; annonce ; cloche par défaut.
- Bref : `features/notification/api/notification.mapper.ts:21-29`, `toNotificationType` par sous-chaîne :
  - tout ce qui contient « stock » prend l'icône **alerte rouge** : `STOCK_TRANSFER_CREATED` et `EMPLOYEE_STOCK_MODIFIED` s'affichent comme des erreurs ;
  - `TREND_UP`, `TREND_DOWN`, `DAY_CLOSED`, `EXPORT_READY` et `EMPLOYEE_PRICE_CHANGED` prennent l'icône « réglages » (engrenage) ;
  - `SALE_DRAFT_VALIDATED` prend l'icône facture.
- Fix (app) : table explicite type → icône et couleur, avec les codes du serveur listés en §3.

#### PIL-10 — Abonnement : accroche du forfait vide (MANQUE, mineur)
- Bref : `features/user/screens/current-plan-screen.tsx:196` affiche `currentPlan?.tagline ?? t('plan.taglineFallback')`. `plan.mapper.ts:124` met `tagline = description ?? ''` : la chaîne vide n'est pas « nullish », donc la ligne reste vide. En base, `public.plans.description` est NULL pour les 7 forfaits. La clé `plan.taglineFallback` n'existe dans **aucune** langue : si le forfait n'est pas trouvé, l'écran affiche la clé brute.
- Fix (app) : ajouter la clé en FR (et dans les autres langues), et remplacer `??` par `||`.

#### PIL-11 — « Mes modules » : sigle technique dans un nom (TECHNIQUE, mineur)
- Bref : `features/dashboard/screens/my-modules-screen.tsx:40` affiche `displayName` tel quel. En base, `public.module_definitions` contient « Accès IA externe (MCP) ». Le correctif K20 a retiré le sigle des avantages du forfait, pas du nom du module.
- Fix : côté backend (additif), renommer le libellé du manifeste en « Accès IA externe » ; ou côté app, retirer « (MCP) » comme dans `enrichPlanFeatures`.

#### PIL-12 — Détails de présentation (mineur)
- Rentabilité produits : V1 affiche le badge « PERTE » (`profitability_row.dart:106`) ; Bref n'a que la couleur (`profitability-screen.tsx:235-238`). Ajouter le mot pour les lecteurs daltoniens.
- Performances boutiques : V1 écrit « Pas de comparaison possible » quand l'écart est inconnu (`store_performance_row.dart:120`) ; Bref n'affiche rien (`profitability-screen.tsx:278`).
- Liste des boutiques : V1 écrit « Désactivée » (`store_card.dart:77`) ; Bref met une simple pastille grise (`shops-screen.tsx:77`).
- Accueil : V1 affiche « Mis à jour à HH:mm » et « Données de cet appareil » hors ligne (`morning_summary_hero_card.dart:120-122`, `total_revenue_card.dart:138`) ; la `FreshnessNotice` de Bref ne couvre que les factures (`dashboard-screen.tsx:318`).

### 3.5 Compte, équipe, synchronisation, erreurs (E)
#### E1. Opérations bloquées : contenu de l'opération perdu, motif générique, texte anglais possible — **bloquant**
- **V1** : `sync_indicator/presentation/widget/quarantined_operations_section.dart:205-247`. Chaque carte affiche le libellé FR de l'opération (`friendlySyncOperationLabel`), « Le jj/mm/aaaa à hh:mm », pour une vente **« N articles — 4 500 FCFA »**, le résumé produit, **« Boutique : … »** ou le trajet du transfert, **« Avec : … »** (opérations enchaînées), puis **« Motif : … »** traduit code par code (`core/sync/sync_rejection_messages.dart:10-61` : 40 codes, par exemple « La journée est déjà clôturée », « Boutique désactivée », « Limite de votre forfait atteinte… »). Un texte libre inconnu donne « Données refusées par le serveur » et un texte en `not found` donne « Élément introuvable sur le serveur ». Les actions sont Renvoyer, Exporter, et pour le **propriétaire seulement** Rattacher (choisir d'autres produits ou une autre boutique, `:440-611`) et Abandonner. Abandonner propose d'abord un export, avec une double confirmation (`:334-430`). L'export (`core/sync/sync_quarantine_service.dart:261-303`) donne l'opération, la date, le motif, la boutique, la boutique de destination, **les articles `nom : qté × PU = total`, la remise, le total et le mode de paiement**.
- **Bref** : `features/sync/screens/blocked-operations-screen.tsx:33-36,137-157`. La carte montre seulement `pendingLabel(kind)` avec un éventuel détail (`pendingDetail`, souvent le nom du client), la date et le motif. Pas de montant, de nombre d'articles, de produits, de boutique ni d'opérations liées. Pas de « Rattacher ». « Supprimer » est ouvert **à tous les rôles** (`:155`, aucune vérification du rôle), alors que V1 le réservait au propriétaire. L'export (`lib/outbox/outbox-policy.ts:600-615`) ne contient que libellé, date et motif : **une vente abandonnée est perdue sans le détail des articles**.
- **Motif** :
  - Les ventes, clôtures, stocks, inventaires, clients et catégories passent par `/sync/push` (`OUTBOX_KINDS.syncOp`, `lib/outbox/outbox-policy.ts:57-102`). Le serveur y renvoie le **nom brut du code** dans `reason` (`AbstractSyncOperationHandler.mapDomainException`, backend `sync/sync/application/handler/AbstractSyncOperationHandler.java:48-51`). Seuls `ProductSyncHandler:236-252` et `CancelSaleSyncHandler:92-105` ajoutent `conflictData.message` en français.
  - Côté app, `classifyPushResult` (`lib/outbox/outbox-policy.ts:782-783`) passe par `readable()` (`:371-375`), qui écarte un code en MAJUSCULES et le remplace par **« L'opération a été refusée par le serveur. »** pour tous les codes. C'est FAUX par perte d'information : V1 disait pourquoi.
  - **TECHNIQUE** : une `IllegalArgumentException` donne `reason = e.getMessage()` en anglais (`AbstractSyncOperationHandler.java:38-39`). On compte 30 messages de ce type dans les handlers, par exemple `"Invalid field: name"` (`CreateStoreSyncHandler.java:58`), `"Invalid requestedStatus: …"` (`SaleSyncHandler.java:147`) et `"Invalid <field>: must be a string"` (`ProductSyncHandler.java:258`). `readable()` et `isTechnicalText()` (`features/sync/utils/sync-presenters.ts:13-18`) ne les filtrent pas, donc **le texte anglais s'affiche tel quel** dans « Motif », dans l'historique (`sync-presenters.ts:80,93`) et dans l'export.
- **Correctif** :
  - Backend, ajout sans effet sur V1 : dans `AbstractSyncOperationHandler`, remplir `conflictData.message = ErrorMessages.of(reason)` pour **tout** REJECTED, et mettre « Données invalides » pour une `IllegalArgumentException`. On généralise ainsi ce que font déjà Product et CancelSale. V1 ne lit `conflictData` que sur APPLIED.
  - App, filet de sécurité : `readable()` doit refuser un texte anglais (préfixes `Invalid `, `not found`, ou aucun caractère accentué ni mot français connu) et le remplacer par le motif par défaut.
  - App : afficher pour une vente le nombre d'articles, le total en FCFA, la boutique et le mode de paiement, à partir des `vars` gardées dans la file. Les mettre dans l'export. Réserver « Supprimer » au propriétaire ou au gérant, et ajouter « Rattacher » (produits, boutique) pour une vente refusée parce qu'un produit ou une boutique n'existe plus.

#### E2. Fiche d'activité d'un membre : dernière activité, alerte 48 h et relance absentes — **gênant**
- **V1** : `team/presentation/widget/employee_activity_sheet.dart:127-197`. La fiche s'intitule « Activité de Prénom Nom ». Elle montre un bandeau **« Sans activité depuis plus de 48 h »** quand `activity.inactive`, puis Dernière connexion (« Aucune connexion »), **Dernière activité**, Aujourd'hui (« N ventes · montant »), Cette semaine et Session (« Connecté sur un appareil » ou « Aucune session active »). Un bouton **« Relancer via WhatsApp »** apparaît pour un membre inactif qui a un numéro.
- **Bref** : `features/user/screens/user-detail-screen.tsx:298-340`. On y trouve dernière connexion, pastille de session, ventes du jour et de la semaine. Il manque la **dernière activité** : `lastActivityAt` est pourtant reçu (`features/user/api/user.mapper.ts:38`) mais jamais affiché. Il manque aussi le **bandeau 48 h** : le champ `inactive` n'est même pas dans `EmployeeActivityDto` (`user.mapper.ts:34-44`), alors que le backend l'envoie (`identity/employee/adapter/in/rest/dto/EmployeeActivityResponseDto.java:21`). La **relance** manque elle aussi, pour la même raison.
- **Correctif (app seulement)** : ajouter `inactive` au DTO, afficher « Dernière activité » et le bandeau, et ajouter « Relancer » par la feuille de partage (jamais `wa.me` dans les tests sur téléphone), avec le texte de V1 (`buildReminderMessage`).

#### E3. Ligne de la liste Équipe : badges et chiffres du jour absents — **gênant**
- **V1** : `team/presentation/widget/employee_card.dart:108-140,644-705`. La ligne montre le nom, la boutique, **« Aujourd'hui : N ventes · montant »**, **« Dernière activité : il y a … »**, un badge **Actif/Inactif**, un badge **« Mot de passe non changé »** (`passwordChangeRequired`) et un badge **« Sans activité 48 h+ »**.
- **Bref** : `features/user/components/user-card.tsx`. La ligne montre le nom, le rôle, la boutique, l'identifiant, le total des ventes et le nombre de factures. L'état actif n'apparaît que par l'opacité et un point de couleur, sans mot. `mustChangePassword` est lu (`user.mapper.ts:81`) mais pas affiché, et il n'y a ni badge 48 h ni ligne « aujourd'hui ».
- **Correctif (app)** : ajouter les trois badges et la ligne du jour, en réutilisant la requête d'équipe déjà en cache (`useMemberActivity`, un seul appel).

#### E4. Définir le mot de passe d'un membre : règle affichée fausse, pas de confirmation — **mineur**
- **V1** : `team/presentation/widget/set_password_bottom_sheet.dart:13-14,121-168`. La fenêtre demande au moins 8 caractères et un chiffre, un champ « Confirmer le mot de passe » (« Les mots de passe ne correspondent pas ») et une confirmation « Définir le mot de passe ? ».
- **Bref** : `user-detail-screen.tsx:425-427`. La règle testée est `newPassword.length < 6`, avec le message `user.details.passwordMinLength` « Le mot de passe doit contenir au moins 6 caractères » (`lib/i18n/locales/fr/user.json:125`). Ensuite `user.api.ts:42` refuse avec « au moins 8 caractères, dont un chiffre » : deux messages contradictoires. Il n'y a pas de champ de confirmation.
- **Correctif (app)** : utiliser `isStrongPassword` (`lib/utils/password-rule.ts`), corriger le texte FR et ajouter le champ de confirmation.

#### E5. Modifier un membre : pas d'avertissement — **mineur**
- **V1** : `team/presentation/page/edit_employee_page.dart:134,319-323`. Le changement de rôle demande « Changer le rôle ? » et précise « Changer le rôle déconnecte l'employé ». Le champ est bloqué avec « Vous ne pouvez pas modifier votre propre rôle ». Pour le téléphone : « Laisser vide pour conserver le numéro actuel ».
- **Bref** : `features/user/screens/user-form-screen.tsx:150-212`. L'enregistrement se fait directement, sans avertissement de déconnexion. Le serveur révoque pourtant les sessions (`STORE_REASSIGNED`, « Votre boutique a été modifiée, veuillez vous reconnecter »).
- **Correctif (app)** : confirmer avant d'enregistrer quand le rôle ou la boutique change.

#### E6. Suppression du compte : cas employé et liste des données — **mineur**
- **V1** : `account/presentation/widget/delete_account_warning_dialog.dart:20-24` liste « Votre boutique et ses paramètres / Toutes vos ventes et clôtures / Votre stock et vos mouvements / Vos employés et leurs accès / Vos rapports et votre historique ». Pour un employé, `account/presentation/page/delete_account_page.dart:263` affiche « Votre compte est lié à $business. Pour supprimer vos données, … ».
- **Bref** : `features/profile/screens/settings-screen.tsx:49,300-350`. La fenêtre a un message général (« passera en lecture seule… 30 jours ») sans la liste. Le bouton est caché pour un non-propriétaire, sans explication.
- **Correctif (app)** : ajouter la liste, et pour un membre afficher la ligne explicative de V1.

#### E7. Conflits de synchronisation : chiffres et dates de version absents — **mineur**
- **V1** : `core/sync/domain/sync_conflict.dart:47-99` et `sync_settings_page.dart:401-419`. Le titre est « Stock négatif — Huile Mayor 1L: -11 unités ». Le détail donne Type, Résolution, Élément, Opération et Date, puis les lignes **Stock précédent**, **Quantité appliquée**, Stock obtenu, et pour une modification écrasée **« Version remplacée du » / « Version conservée du »** (dates).
- **Bref** : `features/sync/utils/sync-presenters.ts:176-187` et `lib/outbox/outbox-policy.ts:749-764`. On a l'opération, le type, l'objet, une phrase « …est passé à -11 dans la boutique », la règle et la date. Il manque `previousStock`, `deltaApplied` et les horodatages LWW (`incomingTimestamp`, `keptTimestamp`, `overwrittenTimestamp`, `winnerTimestamp`). Ces données sont en base (`kv_6s0qob.sync_conflicts_log.conflict_data`) mais ne sont pas montrées. La boutique (`storeId`) n'est montrée nulle part, ni dans V1 ni dans Bref.
- **Correctif (app)** : ajouter les lignes « Stock précédent », « Quantité » et « Version gardée du … ». Optionnellement, ajouter côté backend `storeName` à `conflictData`.

#### E8. Synchronisation : liste des appareils et tentatives — **mineur**
- **V1** : `sync_indicator/presentation/page/sync_settings_page.dart:127-225,500-525`. On voit « Appareils actifs — 30 derniers jours (N) », chaque appareil (« Cet appareil » ou « Autre appareil », « Vu il y a… » ou « Jamais synchronisé »), et dans la file d'attente « temps en file — N tentatives ».
- **Bref** : `features/sync/screens/devices-screen.tsx:26,80-83` ne donne que le **nombre** d'appareils synchronisés sur 30 jours. La liste nominative couvre les sessions, ce qui est MIEUX (fermeture possible). `sync-history-screen.tsx` n'affiche pas le nombre de tentatives.
- **Correctif (app)** : afficher le nombre de tentatives sur une ligne en attente (`attempts` existe dans l'entrée de la file). La liste des appareils synchronisés est optionnelle.

#### E9. Avis : pas de capture d'écran — **mineur**
- **V1** : `feedback/presentation/page/feedback_form_page.dart:74-82,265-285,454-495`. On peut prendre une photo ou en choisir une dans la galerie (« Capture jointe · N Ko », « Retirer la capture »), et l'écran dit « Contexte envoyé automatiquement — … ».
- **Bref** : `features/help/screens/feedback-screen.tsx` (71 lignes). Il n'y a ni capture ni mention du contexte envoyé, alors que `screenContext` est bien envoyé (`:41`).
- **Correctif** : côté app, ajouter la pièce jointe. Côté backend, vérifier que l'API d'avis accepte la capture comme en V1.

## 4. Valeurs techniques

Cette section liste chaque énumération, code ou clé que le backend peut envoyer, et précise pour chacun s'il a un libellé français et ce qui s'affiche pour une valeur inconnue. Les valeurs relevées en base sont celles de `kv_6s0qob`.

### 4.1 Journal d'audit
- `paymentMethod` = `cash`, `mobile_money` (valeurs du client recopiées), affichés bruts — AUD-4.
- Clé `dueDate` → « Due date » (anglais) — AUD-5.
- metadata `kind` = `BUNDLE` / `FORCED` → « Kind : Bundle / Forced » (anglais) — AUD-5.
- Clé `modulesActives` → « Modules actives » ; `pack` → « Pack » (sans libellé) — AUD-5.
- Clé `counts` (objet) : silencieusement perdue — AUD-5.
- Vérifié sans écart : les 106 actions de `AuditLabels.ACTIONS` = `AUDIT_ACTIONS` de l'app (toutes celles présentes en base sont traduites). Les 26 types d'objet sont tous traduits. Toutes les clés JSON de `value_before` / `value_after` / `metadata` présentes dans `kv_6s0qob` sont traduites ou cachées. Les UUID des notes (« Vente <uuid> », « INVENTORY:<uuid> ») sont nettoyés. Les statuts, les rôles et `movementType` sont traduits. Un code inconnu est « humanisé » (jamais brut, mais en anglais si la clé est anglaise).

### 4.2 Caisse et contacts
| Valeur | Où | État |
|---|---|---|
| `PaymentMode` `CASH` / `MOBILE_MONEY` (vente) | `sale-mirror.ts:167` → `cash` / `mobile_money` → `PAYMENT_METHOD_LABELS` (`invoice-detail-screen.tsx:111-117`) | Traduit. Valeur inconnue → `cash` (silencieux) |
| `invoice_payments.method` (`Espèces`, `cash`, `Mobile Money`, `mobile_money`, vide) | `invoice.mapper.ts:119-128` | Traduit. Inconnu → « Autre », vide → « à préciser » : OK |
| `SaleStatus` `COMPLETED` / `CANCELLED` / `PENDING_VALIDATION` | `card-labels.ts:76-79`, `invoice-status-badge.tsx` | Traduit (« Payée », « Annulée », « À valider »). Inconnu → `COMPLETED` |
| `InvoiceStatus` `DRAFT` / `ISSUED` / `PAID` / `CANCELLED` / `CONVERTED` + `paymentState` | `invoice.mapper.ts:99-112` → 5 clés `invoice.statusBadge.*` | Traduit. Pas de clé brute possible |
| `Client comptoir` (nom serveur d'une vente sans client) | `invoice.model.ts:77`, `invoice.mapper.ts:172-174` | Traduit « Client de passage ». Voir C-2 : aussi appliqué à tort aux clients inconnus du téléphone |
| UUID de la vente | `invoice-detail-screen.tsx:540` (titre du partage), `pdf-file-name.ts:23` (`No#XXXXXX`) | **Brut** (C-8) |
| `' XAF'` concaténé | `invoice-create-screen.tsx:327,377` (écran de succès d'une facture, mode facture) | **Brut** : « 12 500 XAF » au lieu de FCFA |
| `Intl … currency: 'XAF'` (21 endroits) | cartes, détail, clients, modèles de ticket | Rendu « FCFA » par ICU fr (vérifié : `12 500 FCFA`) : OK. La V1 affichait « XAF » |
| `'Mobile money'` / suffixe « F » | `day-closure-screen.tsx:158-199` | Codé en dur hors i18n, devise abrégée (C-10) |
| Codes d'erreur de vente (`SALE_NOT_PENDING`, `SALE_ALREADY_CANCELLED`, `SALE_CANCEL_NOT_SAME_DAY`, `SALE_NOT_COMPLETED`, `OPTIMISTIC_LOCK`, `INSUFFICIENT_STOCK`, `FORBIDDEN`, `CLIENT_NOT_FOUND`, `SUPPLIER_NOT_FOUND`) | Serveur `shared/infrastructure/web/ErrorMessages.java:44-222` → `getErrorMessage` (`lib/sdk/api/api.error.ts:5-28`) | Message français du serveur affiché, jamais le code : OK |
| Hors domaine, à signaler | `features/shop/screens/shop-detail-screen.tsx:46` et `features/find-invoice/screens/my-invoices-screen.tsx:17` : `+ ' XAF'` | **Brut** |

### 4.3 Stock, catalogue, inventaire, transferts
| Valeur / source | Ensemble complet (backend) | Valeurs en base `kv_6s0qob` | Libellé Bref | Valeur inconnue |
|---|---|---|---|---|
| `MovementType` (`inventory/stock/domain/entity/MovementType.java`) | SALE, STOCK_ENTRY, TRANSFER_IN, TRANSFER_OUT, ADJUSTMENT, SALE_CANCELLED | les 6 (SALE 60, STOCK_ENTRY 32, ADJUSTMENT 17, TRANSFER_IN 9, TRANSFER_OUT 9, SALE_CANCELLED 5) | les 6 sont traduits (`stockMovements.type_*`) | « Mouvement » (`type_OTHER`), OK |
| Notes de mouvement (`notes`) | texte libre + « Vente <uuid> », « Validation manuelle vente <uuid> », « Annulation vente <uuid> », « Correction vente <uuid> », `INVENTORY:<uuid>`, « Écart constaté à la synchronisation », « Import CSV ligne N », « Stock initial… » | toutes présentes | `notesLabel` du serveur (`MovementNotesLabel`) puis `movementNote` dans l'app (identifiants retirés), OK | — |
| `TransferStatus` (`StockTransfer.java:17`) | IN_TRANSIT, COMPLETED, PENDING_SYNC, CONFLICT | COMPLETED (9) | les 4 sont traduits (`transfer.status_*`) | **clé i18n brute ou repli en anglais** (`t(\`transfer.status_${x.status}\`)`, `transfers-screen.tsx:166`), mineur |
| `InventorySessionStatus` | IN_PROGRESS, VALIDATED, CANCELLED | les 3 | les 3 sont traduits (`inventory.status_*`) | **clé brute** (`inventories-screen.tsx:146`, `inventory-report-screen.tsx:118`), mineur |
| `InventoryScope` / `CountingScope` | FULL, PARTIAL | FULL | traduits (`inventory.scope_*`) | **clé brute**, mineur |
| Colonnes et messages d'erreur de l'import CSV | `nom`, `prix_vente`, `prix_achat`, `cout_transport`, `categorie`, `quantite_initiale`, `seuil_min`, `suivi_stock`, `-` | — | **affichés bruts** dans le rapport du serveur (`product-import-screen.tsx:352`), voir S4 | — |
| Code d'erreur `INSUFFICIENT_STOCK` (transfert) | message + `details.available` | — | message français générique ; la quantité disponible est perdue (S9) | — |
| Type de boutique `storeType` | STORE, WAREHOUSE | — | « Entrepôt » ou icône, OK | — |
| Devise | — | — | `Intl` `currency:'XAF'` (`product-list-screen.tsx:30`, `product-detail-screen.tsx:51`) donne « FCFA » en fr-FR : OK. Le rapport d'inventaire écrit « F » (`inventory-report-screen.tsx:22`, l.129-130 et 199) au lieu de « FCFA » : incohérence, mineur | — |
| Libellé du filtre `untracked` | — | — | « Sans stock » (`product.json:47`) peut se lire comme « en rupture ». Le badge dit « Sans suivi de stock » : FAUX (libellé), mineur, à renommer « Sans suivi » | — |

Aucune valeur de ce domaine n'apparaît à l'écran en code, en identifiant ou en JSON. Les seuls cas bruts sont l'import CSV (S4) et le repli théorique des statuts inconnus.

### 4.4 Pilotage
| Valeur / code | Source | État dans Bref | Priorité |
|---|---|---|---|
| Suffixe « XAF » | shop-detail-screen.tsx:46 (aussi my-invoices-screen.tsx:17, invoice-create-screen.tsx:327,377) | affiché brut | gênant |
| Suffixe « F » au lieu de FCFA | day-closure-screen.tsx:162,195,199 | abrégé non standard | mineur |
| « Mobile money » codé en dur (hors i18n) | day-closure-screen.tsx:162 | FR seulement, autres langues fausses | mineur |
| Clé `plan.taglineFallback` | current-plan-screen.tsx:196 | absente de toutes les langues → clé brute possible | mineur |
| Libellé module « Accès IA externe (MCP) » | public.module_definitions (mcp-access) | sigle affiché | mineur |
| Corps backend « Votre export XLSX est prêt » | ExportJobRunner.java:191 | code de format dans un texte serveur (pareil en V1) ; mettre « Excel » côté backend | mineur |
| Types de notification (couverture) : STOCK_ALERT, STOCK_ALERT_BATCH, EMPLOYEE_STOCK_MODIFIED(_BATCH), EMPLOYEE_PRICE_CHANGED(_BATCH), EMPLOYEE_PRODUCT_CREATED(_BATCH), CSV_IMPORT_DRAFTS_PENDING, SALE_DRAFT_VALIDATED, SALE_PENDING_DRAFT_PRODUCTS, SALE_DRAFT_PRODUCTS_UPGRADED, STOCK_TRANSFER_CREATED, DAY_CLOSED, TREND_UP, TREND_DOWN, INVOICE_OVERDUE, MODULE_EXPIRED, MODULE_DISABLED, EXPORT_READY, EXPORT_FAILED, WHATSAPP_MESSAGE_RECEIVED, PLAN_PAYMENT_CONFIRMED, PAYMENT_*/APP_STORE_*, GLOBAL_ANNOUNCEMENT, PLATFORM_CAMPAIGN, MEMBERSHIP_INVITATION_ACCEPTED | listeners backend ; en base : EMPLOYEE_PRICE_CHANGED, STOCK_TRANSFER_CREATED, STOCK_ALERT, SALE_PENDING_DRAFT_PRODUCTS, DAY_CLOSED, SALE_DRAFT_VALIDATED, EMPLOYEE_STOCK_MODIFIED | Titre et corps sont des textes français du serveur (XAF → FCFA). Chaque type est routé (deep-link.ts:85-102). Type inconnu : reste dans la liste, icône cloche, jamais de code affiché. Défauts : PIL-06 (2 liens groupés) et PIL-09 (icônes) | — |
| Statuts d'export PENDING/RUNNING/READY/FAILED/EXPIRED | ExportJobStatus.java | tous traduits ; un inconnu s'affiche « En attente » (V1 : « Inconnu ») | mineur |
| Formats CSV/XLSX/PDF | ExportFormat.java | CSV / Excel / PDF | OK |
| Jeux d'export (17 clés : sales, sale_items, day_closures, reports, products, categories, stock_levels, stock_movements, stock_transfers, inventory_sessions, inventory_counts, clients, suppliers, employees, stores, audit_log) | *ExportDatasetProvider.java | libellé du catalogue serveur ; clé inconnue → « Export » (exports.ts:229), jamais la clé | OK |
| Types de rapport DAILY / DAILY_COMBINED / WEEKLY | ReportType.java ; base : les 3 | Journalier / Multi-boutique / Hebdomadaire ; inconnu → « Rapport » | OK |
| Statuts d'envoi PENDING / SENT / FAILED / IN_APP_ONLY | DeliveryStatus.java ; base : SENT, IN_APP_ONLY | tous traduits ; inconnu → « En attente » | OK |
| Canaux WHATSAPP / IN_APP_ONLY ; alertes PUSH / WHATSAPP / BOTH | tenant_preferences | traduits (advanced-reports-screen.tsx:43, alerts-screen.tsx) | OK |
| Jour hebdo 0-6 | tenant_preferences.weekly_report_day | `insights.days.*` | OK |
| Tri de rentabilité MARGIN_PCT_DESC, MARGIN_XAF_DESC, CA_DESC, UNITS_DESC | SortOption.java | Marge % / Marge FCFA / CA / Unités | OK |
| Critère de classement CA / SALES_COUNT / AVG_BASKET | RankingMetric.java | CA / Ventes / Panier | OK |
| Niveaux de marge LOSS / LOW / MODERATE / PROFITABLE | MarginLevel.java | couleur seule (voir PIL-12) | mineur |
| Statut boutique STABLE / ATTENTION / EN_BAISSE | dashboard summary | Stable / À surveiller / En baisse | OK |
| Forfaits FREE, PRO, TEAM, BUSINESS, *_TRIAL, PREMIUM(_TRIAL) | public.plans ; tenant : BUSINESS_TRIAL | nom du serveur (`planLabel`) ou Gratuit/Pro/Team/Business ; inconnu → Gratuit | OK |
| Statut d'abonnement ACTIVE / SUSPENDED / EXPIRED | subscriptions | bandeaux (toServerStatus) ; inconnu = actif | OK |
| Catégories de module core / business / premium / platform | ModuleCategory.java | Essentiel / Commerce / Modules avancés ; platform → premium | OK |
| Statut / état de module (TRIAL, ACTIVE, EXPIRED, DISABLED, AVAILABLE / ENABLED, READ_ONLY, DISABLED) | TenantModuleStatus, ModuleState | lignes d'état traduites (my-modules-screen.tsx:107-109) | OK |
| Clés i18n du domaine | script de contrôle sur insights, dashboard, notification, shop, plan, profile, day-closure | seule `plan.taglineFallback` manque ; toutes les clés dynamiques (filter_*, type_*, status_*, sort_*, metric_*, period.*, days.*, categories.*) existent en FR | — |

### 4.5 Compte, équipe, synchronisation, erreurs
| Valeur | Où | Affichée comment | Priorité |
|---|---|---|---|
| Motifs de refus de synchro en anglais (`Invalid field: name`, `Invalid requestedStatus: …`, `Invalid <field>: must be a string`, ≈30 messages `IllegalArgumentException` des handlers) | backend `AbstractSyncOperationHandler.java:38-39` → app `outbox-policy.ts:371-375,783`, `blocked-operations-screen.tsx:150`, `sync-presenters.ts:80,93`, export | **brute, en anglais** | bloquant (avec E1) |
| Codes de refus de synchro (`DAY_ALREADY_CLOSED`, `STORE_NOT_ACTIVE`, `PRODUCT_NOT_FOUND`, `PLAN_LIMIT_EXCEEDED`, `SALE_NOT_PENDING`, `INVENTORY_*`…, soit tout `ErrorCode` sauf Product/CancelSale) | `reason` de `/sync/push` | pas brute, mais **tous remplacés par le même « L'opération a été refusée par le serveur. »** (V1 : 40 libellés distincts) | bloquant (avec E1) |
| `deviceLabel` hérité « Redmi 13C · Redmi/gale_global/gale:15/AP3A.240905.015.A2/OS2.0.208.0.VGPMIXM:user/release-keys 15 » (vu dans `public.refresh_tokens`) | `devices-screen.tsx:115` via `deviceName()` (`sync-presenters.ts:210-212`). `isTechnicalText` ne le détecte pas | brute (sessions ouvertes avant le correctif K30, jusqu'à leur expiration) | mineur. Correctif : `deviceName()` coupe après le premier « · » quand la suite contient `/` ou `:` |
| `baseRole` (`MANAGER`, `EMPLOYEE`, `VIEWER`) | `roles-screen.tsx:59` `baseLabel = … ?? b` | brute quand la liste des rôles n'est pas chargée (puces du formulaire) | mineur. Correctif : repli FR local (Gérant/Vendeur/Lecteur) |
| Rôle de connexion | `auth.mapper.ts:49` `i18n.t('user.roles.'+role, { defaultValue: role })` | les 5 valeurs `toAppRole` sont toutes traduites (`user.json`), sans risque aujourd'hui | — |
| `fallbackLng: 'en'` | `lib/i18n/i18n.config.ts:163` | **toute clé absente du français s'affiche en anglais**. Le contrôle statique (`t('…')` littéraux de toute l'app) ne trouve que 3 clés absentes en FR, aucune dans ce domaine : `otp.invalidCode` (find-invoice/verify-otp-screen.tsx:26, absente aussi en EN : **la clé brute s'affiche**), `plan.taglineFallback` (current-plan-screen.tsx:196, clé brute), `invoice.add.payment.interest` (step-recap.tsx:374). Hors domaine, à router vers les lots concernés | gênant (hors domaine) |
| Erreurs REST du serveur | `lib/sdk/api/api.error.ts:5-30` | OK : `data.error` vient de `ErrorMessages.FR_MESSAGES` (235 entrées, un test garde chaque `ErrorCode`), toujours en français. Repli réseau en FR | — |
| Erreurs locales `throw new Error(...)` | `features/authentication/hooks/use-login-with-google.ts:40` « Google Sign-In: aucun ID token reçu », `use-login-with-apple.ts:22`, `client-auth/hooks/use-client-invoices.ts:10` « No client token » (EN), `insights/services/local-export.ts:84-85` « local-empty » / « share-unavailable » (si non interceptés) | à vérifier : `getErrorMessage` renvoie `error.message` (`api.error.ts:26`) | mineur |
| Types de conflit (`STOCK_NEGATIVE`, `STOCK_FLOORED`, `LAST_WRITE_SUPERSEDED`, `LAST_WRITE_WINS`), stratégies (`DELTA_SUM`, `LAST_WRITE_WINS`), entités (`PRODUCT`, `CLIENT`, `SUPPLIER`, `STORE`, `CATEGORY`, `EXPENSE`, `stock_level`) | `sync-presenters.ts:137-157` | les 4, les 2 et les 7 valeurs produites par le backend sont toutes traduites. Une valeur inconnue donne « Conflit résolu par le serveur », sans objet | — |
| Types d'opération de synchro | `sync-presenters.ts:118-135` + `OUTBOX_KINDS` | toutes traduites. Une valeur inconnue donne « Opération synchronisée » | — |
| Libellés des permissions et des modules (rôles personnalisés) | backend `PermissionCatalog` + manifestes `displayName` (25 modules, tous en FR) | OK, et une permission sans libellé n'est jamais proposée | — |
| Statuts de l'historique de synchro | `common.json syncHistory.status` (6 valeurs) | OK | — |

#### Hors domaine repéré
- `otp.invalidCode` et `plan.taglineFallback` affichent la clé brute (portail client, abonnement). Voir la ligne `fallbackLng` ci-dessus.

## 5. Verdict final après P07 (29/11/2026, passage sur téléphone)

Tous les points AUD-1…7, C-1…12, S1…S11, PIL-01…12, E1…E9 et la section « Valeurs techniques » sont corrigés (story P07, app `feat/parite-keevo-v1` jusqu'à `e17ed23`, API `refonte/modulaire` jusqu'à `6056ce8f`). Chaque ligne du tableau §2 a été ouverte sur le Redmi (ou l'émulateur pour les partages, plusieurs comptes et l'inscription), capturée et comparée à V1. Détail, captures et constats : `screens/P07/P07.md`.

| Ligne | V1 | Verdict initial | Verdict final P07 |
|---|---|---|---|
| R01 | `features/audit/presentation/page/audit_log_page.dart` (Historique des actions) | MANQUE (phrase « qui a fait quoi », regroupement par jour, t | OK |
| R02 | `features/audit/presentation/page/audit_entry_detail_page.dart` (Détail de l'act | MANQUE (Rôle, Appareil, Source, phrase) + TECHNIQUE (quelque | OK |
| R03 | `pos/page/pos_page.dart` (catalogue, recherche, catégories, « Créer '…' à la vol | IDENTIQUE/MIEUX | OK |
| R04 | `pos/page/pos_placeholder_page.dart` + état vide de `pos_page.dart:616-637` | MANQUE + FAUX (C-7) | OK |
| R05 | `pos/widget/product_card.dart` (« Rupture », « N en stock ») | IDENTIQUE | OK |
| R06 | `pos/widget/pos_speed_dial.dart` (Clôturer / Produit) | IDENTIQUE (le vendeur y a accès) | OK |
| R07 | `pos/widget/cart_pill.dart` | IDENTIQUE | OK |
| R08 | `pos/widget/cart_bottom_sheet.dart` (lignes, prix négocié « modifié », stock ini | IDENTIQUE | OK |
| R09 | `pos/widget/discount_sheet.dart` (% ou montant, « Supprimer la réduction ») | IDENTIQUE | OK |
| R10 | `pos/page/checkout_page.dart` (mode, montant reçu, monnaie, réf. MoMo, client) | IDENTIQUE | OK |
| R11 | `pos/page/sale_success_page.dart` | MIEUX | OK |
| R12 | `pos/page/sales_history_page.dart` (+ carte `_SaleHistoryCard`) | MANQUE (C-6) | OK ; OK |
| R13 | `pos/page/sale_detail_page.dart` | FAUX (C-1, C-2, C-4), MANQUE (C-3, C-5), TECHNIQUE (C-8) | OK ; OK |
| R14 | `pos/page/pending_sales_page.dart` | IDENTIQUE (filtre au lieu d'une page) | OK |
| R15 | `pos/page/pending_sale_detail_page.dart` (valider / annuler) | IDENTIQUE, sauf C-9 | OK ; OK |
| R16 | `pos/widget/day_summary_bottom_sheet.dart` + `day_close_success_overlay.dart` | IDENTIQUE/MIEUX, sauf C-10 | OK |
| R17 | `contact/page/client_list_page.dart` | MIEUX, sauf C-11 | OK |
| R18 | `contact/page/client_form_page.dart` (ouvert aussi au toucher d'une ligne) | MIEUX | OK |
| R19 | `contact/page/supplier_list_page.dart` | IDENTIQUE/MIEUX, sauf C-11 | OK |
| R20 | `contact/page/supplier_form_page.dart` (+ choix des produits) | MANQUE (C-12) | OK |
| R21 | catalog/page/catalog_page.dart (onglets Actifs/Archivés/Rupture/Stock bas, broui | IDENTIQUE/MIEUX (compteurs par puce, tri, filtre par boutiqu | OK ; OK |
| R22 | catalog/widget/product_card.dart (REF, prix, stock, badges Jamais stocké/Archivé | IDENTIQUE (actions déplacées sur la fiche, ce qui est assumé | OK |
| R23 | catalog/widget/draft_validation_banner.dart | IDENTIQUE | OK |
| R24 | catalog/page/categories_page.dart | MIEUX (nombre de produits, réactivation, catégories inactive | OK |
| R25 | catalog/page/csv_import_page.dart (choix du fichier, modèle, correspondance des  | TECHNIQUE (erreurs renvoyées par le serveur : nom de colonne | OK |
| R26 | catalog/page/product_form_page.dart + widget/pricing_calculator_widget.dart | MANQUE (ligne « Coût total », alerte « vous vendez à perte » | OK |
| R27 | catalog/page/stock_history_page.dart | MANQUE (période libre, « avant → après ») | OK |
| R28 | catalog/widget/stock_level_widget.dart (stock par boutique, seuil, badge Stock b | IDENTIQUE (le badge « Stock bas » par boutique n'est rendu q | OK |
| R29 | catalog/widget/stock_entry_bottom_sheet.dart | IDENTIQUE | OK |
| R30 | catalog/widget/stock_adjust_bottom_sheet.dart (raison obligatoire) | IDENTIQUE | OK |
| R31 | catalog/widget/stock_threshold_bottom_sheet.dart | IDENTIQUE (l'aide « 0 = pas d'alerte » n'y est pas) | OK |
| R32 | catalog/widget/cross_store_availability_bottom_sheet.dart | IDENTIQUE pour le propriétaire ; pour l'employé, écart assum | OK |
| R33 | catalog/widget/create_draft_product_bottom_sheet.dart (vente avec produit inconn | MANQUE (les « Produit(s) existant(s) » ne sont pas proposés) | OK |
| R34 | inventory/page/global_stock_overview_page.dart + store_stock_card + store_produc | MIEUX (valeur au prix d'achat, à racheter, recherche toutes  | OK |
| R35 | inventory/page/inventory_launch_page.dart + session_history_card + active_sessio | MANQUE (heure absente de l'historique) | OK |
| R36 | inventory/widget/inventory_config_bottom_sheet.dart | IDENTIQUE | OK |
| R37 | inventory/page/inventory_counting_page.dart + inventory_row | IDENTIQUE | OK |
| R38 | inventory/widget/quick_add_product_sheet.dart | IDENTIQUE | OK |
| R39 | inventory/page/inventory_gap_report_page.dart + gap_report_summary_header, gap_r | FAUX (partage signé « Utilisateur ») + MANQUE (rapport détai | OK ; OK |
| R40 | inventory/widget/product_detail_bottom_sheet.dart (détail d'une ligne d'écart) | MANQUE | OK |
| R41 | inventory/page/transfer_history_page.dart | MANQUE (heure ; produit inconnu affiché « — ») | OK |
| R42 | inventory/widget/transfer_form_bottom_sheet.dart | IDENTIQUE (le message d'erreur « stock insuffisant » ne donn | OK |
| R43 | audit/page/stock_movements_page.dart + widget/stock_history_widget.dart | MIEUX (produit, boutique, auteur, filtres) sauf la boutique  | OK |
| R44 | dashboard/page/dashboard_page.dart (propriétaire) | MANQUE (Top produits 7 j, Transactions du mois, Panier moyen | OK |
| R45 | dashboard/page/dashboard_page.dart (employé) | IDENTIQUE/MIEUX | OK |
| R46 | dashboard/page/store_dashboard_page.dart | MANQUE + TECHNIQUE (« XAF », employés, moins vendus, graphiq | OK |
| R47 | profitability/page/product_profitability_list_page.dart | IDENTIQUE (tri, période, boutique, ligne cliquable) ; badge  | OK |
| R48 | profitability/page/product_profitability_detail_page.dart | IDENTIQUE (prix catalogue/achat/transport, unités, CA, coût, | OK |
| R49 | profitability/page/store_performance_page.dart | IDENTIQUE (rang, CA, ventes, panier, écart, produit phare, c | OK |
| R50 | profitability/page/seller_leaderboard_page.dart | IDENTIQUE (périodes, critère, rang, « Propriétaire », panier | OK |
| R51 | reports/page/owner_reports_page.dart | IDENTIQUE (organisation différente) | OK |
| R52 | reports/page/reports_page.dart (onglet Jour) | MANQUE + TECHNIQUE (montants « F », bandeau ventes en attent | OK |
| R53 | reports/page/report_history_page.dart + widget/report_history_card.dart | IDENTIQUE/MIEUX (Tous/Journalier/Hebdo, boutique, employé, p | OK |
| R54 | reports/page/report_detail_page.dart | IDENTIQUE/MIEUX (infos d'envoi, texte intégral copiable, ren | OK |
| R55 | export/page/export_page.dart | IDENTIQUE (jeux + « Tout », CSV gratuit, Excel/PDF + modèle, | OK |
| R56 | export/page/local_export_page.dart | MANQUE (5 jeux au lieu de 16, un seul à la fois, pas de filt | OK |
| R57 | export/page/my_exports_page.dart | MANQUE (heure de création/expiration, période, boutique, lig | OK |
| R58 | notifications/page/notifications_page.dart + widget/notification_card.dart | IDENTIQUE/MIEUX (tous les types du serveur routés, suppressi | OK |
| R59 | settings/page/settings_page.dart | IDENTIQUE (entrées réparties dans Modules/Profil) | OK |
| R60 | settings/page/account_page.dart | IDENTIQUE | OK |
| R61 | settings/page/report_preferences_page.dart | IDENTIQUE (fin de journée, hebdo + jour + heure, inventaire, | OK |
| R62 | settings/page/subscription_page.dart | IDENTIQUE/MIEUX (forfait, dates, jauges boutiques/produits/m | OK |
| R63 | settings/widget/plan_limit_bottom_sheet.dart | IDENTIQUE | OK (note) |
| R64 | stores/page/stores_list_page.dart + widget/store_card.dart | IDENTIQUE (badge Entrepôt, actif/inactif) ; mot « Désactivée | OK ; OK |
| R65 | stores/widget/store_form_bottom_sheet.dart | FAUX (adresse obligatoire alors qu'elle est facultative en V | OK |
| R66 | (réglages) Mes modules | TECHNIQUE mineur (« Accès IA externe (MCP) ») — PIL-11 | OK |
| R67 | auth/…/auth_page.dart | IDENTIQUE/MIEUX (OTP, Google/Apple, messages serveur FR) | OK |
| R68 | auth/…/forgot_password_page.dart | IDENTIQUE | OK |
| R69 | auth/…/reset_password_page.dart | IDENTIQUE | OK |
| R70 | auth/…/password_change_page.dart (mot de passe temporaire) | IDENTIQUE | OK |
| R71 | auth/…/user_password_change_page.dart | IDENTIQUE | OK |
| R72 | auth/…/tenant_picker_page.dart | MIEUX (V1 affichait le `tenantCode` technique « kv_… » sous  | NON JOUABLE |
| R73 | auth/…/previous_account_data_dialog.dart | IDENTIQUE | NON JOUÉ (note) |
| R74 | account/…/delete_account_page.dart | MANQUE (cas employé) | OK |
| R75 | account/…/delete_account_warning_dialog.dart | MANQUE (liste des données supprimées) | OK |
| R76 | onboarding/…/onboarding_page.dart | IDENTIQUE | OK |
| R77 | onboarding/…/sector_selection_page.dart | IDENTIQUE | OK |
| R78 | onboarding/…/shop_name_page.dart | IDENTIQUE | OK |
| R79 | onboarding/…/terms_page.dart | IDENTIQUE | OK |
| R80 | team/…/team_page.dart | IDENTIQUE (filtres rôle, recherche, vide) | OK |
| R81 | team/…/employee_card.dart (ligne de liste) | MANQUE (badges, activité du jour) | OK |
| R82 | team/…/employee_activity_sheet.dart | MANQUE (dernière activité, alerte 48 h, relance) | OK |
| R83 | team/…/create_employee_page.dart | IDENTIQUE (le propriétaire choisit le mot de passe : plus de | OK |
| R84 | team/…/edit_employee_page.dart | MANQUE (avertissement changement de rôle / boutique) | OK |
| R85 | team/…/set_password_bottom_sheet.dart | FAUX (règle affichée 6 car., pas de confirmation) | OK |
| R86 | team/…/temp_password_bottom_sheet.dart | IDENTIQUE (adapté) | OK |
| R87 | sync_indicator/…/blocked_operations_page.dart + widget/quarantined_operations_se | MANQUE + TECHNIQUE + FAUX | OK (partie produit) ; OK |
| R88 | sync_indicator/…/sync_conflict_log_page.dart (+ onglet Conflits de sync_settings | MANQUE (détails chiffrés) | OK |
| R89 | sync_indicator/…/sync_settings_page.dart (Historique / File d'attente / Appareil | MANQUE (liste des appareils, tentatives) / MIEUX (sessions f | OK |
| R90 | sync_indicator/…/sync_detail_bottom_sheet.dart | IDENTIQUE (bandeaux + liens, synchro par tirer-pour-actualis | OK |
| R91 | help/…/help_tutorials_page.dart | IDENTIQUE | OK |
| R92 | feedback/…/feedback_form_page.dart | MANQUE (capture d'écran) | OK |
| R93 | (pas de V1) rôles personnalisés | IDENTIQUE (libellés FR servis par `PermissionCatalog`) + 1 r | OK |
| R94 | (pas de V1) appareils connectés | MIEUX + 1 valeur technique héritée | OK |

Bilan : 92 lignes OK sur 94 ; R72 (sélecteur d'entreprise) et R73 (données du compte précédent) non jouables sur le banc, vérifiées en P02. Valeurs techniques : aucune valeur brute vue (codes, identifiants, XAF, « F », anglais) sur les écrans passés ; exports Excel/PDF et notification de clôture en FCFA.
