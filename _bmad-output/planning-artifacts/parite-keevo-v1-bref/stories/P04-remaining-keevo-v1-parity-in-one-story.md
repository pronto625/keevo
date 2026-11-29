---
title: 'P04 — Remaining Keevo V1 parity in one story (modules, notifications, catalogue & stock, reporting & audit, customers/suppliers/admin, durable offline, Bref contrast)'
type: 'feature'
created: '2026-11-28'
status: 'done'
baseline_revision: 'feeb3ce3af5c24d21e1f551d5d03078a8fb47d36'
backend_baseline_revision: 'd950dfaa4d66a34d83f002f1e2767e490db758b2'
review_loop_iteration: 0
followup_review_recommended: true
context:
  - '{project-root}/_bmad-output/planning-artifacts/parite-keevo-v1-bref/SPEC.md'
  - '{project-root}/_bmad-output/planning-artifacts/parite-keevo-v1-bref/stories/P03-pos-sales-history-and-pos-parity-without-invoicing.md'
  - '{project-root}/_bmad-output/test-artifacts/parite-v1-bref-2026-11-28/lot-C-stock.md'
  - '{project-root}/_bmad-output/test-artifacts/parite-v1-bref-2026-11-28/lot-D-pilotage.md'
warnings: ['multiple-goals', 'oversized']
deferred: []
---

<intent-contract>

## Intent

**Problem:** After P01–P03, a Keevo V1 user moving to the React Native app (Bref Point) still loses many V1 functions (audit 2026-11-28, lots A–D): the owner cannot switch modules on/off and does not know why a feature is locked (reports even Pro-gated in the app although the server serves them free); notifications open nothing; sellers lost catalogue/stock/inventory/transfers; archived products, drafts, categories, SKU, movements are gone; report history, leaderboard, profitability detail, exports, home indicators and a French audit log are missing; customers/suppliers cannot be archived/restored, V1 customers without store are attached to one shop, warehouses/usage gauges/status banners are missing; about a dozen offline writes are lost when the app is killed (24 h cache), refused writes vanish; the Bref palette fails AA contrast on text.

**Approach:** One story, eight internal parts done in order (outbox core, modules, notifications, catalogue/stock, reporting/audit, customers/admin, offline screens + sales mirror, Bref contrast). App work in AI/bref; four additive backend endpoints/params where the API truly lacks data (archived products list, cross-product stock movements, notification delete, sales-only delta pull). Every decision logic lives in pure, unit-tested helpers; business rules stay as the server defines them; the two product questions are recorded, not decided.

## Boundaries & Constraints

**Always:**
- App code in `/var/tmp/keevo-e2e/bref-parite` (branch `feat/parite-keevo-v1`, start `feeb3ce`); several French commits per part, each with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`; push only `git -C /var/tmp/keevo-e2e/bref-parite push origin feat/parite-keevo-v1`. Backend `keevo/backend` on `refonte/modulaire`: additive, V1 2.0.1 compatible (no field removed/renamed, new params optional), tests one class/package at a time.
- Product rules of SPEC.md: French labels (fr + en keys, other locales fall back), FCFA, no ids/codes/enum names/raw JSON on screen; offline-first (queued durably or refused in French, never an endless spinner); roles owner/admin/seller as mapped; server is the authority (403/409/422 → its French message).
- Server rules stay as they are (who may validate inventory, cancel, promote drafts, toggle modules, see the leaderboard; plan entitlements). The app may only stop hiding what the server already allows (e.g. `reporting` and CSV export are free on the server; seller catalogue/stock/inventory/transfers allowed by the server).
- FUS-NFR11: no request per row, paginate (keyset where the server offers it), one shared subscription instead of whole-table observers, cache with invalidation on the matching writes.
- Fixtures at the end: `kv_6s0qob` invoicing disabled (`tenant_module_activation.activated=false`); Awa `+237690000050` / `Vendeur2024`, username NULL; `paul.vendeur` deactivated with his original password hash; owner `+237690000001` / review code `246810`.
- Bref contrast (Part P10): every Bref token used as text reaches 4.5:1 (3:1 icons / ≥ 18 pt) on its background in light and dark; Keevo tokens unchanged; before/after screenshots.

**Never:**
- No change to plan entitlements, module rules, role rules or any business rule on the server; the free-V1-owner gap is written in the story's "Questions for the product owner" section only.
- No other AI/bref branch touched; no `.env*` or secret committed; no real share sheet / WhatsApp on the Redmi; the Redmi is not used in this story (phone campaign later).
- No SQLCipher/native store change (not available in this Expo/WatermelonDB setup: no key option in `SQLiteAdapterOptions`, no plugin) — documented, not built.
- No new deferred-work.md entry; nothing of the P04 description dropped.

## I/O & Edge-Case Matrix

| Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----------|--------------|---------------------------|----------------|
| Push/list tap, transfer | type `STOCK_TRANSFER_CREATED`, deepLink `/stock/transfers`, `transferId` | route `/transfers` with the transfer focused (reception) | unknown type and no mappable link → `/notification` |
| Tap, low stock / product | `STOCK_ALERT` `/products/{id}/edit` | `/product/{id}`; `*_BATCH` `/stock/overview` → `/stock?filter=low` | product not found → product list |
| Tap, sale / pending / export / WhatsApp | `/pos/sales-history/{id}`, `/pos/pending/{id}`, `/exports/{id}`, `/whatsapp/conversations/{tel}` | `/invoice/{id}`, `/invoice/{id}`, `/exports?jobId=`, `/messages/{tel}` | — |
| Server text with XAF | "… 12 500 XAF · …" | shown "… 12 500 FCFA · …" | other text unchanged |
| Locked module | `inPlan=false`, plan FREE, min plan TEAM | French reason "Inclus à partir du plan Team" + "Voir les plans" | — |
| Owner toggles module | `ownerToggleable`, PUT activation | list refreshed, tabs/tiles updated without restart | 409 → server message; non-owner → no switch |
| Audit entry | `valueBefore`/`valueAfter` JSON, `actionLabel` | French action, rows Champ/Avant/Après with French field names; UUID values hidden | non-JSON → shown as text if not an id |
| Outbox result | APPLIED / DUPLICATE | done, row removed | — |
| Outbox result | network error | kept, retry with backoff (5 s × 2ⁿ, max 10 min) | survives app kill |
| Outbox result | REJECTED / 4xx | row "blocked" with French reason (server message) | retry / export / discard (double confirmation, traced) |
| Days since last sync | 4 / 5 / 6 / 8 days | none / warn J5 / warn J6 / locked (writes refused offline with French message) | online 423 keeps the existing auto-resync |
| V1 customer without store | `storeId: null` | local `shop_id` null → listed in every shop and at every POS | — |
| Inventory count filter/search | "ecarts", "cafe" | only rows with physical ≠ theoretical; finds "Café" | — |
| CSV header not recognised | header "Libellé" | mapping step: user maps it to Nom | name/price unmapped → cannot import |
| 7-day chart | server days with gaps | 7 points, missing days = 0, Douala days | — |
| Bref text tokens | light/dark | each ≥ 4.5:1 on its background | Keevo values identical to before |

</intent-contract>

## Code Map

Paths: A = `/var/tmp/keevo-e2e/bref-parite`, B = `keevo/backend/src/main/java/com/keevo` (repo `/home/toor/Project/FreeLance/AI/Keevo`), R = `keevo/backend/src/main/resources`.

Backend (additive):
- `B/catalog/product/adapter/in/rest/ProductController.java:163-211` (GET /products, `findAllActive()` = non-archived incl. drafts) -- add optional `archived=true` (OWNER/MANAGER, `catalog` READ) listing archived, non-merged products; same DTO.
- `B/inventory/.../StockController.java:217-236` (per-product history: `type, from, to, storeId, page, size`; `StockReadScopes`) -- pattern for new `GET /stock/movements?type&from&to&storeId&productId&page&size` (OWNER, `inventory` READ), newest first, each row adds `productName`, `storeName`; one paged SQL with joins (no per-row lookup), index check on `stock_movements (occurred_at)`/`(store_id, occurred_at)`.
- `B/messaging/notification/adapter/in/rest/NotificationController.java:44-83`, `.../out/JdbcNotificationInboxAdapter.java` -- add `DELETE /notifications/{id}` (current user's own row only, 204; other's/unknown → 404).
- `B/sync/sync/adapter/in/rest/SyncController.java:192-237`, `B/sync/sync/application/provider/SaleDeltaProvider.java` (key `sales`, keyset `updated_at`+id, PAGE_SIZE 1000) -- add optional `entities=sales` (comma list) to `GET /sync/pull` so only those providers run; absent = all (unchanged). Check the sale delta row carries what the mirror needs (items, client name/phone, seller, MoMo ref, status, store); add missing fields additively.
- Facts (no change): modules `B/shared/module/adapter/in/rest/TenantModulesController.java` (GET `/tenants/me/modules` → `{moduleId, displayName, state ENABLED|READ_ONLY|DISABLED, expiresAt, graceUntil, status, free, category, inPlan, activated, ownerToggleable}`; PUT `/{moduleId}/activation {activated}` OWNER; 409 MODULE_NOT_IN_PLAN / NOT_TOGGLEABLE / HAS_DEPENDENTS / REQUIREMENT_DISABLED; French texts `B/shared/infrastructure/web/ErrorMessages.java:97-112`). Plans `R/db/migration/V43__plans_fusion.sql`, V50, V56/V58, V65; V1 tenants land on FREE (`B/migration/domain/service/BrefMonetisationPlanner.java:33-56`). Exports: CSV free, XLSX/PDF need `exports` (`ExportService.java:128-136`); PDF template comes from the dataset (`PdfTemplate.java`). Leaderboard `GET /reporting/leaderboard` needs `advanced-reports`. Profitability TEAM. Alerts TEAM (`@ModuleScoped("alerts")`).

App — current state and plug points:
- Modules: `A/features/dashboard/hooks/use-module-access.ts` (key `['tenant','modules']`, stale 10 min, `useModuleAccess` locked = !inPlan, fallback `MODULE_MIN_PLAN`), `A/features/dashboard/utils/module-state.ts:2` (type lacks displayName/state details), `A/features/dashboard/config/module-plans.ts:8-20`, `A/features/dashboard/hooks/use-module-items.ts:36-38` (`gate` → push `/plan`, owner-disabled not handled), `A/features/dashboard/config/coming-soon-modules.ts` + `A/app/coming-soon/[key].tsx` (dead), `A/components/pro-gate.tsx` / `plan-gate.tsx` wrapping `A/app/reports/index.tsx`, `[date].tsx`, `A/app/finance/_layout.tsx` (client-side Pro gate from `user.plan`), `A/app/settings/index.tsx` (single file; settings screen `A/features/profile/screens/settings-screen.tsx:208` owner block).
- Notifications: `A/app/_layout.tsx:216-268` (received/response handlers expect lowercase `whatsapp_message`/`invoice`, ignore `deepLink`), `A/features/notification/api/notification.api.ts` (`deleteOne` = mark read :37; `removePushToken` :51-65), `notification.mapper.ts:23-48` (drops raw `type`; `actionUrl = data.deepLink`, `metadata = data`), `screens/notification-screen.tsx:67-70` (TODO navigate), badge `A/features/dashboard/screens/dashboard-screen.tsx:67-71` (counts list). Server DTO `{id,type,title,body,data,read,readAt,createdAt}`; `GET /notifications/unread-count {count}`; `GET /notifications/announcements?since` → `[{id,title,body,sentAt}]`; DAY_CLOSED metadata `isAutomatic`, `storeName`; only DAY_CLOSED body says "XAF". Types/links table: `STOCK_ALERT|EMPLOYEE_STOCK_MODIFIED|EMPLOYEE_PRODUCT_CREATED|EMPLOYEE_PRICE_CHANGED` → `/products/{id}/edit`; `*_BATCH` → `/stock/overview` or `/products`; `CSV_IMPORT_DRAFTS_PENDING` → `/products`; `SALE_DRAFT_VALIDATED|SALE_DRAFT_PRODUCTS_UPGRADED` → `/pos/sales-history/{saleId}`; `SALE_PENDING_DRAFT_PRODUCTS` → `/pos/pending/{saleId}`; `STOCK_TRANSFER_CREATED` → `/stock/transfers` (+`transferId`); `DAY_CLOSED|TREND_*` → `/reports/history`; `INVOICE_OVERDUE` → `/invoices?paymentState=OVERDUE`; `MODULE_EXPIRED|MODULE_DISABLED` → `/settings/modules`; `EXPORT_READY|EXPORT_FAILED` → `/exports/{jobId}`; `WHATSAPP_MESSAGE_RECEIVED` → `/whatsapp/conversations/{contactPhone}`; payment/app-store types → `/plan`; `GLOBAL_ANNOUNCEMENT|PLATFORM_CAMPAIGN|MEMBERSHIP_INVITATION_ACCEPTED` → no link. App routes: `/product/[id]`, `/stock`, `/transfers`, `/(tabs)/invoices` (params status, period…), `/invoice/[id]` (POS row id = sale id), `/reports`, `/day-closure`, `/exports`, `/messages/[phone]`, `/plan/current`, `/settings`.
- Catalogue/stock: tabs `A/app/(tabs)/_layout.tsx:39-58` (Products/Modules hidden for seller), tiles `use-module-items.ts:55,63-90`; screens already handle a seller (`inventories-screen.tsx:41`, `transfers-screen.tsx:43-50`, `stock-screen.tsx:50`); `product-list-screen.tsx:31`, `product-detail-screen.tsx:63,153-157,307-316,349-353` (10 movements, labels only 3 types); `product-form-screen.tsx:135-169` (no sku, create not queued); `A/features/product/api/catalog.api.ts:58` (archived filtered), `:133,140` categories, `:159` history size 10; `A/features/product/api/product.api.ts:92-97` (UNARCHIVE_PRODUCT push, no stable opId); `A/features/product/hooks/use-product-catalog.ts:64,83,88,94-95,101,140-158` and `A/features/inventory/hooks/use-inventory.ts:37,42,49,77`, `A/features/transfer/hooks/use-transfers.ts:26,60` (unkeyed writes / 50 transfers); `A/features/inventory/screens/inventory-session-screen.tsx:33-47,99-101,146,154`, `inventory-report-screen.tsx:15`, `components/count-modal.tsx`; `A/features/product/utils/product-import.ts:69-80,137-150` (`norm`, HEADERS, parseImport); `A/features/pos/screens/pos-screen.tsx:82,575-578` ("Créer « … »" owner/admin). Server: `GET /roles/me` → `{customRole, permissions[]}` (codes `PURCHASE_PRICE_VIEW`, `PRODUCT_MERGE`, `INVENTORY_SESSION_MANAGE`); drafts promoted by any owner PATCH (non-owner 403 "Seul le propriétaire…"), sync `CREATE_DRAFT_PRODUCT {id,name,priceVente,categoryId?}` any role, `PROMOTE_PRODUCT` owner; CREATE_SALE `requestedStatus:"PENDING_VALIDATION"`; categories `PATCH /{id} {name}` (non-viewer), `DELETE /{id}` = deactivate (owner), `isCustom`; `sku` accepted on PATCH (422 "La référence « X » est déjà utilisée"); transfers `GET /stock/transfers?store&status&from&to&page&size` statuses IN_TRANSIT/COMPLETED/PENDING_SYNC/CONFLICT; `GET /stock/stores/{id}/products` needs `inventory`; `/stock/products/{id}/availability` needs `multi-store`; validate inventory owner only; cancel: member own store (others' session needs INVENTORY_SESSION_MANAGE). V1 employees created ACTIVE products and edited non-draft products (V1 `catalog_page.dart:391`, `product_card.dart:383-389`); server allows both.
- Reporting/audit: `A/features/dashboard/screens/reports-screen.tsx:242-250` and `report-detail-screen.tsx:349-379,434` (UTC bounds, no refresh; fix with `localDayBound` `A/lib/utils/local-date.ts:30`); `A/features/insights/screens/advanced-reports-screen.tsx:15,52,67,87-101` (history link → wrong screen, fixed time lists, leaderboard toggle); `profitability-screen.tsx:57-59` (no detail/sort/metric); `exports-screen.tsx:95-217` (XLSX default :99, raw keys :209, no expiry/retry/refresh, tile gated on `exports` :232); `A/features/governance/screens/audit-screen.tsx:28,40,59,85,93-97`; `A/features/shop/screens/shop-detail-screen.tsx`, `A/features/shop/api/shop.api.ts:99`. Server: `GET /reports?page&size&type&storeId&actorId` → `{items[{id,storeName,actorName,reportType,reportDate,content,deliveryStatus PENDING|SENT|FAILED|IN_APP_ONLY,deliveryAttempts,lastAttemptAt,totalRevenue,totalSales,isAutomatic}],…}`, `POST /reports/{id}/resend` (owner), `POST /reports/trigger-weekly` (owner, advanced-reports; V1 "aperçu" used it); leaderboard `?from&to&storeId&metric=CA|SALES_COUNT|AVG_BASKET` → `[{rank,sellerName,owner,salesCount,totalRevenue,averageBasket,me}]`, 403 for non-owner until shared; profitability `/products?sort=MARGIN_PCT_DESC|MARGIN_XAF_DESC|CA_DESC|UNITS_DESC`, `/products/{id}` (prices, applied min/max/avg, `dailyMarginLast7`, top store), `/stores?metric`; exports `POST {datasets,format,storeId,from,to,criteria}`, `GET /exports` (status PENDING|RUNNING|READY|FAILED|EXPIRED, `expiresAt`), `GET /exports/datasets` (French `label`, `pdfTemplate`), no retry endpoint (re-POST); `GET /dashboard/summary` (owner) `todayCA, yesterdayCA, heroTrendPercent, lowStockCount, weeklyTopProducts, weeklyWorstProducts, dailyCALast30 (gaps), storeOverviews[{storeId,storeName,todayCA,yesterdayCA,employeeCount,statusLevel STABLE|ATTENTION|EN_BAISSE,dailyCA}]`; audit `GET /audit?from&to&storeId&userId&action&entityType&q&cursor&size` → `{entries[{id,entityType,entityId,action,actionLabel,valueBefore,valueAfter,actorName,storeName,entityLabel,occurredAt,metadata}],hasMore,nextCursor}`, `GET /audit/{id}`; French labels source `B/shared/infrastructure/export/AuditLabels.java` (ENTITY_TYPES :152, FIELDS :181, VALUES :299) mirrored in `keevo/contracts/export-datasets.json`.
- Customers/admin: `A/lib/database/sync.ts:580-668` (`syncCustomers` per shop; server returns `store_id IS NULL` clients for every shop; `toCustomer(c, shopId)` `A/features/customer/api/customer.mapper.ts:50-53` ignores `c.storeId`; update branch never rewrites shopId), `customer.mapper.ts:76-93` (phone never sent on update), `A/features/customer/screens/customer-edit-screen.tsx:108-117,222-229`, `A/features/customer/hooks/use-update-customer.ts` (online only, no key). Server: `GET /clients?includeArchived`, `GET /clients/duplicates?phone&storeId`, `PATCH /clients/{id}` (phone ok), `DELETE` = archive, unarchive only via sync `UNARCHIVE_CLIENT`; suppliers same (`includeArchived`, DELETE archive, sync `UNARCHIVE_SUPPLIER`, `productIds` per supplier; picker `A/features/supplier/components/product-picker.tsx:37-40`); stores `type STORE|WAREHOUSE` (immutable, `A/features/shop/api/shop.api.ts:62` hard-codes STORE, `shop.mapper.ts:41-61` drops type), no delete route (only deactivate; `use-delete-shop.ts`); `GET /subscription/me` `max*`/`current*`, `status ACTIVE|SUSPENDED|EXPIRED` (mapper `A/features/user/api/subscription.mapper.ts:6-14`, screen `current-plan-screen.tsx`); `tenantStatus` ACTIVE|DELETION_PENDING|SUSPENDED (writes 403 `ACCOUNT_SUSPENDED`), banner pattern `A/components/account-deletion-banner.tsx` (rendered dashboard :297, profile :116, settings :75); delete dialog `settings-screen.tsx:50-64,261-305`; `POST /feedback {type,description,appVersion,platform,screenContext≤200}` / sync `SUBMIT_FEEDBACK`, `A/features/help/screens/feedback-screen.tsx:25`; `PUT /tenant/report-preferences` accepts any HH:mm; `@react-native-community/datetimepicker` 8.4.4 installed.
- Offline: `A/lib/sdk/query-client.ts` (offlineFirst, dedupe by `writeIdentity`), `A/app/_layout.tsx:310-325` (persist paused mutations, maxAge 24 h), `A/lib/sdk/mutation-defaults.ts` (keys list), `A/lib/sdk/offline-queue.ts:24` (`submitOrQueue`), `A/lib/sdk/sync-push.ts:70-125` (`pushOperation`, APPLIED/DUPLICATE ok, else `SyncOperationError` with `refusalText`; 423 → resync + one replay), `A/lib/sync-log/*` (`use-pending-mutations.ts:20-65` labels 12 keys only), `A/features/sync/screens/sync-history-screen.tsx`, `A/components/ui/offline-banner.tsx`, `A/lib/database/schema.ts` (v19), `A/lib/database/sync.ts:192-203,362,375-414` (offset paging of `/sales/history`), `A/hooks/use-local-data.ts:19-29` (`useLocalInvoices` whole table), `A/lib/clear-local-data.ts:65-85` (`switchDeviceUserIfNeeded`), `A/lib/database/sync-removals.ts` (`/sync/pull` cursor loop pattern). Server: `/sync/push` idempotent by `operationId` (REJECTED re-processed on retry); ops include CREATE_PRODUCT, ARCHIVE/UNARCHIVE_PRODUCT, CREATE_DRAFT_PRODUCT, PROMOTE_PRODUCT, SET_PRODUCT_STOCK_TRACKING, CREATE/RENAME/TOGGLE_CATEGORY, RECORD_STOCK_ENTRY, STOCK_ADJUST, STOCK_TRANSFER, CREATE_INVENTORY_SESSION, SAVE_INVENTORY_COUNT, VALIDATE_INVENTORY, CREATE_DAY_CLOSURE, UPDATE/ARCHIVE/UNARCHIVE_CLIENT, UPDATE/ARCHIVE/UNARCHIVE_SUPPLIER, VALIDATE_SALE, SUBMIT_FEEDBACK; no op for transfer complete, inventory cancel, quick-add, threshold, merge, photo (REST, no server idempotency). 423 `SYNC_REQUIRED` after > 7 days since last push/pull, details `{daysSinceLastSync}`; `GET /sync/conflicts` (owner), `GET /sync/devices`, `GET/DELETE /auth/sessions[/{id}]`.
- Contrast: `A/constants/theme.ts` Bref light/dark (primary `#FFBD18` used as text ~60×, error 43×, success 9×, successStrong `#16A34A`, warningStrong `#D97706`, primaryStrong `#B38000`; Bref dark error `#DC3545` on `#1A1917`), `A/global.css` `text-accent` used as text in `login-verify-otp-screen.tsx:134,141`, `register-verify-otp-screen.tsx:118,122`, `onboarding-screen.tsx:63,65,116`, `dashboard-screen.tsx:656`; `A/components/ui/app-date-picker.tsx:138`, `A/components/terms-acceptance.tsx:55`, `A/components/plan-gate.tsx:55`.
- Tests: `A/scripts/*.test.mjs` with `node:test`; modules using `@/` imports load through `import './alias-hooks.mjs'` then `await import(...)` (see `scripts/report-aggregations.test.mjs:4-6`). Constants importing `react-native` cannot be loaded by node: put pure values in a module without RN imports.

## Tasks & Acceptance

**Execution (in this order; commit and push after each part):**
- Part 0 backend -- `ProductController` `archived` param + repository query; `GET /stock/movements` (controller, port, JDBC adapter, scope); `DELETE /notifications/{id}`; `/sync/pull?entities=` filter + any missing sale delta fields -- controller + adapter tests (Mockito SQL shape) + one PostgreSQL IT for movements; run each test class alone; commit, push origin + origin2, fast-forward develop; restart the local backend with the SPEC command (messaging off) and check the log says noop.
- Part P09a outbox core -- `A/lib/database/schema.ts` v20 table `outbox` (`op_id` unique key, `kind`, `payload_json`, `label_key`, `label_params_json`, `status pending|blocked`, `attempts`, `next_attempt_at`, `last_error`, `created_at`, `user_scope`) + migration + model; `A/lib/outbox/outbox-policy.ts` (pure: `classifyResult`, `nextAttemptAt`, `syncAgeLevel`, `pendingLabel(kind)` for every key); `A/lib/outbox/outbox.ts` (enqueue/settle/block/retry/discard, runner on start + reconnect + after enqueue, FIFO per entity, serial); hook every keyed mutation through it: a MutationCache subscriber writes the outbox row when a keyed mutation starts (vars carry `operationId`), removes it on success, marks blocked on non-network failure; stop persisting mutations in the 24 h react-query cache (`shouldDehydrateMutation` → false) and at start replay outbox rows through the mutation defaults (`mutationCache.build(...).execute(vars)`), so a write is sent once from one store; writes that have a `/sync/push` op use `pushOperation` with the stored `operationId`; REST-only writes are replayed at least once (documented).
- Part P04 modules -- `A/features/dashboard/utils/module-state.ts` (full DTO type, `moduleLockReason`, `isModuleVisible`), `use-module-access.ts` (invalidate on activation, on 403 `MODULE_DISABLED_BY_OWNER|MODULE_NOT_ENTITLED|MODULE_READ_ONLY` from the api client, keep 10 min stale), new `A/app/settings/modules.tsx` + `A/features/dashboard/screens/my-modules-screen.tsx` (owner: switch per toggleable module grouped by category, state/grace in French, "Inclus à partir du plan …" + Voir les plans for `inPlan=false`; others: read-only list), row "Mes modules" in settings owner block; `use-module-items.ts` `gate` opens a lock sheet (`components/module-lock-sheet.tsx`) explaining why and how to unlock, owner-disabled modules hidden (tiles, tabs, quotes view already by P03); remove `PlanGate`/`ProGate` from `/reports` (server `reporting` is free) keeping it on finance (expenses/finance = PRO on the server, use `inPlan` instead of `user.plan`); delete `coming-soon-modules.ts` and `app/coming-soon/[key].tsx` if nothing references them; story file section "Questions for the product owner" (see Design Notes).
- Part P05 notifications -- `A/features/notification/utils/deep-link.ts` (pure `notificationRoute(type, data)` per the table, `displayServerText` XAF→FCFA); mapper keeps raw `type`; `_layout.tsx` received/response handlers use it (uppercase types, WhatsApp refresh of the inbox on receipt); list tap → mark read + navigate; `deleteOne` → `DELETE /notifications/{id}`; unread badge from `/notifications/unread-count` (invalidated with the list); announcements section (`/notifications/announcements`, since 90 days); home notice "Journée clôturée automatiquement" from the latest unread DAY_CLOSED with `isAutomatic=true` (tap → closure screen); `/transfers` accepts `focus` param (scroll/open the transfer), `/stock` accepts `filter=low`, `/exports` accepts `jobId`; push-token removal extracted with injectable storage/http and tested (deferred P02 item).
- Part P06 catalogue & stock -- `A/features/authentication/hooks/use-my-permissions.ts` (`GET /roles/me`, cached, cleared at logout); seller: Products tab (read, add product ACTIVE like V1, edit non-draft), Stock (own shop), Inventaires (count, cancel in own shop), Transferts (receive) reachable from a seller entry (tab or home tiles); buy price fields only for owner/admin or `PURCHASE_PRICE_VIEW`; merge only with `PRODUCT_MERGE` or owner; archived list chip "Archivés" + Restaurer (confirmation, UNARCHIVE_PRODUCT via outbox with stable id); drafts: badge "Brouillon", chip "Brouillons", banner with count, owner "Valider ce produit" (optional stock quantity → PATCH promote then stock entry, queued), non-owner on a draft → V1 message; seller "Créer « … »" at POS → CREATE_DRAFT_PRODUCT + sale `requestedStatus: PENDING_VALIDATION` (owner validates later; P03 pending flow); categories screen `A/app/categories/index.tsx` (list, system mention for `isCustom=false`, rename, deactivate owner; offline via RENAME/TOGGLE_CATEGORY); SKU field in product form (uppercase, ≤ 20, server 422 shown); stock movements screen `A/app/stock-movements/index.tsx` (owner, `GET /stock/movements`, filters type/period/store, infinite scroll); product history screen (paged, filters type/period/store, all 6 types labelled incl. transfers); availability view: cards per shop on `/stock` (`/stock/overview` when multi-store), search across shops, "Transférer" prefilled from product availability; transfers list filters status/store + pagination; unsaved-changes confirmation on the product form; CSV import manual column mapping (`parseImport(text, mapping?)` returns unresolved keys); inventory: "Écarts seulement" filter, accent-insensitive search (`norm`), quick inline count field on each row (keep the sheet), cancel for members of the shop, gap report with signed lines and "Valider l'inventaire" (owner) on the report, "Compter l'existant" on quick-add duplicate; offline writes (product create, entry/adjust, archive/restore, threshold, tracking, inventory start/count/validate/cancel, quick-add, transfer receive, categories) keyed + through the outbox with `operationId`; verify and document `/stock/stores/{id}/products` without `inventory` (fallback to company counter, message).
- Part P07 reporting & audit -- `A/features/insights/screens/report-history-screen.tsx` + route `/reports/history` (GET /reports, type filter Tous/Journalier/Hebdo, employee filter for owner, status pill, detail with full text copyable and owner "Renvoyer via WhatsApp" → resend, emulator only); advanced reports link → history; "Générer le rapport de la semaine" (owner, V1 behaviour) ; leaderboard screen `/leaderboard` (period Aujourd'hui/7 j/30 j/plage, criterion CA/Ventes/Panier, owner badge, "Vous" row; 403 → French "Le propriétaire n'a pas partagé le classement"; lock sheet when not entitled); profitability: sort chips, Aujourd'hui + custom range, tap row → detail screen `/profitability/[productId]` (prices, costs, applied min/max/avg, 7-day margin bars, best store), stores metric toggle + top product; exports: CSV always available, XLSX/PDF locked with explanation when `exports` not in plan, "Tout", Aujourd'hui + plage, PDF only when exactly one dataset with a template (template label shown), dataset labels from `/exports/datasets`, status labels incl. "Expiré", `expiresAt`, "Relancer" (re-POST same params), refetch every 5 s while a job is PENDING/RUNNING, prefilled from Ventes, Stock, Audit (with its filters as `criteria`) and Rapports via route params, local CSV offline (products, stock, sales rows, customers, expenses from WatermelonDB via `expo-file-system` + share sheet, emulator only); home (owner): today vs yesterday with trend, 7-day chart (gap-filled), per-store cards with French status, low-stock count → `/stock?filter=low`, least sold (from `/dashboard/summary`, cached, refreshed with sales invalidation); store detail: today vs yesterday, 7-day chart from `storeOverviews`, top products from local rows of that shop, low stock of the shop; report bounds in Douala days, pull-to-refresh on reports list/detail; audit: French `actionLabel` and entity labels, readable changes (`A/features/governance/utils/audit-presenter.ts`), filters store/employee/action/entity/date range, detail screen `/audit/[id]` with "Voir la vente" for `Sale`, pull-to-refresh.
- Part P08 customers/suppliers/admin -- customers: archive (DELETE) + "Afficher les archivés" + Restaurer (UNARCHIVE_CLIENT), edit offline (UPDATE_CLIENT via outbox), phone editable with duplicate warning (`/clients/duplicates`), `toCustomer` maps `storeId` (null = company-wide, `shop_id` null locally) and the sync update branch rewrites `shop_id`, local shop filters include null; suppliers: archived view + Restaurer (UNARCHIVE_SUPPLIER), offline edit (UPDATE_SUPPLIER), picker excludes products linked to another supplier; stores: type Boutique/Entrepôt at creation, badge "Entrepôt", single "Désactiver/Activer" action (remove misleading "Supprimer"); subscription gauges used/max (stores, products, members; "Illimité" when null); banners: suspended (`tenantStatus=SUSPENDED` or 403 `ACCOUNT_SUSPENDED`), trial/plan expired (`subscription.status=EXPIRED`), same pattern as the deletion banner; deletion second step: type the owner's phone (or "SUPPRIMER" when the owner has no phone); feedback: `screenContext` (origin route passed by the caller) and offline send via SUBMIT_FEEDBACK; report preferences: free time picker for daily/weekly times.
- Part P09b offline screens & mirror -- `A/features/sync/screens/blocked-operations-screen.tsx` (reason, retry, export as text via share — emulator only, discard with double confirmation, logged); sync history lists every outbox kind with French labels; conflicts screen (owner, `/sync/conflicts`); devices/sessions screen (`/auth/sessions`, revoke one / all others; `/sync/devices` count); J5/J6 banner + J7 lock (store last successful sync time; pure `syncAgeLevel`); CREATE_SALE CONFLICT handling verified against `SyncPushService` (if the sale was stored, success + conflict entry, else blocked); account-switch test with injected deps counting outbox rows (deferred P02); sales mirror: pure `classifySaleRows` extracted from `writeSaleRows`/bridged cleanup and tested (deferred P03), mirror reads `/sync/pull?entities=sales` with a stored cursor (deferred P03), `useLocalInvoices` → one shared subscription (module-level store) consumed by all hooks (deferred P03); document SQLCipher as not feasible.
- Part P10 Bref contrast -- move token values to a pure module (e.g. `A/constants/theme-tokens.ts`, re-exported by `theme.ts`), add text tokens (`primaryText`, `successText`/use strong, `errorText`) with Bref values darkened/lightened to ≥ 4.5:1 and Keevo values equal to the current ones; route the text uses listed in the Code Map (incl. `text-accent` sites) to text tokens; `scripts/contrast.test.mjs`; screenshots before (build of `feeb3ce` or current APK) and after of the affected screens (login OTP, onboarding, invoice create steps, POS, plan, date picker) in Bref light and dark, plus Keevo unchanged check.
- Tests (pure, `A/scripts/*.test.mjs`) -- `notification-deeplink`, `module-state` (extend), `audit-presenter`, `outbox-policy`, `customer-mapper`, `inventory-filter`, `product-import` (mapping), `dashboard-series`, `contrast`, `pending-labels`, `sale-mirror` (classification), `account-switch` (extend), `push-token`: one case per matrix row at least.
- Story file -- sections "Questions for the product owner" and "Phone campaign scenarios" (exact list), video index `videos/P04.md`.

**Acceptance Criteria:**
- Given the owner of `kv_6s0qob` on the emulator, when he opens Paramètres › Mes modules and switches Facturation on, then the Devis/Factures views and invoice actions appear without restart; when he switches it off, they disappear; a module outside the plan explains which plan includes it; the module state is `activated=false` again at the end.
- Given a transfer to Awa's shop (notification in her list), when she taps it, then the transfer reception opens; when she deletes a notification, then it does not come back after refresh.
- Given Awa (seller), when she opens the app, then she reaches the catalogue (read, add), her shop's stock, an inventory count and transfer reception; given the owner, when he restores an archived product, then it is back in the catalogue (`products.archived=false` in DB).
- Given the owner, when he opens the home, then today vs yesterday, the 7-day chart, store cards with status and low stock show; the audit log shows French actions and a detail with readable changes.
- Given a customer, when the owner archives then restores it, and edits its phone offline then goes online, then the DB holds the restored customer with the new phone, sent once.
- Given the emulator offline, when three writes are made (sale, stock entry, customer edit) and the app is killed and restarted then the network returns, then each write reaches the server exactly once (DB), and a write the server refuses appears in "Opérations bloquées" with its French reason.
- Given Bref light/dark, when the affected screens are captured, then text colours meet 4.5:1 and Keevo screens are unchanged (screenshots before/after).
- Given each part, then one quick filmed pass exists (`videos/P04-*.mp4`, index `videos/P04.md`) and DB effects are checked; fixtures are as listed in Boundaries at the end.

## Questions for the product owner

Recorded, not decided in code (Boundaries: no change to plan entitlements, module or role rules).

1. **Part P04 — free V1 owners.** Migrated V1 companies land on the FREE plan (`BrefMonetisationPlanner`). Keevo V1 gave
   every owner the daily reports, CSV exports and stock alerts. The server keeps `reporting` and CSV exports free (the
   app now shows them without a Pro screen), but stock and owner alerts (TEAM, `alerts`), report settings (PRO), weekly /
   advanced reports and the leaderboard (TEAM, `advanced-reports`), XLSX / PDF exports (PRO, `exports`) and expenses /
   finance (PRO) stay paid. Keep these locks, or grant them to the migrated V1 tenants? The app explains each lock
   (« Inclus à partir du plan … » + « Voir les plans »).
2. **Part P10 — Bref text colours.** Reaching WCAG AA (4.5:1 for text) darkens the Bref text colours in light mode
   (yellow text becomes dark gold, greens and oranges darker) and adjusts the dark-mode error red. Applied per the
   interim acceptance (AA, Keevo unchanged, screenshots before/after): to confirm with the Bref owner.

## Phone campaign scenarios

To play later on the Redmi (phone campaign), never opening a share sheet / WhatsApp on it:

1. Owner, Paramètres › Mes modules: switch Facturation on then off; Devis / Factures appear and disappear without
   restart; a module outside the plan shows « Inclus à partir du plan … »; end with `activated = false`.
2. Seller (Awa) taps a « Transfert » notification → transfer reception focused; deletes a notification → gone after
   refresh; owner taps a low-stock push → product sheet, a batch low-stock push → Stock filtered « bas ».
3. Seller: Produits tab (read, add an active product, edit a non-draft product), own-shop Stock, inventory count
   (quick inline field, « Écarts seulement », accent-insensitive search), cancel own-shop inventory, receive a transfer.
4. Owner: « Archivés » chip → Restaurer (DB `archived = false`); « Brouillons » chip → « Valider ce produit » with a stock
   quantity; seller « Créer « … » » at the POS → draft + sale « À valider », validated by the owner.
5. Owner: Catégories (rename, deactivate, system mention), SKU in the product form (duplicate → server message),
   stock movements journal and product history filters, availability per shop + « Transférer » prefilled, CSV import
   with a « Libellé » column mapped by hand.
6. Owner home: today vs yesterday, 7-day chart, store cards with status, low-stock count → Stock; store detail.
7. Reports: history (type / employee filters, status pill, full text, Renvoyer via WhatsApp — on the emulator only),
   « Générer le rapport de la semaine », leaderboard (periods, criteria, « Vous »), profitability sort + detail,
   exports (CSV free, XLSX/PDF lock, Relancer, Expiré), audit (French actions, readable changes, « Voir la vente »).
8. Customers: archive / restore, phone edited offline then online (sent once), V1 customer without shop listed in every
   shop; suppliers archive / restore; warehouse creation and badge; subscription gauges; suspended / expired banners;
   account deletion second step (type the phone); feedback offline; report times with the time picker.
9. Offline: sale + stock entry + customer edit offline, app killed, network back → each write once in DB; a refused
   write in « Opérations bloquées » (retry, export as text — emulator only —, discard with double confirmation);
   J5 / J6 banners and J7 lock (device date moved), conflicts screen, devices / sessions (revoke one / all others).
10. Bref light and dark: login OTP, onboarding, invoice create steps, POS, plan, date picker — readable text; Keevo
    theme unchanged.

11. Review build: offline writes on one record and dependent writes (product created offline then its stock entry;
    customer created offline then a sale for him) → sent in order, once; several inventory counts → one request; day
    closure offline; « Tout renvoyer »; a cancelled-then-discarded sale shows its server status again; upgrade from the
    previous build runs migration 22 (no crash).
12. Seller transfers: shop names shown, new transfer from his shop to another shop, reception by the destination seller.
13. Modules: switching a module off asks for confirmation; a notification link to a module the owner disabled opens the
    list, to a locked module the lock sheet; read-only module shows « Lecture seule jusqu'au … »; a free-plan owner sees
    why alerts / XLSX / leaderboard are locked.
14. Leaderboard shared to employees (owner toggle) → seller sees it with others anonymised; not shared → no tile.
15. Suspended company (tenantStatus SUSPENDED or subscription SUSPENDED) and expired plan banners; account deletion
    confirmation with the phone typed with/without +237.
16. V1 customer without shop in a two-shop company: listed in both shops and at both POS; customer archived on another
    device disappears after sync.
17. Real push taps (cold and warm start) on the phone for: transfer, low stock, export ready, day closed (automatic
    closure notice on the home), WhatsApp message (business plan), invoice overdue.

## Spec Change Log

- 2026-11-28 (implementation): the sale delta row already carried every field the mirror needs; no field added to
  `SaleDeltaProvider`. `/sales/history` is no longer read by the mirror (first `/sync/pull?entities=sales` without
  `since` returns the whole history, V1 included).
- 2026-11-28: a write refused at once while online is not put in « Opérations bloquées » (the screen already shows the
  server message); only queued writes become blocked.
- 2026-11-28: CREATE_SALE / stock ops answered CONFLICT with a `serverEntityId` (stock went negative, operation applied)
  count as success + a conflict entry in the sync history; any other non-success is blocked.
- 2026-11-28: a sale containing a draft product is sent `PENDING_VALIDATION` only by a manager / seller; the owner's
  stays COMPLETED (server: requested status applied as sent, drafts promoted only for the owner).
- 2026-11-28: the free time picker of the report settings was done in Part P07 (« Autre heure »), not P08.
- 2026-11-28: the active tab label/icon uses the text token (Bref light 1.67:1 seen on the emulator).

- 2026-11-29 (review): the review diff (1.4 MB) was split in 5 chunks, each reviewed by the 5 layers; fixes applied by
  area agents. Decisions recorded: sale owner REST actions (earlier-day cancel, correct, validate) stay online-only (P03
  rule), not in the outbox; REST-only writes stay "at least once" (no server idempotency key); product creation and its
  initial stock entry are never batched (a name merge would apply the entry to the existing product); the 7-day gate is
  reset by a partial pull (a real exchange).
- 2026-11-29 (review): new additive endpoint `GET /api/v1/stores/directory` (any member, active stores `{id, name, type}`)
  so a seller sees shop names in Transferts and can send from his own shop (V1 employee parity); `GET /stores` stays
  owner-only.
- 2026-11-29 (review): journal `GET /stock/movements` pages by keyset `cursor` (`nextCursor`), returns `actorName`, keeps
  movements of deleted products; the V4 index migration became a no-op (the existing concurrently-built
  `idx_stock_movements_sync_keyset` covers the sort); `/sync/pull?entities=` refuses unknown keys (400).
- 2026-11-29 (review): Stock « À racheter » = server rule (quantity ≤ threshold, out of stock included, default threshold
  5); the home card opens `/stock?filter=restock` so both show the same count.

## Review Triage Log

### 2026-11-29 — Review pass
- Diff too large for one reviewer (1.4 MB): split into 5 chunks (c1 offline/sync/local DB + backend, c2 modules/notifications/home/contrast, c3 catalogue/stock, c4 reporting/audit/exports, c5 customers/admin); the 5 layers ran on each chunk (25 reviewers; 16 resumed after a usage-limit cut). Fixes applied by 5 parallel fix agents (lists in the run scratchpad `fix/A..E`).
- verdicts: 311 findings (reviewer IDs, duplicates across layers grouped into 201 rows by shared root cause) — rows: high 6, medium 81, low 105, false 9, maybe-false 0
- findings (ID = layer+chunk.n: B blind, E edge, V verification-gap, I intent, N NFR11):
  - `[high]` `[patch]` N1.1 invoices.sale_id unindexed, scanned per 1000-row page — schema v22 index (unsafeExecuteSql).
  - `[high]` `[patch]` N1.2 shared invoices observer re-converts the whole table per change — per-id cache + coalesced emissions.
  - `[high]` `[patch]` N1.3 / N5.7 / B5.4 syncCustomers per-row queries (O(C²)), company-wide rows rewritten per shop, archived elsewhere never removed — batched per shop, dedupe, server-absent rows marked deleted (pending writes kept).
  - `[high]` `[patch]` E1.1 / E1.22 / E1.10 replays built paused are resumed in parallel by react-query (backoff and order ignored); legacy restored mutations resumed before enrolment — only the outbox runner starts replays; startOutbox before resumePausedMutations.
  - `[high]` `[patch]` B1.1 / E1.6 blocked row does not hold later writes of the same record — blocked entities held.
  - `[high]` `[patch]` B1.2 / E1.5 / E3.15 dependent writes (create then use: product→stock, customer→sale, category→product, session→counts, draft→sale) in different queues — pure dependsOn + runner hold, tested.
  - `[medium]` `[patch]` B1.3 queue read error counted 0 → account switch erases without asking — unknown = ask.
  - `[medium]` `[patch]` B1.4 / E1.7 / E1.13 no-response errors blocked as 400; 401/423 retried forever — network-like/unknown retried with cap then blocked in French; 401/423 capped.
  - `[medium]` `[patch]` B1.5 / E1.14 / E1.16 / V1 other hasMore with null cursor advances since; skipped sales never re-read; outbox-only pending writes missed — since kept; outbox snapshot consulted; sale re-read after discard/settle.
  - `[medium]` `[patch]` B1.6 unknown `entities` keys silently accepted — 400 French, test.
  - `[medium]` `[patch]` B1.7 / E1.19 / N1.6 journal OFFSET paging, int overflow 500, bad type not French — keyset cursor, long cap, French 400.
  - `[medium]` `[patch]` B1.8 journal returns actor id not name; inner JOIN drops movements — actorName joined, LEFT JOIN.
  - `[medium]` `[patch]` B1.9 / E1.12 retry of a blocked write does not re-apply local state — onMutate re-run.
  - `[medium]` `[patch]` B1.10 resetOutbox keeps state; other-account rows forever — state cleared, old rows pruned.
  - `[low]` `[patch]` B1.11 banner age not ticking; "terminée" shown on failure — minute tick, failure message.
  - `[low]` `[patch]` B1.12 / E1.17 shopId undefined; '' company-wide rows; provisional cleanup per shop — `?? null`, '' matched, cleanup across shops.
  - `[low]` `[reject]` B1.13 / N1.13 device count downloads the list — bounded by the tenant's devices over 30 days (a handful), a count endpoint is new surface.
  - `[low]` `[patch]` B1.14 blocked export hard-coded French — i18n keys.
  - `[low]` `[patch]` B1.15 legacy alias outside deep-link; route pushed unchecked — fallback to the list.
  - `[false]` `[reject]` B1.16 customers.shop_id optional without migration — SQLite columns are nullable; WatermelonDB's isOptional is a JS-side flag, no migration needed (index added anyway by N1.1 group).
  - `[medium]` `[patch]` B1.17 / E1.18 SyncLockedError checked by name, other onMutate errors swallowed, no-token write untracked — instanceof; fail the mutation; no untracked write.
  - `[medium]` `[patch]` B1.18 / V1.1–V1.7 / V1.10 / V1.11 outbox engine wiring untested — pure transition reducer, mayReplay/rowsToRestore, pickDue, J7 wrapper, last-sync, pushOperation CONFLICT, pullAllSales, isUntrackedWrite, schema-vs-migrations tests added.
  - `[medium]` `[patch]` V1.8 sales delta row shape not contract-tested across repos — fixed key list asserted on both sides (backend provider test + vendored fixture in the RN test).
  - `[medium]` `[patch]` V1.9 partial pull rememberScope untested — test added.
  - `[medium]` `[patch]` E1.20 partial pull re-seeds history at every sales pull after a scope change — reseed decision skipped on partial pulls.
  - `[medium]` `[patch]` E1.2 discard during a run still sent — live entry re-read.
  - `[low]` `[patch]` E1.3 settle does not schedule followers — scheduleRun(0).
  - `[low]` `[patch]` E1.4 scheduleRun last call wins — earliest kept.
  - `[medium]` `[patch]` E1.8 / V1 other live write without response shows a failure while retried, default onError reverts local data — treated as queued, revert only when blocked.
  - `[low]` `[patch]` E1.9 retry/restore race builds two mutations — guard.
  - `[medium]` `[patch]` E1.11 persist time-boxed 3 s before send — awaited offline.
  - `[low]` `[patch]` E1.15 markServerSync unhandled rejection — catch.
  - `[false]` `[reject]` E1.21 refused online write not shown in Opérations bloquées — a live refusal is shown on the screen with the server's French message (P03 rule); the blocked list is for writes refused after leaving the screen, as specified.
  - `[false]` `[reject]` E1.23 op_id not unique — the record id is the opId (primary key, unique).
  - `[medium]` `[patch]` N1.4 emit re-sorts everything, all subscribers re-render — ordered entries, incremental counts, microtask coalescing, blockedCount selector.
  - `[medium]` `[patch]` N1.5 "Tout renvoyer" sequential full runs — retryEntries batch.
  - `[medium]` `[patch]` N1.7 V4 index built blocking — registered in SyncKeysetIndex (CONCURRENTLY).
  - `[low]` `[patch]` N1.8 archived products no limit — capped.
  - `[low]` `[patch]` N1.9 per-day grouping O(n²), not virtualized — push + SectionList.
  - `[low]` `[reject]` N1.10 redundant outbox indexes — one extra index write per queued op on a table of a few rows; dropping indexes needs a migration step for no measurable gain.
  - `[low]` `[patch]` N1.11 SecureStore read per replay — scope cached, invalidated on token change.
  - `[low]` `[patch]` N1.12 legacy restore sequential — one batched write.
  - `[low]` `[patch]` N1.14 sync log re-read per append — list passed to listeners.
  - `[medium]` `[patch]` N3.2 one /sync/push per operation — pushOperations batch (drafts+sale, product+entry, consecutive counts of a session).
  - `[medium]` `[patch]` I1.1 day closure outside the outbox — CREATE_DAY_CLOSURE through the outbox.
  - `[low]` `[reject]` I1.1 (second half) owner sale actions (earlier-day cancel, correct, validate) outside the outbox — P03 rule: online REST only (`networkMode: 'always'`), refused offline with "connexion requise"; product rule 2 allows a clear French refusal.
  - `[low]` `[reject]` I1.2 REST-only writes at least once — documented in the spec Design Notes; the server has no idempotency key for these routes (adding one is a server rule change outside this story); duplicates bounded to a crash between server success and row delete.
  - `[low]` `[patch]` I1.3 outbox engine without automated test — see the V1 group.
  - `[false]` `[reject]` I1.6 partial pull resets the 7-day gate — a partial pull is a real server exchange; the gate measures time since the device last synced, which it did.
  - `[low]` `[patch]` I1.7 useLocalInvoices unbounded — shared source + per-id cache (N1.2 group); date-bounded queries per screen rejected as more than a direct fix (one subscription now).
  - `[low]` `[reject]` I1.4 / I1.5 offline/J5–J7/conflicts/devices scenarios not played — user rule: quick emulator pass per part during development, full device proof in the phone campaign (listed scenario by scenario).
  - `[medium]` `[patch]` E2.1 / V2.7 / I4.3 report period crash on bad param; bounds follow the phone time zone — guard + fixed Douala offset, non-Douala TZ test.
  - `[medium]` `[patch]` E2.2 malformed % in deepLink crashes the tap — safe decode.
  - `[low]` `[patch]` E2.3 actionUrl ignored — used as fallback.
  - `[low]` `[patch]` E2.4 absolute URL / query links unmatched — origin and query stripped.
  - `[false]` `[reject]` E2.5 / B2.6 sale ids routed to /invoice/[id] — POS rows are stored with id = sale id (sale-mirror.ts), pending sales included, so /invoice/{saleId} opens the sale (played in P03 and P04-03).
  - `[medium]` `[patch]` E2.6 / B2.8 auto-closure notice when pos hidden or role cannot close; marked read before navigation — gated, navigate then mark.
  - `[low]` `[patch]` E2.7 lexicographic createdAt — Date.parse.
  - `[medium]` `[patch]` E2.8 / B2.11 non-owner sees upgrade pitch — "Demandez au propriétaire".
  - `[low]` `[patch]` E2.9 / V2.10 gate decides on plan fallback while modules load — combined loading.
  - `[medium]` `[patch]` E2.10 / E2.11 / B2.17 sale tab routes to a locked pos/invoicing; loading race; viewer empty Modules tab — tab rule extracted and tested.
  - `[medium]` `[patch]` E2.12 / B2.15 leaderboard tile for viewers/unshared members — gated.
  - `[low]` `[patch]` E2.13 rapid toggles before refetch — switch disabled until refreshed.
  - `[low]` `[patch]` E2.14 / E2.15 / B2.13 / V2.5 unread badge not decremented without list, not restored on error — fixed, pure count update tested.
  - `[low]` `[patch]` E2.16 / E2.17 / N2.6 keys not user-scoped, announcements without user — user id in keys, enabled guard.
  - `[low]` `[patch]` E2.18 employeeCount null — `?? 0`.
  - `[low]` `[patch]` E2.19 trend direction from server percent — from today−yesterday.
  - `[medium]` `[patch]` E2.20 push-token storage read can hang logout — raced with the timeout.
  - `[medium]` `[patch]` E2.21 / B2.19 / N2.2 reports refresh bypasses single-flight and leaves the home summary stale — requestSync + shared invalidation.
  - `[low]` `[patch]` E2.22 lock sheet stays after unlock — closed.
  - `[medium]` `[patch]` B2.1 suspended banner 3.3:1 — AA pair, contrast test extended.
  - `[medium]` `[patch]` B2.2 Bref dark primaryText on primaryFaint 1.6:1; soft backgrounds untested in dark — fixed, both modes tested, Keevo unchanged.
  - `[medium]` `[patch]` B2.3 read-only date shown as raw ISO — French date.
  - `[medium]` `[patch]` B2.4 read-only module without notice — banner in PlanGate.
  - `[medium]` `[patch]` B2.5 deep links bypass module state — routeModule + lock/list fallback.
  - `[low]` `[patch]` B2.7 low-stock card ignores inventory module — gated.
  - `[medium]` `[patch]` B2.9 / N2.1 home loads up to 500 notifications for the notice — page 0 / size 20 query.
  - `[low]` `[patch]` B2.10 switching a module off without confirmation — confirmation sheet.
  - `[low]` `[reject]` B2.12 announcements not dismissible — V1 listed announcements the same way (remote_announcement_datasource, no read state); a per-device dismiss state is new behaviour beyond parity.
  - `[low]` `[patch]` B2.14 storeStatus `in` — Object.hasOwn.
  - `[medium]` `[patch]` B2.16 / V2.1 / V2.2 / V2.3 module access, tiles/tabs and PlanGate decisions untested — pure functions extracted and tested; purchases tile mapped.
  - `[false]` `[reject]` B2.18 listener registered in a single slot — `setErrorResponseListener` adds to a Set (checked by the c2 edge reviewer).
  - `[medium]` `[patch]` V2.4 / V2.6 module-refusal dispatch and notification API contract untested — injected http client tests.
  - `[low]` `[reject]` V2.8 static scan for fill tokens used as text — would be a source-text test (does not count as verification); token pairs are tested and screenshots checked; same decision as P01.
  - `[low]` `[patch]` N2.3 ShopStatsRow two calls per shop — storeOverviews.
  - `[low]` `[patch]` N2.4 / N2.5 double find, manual date arithmetic — Map, addDays.
  - `[low]` `[reject]` I2.1 invoices tab not hidden when invoicing is off — the Ventes tab is the POS sales list a V1 company needs (P03); only the quotes/invoices views hide, as specified.
  - `[low]` `[reject]` I2.3 app-side access changes to tell the user — reported in the final summary (reports Pro gate removed because the server serves `reporting` free, CSV free, seller tabs per server rights); no code change.
  - `[low]` `[reject]` I2.2 / I2.4 V1-free-owner lock and real push / low-stock tap not played — phone campaign.
  - `[low]` `[patch]` I2.5 not every text use of fill tokens verified — remaining amber/orange/role text uses moved to text tokens (B4.9, B5.14); pairs tested.
  - `[medium]` `[patch]` I2.6 home "2 en stock bas" vs Stock "0 à racheter" — one rule (server lowStockCount: qty ≤ threshold incl. 0) for card and filter.
  - `[medium]` `[patch]` B3.1 inventory writes without common scope — scope per session.
  - `[low]` `[patch]` B3.2 / E3.11 report route drops storeId — passed.
  - `[medium]` `[patch]` B3.3 / E3.7 / E3.8 cancel shown for others' sessions, owner without store for 409 recovery — session read.
  - `[medium]` `[patch]` B3.4 / E3.6 quick-add recovery too broad — 409 PRODUCT_NAME_ALREADY_EXISTS only.
  - `[medium]` `[patch]` B3.5 / E3.12 / E3.13 / B3.19 / E3.14 / B3.20 / V3 other POS drafts lost after remount, refusal aborts the sale, double tap, price drift — drafts derived from cart lines, errors surfaced, guard, creation price kept.
  - `[medium]` `[patch]` B3.6 / E3.16 / E3.17 / E3.18 product create: entry failure rolls back a created product, opId reused after refusal, stock silently dropped without store, possible double stock — two steps, new opId, submit blocked, server semantics checked.
  - `[medium]` `[patch]` B3.7 / E3.19 promote: entry failure reverts to DRAFT; stock dropped without store — same treatment.
  - `[medium]` `[patch]` B3.8 / E3.23 / E3.24 deactivated categories vanish, no reactivation, duplicates vs inactive, system categories deactivatable — inactive section + Réactiver, all-category duplicate check, custom only.
  - `[low]` `[patch]` B3.9 rename without duplicate check — added.
  - `[medium]` `[patch]` B3.10 / E3.2 / E3.3 / V3.6 stock patch touches other stores' lists; adjust without store cache — targeted, pure + tested.
  - `[medium]` `[patch]` B3.11 / E3.20 / I3.5 offline product link → false "introuvable"; empty catalogue offline after login spins — 404 only; offline empty state, no endless spinner.
  - `[medium]` `[patch]` B3.12 / N3.1 / E3.1 all-shops search downloads every store's stock; memo deps — in-memory match + availability on open.
  - `[low]` `[patch]` B3.13 / B3.14 / B4.10 / E4.15 owner checks disagree (superadmin) — one rule.
  - `[medium]` `[patch]` B3.15 / E3.9 inline count double send, no pending/error state — guard + field state.
  - `[low]` `[patch]` B3.16 / E3.21 history defaults to 30 days — 'all' for a product.
  - `[low]` `[patch]` B3.17 no `to` bound — sent.
  - `[low]` `[patch]` B3.18 offline inventory start without message — listed + queued message.
  - `[false]` `[reject]` B3.21 productApi.update throws for isArchived without operationId — no caller passes isArchived without it (git grep before the change, checked by the c3 verification reviewer).
  - `[medium]` `[patch]` B3.22 / V3.1–V3.5 two-step writes, recovery paths, POS draft mapping, transfer payload untested — stubbed tests added.
  - `[medium]` `[patch]` E3.4 / E3.5 transfer/count ids regenerated per retry — fixed once.
  - `[medium]` `[patch]` E3.10 offline validation re-enables the button — pending incl. paused + message.
  - `[low]` `[patch]` E3.22 / N3.4 focused transfer only on page 1 — pages fetched until found.
  - `[low]` `[patch]` E3.25 duplicate header texts collide — mapping by index.
  - `[low]` `[patch]` N3.3 invalidation too broad / missing POS catalog / stock overview — targeted keys.
  - `[low]` `[reject]` N3.5 cancel 409 reads the 20-row list — bounded and rare (the reviewer judged it acceptable); a session endpoint is new server surface.
  - `[low]` `[patch]` N3.6 search normalisation per keystroke — memoised index.
  - `[low]` `[patch]` V3.7 transfer modal search accent-sensitive — normalizeSearch.
  - `[medium]` `[patch]` I3.3 seller draft at the POS without initial stock — V1 behaviour checked and replicated if the server accepts it (fix report records the outcome).
  - `[low]` `[reject]` I3.4 inventory cancel follows the server rule, not V1 "any role" — product rule: server rules stay; documented in the story.
  - `[low]` `[reject]` I3.1 / I3.2 draft validation, category rename, movements filter, offline create/archive/inventory not filmed — phone campaign.
  - `[medium]` `[patch]` B4.1 / E4.8 retry drops criteria — criteria remembered per job, warning otherwise.
  - `[medium]` `[patch]` B4.2 / E4.10 export sent with no datasets — disabled until catalog matches.
  - `[medium]` `[patch]` B4.3 / E4.1 hidden employee filter — actorId validated.
  - `[low]` `[patch]` B4.4 / E4.2 audit detail never refetched — seeded stale.
  - `[low]` `[patch]` B4.5 / E4.17 report detail trusts stale list data — initialDataUpdatedAt.
  - `[low]` `[patch]` B4.6 restore actions with trash icon — regex fixed, tested.
  - `[medium]` `[patch]` B4.7 "Voir la vente" opens an empty screen for unsynced sales — button only when the row exists locally, French notice otherwise.
  - `[medium]` `[patch]` B4.8 sort change hides the page — keepPreviousData.
  - `[medium]` `[patch]` B4.9 amber/orange margin text fails AA — text tokens.
  - `[medium]` `[patch]` B4.11 / E4.16 weekly trigger opens an arbitrary report — week's WEEKLY reports listed.
  - `[low]` `[patch]` B4.12 / E4.18 / E4.19 time picker cannot be cancelled, '' → 00:00 — cancel, close on chip, default 20:00, test.
  - `[low]` `[patch]` B4.13 / E4.13 duplicate leaderboard keys — sellerId ?? rank-index.
  - `[low]` `[patch]` B4.14 422 shown as "introuvable" — server message.
  - `[low]` `[patch]` B4.15 product profitability without period control — period chips.
  - `[medium]` `[patch]` B4.16 / E4.25 / I4.4 shop low stock excludes zero, count only — zero included, up to 5 names.
  - `[low]` `[patch]` B4.17 same text twice on the report card — once.
  - `[low]` `[patch]` B4.18 CSV dates in phone TZ, minus signs differ — Douala dates, one FCFA formatter.
  - `[low]` `[patch]` B4.19 offline share of a cached export → raw error — offline message.
  - `[medium]` `[patch]` B4.20 / V4.1 / V4.2 / V4.3 missing tests (icons, time choice, retry criteria, audit filters, label parity, CREATE_STORE type, local CSV mapping) — added; contract fixture vendored.
  - `[low]` `[patch]` E4.3 reset keeps the old custom range — reset.
  - `[low]` `[patch]` E4.4 empty-journal flash — loader.
  - `[low]` `[patch]` E4.5 scalar side dropped in changes — kept.
  - `[low]` `[patch]` E4.6 cut action codes → wrong filter — long code rejected.
  - `[low]` `[patch]` E4.7 exponent notation loses decimals — toLocaleString.
  - `[low]` `[patch]` E4.9 retry of a locked format → raw 403 — lock sheet / coerced format.
  - `[low]` `[patch]` E4.11 "Filtres appliqués" while dropped — shown only when sent.
  - `[low]` `[patch]` E4.12 "Relancé" over an immediate share — background only.
  - `[low]` `[patch]` E4.14 refetch error hides cached rows — notice only without data.
  - `[medium]` `[patch]` E4.20 null marginPercent crashes — null-safe.
  - `[low]` `[patch]` E4.21 detail without productId — not-found text.
  - `[low]` `[patch]` E4.22 null report date → Invalid Date — guarded.
  - `[low]` `[patch]` E4.23 deactivated members in filters — filtered.
  - `[medium]` `[patch]` E4.24 null expense date crashes offline CSV — null-safe.
  - `[low]` `[patch]` V4 other CSV status labels plural — singular keys.
  - `[medium]` `[patch]` N4.1 profitability list unbounded, not virtualised — FlatList + 100 first.
  - `[medium]` `[patch]` N4.2 local export loads all invoices — Q.where type sale.
  - `[low]` `[patch]` N4.3 download reads the list — GET /exports/{id}.
  - `[low]` `[patch]` N4.4 flatMap per render — memo/select.
  - `[low]` `[patch]` N4.5 audit page paging — API cursor.
  - `[low]` `[patch]` N4.6 users loaded for non-owner — owner only.
  - `[low]` `[reject]` I4.1 report history route files to confirm — `app/reports/history*` exist and were played in the P04 clip index; no defect claimed.
  - `[false]` `[reject]` I4.2 PDF without template choice — the server takes the template from the dataset (`PdfTemplate.java`), so choosing a template is choosing its dataset; the screen shows the template label and allows PDF for exactly one templated dataset.
  - `[medium]` `[patch]` I4.5 export prefilled only from Audit — Ventes and Rapports buttons added (Stock already has one).
  - `[low]` `[reject]` I4.6 WhatsApp resend and leaderboard not played — phone campaign (resend on the emulator only).
  - `[medium]` `[patch]` B5.1 / E5.1 / E5.2 / B5.13 archive toasts lost; double tap — toasts in hooks; guard.
  - `[medium]` `[patch]` E5.3 screens close on the J7 lock as if done — submitOrQueue returns a boolean, back only when true.
  - `[low]` `[patch]` B5.2 seller may archive a customer — server rule checked; action hidden if the server refuses sellers (fix report records it).
  - `[medium]` `[patch]` B5.3 / N5.1 archived view loads all clients — limit + cursor.
  - `[medium]` `[patch]` B5.5 / N5.2 / E5.20 refused edit triggers a full sync — single GET /clients/{id}, server-wins marker offline.
  - `[medium]` `[patch]` B5.6 / E5.6 clearing a phone silently kept — French error.
  - `[low]` `[patch]` B5.7 / N5.6 duplicate check per keystroke, raw key — digits key + debounce.
  - `[low]` `[patch]` B5.8 contradictory offline messages — one message.
  - `[medium]` `[patch]` B5.9 / E5.14 subscription SUSPENDED without banner — 'suspended'.
  - `[low]` `[patch]` B5.10 / N5.5 / E5.17 suspension 403 burst, no unsubscribe — throttled, unsubscribe, tested.
  - `[medium]` `[patch]` B5.11 / E5.15 / V5 other deletion confirmation rejects valid owner input — national numbers compared both ways.
  - `[medium]` `[patch]` B5.12 / E5.19 restoring a supplier breaks one-supplier-per-product — conflicting links dropped with a message.
  - `[low]` `[patch]` B5.14 "Lecteur" role colour fails contrast — text token.
  - `[low]` `[patch]` B5.15 / E5.13 gauges: unlimited shown full red, no near-full, 0/0 red — fixed, tested.
  - `[low]` `[patch]` B5.16 offline feedback without thanks — queued message.
  - `[low]` `[patch]` B5.17 archived search not phoneDigits — fixed.
  - `[medium]` `[patch]` B5.18 / V5.1 / V5.3 / V5.4 / V5.5 / V5.6 customer writes, clause, payload builders, supplier selector, suspension listener untested — tests added (WatermelonDB Q matcher in node).
  - `[low]` `[patch]` V5.2 sync test misnamed — renamed.
  - `[medium]` `[patch]` E5.4 refused unarchive deletes a pre-existing row — re-archived.
  - `[low]` `[patch]` E5.5 feedback error shown twice — one handler.
  - `[low]` `[patch]` E5.7 duplicate lookup for a company-wide customer uses the route shop — company-wide lookup.
  - `[low]` `[reject]` E5.8 archived view empty when the server omits `archived` — the server DTO always carries it (ClientResponseDto); guarding an impossible response adds a branch.
  - `[medium]` `[patch]` E5.9 useCustomer without shopId opens any customer — strict when falsy.
  - `[low]` `[patch]` E5.10 / N5.4 count without shop counts company-wide; counts load rows — skipped; observeCount.
  - `[medium]` `[patch]` E5.11 supplier edit before load sends productIds [] — submit blocked until loaded.
  - `[low]` `[patch]` E5.12 partial supplier update failure shows a generic error — partial message, PATCH retried.
  - `[medium]` `[patch]` E5.16 SUPPRIMER accepted before the user loads — confirm disabled until loaded.
  - `[low]` `[reject]` E5.18 archive sent as ARCHIVE_CLIENT instead of REST DELETE — both archive on the server; the sync op is idempotent and queueable offline, which the intent asks for.
  - `[medium]` `[patch]` N5.3 customers.shop_id not indexed (Q.or scans) — index (v22, N1.1 group).
  - `[low]` `[reject]` I5.1 Redmi and "videos for each" — user instruction for this run: quick emulator pass per part, full device proof in the phone campaign (scenarios listed).
  - `[false]` `[reject]` I5.2 weekly "preview" is a trigger — V1's weekly report "aperçu" called the same `/reports/trigger-weekly` (lot A §10 row 160); parity kept.
  - `[low]` `[reject]` I5.3 duplicate phone check online only — the check is a server query; offline creates still dedupe server-side (DUPLICATE_PHONE warning on sync).
  - `[low]` `[reject]` I5.4 archived customers need the network — archived rows are not mirrored locally by design (lists stay light); a clear offline message is shown (product rule 2).
  - `[low]` `[reject]` I5.5 supplier product links by REST — idempotent target-set PATCH, replay-safe; no sync op exists for links.
  - `[low]` `[patch]` I5.6 feedback origin only from Aide — every entry point passes its route.
  - `[low]` `[reject]` I5.7 V1 null-store customer only unit-tested — phone campaign (two shops, V1 customer).

## Design Notes

Patterns. **Transactional outbox** on the device: one durable table is the single source of pending writes (idempotency key = `operationId`, sent by `/sync/push` when an op exists), a serial runner with exponential backoff, and a dead-letter state ("blocked") the user can retry, export or discard — replaces the 24 h persisted mutation cache as the durable store while keeping react-query for in-session pause/UI. **Pure policy + thin IO** everywhere (deep-link router, module lock reason, audit presenter, outbox policy, customer mapping, series gap fill, contrast) so the matrix is unit-tested without RN. **Read-model mirror** (P03) now fed by the keyset delta (cursor stored per user) instead of offset paging; **shared subscription** (one WatermelonDB observer, module-level store) for local invoices. **Strategy table** for notifications (type/link → route). Backend: ports and adapters, additive params.

Costs. Outbox: one insert/delete per write, runner O(pending) serial, no polling while offline (triggered by connectivity events and start). Modules: one cached GET, invalidated only on toggle / module 403. Notifications: list paged (existing), unread count one GET per focus at most every 30 s (staleTime). Home: one `/dashboard/summary` (owner) cached 60 s; store detail reuses it (no per-store call). Audit/exports/movements/history/transfers: server paging (keyset for audit, page for others), infinite scroll, no full reload on focus. Leaderboard/profitability: one call per filter change. Sales mirror: `/sync/pull?entities=sales` pages of ≤ 1000 by keyset, one batch write per page (3 `IN` lookups, no per-row query). Movements endpoint: one paged SQL with joins on indexed `(store_id, occurred_at)`. Customers sync: unchanged per-shop calls (bounded by shops), shop id from the DTO. Exports refresh: interval only while a job is pending.

Questions for the product owner (write them in the story file, do not decide in code):
1. Part P04 — Free V1 owners land on FREE (`BrefMonetisationPlanner`). V1 gave every owner daily reports, CSV exports and stock alerts. The server keeps `reporting` and CSV free (the app now shows them), but stock/owner alerts, report settings (PRO), weekly/advanced reports, leaderboard (TEAM), XLSX/PDF exports (PRO), expenses/finance (PRO) are paid: keep, or grant to migrated V1 tenants? The app explains each lock.
2. Part P10 — darkening Bref text colours changes the Bref look (yellow text becomes dark gold, greens/oranges darker). Applied per the interim AC (AA, Keevo unchanged, screenshots before/after): confirm with the Bref owner.

Build: `cd android && ./gradlew assembleRelease -PreactNativeArchitectures=x86_64,arm64-v8a` (no relocate-build.gradle; `org.gradle.jvmargs` as in `android/gradle.properties`; if memory is short stop other Gradle daemons; keep large outputs under `/var/tmp/keevo-e2e`). Device: emulator-5554 only, tools `_bmad-output/test-artifacts/e2e-rn-2026-11-23/tools/` (`k.py emu on/off`, `kdrive.py`, `takes.py`, proxy on 8888). Tests during development stay quick (user rule): `pnpm test`, tsc, lint, one filmed main scenario per part; the big campaign runs later on the phone.

## Verification

**Commands:**
- `cd keevo/backend && MAVEN_OPTS=-Xmx1g mvn -q test -Dtest='<each new/changed test class>' -DforkCount=1 -DargLine=-Xmx1536m` (one class at a time) -- expected: green.
- `cd /var/tmp/keevo-e2e/bref-parite && pnpm test` -- expected: all pass (53 before + new).
- `pnpm exec tsc --noEmit` -- expected: no error in changed files (42 pre-existing); `pnpm lint` -- no new problem (baseline 5).

**Manual checks (if no CLI):**
- Release APK on emulator-5554, backend restarted with messaging off (log "noop"), one filmed scenario per part (`videos/P04-01…07-*.mp4`, index `videos/P04.md`), DB effects checked in `keevo_e2e`, screenshots read; fixtures restored.

## Auto Run Result

**Summary.** One story for all remaining Keevo V1 parity (former P04–P10), in internal parts: backend Part 0, durable
outbox (P09a), modules and plans (P04), notifications (P05), catalogue / stock / inventory / transfers (P06), reporting /
exports / audit (P07), customers / suppliers / admin (P08), offline screens and sales mirror (P09b), Bref contrast (P10).
Review done (5 layers × 5 chunks), fixes applied, quick emulator replay of the review build, status `done`. The two
product questions are in « Questions for the product owner »; the phone campaign list is « Phone campaign scenarios ».

**Commits.**
- Backend `refonte/modulaire` (pushed origin + origin2, develop fast-forward): `bc8eeddf` (archived products, stock
  movements journal, notification delete, partial pull), `ea7b84f1` (review: unknown entities 400, partial pull without
  reseed, journal keyset cursor + actorName + deleted products, V4 no-op, archived list cap, sales delta key test),
  `dd195110` (`GET /stores/directory` for members).
- App AI/bref `feat/parite-keevo-v1` (pushed origin): implementation `e8dc259` … `a1d94f4` (36 commits, see the previous
  run notes in git log); review `0d838d6` (outbox/sync/local DB), `6c5f53d` (modules/notifications/home/contrast),
  `62e6079` (catalogue/stock/inventory/transfers), `59b753a` (exports/audit/reports), `d224c36` (customers/admin),
  `708b5a2` (tests + i18n), `603991f` (seller login crash on the « + » tab, found on the emulator), `bda95e7` (« À
  racheter » counted like the server).

**Files changed (main).** Backend: `catalog/product/.../ProductController` (+archived), `inventory/stock/.../
StockMovementJournalController` + `JdbcStockMovementJournal`, `messaging/notification/.../NotificationController`
(+DELETE), `sync/sync/.../SyncController` + `SyncPushService` (entities filter), `store/store/.../StoreController`
(+directory), tests. App: `lib/outbox/*` (durable outbox, policy, runner), `lib/sdk/*` (pushOperations, J7 lock),
`lib/database/*` (schema v22, outbox table, sales pull by keyset, customer sync plan), `features/sync/*` (blocked
operations, conflicts, devices, history), `features/dashboard/*` (Mes modules, lock sheet, tile/tab rules, owner home),
`features/notification/*` (deep links, unread count, announcements, delete), `features/product|inventory|transfer|pos/*`
(seller access, archived, drafts, categories, SKU, movements, availability, transfers, CSV mapping, inventory),
`features/insights|governance|shop/*` (report history, leaderboard, profitability detail, exports, audit, store detail),
`features/customer|supplier|user|help|profile/*`, `lib/account-status/*` (banners, deletion confirmation, suspension),
`constants/theme-tokens.ts` (Bref AA text tokens, Keevo unchanged), fr/en keys, 40+ `scripts/*.test.mjs`.

**Review findings.** 311 reviewer findings grouped in 201 rows (high 6, medium 81, low 105, false 9): every high and
medium patched; 105 low mostly patched; rejected with reasons in the triage log (online-only owner sale actions, REST
« at least once », device count list, redundant outbox indexes, announcement dismiss, static colour scan, cancel-409
list read, ARCHIVE_CLIENT vs DELETE, server-only duplicate check, archived customers online-only, supplier links PATCH,
device-only proofs moved to the phone campaign). No item deferred (frontmatter `deferred` empty, deferred-work.md
untouched).

**Follow-up review recommendation: true.** 6 high and 81 medium rows patched by five parallel fix agents; unverified
risk: the reworked outbox runner (dependsOn hold, batching, replays started only by the runner) is unit-tested and
played once on the emulator (3 writes in order, once), but concurrency with a live paused write on the same record
(react-query still resumes it on reconnect) and the account-switch keep path were not exercised on a device.

**Verification.**
- Backend, one class at a time: StockMovementJournalControllerTest 7, JdbcStockMovementJournalPostgresTest 5,
  SyncPullEntitiesFilterTest 5, SyncControllerPullGateTest 17, ProductControllerTest 21, SaleDeltaProviderTest 8,
  FlywayModuleMigrationsTest 8, FoundationMigrationsPostgresIntegrationTest 12, KeevoArchitectureRulesTest 5,
  StoreControllerTest 21 (plus the first run's classes). Local backend restarted with messaging noop.
- App on `bda95e7`: `pnpm test` 387/387; `tsc` 42 errors (baseline, none in changed files); `pnpm lint` 5 problems
  (baseline).
- Emulator (release APK `708b5a2` then `603991f`): clips P04-09 … P04-15 OK (offline outbox 3 writes in order once,
  categories, customers, exports/audit/movements author, seller login + offline closure + blocked operation, seller
  transfer + POS draft with stock → sale à valider, owner validates the draft and receives the transfer); P04-10 KO on
  the « à racheter » count, fixed afterwards in `bda95e7` (unit-tested, not re-filmed: phone campaign item 11).
  Migration 21 → 22 ran on upgrade. Fixtures: invoicing `activated = false`, Awa without username / `Vendeur2024`,
  paul.vendeur untouched.

**Residual risks.**
- A live write paused offline is resumed by react-query on reconnect and can pass an older queued replay of the same
  record; a screen's own error toast can still show for a write the outbox will retry.
- REST-only writes (threshold, inventory cancel, quick-add, transfer receive, supplier product links) stay « at least
  once ».
- Not replayed after the review (phone campaign): real push taps, module outside the plan (tenant on a Business trial),
  leaderboard shared to employees, suspended/expired banners, deletion confirmation, J5/J6/J7, conflicts, devices,
  V1 null-store customers across two shops, CSV mapping, report resend.
- Seen on the emulator, minor, not fixed: no audit row for UPDATE_CLIENT through sync (server), « 0 ventes
  aujourd'hui » plural, « Marge faible 0.0 % » for a product without buy price, seller offline right after login has no
  cached sales (P03 note).
- SQLCipher not feasible in this Expo/WatermelonDB setup (documented in `lib/database/index.ts`).
- Bref text colours darkened (question 2).
