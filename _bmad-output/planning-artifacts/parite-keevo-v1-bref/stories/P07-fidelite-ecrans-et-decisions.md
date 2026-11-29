---
title: 'P07 — Fidélité écran par écran et décisions produit (fidelity audit gaps + owner decisions of 2026-11-29)'
type: 'feature'
created: '2026-11-29'
status: 'done'
baseline_revision: '859e88e945ba21a6f653123931ad81383f4936df'
backend_baseline_revision: 'e4a7b04d898db6cb989e73952870f22e40134ba7'
review_loop_iteration: 0
followup_review_recommended: true
context:
  - '{project-root}/_bmad-output/planning-artifacts/parite-keevo-v1-bref/SPEC.md'
  - '{project-root}/_bmad-output/test-artifacts/parite-v1-bref-2026-11-28/fidelite-ecrans.md'
warnings: ['multiple-goals', 'oversized']
deferred: []
---

<intent-contract>

## Intent

**Problem:** The 2026-11-29 screen-by-screen audit (`fidelite-ecrans.md`, 91 rows, 51 points: 1 blocker, 19 bothersome, 31 minor, plus a « Valeurs techniques » section) shows that Bref still loses V1 information or shows technical values: the audit log (« qui a fait quoi ») lost the V1 sentence and the Qui / Quoi / Sur quoi / Quand et où sections, blocked operations lose the operation content and reason, several screens show XAF / F, English keys or raw codes. The owner also took 4 product decisions on 2026-11-29. Owner, verbatim: « toutes, je dis bien toutes les fonctionnalités et écrans de keevo ont bien été rapatriés et marchent bien … le qui a fait quoi de bref retournait des valeurs techniques au lieu d'un écran de détail comme dans keevo, vérifie bien tout cela, c'est extrêmement important ».

**Approach:** Fix every audit item (AUD-1..7, C-1..12, S1..S11, PIL-01..12, E1..E9, every « Valeurs techniques » line; duplicates once: C-10 = PIL-07, XAF/F currency) in the app, with additive V1-2.0.1-compatible backend changes where the API lacks data; implement the 4 decisions (V1 free features grandfathered server-side, sends/payments off, free-format SKU, per-day closure catch-up capped at 7 days); then verify every one of the 91 rows and every audit action family on the Redmi (emulator for sharing / multi-device) until 100 % OK.

## Boundaries & Constraints

**Always:**
- App: worktree `/var/tmp/keevo-e2e/bref-parite`, branch `feat/parite-keevo-v1`, French commit messages ending with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`, push only that branch to `origin`. French labels only, no UUID / raw code / enum / JSON / English / `XAF` / « F » on screen, in exports or in shared texts; amounts through the common FCFA formatter (`formatFcfa`, or `Intl` fr `currency:'XAF'` which renders FCFA).
- Backend: `keevo/backend`, branch `refonte/modulaire`; additive only (new nullable fields, new endpoints, new optional params, new columns with defaults), every existing response keeps its fields and meaning for V1 2.0.1 clients; tests run class by class / package by package, never the whole suite; each commit pushed to `origin` and `origin2`, then `develop` fast-forwarded on both remotes. Never deploy.
- Colours: never change a Bref colour (P06 lock, `scripts/contrast.test.mjs` stays green); new UI uses existing tokens only.
- FUS-NFR11: no per-row request or query loops (one query per page, set-based SQL, joins instead of N+1), pagination kept, React Query caches with correct invalidation.
- Real sends and payments stay off (decision 2): no real SMS, WhatsApp, e-mail, push or payment in any test.

**Never:**
- No tenant `kv_11b5zm`, no prod, no Bref production DB, no deploy, no other AI/bref branch, no `.env*` / `bref-env.zip` / secrets committed.
- Never open a share sheet / WhatsApp / wa.me / dialer on the Redmi; never airplane mode (cut network with the relay).
- No videos (owner: later). Nothing to `deferred-work.md`.

## I/O & Edge-Case Matrix

| Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----------|--------------|---------------------------|----------------|
| Audit sentence, stock sale | `STOCK_ADJUSTED`, `valueAfter.movementType=SALE`, actor Awa, entityLabel « Huile Mayor 1L » | list + detail: « Awa a vendu Huile Mayor 1L » | unknown movementType → « Awa a ajusté le stock de Huile Mayor 1L » |
| Audit sentence, self transfer | `STOCK_ADJUSTED` TRANSFER_OUT by the connected user, metadata `destinationStoreName=B` | « Vous avez transféré du stock de Riz 5 kg vers B » | no counterpart → no « vers » tail |
| Audit sentence, cancelled sale | `SALE_CANCELLED`, Sale, total 4500 | « Paul a annulé une vente de 4 500 FCFA » | no total → « … une vente » |
| Audit unknown action | action not in table | « X a effectué « Libellé humanisé » » in French words, never the raw code | — |
| Audit values | `paymentMethod=cash/mobile_money`, `dueDate`, `kind=BUNDLE/FORCED`, `modulesActives`, `pack`, `counts={clients:12}` | « Espèces », « Mobile Money », « Échéance », « Type : Pack appliqué / Désactivation forcée », « Modules activés », « Pack », one line per count (« Clients importés : 12 ») | any key without label → test fails |
| Grandfathered FREE V1 tenant | tenant flagged `migrated_from_v1`, plan FREE | modules alerts, report-config, advanced-reports, profitability, counting = enabled in `/tenants/me/modules` and on every gated endpoint; employee limit 3 | owner can still switch them off |
| New FREE tenant | not flagged, plan FREE | the same 5 modules stay locked (`MODULE_NOT_ENTITLED`) | — |
| SKU free format | create/update/sync/CSV with `sku="abc-12/x"` | accepted, stored trimmed (max 20) | duplicate → 422 « Cette référence est déjà utilisée par <nom> »; > 20 chars → 422 French message |
| Closure catch-up | store last closed 3 days ago, scheduler fires today after the report hour | 3 closures (D-2, D-1, D), each with that day's sales and its own report; only D notified / WhatsApp-sent; D-2, D-1 reports in history as « Dans l'app » | gap > 7 days → only the last 7 days are closed; older sales fall in the first catch-up closure's « Période » |
| Blocked sale | sale refused by `/sync/push` with `DAY_ALREADY_CLOSED` | card: « Vente — 3 articles — 4 500 FCFA », « Boutique : … », mode, « Motif : La journée est déjà clôturée » | English reason → default French reason; seller has no « Supprimer » |
| i18n missing key | a `t('literal')` key absent from fr | `pnpm test` fails, naming the key | — |

</intent-contract>

## Code Map

App root `/var/tmp/keevo-e2e/bref-parite` (shortened `app:`); backend `keevo/backend/src/main/java/com/keevo/` (shortened `be:`). V1 code: `git -C /home/toor/Project/FreeLance/AI/Keevo show origin2/release/2.0.x:keevo/app/lib/<path>`. Every audit item cites its exact V1 and Bref lines in `fidelite-ecrans.md` §3 — read the item there before fixing it.

**Audit log**
- `app:features/governance/screens/audit-screen.tsx` (list, `useInfiniteQuery` `GET /audit`, row L190-210, period default 7d L56, offline L181), `audit-detail-screen.tsx` (facts L59-64, sale link via `useLocalInvoice` L122-128), `utils/audit-presenter.ts` (`humanize` L66, `formatValue` L144-176, `auditChanges` L210, `auditContext` L263, `objectText` L288-310), `utils/audit-labels.ts` (hand copy of `keevo/contracts/export-datasets.json`), test `scripts/audit-presenter.test.mjs` + fixture `scripts/fixtures/export-datasets-audit.json`.
- V1: `features/audit/presentation/audit_presenter.dart` (`sentence` L421-463, `transferCounterpart` L468-480, `stockMovementPhrase` L486-494, `sourceLabel`/`deviceLabel` L562-591, `dayHeader` L626-634), pages `audit_log_page.dart`, `audit_entry_detail_page.dart` L85-195. Verb table: port the full `AuditInfo` table (label | phrase | takesObject | fallbackObject | reflexive) from the V1 presenter; elision « de » + vowel → « d' ».
- `be:shared/infrastructure/export/AuditLabels.java` (ACTIONS L24, ENTITY_TYPES L152, FIELDS L181, VALUES L299, CONTEXT L350, HIDDEN_KEYS L369, CODE_KEYS L380); contract `keevo/contracts/export-datasets.json` regenerated by `mvn -o test -Dtest=ExportContractFileTest -Dexport.contract.write=true`.
- `be:shared/infrastructure/web/AuditEventListener.java`: action literals in `write(actor, tenant, "ACTION", "Entity", …)` (9th arg = entityLabel), `writeRaw` L1281; `paymentMethod` L1049, L1092; `dueDate` L1088; null labels: USER_AUTHENTICATED L214, EMPLOYEE_UPDATED L577, EMPLOYEE_PASSWORD_SET_BY_OWNER L596, PRODUCT_ACTIVATED L824, STOCK_FORCED_ZERO L894, INVENTORY_COUNT_SAVED ~L955; `forcedProducts` L862; transfer counterpart metadata L368-371. `be:shared/module/application/ModuleLifecycleService.java` `pack`/`modulesActives`/`statut` L805-807, `kind` L930. `be:migration/application/step/FinalizeStep.java` `counts` L101.
- `be:shared/infrastructure/web/dto/AuditEntryResponse.java` (no role; `AuditPort.AuditEntryRecord.actorRole` exists, filled `AuditLogRepositoryAdapter.java:274`), `AuditController.java` (`GET /api/v1/audit`, from/to optional → all dates).

**Caisse / contacts**
- `app:lib/database/sale-mirror.ts` (`initialPayment` L166, client L147-156, items L136-145), `lib/database/sync.ts:393-395` (`cancelledAt = updatedAt`), `features/invoice/screens/invoice-detail-screen.tsx` (paid L167-171, header L598-601, payment card L660-677, cancelled L623, share title L540, cancel/correct sheets L988-1046), `utils/pdf-file-name.ts:23`, `components/invoice-card.tsx:92-97`, `features/pos/screens/pos-screen.tsx` (empty L646-676, draft modal L230-260), `features/governance/screens/day-closure-screen.tsx` (L158-205), `features/customer/screens/customer-list-screen.tsx:44-48`, `features/supplier/screens/suppliers-screen.tsx:107`, `components/product-picker.tsx:32,66-82`, `supplier-rules.ts:29-40`.
- `be:commerce/sale/adapter/in/rest/SaleHistoryController.java` `toHistoryDto` L109-127, `dto/SaleHistoryItemDto.java`; `be:sync/sync/application/provider/SaleDeltaProvider.java` columns L54-56, `mapSale` ~L108. No `GET /sales/{id}` exists.

**Stock**
- `app:features/inventory/screens/inventory-report-screen.tsx` (share L79-85, header L118, rows L160-205, « F » L22,129-130,199), `inventories-screen.tsx:146-147`, `features/product/components/movement-row.tsx:26-53`, `utils/stock-movements.ts:73`, `features/product/screens/product-import-screen.tsx:352`, `product-form-screen.tsx:412-445`, `features/transfer/screens/transfers-screen.tsx:91,166-168`, transfer modal `components/new-transfer-modal.tsx`, `hooks/use-product-suggestions.ts`.
- `be:inventory/counting/adapter/in/rest/InventoryReportController.java:80` (`"Utilisateur"`), `domain/service/InventoryReportTextFormatter.java:76` (`formatDetailedText`), `shared/infrastructure/security/CurrentActor.java:210` (`actorLabel()`); `be:inventory/stock/domain/port/out/StockMovementJournalPort.java` (JournalRow), `adapter/out/persistence/JdbcStockMovementJournal.java`, `StockOperationService` (already has `counterpartStoreId`, ~L139-146), `db/modules/inventory/` (latest V4); `be:inventory/transfer/adapter/in/web/dto/StockTransferResponseDto.java`, `StockTransferController.java:131`.

**Pilotage**
- `app:features/dashboard/components/owner-overview.tsx:75-150`, `utils/dashboard-series.ts:24-36`, `features/shop/screens/shop-detail-screen.tsx` (L46 XAF, L237-272), `features/find-invoice/screens/my-invoices-screen.tsx:17`, `features/invoice/screens/invoice-create-screen.tsx:327,377`, `features/insights/screens/exports-screen.tsx:307,411`, `utils/exports.ts:67`, `utils/local-csv.ts:11`, `features/notification/utils/deep-link.ts:43,94`, `api/notification.mapper.ts:21-29`, `features/user/screens/current-plan-screen.tsx:196`, `plan.mapper.ts:124`, `features/dashboard/screens/my-modules-screen.tsx:40`, `features/shop/screens/shop-form-screen.tsx:115`, `shops-screen.tsx:77`, `insights/screens/profitability-screen.tsx:235-238,278`, `report-history-screen.tsx:47`.
- `be:reporting/dashboard/adapter/in/rest/dto/DashboardSummaryResponseDto.java` (StoreOverviewDto L66-77 has per-store daily/weekly/monthly/yearlyCA + employeeCount; top/worst only global L20-21), `be:reporting/export/application/service/ExportJobRunner.java:189-191`, `src/main/resources/keevo/modules/mcp-access/module.json:4`.

**Compte / équipe / sync / i18n**
- `app:features/sync/screens/blocked-operations-screen.tsx:33-36,137-157`, `lib/outbox/outbox-policy.ts` (`readable` L371-375, `classifyPushResult` L782-783, export L600-615, conflicts L749-764), `features/sync/utils/sync-presenters.ts` (L13-18, 80, 93, 176-187, `deviceName` L210-212), `sync-history-screen.tsx`, `devices-screen.tsx`, `features/user/screens/user-detail-screen.tsx` (L298-340 activity, L383-451 reset), `api/user.mapper.ts:34-44,81`, `components/user-card.tsx`, `user-form-screen.tsx:150-212`, `features/profile/screens/settings-screen.tsx:279-350`, `features/help/screens/feedback-screen.tsx`, `features/governance/screens/roles-screen.tsx:59`, `lib/utils/password-rule.ts`.
- `app:lib/i18n/i18n.config.ts` (merge L106-137 one level deep, detection L152-171, `fallbackLng:'en'` L163); module tiles `features/dashboard/hooks/use-module-items.ts` (L114 `dashboard.modules.stockMovements`, L145 `product.categories.title`). Emulator locale is `en-US`, Redmi `en-GB`: an `en` device runs the app in English.
- `be:shared/application/port/sync/AbstractSyncOperationHandler.java:28,38-51`, `shared/infrastructure/web/ErrorMessages.java` (`of` L261); `be:feedback/feedback/adapter/in/rest/FeedbackController.java:36,60-66`, `sync/sync/application/handler/SubmitFeedbackSyncHandler.java:55-62` (no screenshot; V1 sent `screenshotBase64` ≤ 500 KB, ignored by V1 server).

**Decisions**
- D1: `be:shared/module/application/ModuleStateRules.java:54-73` (`stateOf`), `PlanModuleRows.java:100-144` (`rowFor`, `granted`), `PlanModuleRowSyncService.java:138-150`, `TenantModuleStatePort.TenantRows`, `JdbcTenantModuleStateStore` (plan query ~L66), `ModuleRegistryService.java:99-181` (request-scoped cache, `evict`). Plan limits `public.plan_profiles` (FREE employees 1, V1 had 3: V1 `PlanType.java:10-11`). Public Flyway latest V94 → use V95. V1 ended at public V27; refonte starts V28.
- D3: `be:catalog/product/domain/entity/Product.java:26,114-117,157`, `application/usecase/ProductReferenceRules.java:20-47`, `CreateProductUseCase.java:177,234-250`, `UpdateProductUseCase.java:198-203`, DTOs `CreateProductRequestDto.java:26`, `UpdateProductRequestDto.java:19`, `adapter/out/csv/ProductCsvRowFactory.java:25,69-71`; tests `CreateProductUseCaseTest` L241-274, `UpdateProductUseCaseTest:503`, `ProductSyncHandlerTest:586`. App `features/product/utils/catalog-rules.ts:205-230` (no KEV check, dead `skuRefusalText`). V1 2.0.1 app: check `keevo/app/lib` for any KEV regex applied to received products.
- D4: `be:commerce/sale/application/service/DayClosureAutoScheduler.java:110-196`, `CloseDayService.java:48-137` (`MAX_BACKDATE` 7 d L51, forward-only L87-93), `commerce/api/ClosureWindow.java`, `ClosurePeriodService.java`, `DayClosedEvent`; listeners `reporting/report/application/service/EndOfDayReportListener.java:66-131`, `AbstractReportGenerator.java:49-140` (IN_APP_ONLY L105), `messaging/notification/application/listener/DayClosureWhatsAppListener.java:76-110`, `DayClosureNotificationListener.java:55-96`, `MultiStoreSummaryService`. Tests: `DayClosureAutoSchedulerTest`, `CloseDayServiceTest`, `ClosureWindowTest`, `EndOfDayReportListenerTest`.

## Tasks & Acceptance

Implementation is dispatched in four parallel parts (scale): **Part BE** (all backend), **Part APP-1** (audit log + stock), **Part APP-2** (caisse/contacts + pilotage + currency), **Part APP-3** (compte/équipe/sync + i18n + residual technical values). App parts code against the API contract below; they do not commit (the orchestrator commits per part); Part BE commits and pushes itself.

**API contract added by Part BE (all additive):**
- `GET /api/v1/audit` and `/{id}`: new field `actorRole` (`OWNER|MANAGER|EMPLOYEE|…|null`). Labels added to `AuditLabels` (FIELDS `dueDate`→« Échéance », `modulesActives`→« Modules activés », `pack`→« Pack », `forcedProductNames`→« Produits forcés à zéro »; CONTEXT `kind`→« Type »; VALUES `BUNDLE`→« Pack appliqué », `FORCED`→« Désactivation forcée », lower-case payment codes `cash`, `mobile_money`, `card`, `bank_transfer`, `cheque`, `credit`, `other` → French); `paymentMethod` translated before write (French stays French); `counts` written flattened as extra metadata keys `clientsImportes`, `produitsImportes`, `ventesImportees`, … (one key per count, labelled) while `counts` stays for compatibility (hidden); `entityLabel` filled for USER_AUTHENTICATED (user name), EMPLOYEE_UPDATED / EMPLOYEE_PASSWORD_SET_BY_OWNER (employee name), PRODUCT_ACTIVATED / STOCK_FORCED_ZERO (product name), INVENTORY_COUNT_SAVED (store name), resolved without per-row queries; `forcedProductNames` (list of names) next to `forcedProducts`.
- `GET /api/v1/sales/{id}` (new): one sale as `SaleHistoryItemDto` with items; member limited to his store (404 otherwise, French message).
- `SaleHistoryItemDto` (+ sync `sales` rows): `clientName`, `clientPhone` (join, null when no client), `updatedAt`, `cancelledAt` (= `updated_at` when CANCELLED, else null), `cancellationReason` (from the `SALE_CANCELLED` audit `justification`, one set-based query per page).
- `GET /api/v1/inventory/sessions/{id}/gap-report/text`: signed with `CurrentActor.actorLabel()` (fallback « Propriétaire »); optional `?format=detailed` → `formatDetailedText`.
- Stock movements journal: `counterpartStoreId`, `counterpartStoreName` (TRANSFER_IN / TRANSFER_OUT), from a new nullable column `stock_movements.counterpart_store_id` (inventory module migration V5) written by `StockOperationService`, best-effort backfill from `STOCK_ADJUSTED` audit metadata in the same migration (set-based).
- `StockTransferResponseDto`: `productName`, `sourceStoreName`, `destinationStoreName` (joins in the paged read).
- `ExportJobRunner` notification body « Votre export Excel est prêt » (format label, not `XLSX`).
- `mcp-access` manifest displayName « Accès IA externe » (and the stored definition updated however the manifest is synced).
- `/sync/push` REJECTED results: `conflictData.message` = French `ErrorMessages` text for every code; `IllegalArgumentException` → `conflictData.message` « Données invalides » (`reason` unchanged for V1).
- Feedback: optional `screenshotBase64` (≤ 700 KB decoded, image only) on `POST /feedback` and the `SUBMIT_FEEDBACK` sync op, stored in a new nullable column (public migration); oversize → 422 French message.
- Dashboard: if the app needs per-store top / least sold, add `topProducts` / `worstProducts` (7 days) to `StoreOverviewDto` with one set-based query for all stores.
- D1: V95 adds `public.tenants.migrated_from_v1 BOOLEAN NOT NULL DEFAULT false`, backfilled for tenants created before the install time of public migration 28 (careful with `installed_on` local time; also true when the tenant has a V1-era plan event `PREMIUM_TRIAL`/`PREMIUM`/`FREE` registration). For a flagged tenant on plan FREE, modules `alerts`, `report-config`, `advanced-reports`, `profitability`, `counting` are entitled (same rule in `ModuleStateRules.stateOf` row branch, `PlanModuleRows.granted/rowFor` and plan-row sync, so PLAN rows never re-disable them), and the FREE employee limit is 3. `exports` XLSX/PDF stays paid (Premium in V1), `expenses` (not in V1) and `multi-store` stay as today. Owner on/off layer and ADMIN rows still win. Bench: `UPDATE public.tenants SET migrated_from_v1=true WHERE schema_name='kv_6s0qob'` in `keevo_e2e` (the bench V1 fixture was registered after V28).
- D3: SKU free text: trimmed, upper-cased like the app, not blank when given, max 20 chars (column size), French 422 for > 20; uniqueness per tenant kept (« Cette référence est déjà utilisée par <nom> »); `Product` loads any stored SKU; CSV keeps a typed SKU; generated SKUs keep the KEV form; `PRODUCT_SKU_INVALID_FORMAT` no longer emitted for the format (only length).
- D4: scheduler catch-up as in the matrix: for each store, unclosed WAT dates from max(lastClosure+1, today−6) to today in ascending order, `closeDay` with `closedAt` = end of that WAT day (today: now); a `silent` (catch-up) flag on `CloseDayCommand` / `DayClosedEvent` makes WhatsApp + push listeners and the multi-store summary skip, and the end-of-day reports of those days are stored IN_APP_ONLY (no send, no retry); the most recent day behaves as today. Window documented in `DayClosureAutoScheduler` javadoc and in the Mobile section.

**Execution:**
- Part BE — backend files listed in the Code Map -- implement the API contract and D1/D3/D4 with tests per class: a new `AuditLabelsCompletenessTest` that scans `AuditEventListener.java`, `ModuleLifecycleService.java`, `FinalizeStep.java` (and any other `AuditPort` writer found by grep) for every action / entity literal and every metadata / before / after key and asserts each has a label in ACTIONS / ENTITY_TYPES / FIELDS ∪ CONTEXT ∪ VALUES ∪ HIDDEN_KEYS; regenerate the contract JSON; tests for grandfathering (flagged FREE vs new FREE), SKU (free text, length, duplicate), catch-up (N days → N ascending closures, last only not silent, cap 7), sale by id scope, sync rejection message. Commit + push per the rules.
- Part APP-1 — audit (AUD-1..7) and stock (S1..S11 + §4.3 values) -- `audit-presenter.ts`: port the V1 verb table, `sentence()` with « Vous » / elision / bold parts, `stockMovementPhrase`, `transferCounterpart`, `sourceLabel` / `deviceLabel` / role label (`actorRole` from API, fallback V1 rule), `dayHeader`; list rows = sentence (actor and object bold) + « boutique · HH:mm », grouped under « Aujourd'hui / Hier / 12 novembre 2026 »; detail = sentence title + cards Qui (Nom / Rôle / Appareil), Quoi (Action), Sur quoi (Objet + « Voir la vente » always for Sale — the invoice screen reads `GET /sales/{id}` when the sale is not local —, « Voir la facture » for Invoice, « Voir le devis » for Quote when invoicing is active), Quand et où (Date dd/mm/yyyy HH:mm, Boutique / « Boutique inconnue » / « Non renseignée », Source « En ligne » / « Synchronisé depuis l'appareil de X » / « Automatique (système) »), Changements (avant → après, French values), Contexte (incl. counts lines, `forcedProductNames`); period « Toutes les dates », offline last-known list with banner « Hors ligne — dernier état connu », empty « Aucune action pour ces filtres » when filters are set. Sync `audit-labels.ts` and the fixture with the regenerated contract; `scripts/audit-presenter.test.mjs`: iterate every action, entity type and every FIELDS/CONTEXT/VALUES key of the fixture plus the backend metadata keys list and assert a French rendering (never `humanize` of an English key, no `_`, no raw code). Stock: S1 (owner « Rapport détaillé » via `?format=detailed`, scope in header, FCFA), S2 (« Transfert envoyé → B » / « Transfert reçu ← A »), S3 (date-range chip + « avant → après »), S4 (map CSV columns/messages to French, ignore `-`), S5 (« Coût total » + loss sentence), S6/S8 (time, « Produit » fallback, names from API), S7 (tap a gap line → sheet with « 3 × 1 500 FCFA = −4 500 FCFA »), S9 (« Stock insuffisant — disponible : N unité(s) »), S10 (suggestions in the draft sheet), S11 (no change: decision of 10/11 holds; documented), unknown statuses/scope → French fallback, filter `untracked` → « Sans suivi ».
- Part APP-2 — caisse/contacts (C-1..C-12) and pilotage (PIL-01..12) + all XAF/F -- C-1 (POS sale: Sous-total / Remise / Total, no Payé/Restant unless COMPLETED; `initialPayment=0` when not COMPLETED), C-2 (keep `clientId`/`clientName` from API, « Client enregistré » fallback, purchase history by clientId), C-3 (catalogue price struck through), C-4 (`cancelledAt` / reason from API, else « Vente annulée » without date), C-5 (closed-day warning), C-6 (payment mode + discount on card), C-7 (empty POS per role, invoice mention only if invoicing active), C-8 (`formatInvoiceRef` for share title and PDF name), C-9 (seller on a pending sale: quantities only, like V1), C-10 = PIL-07 (i18n « Mobile Money », FCFA, pending line opens pending sales, top 3), C-11 (e-mail line), C-12 (taken products greyed with reason, price shown); PIL-01 (top 7 days, month transactions, average basket with deltas, CA on least sold), PIL-02 (FCFA everywhere incl. my-invoices and invoice-create), PIL-03 (employees count, least sold, reports history link with `storeId` read by the history screen, « qté / seuil », chart Jour/Semaine/Mois/Année), PIL-04 (time, format · période · boutique, n lignes · taille, « Inconnu »), PIL-05 (all locally available datasets, multi-choice, store/period filter, row counts, unavailable list), PIL-06 (batch notifications → `/stock` or `/stock-movements` filtered by actor), PIL-08 (address optional, name 2–100), PIL-09 (explicit type → icon/colour table), PIL-10 (`||` + key), PIL-11 (strip « (MCP) » too), PIL-12 (« Perte » word, « Pas de comparaison possible », « Désactivée », « Mis à jour à HH:mm » / « Données de cet appareil »).
- Part APP-3 — E1..E9, i18n, residual technical values -- E1 (card: label, date/time, sale « N articles — total FCFA », store or transfer path, payment mode, linked ops, « Motif : » from `conflictData.message` or a code → French table like V1 `sync_rejection_messages.dart`, English text never shown; delete for owner/admin only with export first + double confirmation; « Rattacher » for owner/admin on a sale refused for a missing product/store; export with items `nom : qté × PU = total`, discount, total, mode), E2 (« Dernière activité », 48 h banner, « Relancer » via share sheet with V1 text), E3 (badges Actif/Inactif, « Mot de passe non changé », « Sans activité 48 h+ », « Aujourd'hui : N ventes · montant », one cached query), E4 (`isStrongPassword`, confirm field, French text), E5 (confirm on role/store change), E6 (data list + member text), E7 (previous stock, quantity, version dates), E8 (attempts count; device list optional), E9 (screenshot pick/camera, compress ≤ 500 KB, « Capture jointe · N Ko », « Retirer », context sentence); `deviceName()` cut, `baseRole` French fallback, local `Error` messages in French; i18n: language = saved choice else `fr` (V1 was French-only; device locale no longer switches to English), `fallbackLng: 'fr'`, merge deep enough that no namespace overrides another, add `otp.invalidCode`, `plan.taglineFallback`, `invoice.add.payment.interest` (+ en), and `scripts/i18n-keys.test.mjs` that extracts every literal `t('…')` / `i18n.t('…')` / `i18nKey` and every template prefix with a known suffix set, and fails on any key missing in the merged fr resources.

**Acceptance Criteria (one per item; each verified on the Redmi unless it shares or needs two devices → emulator):**
- AUD-1: Given any audit entry, when its detail opens, then the title is the V1 sentence and cards Qui (Nom/« Vous », Rôle, Appareil), Quoi, Sur quoi, Quand et où (Date, Boutique, Source), Changements, Contexte show French values only.
- AUD-2: Given the audit list, when it loads, then each row is a sentence with the movement verb (« a vendu », « a réapprovisionné », « a transféré … vers B ») under day headers, time HH:mm.
- AUD-3: Given a Sale entry whose sale is not on the phone, when « Voir la vente » is tapped, then the sale detail opens from the server; Invoice/Quote entries offer « Voir la facture » / « Voir le devis » when invoicing is active.
- AUD-4..AUD-6: Given entries with payment codes, `dueDate`, `kind`, `modulesActives`, `counts`, null labels or `forcedProducts`, when shown, then French labels, names and per-count lines appear; `AuditLabelsCompletenessTest` and the app fixture test pass over every action, entity type and key.
- AUD-7: Given the filters, then « Toutes les dates » exists, offline shows the last known list with « Hors ligne — dernier état connu », and an empty filtered list says « Aucune action pour ces filtres ».
- C-1..C-12, S1..S11, PIL-01..PIL-12, E1..E9: Given the screen named in the item of `fidelite-ecrans.md` §3, when opened on the device in the state described there, then the item's correction is visible and no technical value appears (S11: member still sees only his store, per the decision of 10/11).
- VT (Valeurs techniques §4): Given every line of §4.1–4.5, then the value renders in French (FCFA, statuses, scopes, « Sans suivi », device names, base roles, local errors, export body « Excel »).
- I18N: Given a device in English locale with no saved language, when the app starts, then module tiles read « Mouvements de stock » and « Catégories »; and `pnpm test` fails if a used key is missing in fr.
- D1: Given `kv_6s0qob` flagged and switched to FREE, when the owner opens Modules, alerts, report settings, leaderboard, profitability and inventory counting, then they work; given a new FREE tenant, then they stay locked; the plan is restored after the test.
- D2: Given the whole run, then no real SMS/WhatsApp/e-mail/push/payment was sent (backend noop/off).
- D3: Given the product form, when the owner types a free reference « Riz-local 5 »  (or a V1 2.0.1 client sends one), then it is saved; a duplicate shows « Cette référence est déjà utilisée par <nom> ».
- D4: Given a store unclosed for 3 days, when the scheduler runs, then 3 closures exist with their own figures and reports, only the latest notified; > 7 days is capped.
- Screens: Given the release APK (versionCode 6) on the Redmi and the emulator, when every one of the 91 rows of `fidelite-ecrans.md` is opened and screenshotted, then each is OK (recorded in `screens/P07/P07.md`) and every audit action family generated for real shows a correct list row and detail.
- Checks: `pnpm test` passes (≥ 437 + new), `pnpm exec tsc --noEmit` ≤ 42 errors, `pnpm lint` ≤ 5 problems; backend test classes touched pass; `scripts/contrast.test.mjs` green.

## Spec Change Log

## Review Triage Log

### 2026-11-29 — Review pass (app 5 couches × 3 morceaux, API 5 couches × 2 morceaux, puis passage sur téléphone)
- verdicts: 179 findings recorded (25 reviewer layers; duplicates grouped under their root cause) — high 2, medium 45, low 102, false 3, grouped 25, rejected/pre-existing 2; device pass added 14 findings (all fixed, listed at the end).
- findings (ID = morceau-couche.n ; A audit+stock, B caisse+pilotage, C compte/synchro/i18n, BE1/BE2 API ; B blind, E edge, V verification-gap, I intent, N FUS-NFR11):
  - `[medium]` `[patch]` C-N1 — medium: blocked-operations-screen.tsx:60-67 linked ops O(b²·V) per outbox tick -> createdBy map + referencedIds helper, O(b·V)
  - `[low]` `[patch]` C-N2 — low: ReattachSheet filters whole catalogue per keystroke -> memo lowercased names (cheap)
  - `[low]` `[patch]` C-N3 — low: users-screen activity query duplicated in 3 places; pull-to-refresh doesn't invalidate EMPLOYEES_ACTIVITY_QUERY_KEY -> add invalidate
  - `[low]` `[reject]` C-N4 — low nit: exportBlocked includes O(n·k), k=1 -> reject
  - `[low]` `[reject]` C-N5 — pre-existing: UserCardWithStats useInvoiceStats per row O(rows×invoices) -> pre-existing (P07 diff did not add)
  - `[medium]` `[patch]` A-N1 — medium: audit q search unbounded with "Toutes les dates" (ILIKE leading wildcard, no trgm) -> backend pg_trgm index OR app bound; fix: backend index (tenant audit_log GIN trgm on label?) -- consider app: when q set & all dates -> server still fine? decide
  - `[medium]` `[patch]` A-N2 — medium: entity_type filter no index -> backend tenant migration idx_audit_log_entity_occurred
  - `[low]` `[patch]` A-N3 — low: auditSentence recomputed per render, JSON parsed 4x -> compute in items memo, parse once
  - `[low]` `[patch]` A-N4 — low: day headers stale after midnight -> add localIsoDate() dep
  - `[low]` `[patch]` A-N5 — low: useUsers 500 on each detail even with actorRole -> enabled only when !actorRole
  - `[low]` `[reject]` A-N6 — low: regex per message in importMessageText -> reject (cheap, bounded 50)
  - `[low]` `[patch]` C-I1 — device evidence pending (verification phase) — expected
  - `[low]` `[patch]` C-I2 — i18n test misses dot-less keys like t('pendingSync') -> extend? low
  - `[low]` `[reject]` C-I3 — language default fr ignoring device locale: product change — justified (V1 FR only, intent fixes English tiles) -> reject/keep
  - `[low]` `[patch]` C-I4 — E5 self-role lock & phone hint V1; E6 business name vs shop -> check
  - `[medium]` `[patch]` B-N1 — medium: countLocalRows builds full CSVs, sales decoded before filter -> selectLocalRows + Q filters
  - `[low]` `[patch]` B-N2 — low: customer_phone not indexed; OR can't use index -> add index in v24 migration + schema
  - `[low]` `[patch]` B-N3 — low: local counts stale 30s -> staleTime 0
  - `[low]` `[patch]` B-N4 — low: shop-detail computeTopProducts when server lists present -> guard
  - `[false]` `[reject]` B-B1 — false: locale keys absent — they are in chunk C diff (locales), i18n-keys test green
  - `[low]` `[patch]` B-B2 — low: Expiré/Échec duplicated in Mes exports -> drop extra push
  - `[low]` `[patch]` B-B3 — low: jobTitle/shareLocalCsv dead code -> remove
  - `[(groupé)]` `[grouped]` B-B4 — = B-N1 (countLocalRows)
  - `[medium]` `[patch]` B-B5 — medium: sale_items export includes cancelled/pending without status; date day-only -> add status column + createdAt timestamp
  - `[medium]` `[patch]` B-B6 — medium: closed-day warning only owner (manager can cancel too); appears after load -> include admin; disable confirm while loading
  - `[medium]` `[patch]` B-B7 — medium: C-9 hideAmounts only detail; InvoiceCard list shows total for seller pending; empty Paiement heading -> hide in card too, hide heading
  - `[medium]` `[patch]` B-B8 — medium: useSaleOrInvoice no seller/shop names ctx; offline missing -> "introuvable" no hint -> pass ctx (sellers map, shops), offline message
  - `[low]` `[patch]` B-B9 — low: InvoiceCard non-mobile_money labelled Espèces -> use PAYMENT_METHOD_LABELS
  - `[low]` `[patch]` B-B10 — low: best/least lists overlap with 6-9 products local fallback; inconsistent fallback -> exclude top from worst, same rule
  - `[low]` `[patch]` B-B11 — low: employeeCount ?? 0 -> hide when null
  - `[low]` `[patch]` B-B12 — low: ?? 5 hardcoded threshold -> shared rule
  - `[low]` `[patch]` B-B13 — low: "Mis à jour à" toLocaleTimeString -> formatTime
  - `[low]` `[patch]` B-B14 — low: "Voir tout" not gated by module access -> gate
  - `[medium]` `[patch]` B-B15 — medium?: invoices tab reading status/shopId params — VERIFY
  - `[low]` `[patch]` B-B16 — low: canManageCatalog dup of posCreationMode -> derive
  - `[medium]` `[patch]` B-B17 — medium?: local POS sale customer_id not set -> VERIFY, set
  - `[low]` `[reject]` B-B18 — low: MCP strip ad hoc; backend renamed manifest -> keep (defensive), reject
  - `[low]` `[patch]` B-B19 — low: missing tests pdf name etc. -> add pdf name test
  - `[low]` `[patch]` B-B20 — low: suppliers email third line cut (subtitleLines) -> pass subtitleLines 3
  - `[false]` `[reject]` A-B1 — false: locale keys in chunk C (i18n test green); saleNotLocal unused -> remove (low)
  - `[medium]` `[patch]` A-B2 — medium?: Voir facture/devis route to /invoice/[id] — VERIFY quote route; fix routing by kind
  - `[medium]` `[patch]` A-B3 — medium: Voir la vente offline + not local -> "introuvable" -> hide/disable offline when not local (or message)
  - `[low]` `[patch]` A-B4 — low: gap unit price fallback differs per tab; fractional price -> use server unitPriceXaf only, skip if absent
  - `[low]` `[patch]` A-B5 — low: GapRow type unitPriceXaf -> verify (tsc clean -> false probably)
  - `[medium]` `[patch]` A-B6 — medium: inventory report share errors swallowed (network/403) -> toast French error, spinner/offline guard
  - `[low]` `[reject]` A-B7 — low: roleLabel known member w/o actorRole = Employé; ADMIN/MANAGER Gérant -> acceptable V1 rule; reject
  - `[low]` `[patch]` A-B8 — low: Vous inconsistency: device "Appareil de Awa" for own action -> "Votre appareil"/"Synchronisé depuis votre appareil"; elision d'Awa
  - `[low]` `[patch]` A-B9 — low: counts flat path: creditImporteFcfa shown as bare number -> format FCFA
  - `[low]` `[reject]` A-B10 — low: AUDIT_COUNT_LABELS vs AUDIT_CONTEXT duplication -> reject (low, refactor)
  - `[low]` `[patch]` A-B11 — low: accessibilityLabel sentenceText unused -> wire it (direct)
  - `[low]` `[reject]` A-B12 — low: viewer useMemo duplicated, date formatting reimplemented -> reject partial
  - `[low]` `[patch]` A-B13 — low: dayHeader stale (= A-N4); duplicate keys -> key include index
  - `[low]` `[patch]` A-B14 — low: offline with no cache: no offline explanation -> show offline text
  - `[low]` `[patch]` A-B15 — low: test hard-coded backend path -> use env KEEVO_BACKEND fallback rel path
  - `[low]` `[patch]` A-B16 — low: custom movement period not summarized; export ignores custom -> show range label
  - `[low]` `[reject]` A-B17 — low: insufficient stock queued offline -> reject (sync path no available, noted)
  - `[low]` `[patch]` A-B18 — low: importMessageText lookbehind Hermes; quantite not replaced -> Hermes supports lookbehind (0.74+) ; fix quantite
  - `[medium]` `[patch]` C-B1 — medium: Rattacher never offered for English "not found" refusals (translated text) -> keep refusal code on entry (lastErrorCode) and detect on code + SERVER_NOT_FOUND_TEXT
  - `[low]` `[patch]` C-B2 — low: reattach can resend unchanged -> require a change
  - `[low]` `[patch]` C-B3 — low: picker shows unsent/draft products -> filter drafts & unsynced
  - `[medium]` `[patch]` C-B4 — medium: reattachEntry persist failure ignored, labelParams not updated, unhandled rejection -> await persist and abort with French error, update labelParams, catch errors
  - `[medium]` `[patch]` C-B5 — medium: Android Share returns before closing -> second confirm too early -> on Android ask confirm after share with explicit "J'ai gardé une copie" step? simplest: show discard confirm only from a separate tap (export first button, then delete button)
  - `[medium]` `[patch]` C-B6 — medium: confirm modal over reset-password modal (iOS) -> close first modal then confirm / inline confirm
  - `[medium]` `[patch]` C-B7 — medium: English detection misses "Insufficient stock: 2 left" -> invert: treat as French only if contains accented chars or French word; widen ENGLISH_HINT
  - `[low]` `[reject]` C-B8 — low: English UI mixed French hard-coded strings (formatLastSeen, blockedContent...) -> app default fr; reject? Spec: fr reference, en added. low -> reject (English only if user chooses)
  - `[low]` `[patch]` C-B9 — low: i18n test does not check en parity of new keys -> add en parity check for keys used (fr has, en missing -> fail)
  - `[low]` `[reject]` C-B10 — low: screenshot not resized -> use ImageManipulator resize width 1080 if available; else reject; app.json permission text -> update text
  - `[low]` `[reject]` C-B11 — low: reminder requires phone but doesn't use it -> drop condition? V1 required number (wa.me). keep; reject
  - `[low]` `[patch]` C-B12 — low: member notice names shop not business; contextNotice says phone type -> use company name; adjust text
  - `[low]` `[patch]` C-B13 — low: confirmError not cleared on new password change -> clear
  - `[low]` `[patch]` C-B14 — low: no tests reattachEntry -> add test
  - `[low]` `[patch]` C-B15 — low: "N articles" fractional -> round/ use lines count? V1 "N articles" = lines? use line count
  - `[medium]` `[patch]` A-I1 — medium: Invoice/Quote link to /invoice/[id] w/ sale fallback; invoice not local -> introuvable; CreditNote no link -> route by kind with server fallback (GET /invoices/{id}, quotes)
  - `[low]` `[patch]` A-I2 — transfer DTO names not yet (BE pending)
  - `[medium]` `[patch]` B-I1 — medium: per-store top/worst not in backend -> sent to BE
  - `[medium]` `[patch]` B-I2 — medium: closure top3 not in backend -> sent to BE
  - `[low]` `[patch]` B-I3 — low: ExportJobRunner XLSX -> sent to BE
  - `[low]` `[patch]` B-I4 — low: XAF test scans JSON only -> add source scan for "' XAF'" / "} F" concatenation
  - `[low]` `[patch]` B-I5 — low: C-9 seller only; V1 hid for any employee -> hide for every non owner/admin (seller, viewer, custom)
  - `[low]` `[patch]` B-I6 — low: draftMatches = S10 (in APP-1) -> false (it IS asked: S10)
  - `[medium]` `[patch]` C-V1 — medium (pre-verified, patch): i18n merge test uses own deepMerge copy -> extract lib/i18n/merge-resources.ts imported by config + test
  - `[medium]` `[patch]` C-V2 — medium (patch): blockedRows(rows, opIds) + reattachedSaleVars pure in outbox-policy + tests; reattachEntry engine -> no harness (reject/doc: device-verified)
  - `[(groupé)]` `[grouped]` C-V3 — = C-B1 older blocked ops (DEFAULT_REFUSAL) cannot be reattached -> also allow Rattacher when lastErrorCode in set or lastError=DEFAULT for create-sale? store code going forward; old rows: offer when create-sale refused with default text? keep: offer for any refused create-sale (owner) — simplest
  - `[(groupé)]` `[grouped]` C-V4 — = C-B2
  - `[low]` `[patch]` C-V5 — : feedback handler BE pending (in progress)
  - `[medium]` `[patch]` B-V1 — medium patch: tests saleRowChanged customerId/cancelledAt/reason
  - `[medium]` `[patch]` B-V2 — medium patch: pdf-file-name pure module + test
  - `[low]` `[reject]` B-V3 — defer->reject?: local export per-dataset selection untested -> covered by fix B-N1 (selectLocalRows pure) + test
  - `[low]` `[patch]` B-V4 — : customer history Q.or untested -> extract pure clause builder + test (low)
  - `[low]` `[patch]` B-V5 — low: inLocalPeriod UTC day vs Douala -> use Douala day
  - `[low]` `[patch]` C-E1 — low: pickShot errors unhandled -> try/catch French message
  - `[low]` `[patch]` C-E2 — low: library permission gate unnecessary -> skip for library
  - `[(groupé)]` `[grouped]` C-E3 — = C-B2 reattach unchanged
  - `[low]` `[patch]` C-E4 — low: replaced draft product still created / pending status -> filter drafts
  - `[low]` `[patch]` C-E5 — low: shops not loaded at mount -> effect preselect
  - `[(groupé)]` `[grouped]` C-E6 — = C-B4 unhandled rejection
  - `[(groupé)]` `[grouped]` C-E7 — = C-B6 modal over modal
  - `[low]` `[patch]` C-E8 — low: false sign-out warning when shop field blank -> guard
  - `[low]` `[patch]` C-E9 — low: empty items "0 article" -> guard
  - `[(groupé)]` `[grouped]` C-E10/11/12 — = C-B7 English detection -> invert to require French hint
  - `[medium]` `[patch]` C-E13 — medium: sync-refusal: English conflictData.message with known code -> code table first
  - `[(groupé)]` `[grouped]` C-E14 — = C-V3 old entries
  - `[medium]` `[patch]` C-E15 — medium: screenshot feedback in batch of 50 -> 413 -> push feedback-with-screenshot alone
  - `[medium]` `[patch]` A-V1 — medium patch: helper-returned keys (status_OTHER, scope_OTHER, view*) not checked -> add test in i18n-keys
  - `[low]` `[reject]` A-V2 — low defer->reject: reportText param app test (device-verified)
  - `[medium]` `[patch]` A-V3 — medium: counterpartStoreName missing in per-product history DTO -> BE (sent)
  - `[medium]` `[patch]` A-V4 — medium: transfer names not sent -> BE (sent)
  - `[(groupé)]` `[grouped]` A-V5 — = A-I1 invoice/quote route
  - `[low]` `[patch]` B-E1 — low: monthDelta prev null -> "Nouveau" -> return null when previous not number
  - `[low]` `[patch]` B-E2 — low: MonthTile each own figure
  - `[(groupé)]` `[grouped]` B-E3/4 — = B-B10 lists overlap/source
  - `[(groupé)]` `[grouped]` B-E5 — = B-B11
  - `[low]` `[reject]` B-E6 — low: older server no weekly series -> "unavailable" text (reject: server has them)
  - `[(groupé)]` `[grouped]` B-E7 — = B-B8 offline/5xx -> distinct message
  - `[(groupé)]` `[grouped]` B-E8 — = B-B8 ctx names
  - `[low]` `[patch]` B-E9 — low: unparsable date crash -> guard in unwrapSale
  - `[(groupé)]` `[grouped]` B-E10/E20 — = B-B6 managers no warning
  - `[medium]` `[patch]` B-E11 — medium: closure query error/loading -> neutral notice / disable confirm while loading
  - `[medium]` `[patch]` B-E12 — medium: invoices-screen status param never consumed -> filter stuck -> setParams after apply (VERIFY)
  - `[low]` `[patch]` B-E13 — low: unlisted notification types lose family visual -> fallback to old substring mapper
  - `[low]` `[patch]` B-E14 — low: invisible stale store filter -> reset
  - `[(groupé)]` `[grouped]` B-E15 — = B-N3
  - `[(groupé)]` `[grouped]` B-E16 — = grouped-list clamp -> fix
  - `[low]` `[patch]` B-E17 — low: draftName not reset on select -> reset
  - `[(groupé)]` `[grouped]` B-E18/19 — = B-B3 dead code
  - `[medium]` `[patch]` B-E21 — medium: PIL-06 spec says /stock-movements filtered by actor; implemented /stock no filter -> route to /stock-movements with actor filter if screen supports actor filter param; else add actorId param to movements screen
  - `[(groupé)]` `[grouped]` B-E22 — = B-B7 C-9 card
  - `[medium]` `[patch]` BE2-N1 — medium: findTopProductsForClosure OR -> UNION arms (or compute at close & store)
  - `[low]` `[patch]` BE2-N2 — low: previous closure read twice -> detailsOf
  - `[medium]` `[patch]` BE2-N3 — medium(hourly path): no index (store_id, closed_at DESC) -> pos migration + fresh-tenant-shape
  - `[low]` `[patch]` BE2-N4 — low: V1 flag read per findCurrentPlan (per product create) -> apply only at employee limit checks
  - `[low]` `[patch]` BE2-N5 — low: employee-limit rule duplicated in GetSubscriptionService -> reuse V1Grandfathering
  - `[low]` `[reject]` BE1-I1 — old rows not backfilled (entityLabel null, nested counts) -> app renders nested counts + fallback « un produit » like V1: low, reject (V1 parity, history immutable)
  - `[low]` `[patch]` BE1-I2 — text search bounded 365 d w/o from -> low: app shows hint « recherche sur les 12 derniers mois » when q + all dates (patch app)
  - `[low]` `[patch]` BE1-I3 — actorRole raw codes -> app maps (verified in presenter) false
  - `[low]` `[reject]` BE1-I4 — E1 accent heuristic server side; app also filters -> low reject
  - `[medium]` `[patch]` BE1-N1 — medium: AuditSubjectNames per forced product (k queries) and per inventory count (N store lookups) -> productName in StockForcedZeroEvent; storeName memo per transaction / in event
  - `[(groupé)]` `[grouped]` BE1-N2 — = BE2-N2 medium/low: previous closure twice -> details()
  - `[low]` `[patch]` BE1-N3 — low: extras SQL duplicated JdbcSaleExtras/SaleDeltaProvider -> reuse port
  - `[low]` `[reject]` BE1-N4 — low: cancellation reason from audit (retention) -> reject (low, documented)
  - `[low]` `[reject]` BE1-N5 — low: to_regclass probe per page -> reject
  - `[(groupé)]` `[grouped]` BE1-N6 — = BE2-N1 store top3 at close time (consistency + perf) -> compute in CloseDayService & store in summary
  - `[low]` `[reject]` BE1-N7 — low: audit index add id -> reject
  - `[high]` `[patch]` BE1-B1 — high?: feedback screenshot UPDATE before INSERT flush -> VERIFY; saveAndFlush or map on entity; assert count; PG test
  - `[low]` `[patch]` BE1-B2 — low: no reader of screenshot (admin dashboard other repo) -> add to admin feedback DTO? dashboard section; low -> add field to admin feedback read if exists
  - `[medium]` `[patch]` BE1-B3 — medium: cancelledAt from updated_at -> take occurred_at of SALE_CANCELLED audit row (LATERAL)
  - `[medium]` `[patch]` BE1-B4 — medium: member sees store-less sale -> check resolved store equals sale store
  - `[low]` `[reject]` BE1-B5 — low: clientPhone to all roles -> V1 employees saw client names/phones in POS; reject (low)
  - `[high]` `[patch]` BE1-B6 — high: AuditSubjectNames failing SQL aborts business tx -> to_regclass guard / savepoint
  - `[reject]` `[reject]` BE1-B7 — reject: payment method written French — AUD-4 audit-prescribed fix
  - `[low]` `[patch]` BE1-B8 — low: method lowercase not translated -> route method through paymentMethodLabel + test
  - `[medium]` `[patch]` BE1-B9 — medium: closure top3 groups null product_id + line names -> filter non-null, catalogue name
  - `[low]` `[reject]` BE1-B10 — low: worst excludes zero sales -> V1 "Moins vendus" = least sold among sold? keep; reject
  - `[low]` `[patch]` BE1-B11 — low: 365 cut silent -> return effective from? app hint (patch app)
  - `[medium]` `[patch]` BE1-B12 — medium: accent heuristic drops French without accents -> English-pattern detection instead
  - `[low]` `[patch]` BE1-B13 — low: base64 line breaks size; PNG check 4 bytes -> strip whitespace before length; fix check
  - `[low]` `[reject]` BE1-B14 — low: signature fallback unreachable; unknown format -> fix comment/test; 400 on unknown? low reject
  - `[low]` `[patch]` BE1-B15 — low: FLAT keys drift -> test keys match ImportRun counters
  - `[low]` `[patch]` BE1-B16 — low: forcedProductNames alignment -> keep placeholder per id
  - `[medium]` `[patch]` BE1-B17 — medium: V5 backfill ambiguous match -> only unique matches
  - `[low]` `[patch]` BE2-I1 — marker depends on in-place upgrade (prod plan = in-place Flyway upgrade) -> document; flag settable by admin? low
  - `[low]` `[patch]` BE2-I2 — untested: V95 backfill, JdbcTenantOrigin, SubscriptionPlanAdapter, sync path SKU -> add PG test for V95 rule + JdbcTenantOrigin (medium, verification gap)
  - `[low]` `[patch]` BE2-I3 — today zero sales -> no push: acceptable (newest follows usual rules)
  - `[medium]` `[patch]` BE2-B1 — medium: catch-up continues after failed day -> break on error
  - `[low]` `[patch]` BE2-B2 — low: catch-up only if today unclosed -> doc (auto-only per intent)
  - `[low]` `[reject]` BE2-B3 — low: empty past days produce reports -> skip report generation for past days with 0 sales? keep closure; low reject (V1 closes empty days too)
  - `[(groupé)]` `[grouped]` BE2-B4 — = BE1-N6 top3 at close
  - `[(groupé)]` `[grouped]` BE2-B5 — = BE2-N2
  - `[(groupé)]` `[grouped]` BE2-B6 — = BE1-B9 + MAX name -> latest/catalogue name
  - `[medium]` `[patch]` BE2-B7 — medium: Product no length guard -> other paths 500 -> keep length check in Product (IAE)
  - `[low]` `[patch]` BE2-B8 — low: CSV long ref silently replaced -> line warning
  - `[low]` `[patch]` BE2-B9 — low: internal whitespace -> collapse
  - `[(groupé)]` `[grouped]` BE2-B10 — = BE2-N5 employee limit duplicated; other screens -> reuse helper
  - `[medium]` `[patch]` BE2-B11 — medium: SYSTEM-origin DISABLED rows / Plan.NONE ignore flag; expiry job -> VERIFY & fix
  - `[low]` `[patch]` BE2-B12 — low: no way to set flag (SQL only) -> doc (admin later)
  - `[medium]` `[patch]` BE2-B13 — medium: V95 rule2 REGISTRATION to FREE could flag new tenants -> VERIFY TenantFactory never registers FREE; restrict to PREMIUM_TRIAL/PREMIUM + created before go-live?
  - `[low]` `[patch]` BE2-B14 — low: tests missing / create too-long verify findBySku never -> add
  - `[low]` `[patch]` BE2-B15 — low: 3-day test name/comment mismatch -> fix
  - `[(groupé)]` `[grouped]` BE2-B16 — = BE2-N4 extra query
  - `[medium]` `[patch]` DEV-1 — SALE_CANCELLED sans montant (« a annulé une vente ») — API 6056ce8f : total + boutique, rejoué « Vous avez annulé une vente de 4 500 FCFA ».
  - `[high]` `[patch]` DEV-2 — CLIENT_CREATED / CLIENT_UPDATED, SUPPLIER_CREATED (synchro), EMPLOYEE_CREATED / DEACTIVATED / REACTIVATED, USER_LOGGED_OUT non écrits — API f33f16f2, rejoué.
  - `[medium]` `[patch]` DEV-3 — PRODUCT_UPDATED sans prix (« Aucun changement à afficher ») — API dd6afc5b, rejoué « Prix de vente 900 → 950 FCFA ».
  - `[medium]` `[patch]` DEV-4 — « XLSX » dans l'objet et le format d'un export — API dd6afc5b + app 3975959.
  - `[medium]` `[patch]` DEV-5 — « XAF » dans les exports Excel/PDF et la notification de clôture — API 591b476a, 0c382504.
  - `[low]` `[patch]` DEV-6 — DEVICE_SESSION_CLOSED / EMPLOYEE_ROLE_CHANGED sans nom — API dd6afc5b, f33f16f2.
  - `[low]` `[patch]` DEV-7 — « Active » (libellé de catégorie réutilisé) sur un membre, « Modifié le » dans les changements — API 0025bfa6 (« Compte actif », dates masquées).
  - `[medium]` `[patch]` DEV-8 — rapport d'écarts signé « Le propriétaire », « 1 produits », « Keevo 6 → Réel 4 » — API d145a820, rejoué « Réalisé par : Jean-Pierre ».
  - `[medium]` `[patch]` DEV-9 — export hors ligne : nombre de lignes jamais affiché (requête en pause hors réseau) — app e17ed23, rejoué.
  - `[low]` `[patch]` DEV-10 — clôture : heure avec secondes, « jours non clôturés rattrapés » faux après une clôture la veille — app 3975959, rejoué.
  - `[low]` `[patch]` DEV-11 — PDF d'une vente de caisse nommé « Facture_… » — app e17ed23, rejoué.
  - `[low]` `[patch]` DEV-12 — « 0 % conformes sur 1 produits » — app e17ed23, rejoué.
  - `[low]` `[patch]` DEV-13 — recherche du journal bornée à 12 mois sans le dire — app 3975959 (`searchFrom`), rejoué.
  - `[low]` `[reject]` DEV-14 — banc : NoClassDefFoundError après recompilation sous l'API en marche (tutoriels) — artefact du banc, rejoué après redémarrage.

## Design Notes

- Patterns: presenter (pure functions, table-driven) for audit sentences and labels — the V1 design, testable in node; adapter/DTO enrichment by SQL join for names (one query per page, never one per row); strategy flag (`silent`) on the closure event instead of a second event type, so existing listeners keep one entry point; entitlement rule centralised in `ModuleStateRules` (single source for registry, `/tenants/me/modules` and `@RequiresEntitlement`), request-scoped cache unchanged (flag loaded with the plan row, same query).
- Complexity: audit list O(page) with labels resolved in the existing page query (role already in the record); entityLabel for the 6 actions is written at event time (no read-time lookup); sale by id = 1 query + items; `SaleHistoryItemDto` client names by LEFT JOIN and cancellation reasons by one `IN (:ids)` audit query per page; journal counterpart by LEFT JOIN `stores`; transfer names by joins; catch-up ≤ 7 closures per store per run, each a bounded window query; i18n key test O(files). App: no request per row (blocked ops, team badges from the one cached activity query, shop top/least from summary).

## Verification

**Commands:**
- `cd /var/tmp/keevo-e2e/bref-parite && pnpm test` -- expected: all pass, count ≥ 437 + new tests
- `pnpm exec tsc --noEmit 2>&1 | grep -c 'error TS'` -- expected: ≤ 42; `pnpm lint` -- expected: ≤ 5 problems
- `cd keevo/backend && mvn -q -o test -Dtest=<each touched test class>` -- expected: green, class by class

**Manual checks:**
- Release APK (`cd android && ./gradlew assembleRelease -PreactNativeArchitectures=x86_64,arm64-v8a`, versionCode 6) installed in place on `JRPJDYVK69GYY9KZ` and `emulator-5554`; 91 rows + audit families screenshotted into `_bmad-output/test-artifacts/parite-v1-bref-2026-11-28/screens/P07/` with `P07.md`; DB checks with `docker exec keevo_postgres psql -U keevo -d keevo_e2e`.

## Mobile (React Native — dépôt AI/bref)

**Statut :** API livrée côté Keevo (branche `refonte/modulaire`, poussée sur `origin` et `origin2`, `develop` avancé en avance rapide ; rien de déployé). Commits : `13c1a5b3` (journal d'audit), `721740ba` (ventes), `ff606ac2` (stock), `548ea4fd` (décision 1), `82340dde` (décision 3 et codes de paiement), `fa5d7268` (motifs de synchro), `f616fa1e` (avis, export, module), `49557b1e` (journal filtré par auteur), `eed5b007` (index du journal d'audit), `bb099bf7` (accueil par boutique), `a2ab7f1a` (top 3 de la clôture), `94a18c3a` (décision 4), `f252e55e` (forme de référence des migrations). Les migrations publiques V95 / V96 et les scripts de module (core V6, inventory V5 / V6) s'appliquent au prochain démarrage du backend.

**Ce qui est fait côté API (tout est additif, les clients V1 2.0.1 ne voient aucun changement de sens) :**
- Journal d'audit : rôle de l'auteur, libellés français de toutes les clés écrites (test de complétude), objet nommé pour les connexions, employés, produits activés, stocks forcés à zéro et comptages, noms des produits forcés à zéro, compteurs d'import aplatis, mode de paiement écrit en français.
- Ventes : lecture d'une vente par identifiant ; client, date et motif d'annulation dans l'historique et dans la synchro.
- Stock : rapport d'écarts signé du prénom et format détaillé ; boutique d'en face des transferts (nouveaux mouvements et rattrapage des anciens) ; noms des produits et boutiques dans les transferts ; journal filtrable par auteur.
- Synchro : un motif français pour chaque opération refusée.
- Avis avec capture d'écran ; notification d'export « Excel » ; module « Accès IA externe ».
- Accueil : meilleures et moins bonnes ventes par boutique ; clôture : 3 meilleures ventes.
- Décision 1 (entreprises venues de V1), décision 3 (référence libre), décision 4 (rattrapage des clôtures).

**À utiliser :**
- `GET /api/v1/audit` et `GET /api/v1/audit/{id}` : champ `actorRole` (`OWNER` | `MANAGER` | `EMPLOYEE` | `VIEWER` | `SUPER_ADMIN` | `null`). Libellés du contrat `keevo/contracts/export-datasets.json` (régénéré) : FIELDS `dueDate` « Échéance », `pack` « Pack », `modulesActives` « Modules activés » ; CONTEXT `kind` « Type », `forcedProductNames` « Produits forcés à zéro », `source` « Provenance », et un compteur par clé pour `TENANT_IMPORTED` (`clientsImportes` « Clients importés », `produitsImportes`, `facturesImportees`, `boutiquesImportees`, `employesImportes`, `categoriesImportees`, `devisImportes`, `paiementsImportes`, `depensesImportees`, `modulesInstalles`… — liste complète dans CONTEXT) ; `counts` est caché. VALUES `BUNDLE` « Pack appliqué », `FORCED` « Désactivation forcée », `cash` « Espèces », `mobile_money` « Mobile Money », `card` « Carte bancaire », `bank_transfer` « Virement bancaire », `cheque` « Chèque », `credit` « Crédit », `other` « Autre ». CODE_KEYS ajoute `kind`, `method`, `paymentMethod`. Metadata `forcedProductNames` (liste de noms) à côté de `forcedProducts`. `entityLabel` désormais rempli pour USER_AUTHENTICATED (nom de l'utilisateur), EMPLOYEE_UPDATED / EMPLOYEE_PASSWORD_SET_BY_OWNER (nom de l'employé), PRODUCT_ACTIVATED / STOCK_FORCED_ZERO (nom du produit), INVENTORY_COUNT_SAVED (nom de la boutique) — anciennes lignes inchangées. Recherche `q` sans `from` : limitée aux 365 jours avant `to` (sinon avant maintenant) ; la réponse porte alors `searchFrom` (borne utilisée, pour afficher « 12 derniers mois »).
- `GET /api/v1/sales/{id}` (nouveau) : une vente au format `SaleHistoryItemDto` avec `items` ; propriétaire : toute vente ; membre : une vente de sa boutique (et seulement les siennes sans `STORE_SALES_VIEW`) ; sinon **404** `SALE_NOT_FOUND`, message « Vente introuvable ».
- `SaleHistoryItemDto` (`GET /sales/history`, `GET /sales/{id}`) et lignes `sales` de `/sync/pull` : `clientName`, `clientPhone` (null sans client), `updatedAt`, `cancelledAt` (heure de l'entrée d'audit `SALE_CANCELLED`, null sinon), `cancellationReason` (justification saisie à l'annulation, null sinon).
- `GET /api/v1/inventory/sessions/{id}/gap-report/text` : signé du prénom de l'acteur (jeton, sinon compte ; à défaut le libellé de rôle, jamais le numéro) ; texte détaillé « Attendu X → Réel Y », « 1 produit » / « 2 produits » ; `?format=detailed` → rapport détaillé (chaque manquant et surplus).
- `GET /api/v1/stock/movements` : chaque ligne porte `counterpartStoreId`, `counterpartStoreName` (TRANSFER_OUT → destination, TRANSFER_IN → origine) ; nouveau paramètre facultatif **`actorId`** (mouvements d'un seul auteur ; `actorId` est déjà sur chaque ligne). `GET /api/v1/products/{id}/stock/history` : `counterpartStoreId`, `counterpartStoreName`.
- `GET /api/v1/stock/transfers` (et la réponse de création / réception) : `productName`, `sourceStoreName`, `destinationStoreName` (null si inconnu).
- `/sync/push`, résultat `REJECTED` : `conflictData.message` toujours en français (texte du handler, sinon texte du code, sinon « L'opération a été refusée par le serveur. » ; un texte anglais devient « Données invalides ») ; `reason` inchangé ; les détails de limite (`limit`, `current`…) restent.
- `POST /api/v1/feedback` et opération `SUBMIT_FEEDBACK` : champ facultatif `screenshotBase64` (base64 simple ou `data:image/…;base64,`), image JPEG / PNG / WebP, 700 Ko au plus décodée ; sinon **422** `VALIDATION_ERROR`, `details.reason = FEEDBACK_SCREENSHOT_INVALID`, message « La capture d'écran doit être une image JPEG, PNG ou WebP de 700 Ko au plus. » (rien n'est enregistré).
- `GET /api/v1/dashboard/summary` : chaque `storeOverviews[]` porte `topProducts` et `worstProducts` (7 derniers jours, 5 au plus : `productId`, `productName`, `unitsSold`, `revenue`, `sharePercent` dans la boutique).
- `GET /api/v1/day-closures?storeId&date` et `POST /api/v1/day-closures` : `summary.topProducts` = `[{productName, quantity, revenue}]` (3 au plus, figé à la clôture ; calculé à la lecture pour les clôtures antérieures) ; `topProductId` / `topProductName` / `topProductQty` inchangés.
- Notification `EXPORT_READY` : « Votre export Excel est prêt » (Excel / PDF / CSV). Module `mcp-access` : nom « Accès IA externe ».
- **Décision 1 — modules gardés par les entreprises venues de V1** (`public.tenants.migrated_from_v1`) sur le forfait gratuit : `alerts`, `report-config`, `advanced-reports`, `profitability`, `counting` (vus ouverts par `/tenants/me/modules` et par chaque point d'accès protégé) ; limite de **3 employés** (`GET /subscription` : `maxEmployees` et `maxEmployeesPerStore` à 3). `exports`, `expenses`, `multi-store` restent payants. Le choix du propriétaire (Mes modules) et les lignes posées par l'administrateur gagnent toujours. Une nouvelle entreprise gratuite reste fermée (`MODULE_NOT_ENTITLED`).
- **Décision 3 — référence libre** : `sku` en texte libre (création, modification, synchro, CSV), rogné et mis en majuscules par le serveur, vide = absent (généré `KEV-XXXXXX` à la création), 20 caractères au plus sinon **422** `VALIDATION_ERROR` « La référence ne doit pas dépasser 20 caractères » (`details.reason = PRODUCT_SKU_INVALID_FORMAT`, `details.field = sku`) ; doublon : **422** « Cette référence est déjà utilisée par <nom> » (`PRODUCT_SKU_ALREADY_EXISTS`). L'app V1 2.0.1 n'applique aucune règle KEV aux produits reçus (saisie libre de 20 caractères en majuscules, colonne texte locale) : rien ne casse.
- **Décision 4 — fenêtre de rattrapage des clôtures : 7 jours.** La clôture automatique clôture chaque jour non clôturé, du lendemain de la dernière clôture (au plus tôt aujourd'hui − 6) jusqu'à aujourd'hui, dans l'ordre : un jour passé est clôturé à 23:59:59 avec ses ventes et ses rapports, rangés « Dans l'app » (`IN_APP_ONLY`), sans WhatsApp, sans push, sans résumé multi-boutique ; seul le jour courant est notifié. Jamais avant la dernière remise en route de la clôture automatique (rapport de fin de journée réactivé, module Point de vente réactivé, boutique réactivée) ; un jour en échec arrête le rattrapage de la boutique. Les ventes plus anciennes que 7 jours tombent dans la « Période » de la première clôture de rattrapage. Une boutique jamais clôturée ne l'est que pour aujourd'hui.

## Auto Run Result

Status: done (2026-11-29)

**Summary.** Every gap of the 2026-11-29 fidelity audit (AUD-1…7, C-1…12, S1…S11, PIL-01…12, E1…E9, « Valeurs techniques ») and the 4 owner decisions are implemented, reviewed (25 layers) and verified on the Redmi and the emulator (screens/P07/P07.md: 92/94 rows OK, 2 not playable on the bench: R72, R73).

**Commits.** App `AI/bref` `feat/parite-keevo-v1`: 5eefa2f, dcf5d7b, 6b0f010, 3975959, e17ed23 (pushed to origin). API `refonte/modulaire`: 13c1a5b3 … 6056ce8f (31 commits, pushed to origin + origin2, develop fast-forwarded on both).

**Decisions.** D1 — `public.tenants.migrated_from_v1` (V95, rule tightened by V98: created before V28's install, or a V1-era registration event before it); a flagged FREE tenant keeps `alerts`, `report-config`, `advanced-reports` (weekly report, leaderboard, trends), `profitability`, `counting` and 3 employees (V1 FREE = 1 store, 500 products, 3 employees, everything except XLSX/PDF export); `exports` XLSX/PDF stays paid as in V1, `expenses`/`multi-store` unchanged. D2 — WhatsApp noop, FCM/Expo off, no SMS/e-mail/payment provider during the whole run. D3 — SKU free text (trimmed, upper-cased, inner spaces collapsed, ≤ 20 chars, French 422), unique per tenant « Cette référence est déjà utilisée par <nom> », generated KEV kept, V1 2.0.1 app checked (no KEV rule on received products). D4 — scheduler closes each unclosed WAT day from max(last closure + 1, today − 6, last re-enable of auto-close/POS) to today, past days at 23:59:59 WAT with a `silent` flag (reports kept « Dans l'app », no WhatsApp/push/multi-store summary), stops on a failed day; window = 7 days, documented in DayClosureAutoScheduler and the Mobile section.

**Review.** App: 15 reviewers on 3 chunks; API: 10 reviewers on 2 chunks; then 14 device-pass findings. Patched: 2 high, 45 medium and the actionable lows; rejected with reason: false positives, pre-existing per-row stats, cosmetic refactors. Nothing deferred (deferred-work.md untouched).

**Verification.** `pnpm test` 498/498, `tsc` 42 errors (baseline), `pnpm lint` 5 problems (baseline), contrast test green (Bref colours untouched); API test classes run one by one (≈ 60 classes incl. Postgres integration, completeness, architecture rules). Release APK versionCode 6 installed in place on both devices.

**Follow-up review recommended: true** — 2 high + many medium patched in one pass; specific risk: the V95/V98 marker (installed_on of V28 read in Africa/Douala time) must be checked on a prod dump before go-live, and the catch-up bound read from the audit log.

**Residual risks / not playable.** R72 (tenant picker: no bench account in two companies), R73 (previous-account dialog needs a forced session cut); plan/subscription audit family not generated (no usable super-admin account on the bench; plan switched in SQL for D1). Bench settings to note: kv_6s0qob flagged migrated_from_v1 = true; test tenant kv_ihs08b (« Boutique Test P07 ») created by the onboarding check, left on its trial; invoicing back to owner-disabled.
