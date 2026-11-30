---
title: 'P05 — Corrections campagne telephone (phone campaign defects K01 to K30)'
type: 'bugfix'
created: '2026-11-29'
status: 'done'
baseline_revision: 'c94363e9f778b0c5b09b2314078142d40bb1d83b'
previous_baseline_revision: 'bda95e7ca008f8681842e0df9f7503f0915a30dd'
backend_baseline_revision: '144fa55806f4e3fea408986949f9c025398d2864'
review_loop_iteration: 0
followup_review_recommended: true
context:
  - '{project-root}/_bmad-output/planning-artifacts/parite-keevo-v1-bref/SPEC.md'
  - '{project-root}/_bmad-output/test-artifacts/parite-v1-bref-2026-11-28/videos/CAMPAGNE.md'
  - '{project-root}/_bmad-output/planning-artifacts/parite-keevo-v1-bref/stories/P04-remaining-keevo-v1-parity-in-one-story.md'
warnings: ['multiple-goals', 'oversized']
deferred: []
---

<intent-contract>

## Intent

**Problem:** The 2026-11-29 phone campaign (CAMPAGNE.md, 27 scenarios, 36 % fully OK) found 30 defects K01–K30 in the RN app (AI/bref `feat/parite-keevo-v1` `bda95e7`) and the backend. Two are blockers: a POS sale made while the company is suspended is shown "enregistrée" and silently lost (K25), and a seller never sees the shared leaderboard (K22). The others are wrong figures (K04, K05, K07–K09, K17, K18, K23), stale states (K02, K03, K28), lost or unreadable messages (K12, K14), data-path errors (K10, K15, K16, K27) and French/labelling issues.

**Approach:** One story, one acceptance criterion per K id. App fixes in AI/bref with pure, unit-tested helpers; additive backend fixes (V1 2.0.1 compatible) where the server is the cause (K10, K12, K18, K19, K20, K23, K07 home count, K11 profitability). Then replay every K scenario on the Redmi (emulator for sharing and multi-device), filmed, until 100 % OK.

## Boundaries & Constraints

**Always:**
- App code in `/var/tmp/keevo-e2e/bref-parite` (branch `feat/parite-keevo-v1`); French commits with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`; push only `feat/parite-keevo-v1` to `origin`.
- Backend `keevo/backend` on `refonte/modulaire`: additive only (new optional fields/params, no field removed or renamed, existing codes kept), tests one class/package at a time; each commit pushed to `origin` and `origin2`, branch and `develop` (fast-forward).
- SPEC.md product rules: French labels (fr + en keys), FCFA, no technical data on screen, French number format (`66,7 %`, spaces as thousands separator), offline-first (queued or refused in French), roles as mapped, server is the authority.
- A write the screen has already announced is never dropped on refusal: it goes to "Opérations bloquées".
- FUS-NFR11: no request per row, cache with invalidation, at most one extra read per account-state refresh.
- Fixtures restored at the end: `invoicing` owner-disabled; Awa without username, same password; `paul.vendeur` deactivated with his original hash; tenant ACTIVE; subscription ACTIVE until 23/12; leaderboard not shared.

**Never:**
- No change to plan entitlements, module or role rules, the auto-closure catch-up rule (decision D1, spec-v1s-13-11) or the `KEV-XXXXXX` reference format (server rule; the V1 free-reference gap is a product question, recorded below).
- No real SMS/WhatsApp/e-mail/push; no share sheet, WhatsApp, wa.me or dialer on the Redmi; no airplane mode; no deploy; no other AI/bref branch; no `.env*` or secret committed; no access to Bref prod or tenant `kv_11b5zm`.

## I/O & Edge-Case Matrix

| Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----------|--------------|---------------------------|----------------|
| Suspended, known | profile `tenantStatus=SUSPENDED` (or recent 403 ACCOUNT_SUSPENDED) | POS "Valider" refused up front, French message, cart kept; forms refused the same way | nothing queued |
| Suspended, unknown | stale profile says ACTIVE; server answers 403 ACCOUNT_SUSPENDED | write kept as blocked "en attente du compte" with French reason; visible in Opérations bloquées | re-sent automatically once the profile says ACTIVE |
| Live refusal, optimistic kind | create-sale / cancel / payments / archive… refused 4xx | blocked, never discarded | user retries or discards (double confirmation) |
| Live refusal, form waits | create-customer, stock entry… refused 4xx | form shows the server message; nothing kept (unchanged) | — |
| Network back during an offline-started sync | forced sync while one is in flight | one more full sync right after; freshness banner cleared | — |

</intent-contract>

## Code Map

App (paths under `/var/tmp/keevo-e2e/bref-parite`):
- `lib/outbox/outbox-policy.ts` -- `classifyResult` (~370), `describeFailure`, `failureTransition` (~423): drop vs block; add error `code`, `hold`, `SCREEN_WAITS_FOR_ANSWER`, `heldEntryIds`.
- `lib/outbox/outbox.ts` -- `onMutationError` (~530: `drop` → `settle('discarded')`), `retryEntries` (~923), snapshot counts; add `heldFor`, `retryHeldEntries`.
- `lib/database/{schema,migrations}.ts`, `lib/database/models/outbox.model.ts` -- outbox table v22 → v23 `held_for`.
- `lib/account-status/*` -- `accountBanner`, suspension store (`getSeenAt`); new `account-watch.ts` (up-front refusal, auto retry, account-state refresh), `account-hold.ts` (pure).
- `lib/sdk/offline-queue.ts` `submitOrQueueChecked` (J7 check site), `features/pos/screens/pos-screen.tsx` `confirm()` (~265), invoice toggle (~589, ~669).
- `features/dashboard/hooks/use-module-items.ts:51` (K22 cache-only read) ; `features/insights/hooks/use-tenant-prefs.ts` (`GET /tenant/preferences`, callable by a seller — verified with Awa's token: 200 with `leaderboardVisibleToEmployees`).
- `lib/database/sync.ts` `requestSync` (~983, K02) ; `components/sync/freshness-notice.tsx` (K28 two clocks) ; `app/_layout.tsx` persister `onSuccess` (~343), FlashMessage mount (~437) ; `lib/sdk/query-client.ts` (no `focusManager`, K28).
- 44 `<FlashMessage position="top" />` mounts: react-native-flash-message pads 6 px outside Expo Go and app is edge-to-edge (`app.json:30`) → banner under the status bar (K12, K14; the POS limit toast `pos.stockLimit` exists at `pos-screen.tsx:162-181`).
- `features/governance/screens/day-closure-screen.tsx` (K01 params, K23 `justClosed` kept; server read owner-only) ; `features/dashboard/screens/dashboard-screen.tsx:326` (K01 card).
- `features/invoice/hooks/use-infinite-invoices.ts:29` (K04 UTC bound sliced) ; `invoices-screen.tsx:86,313,522` (K05, K06) ; `invoice-status-badge.tsx:22`, `invoice-card.tsx:18` (K06).
- `lib/database/sale-mirror.ts` `pendingSaleIds` (~452, blocked rows frozen, K17) ; `lib/database/report-aggregations.ts:72` (walk-in counted as a client, K17).
- `lib/i18n/locales/{fr,en}/common.json` `transfer.receiveBody` (K13).
- `features/shop/screens/shop-detail-screen.tsx:94` (K07) ; `features/product/screens/stock-screen.tsx:146,381,405` (K08) ; `product-list-screen.tsx:52` + `use-store-levels.ts:128` (K09 legacy `stockQuantity`) ; `product-detail-screen.tsx:558-608` PromoteSheet (K10) ; `features/product/utils/margin.ts:30` + 7 `toFixed` sites (K11) ; `catalog-rules.ts:208` `skuRefusalText` (K12) ; `use-product-catalog.ts:158` (K15) ; `utils/stock-cache.ts` `planStockPatch` (K16) ; `hooks/use-local-data.ts:55`, `features/shop/hooks/use-shops.ts`, `sync.ts:705` customers loop (K27).
- `features/governance/utils/audit-presenter.ts:298` (K19) ; `features/user/api/subscription.mapper.ts`, `current-plan-screen.tsx` (K20) ; `notification.ts:31` `!Device.isDevice` (K21) ; `components/ui/app-otp-input.tsx` (K24) ; `components/ui/app-dialog.tsx` (K26) ; `pos-screen.tsx:596-632`, `dashboard-screen.tsx:283-308` fixed heights (K29) ; `features/authentication/api/auth.api.ts:48,77`, `lib/sdk/api/api.interceptor.ts:88` (K30: backend already stores `deviceLabel` on select-tenant/refresh/create-company).

Backend (paths under `keevo/backend/src/main/java/com/keevo`):
- `commerce/sale/application/service/ValidateSaleService.java:111-138` (K10b: no movement without a stock level) ; `SaleValidationCascadeService.java:94,121` (partial stock throws) ; `ProductSyncHandler.java:141` PROMOTE_PRODUCT ; `ProductResponseDto` (K10a: no draft store).
- `catalog/product/...UpdateProductUseCase.java:199-210`, `CreateProductUseCase.java:227`, `Product.java:115`, DTO `@Size` messages, `ErrorMessages.java:279` (K12: duplicate masked as "Données invalides", `KEVZZTEST1` → `IllegalArgumentException` → 500).
- `commerce/api/ClosureWindow.java:94`, `DayClosureResponseDto`, `DailyReportFormatter.java:36`, `AbstractReportGenerator.java:122-127`, `MultiStoreSummaryService.java:110` (K18) ; `DayClosureController.java:118` (K23 owner-only GET).
- `shared/infrastructure/web/AuditEventListener.java:133,789` (K19) ; `GetSubscriptionService.java:92`, `SubscriptionResponse.java` (K20) ; `reporting/dashboard/application/service/DashboardService.java:179` (K07) ; `JdbcProfitabilityRepository.java:230` (K11).

## Tasks & Acceptance

**Execution:**
- `lib/outbox/*`, `lib/database/*` (v23), `lib/account-status/*`, `lib/sdk/offline-queue.ts`, `features/pos/screens/pos-screen.tsx`, `app/_layout.tsx` -- K25: hold + block-instead-of-drop + up-front refusal + auto retry -- no write lost.
- `features/dashboard/hooks/use-module-items.ts`, `features/insights/hooks/use-tenant-prefs.ts` -- K22 real query for non-owner roles (staleTime 60 s).
- `components/ui/app-flash-message.tsx` + every mount -- safe-area top, 3.5 s -- K12/K14 readable.
- `lib/sync-trigger.ts`, `lib/database/sync.ts`, `lib/sdk/query-client.ts` (focusManager), `lib/account-status/account-watch.ts` (`refreshAccountState` at restore + reconnect), `use-my-subscription.ts` (15 min), `freshness-notice.tsx`, `settings-screen.tsx` (sale mode only with invoicing) -- K02, K03, K28.
- Sales/closure/report files listed in the Code Map -- K01, K04, K05, K06, K13, K17, K23.
- Catalogue/stock files -- K07, K08, K09, K10 (sheet always names the store; default = draft's pending-sale store from the API), K11 (`lib/format-number.ts`), K15, K16, K27.
- Misc -- K19, K20, K24, K26, K29, K30; K21 log line `[PushNotif] skip` + bench note.
- Backend -- K10a/b, K12, K18, K19, K20, K23, K07, K11 as in the Code Map, with tests per class; Mobile section below.
- `scripts/*.test.mjs` -- unit tests for every pure helper added (outbox outcome matrix included).

**Acceptance Criteria (one per K id):**
- K01: Given an automatic closure notice on Home, when the owner taps it, then Day closure opens on the closed day and store with its figures.
- K02: Given the app restarted offline, when the network returns, then a full sync runs within seconds and the "jamais" banner disappears without tapping "Actualiser".
- K03: Given an app updated over an older version, when it starts online, then Profile shows phone, "Actif depuis" and "Dernière connexion" without pull-to-refresh.
- K04: Given Sales › Période « Aujourd'hui », when applied, then only today's (Africa/Douala) sales are listed.
- K05: Given the Sales header, when any period/filter is shown, then the count and the total describe the same rows.
- K06: Given a POS sale card, then the badge is singular ("Payée", "Annulée", "À valider"), a walk-in customer has no "CD" initials, and a tenant without invoicing gets no "Partiel"/"En retard" filter and "À valider" in the filter.
- K07: Given Home, Stock and a store page, then "à racheter" uses the same rule (active stores, product lines with a stock level, drafts excluded) and the figures agree.
- K08: Given the Stock page, then the value tile and shop cards use one stated basis, and a product without its own threshold shows the default threshold, not "Pas de seuil d'alerte".
- K09: Given Products › Toutes les boutiques, then a product without any stock line shows 0 / Rupture, never the legacy 12.
- K10: Given a draft sold in store S pending validation, when the owner validates the draft with stock, then the sheet names the target store (default S) and the stock goes to S; when a pending sale is validated, then every line gets its SALE movement even without a prior stock level; no UUID shown in movement notes.
- K11: Given margins and profitability, then numbers read `66,7 %`, a product without buy price says "Prix d'achat non renseigné", and lines without buy price are flagged, not counted at 100 %.
- K12: Given a duplicate reference, then the message names the product using it; a malformed reference gets a 4xx French "La référence doit respecter le format KEV-XXXXXX" (never 500, never "SKU"); error banners are fully below the status bar.
- K13: Given a transfer of quantity 1, then the reception text is singular.
- K14: Given a product at its stock limit, when tapped again at the POS, then "Stock insuffisant…" is visible.
- K15: Given a product just created without reference, then its detail shows the server-generated reference.
- K16: Given an offline stock entry, then the product page and per-store stock show the new quantity at once.
- K17: Given a past day with a sale cancelled later, then Reports by day excludes it; walk-in sales are not counted as a client.
- K18: Given an automatic closure that caught up several days, then the closure and its report state the real period; a report not actually sent (app only / no WhatsApp) is not shown "Envoyé" with 0 attempts.
- K19: Given a POS sale in the audit log, then the object reads like "Vente de 4 500 FCFA", not "Vente · Vente".
- K20: Given a trial subscription, then the plan screen says "Essai … jusqu'au …" with no "Mensuel/Actif" price rows and shows its start date.
- K21: Given the emulator, then the push-token skip is explained (bench: `Device.isDevice` false) with logcat evidence; real devices unchanged.
- K22: Given the owner shares the leaderboard, when the seller opens Modules (or comes back to it after a minute / to the foreground), then the "Classement" tile appears; unshared → hidden.
- K23: Given a seller closes the day offline, when the closure is sent, then the screen shows the server's figures (sales count, total, cash).
- K24: Given the OTP field, then TalkBack labels are French.
- K25: Given a suspended company, when a POS sale is attempted, then it is refused up front in French, or (status not yet known) kept in "Opérations bloquées" and re-sent automatically after reactivation; never "Vente enregistrée" then lost.
- K26: Given the delete-account dialog with the keyboard open, then both buttons stay visible and "back" closes the keyboard first.
- K27: Given a deactivated store, then it is not offered in stock entry, product stock, exports or restock, and the customer sync no longer fails on it.
- K28: Given the app restarted offline after states changed, then the invoice toggle and "forfait terminé" banner follow the last known state, refreshed at the next connection or foreground; the header has no contradictory sync messages.
- K29: Given the system font scale changed while the app is open, then texts are not clipped.
- K30: Given Connected devices, then each session shows its device model.

## Questions for the product owner

1. V1 accepted a free 20-character reference; the server (also for V1 2.0.1) only accepts `KEV-XXXXXX`. Keep the format, or accept free references again?
2. Automatic closure catches up unclosed days (decision D1): keep (now shown with its real period) or bound to one business day?

## Spec Change Log

### 2026-11-30 — Reopened for the item routed from P08 (empty « Stock : » count on the Redmi)
- Trigger: « Deferred items routed 2026-11-29 » below (P08 device pass, DEV1). mp05 was set back to in-progress; this pass closes that single item. Baseline moved to `c94363e` (app); the K01–K30 work is unchanged.
- Root cause (reproduced 2026-11-30 on the Redmi `JRPJDYVK69GYY9KZ`, then on emulator-5554 set to the Redmi display: `wm size 720x1600`, `wm density 320`, `font_scale 0.81`): the data is right. The accessibility text of the row is « Stock : 177 », the server says 177, and the pill is wide enough for « Stock : 177 », but Android draws « 177 » on a second line that the one-line-high pill clips. `features/product/components/stock-badge.tsx` renders its label in a hand-made pill `Text` with `lineHeight: 14` and no `numberOfLines`; with font scale 0.81 at density 2 the measured one-line width and the drawn layout disagree, so the label wraps at the space after « : ». Width-dependent: seen on « Stock : 177 », not on « Stock : 12 ». The cache theory (`patchCatalogCaches` writing `stockQuantity: undefined`) is ruled out: i18next would also leave the accessibility text empty.
- Diagnostic build (not committed): same label in six variants on the emulator. Wrong: current (clipped), `textBreakStrategy="simple"` and `"balanced"` (wrap onto two lines). Right: `numberOfLines={1}`, no-break spaces, no `lineHeight`.
- Amended (code only, no change to the intent contract):
  - `features/product/components/stock-badge.tsx` -- render every state through the kit `StatusPill` (`@/components/ds`). It is already one line (`numberOfLines={1}`), radius 6, 7/2, Outfit_600 11, lineHeight 14. Pass the current colours explicitly as `bg` / `fg` (out: `colors.error + '1F'` / `colors.errorText`; low: `colors.warningSoft` / `colors.onWarningSoft`; untracked and quantity: `colors.surfaceVariant` / `colors.textSecondary`). The pill never wraps or clips, there is one pill implementation, and the colours stay the same (P06 snapshot stays green).
  - Pure label rule `stockBadgeLabelKey` / `stockBadgeView(product)` (new, e.g. `features/product/utils/stock-badge-view.ts`): state → i18n key + count + colour role, used by `StockBadge`. Unit test (`scripts/stock-badge.test.mjs`, same harness as the other `scripts/*.test.mjs`): 177 / 12 / 0 / negative / low (threshold 0 → 5, custom threshold) / untracked give the right key, the count passed and the role; the count is never `undefined` for a tracked product.
  - Guard (extend `scripts/design-guard.test.mjs`): `StockBadge` has no raw `<Text` and uses `StatusPill`; `StatusPill` and `TagPill` keep `numberOfLines={1}` on their label.
  - Same-pattern check: scan the files changed since `00daac2` under `features/**` and `components/**` for hand-made one-line pills (a `<Text` with `lineHeight` inside a `View` with `alignSelf: 'flex-start'` + `borderRadius`, no `numberOfLines`). Move each one to `StatusPill` / `TagPill`, or add `numberOfLines={1}` where a kit pill does not fit. List them in this log.
- Acceptance (this pass):
  - Given the Redmi (font 0.81, density 2) or emulator-5554 at the Redmi display, when the product list « Toutes les boutiques » and a single store are opened, then every stock pill shows its full number (« Stock : 177 » for Huile Mayor 1L). Those numbers equal the database sums over active stores for several products, and the store rows for at least two stores.
  - Given `pnpm test`, then the new stock-badge test, the design guard and the P06 contrast snapshot pass. `pnpm exec tsc --noEmit` stays at 42 errors and `pnpm lint` at 5 problems.
- KEEP: data path untouched (`withStockTotals`, `stockTotalsByProduct`, `planStockPatch`, `inStore`); it was correct.
- Done (app `b949802`, pushed; `versionCode 9`):
  - `StockBadge` → `StatusPill` with the same colours; `features/product/utils/stock-badge-view.ts` (`stockBadgeView` on the same `stockStateOf` rule as the catalogue chips, count passed as is; `stockBadgeLabel(view, t)` builds the label); `scripts/stock-badge.test.mjs` (6 tests, label checked with a fake `t`); design guard +2 tests (StockBadge and MarginBadge on `StatusPill`; kit pills one line).
  - Same-pattern scan (files changed since `00daac2`): 2 hand-made one-line pills found — `features/product/components/margin-badge.tsx` (→ `StatusPill`, colours passed as `bg` / `fg`; padding 8 → 7 of the kit) and `features/pos/screens/pos-screen.tsx` `StockTag` (font 10 / line height 13, kit pill does not fit → `numberOfLines={1}` on its three labels). Other hits were not one-line pills (auth back buttons `rounded-xl self-start` = `AppButton`, customer archive toggle already annotated `bref-design`, marketing chat bubble).
  - Checks: `pnpm test` 511/511; `tsc` 42 errors, `pnpm lint` 5 problems (baseline, none in changed files).
  - Device: Redmi « Toutes les boutiques » Huile Mayor 1L « Stock : 177 » in full (clip P05-27); emulator at the Redmi display (P05-28): all stores Huile 177; Ma Boutique Huile 178, Riz 211; Boutique Akwa Riz 30, Huile −1 → « Rupture », Bissap 12 — each equal to the database sum over active stores (`stock_levels` × `stores.is_active`). Index `videos/P05.md` (« 30/11 »).

### 2026-11-29 — Device replay (Verification standard), fixes outside the intent contract
- Trigger: replay KOs R1–R9 (videos/P05.md, « Défauts trouvés au rejeu »).
- Amended (code only, no change to the intent contract):
  - store page restock from company stock lines (R1);
  - product-list low-stock default threshold 5 (R2);
  - pending writes made due on reconnect and on online start (R3);
  - deactivated stores removed from every choice list (R4);
  - dialog height capped above the keyboard (R5);
  - font-scale reload on window-dimension change too (R6);
  - device label without the Android fingerprint (R7);
  - leaderboard preference re-read on screen focus (R8);
  - "hors catalogue" banner wording (R9).
- Known-bad states avoided:
  - a write made at the moment of a network cut waited up to 10 min;
  - store page counted products never stocked in the store;
  - K26 buttons cut under the keyboard;
  - K29 reload never triggered when the font changed with the app in front.
- KEEP:
  - outbox policy table (`SCREEN_WAITS_FOR_ANSWER`, hold `account`, ACTIVE-only retry, single-flight);
  - `restockLineCount` as the Home source;
  - `pickShownClosure` server-first;
  - mirror version 2 with the version kept on the last page.

## Review Triage Log

### 2026-11-29 — Review pass

Four parts (app A: outbox/account/sync/POS; app B: sales, closure, audit, plan, dialogs, banners; app C: catalogue/stock/profitability; backend), five layers each (blind, edge case, verification gap, intent alignment, FUS-NFR11) = 20 reviewers, all launched together.

- verdicts: 135 findings — high 5, medium 44, low 47, false 13, maybe-false 0 (26 intent-alignment observations recorded as low/false: descriptive, acceptance on device covered by the replay)
- findings (grouped by root cause; numbering = review notes):
  - `[high]` `patch` A: sales pull state loses `v` on the last page → full history re-read on every sync (A-vgap, A-blind, A-edge) — `nextSalesPullState` carries `v`; round-trip test added.
  - `[high]` `patch` A: with invoicing active, `syncInvoices` rewrites the still-paid automatic invoice of a cancelled sale and deletes its POS row → K17 undone — invoices of locally cancelled sales skipped (one grouped read) + `invoicesOfCancelledSales` test.
  - `[high]` `patch` C: company stock-lines cache not patched → offline entry invisible under « Toutes les boutiques » (K16) — patched in `planStockPatch`/`patchStockCaches` + test.
  - `[high]` `patch` BE: report retry and manual resend mark SENT through the noop sender (K18) — `canSend` guard on retry (IN_APP_ONLY) and resend (French refusal) + tests.
  - `[high]` `patch` A: global focus refetch → every stale list refetched on each foreground (FUS-NFR11) — default off, opt-in on profile, subscription, modules, seller leaderboard preference.
  - `[medium]` `patch` A: `retryHeldEntries` without single-flight (onMutate replayed twice) — one retry at a time.
  - `[medium]` `patch` A: held writes retried for any non-suspended status (EXPIRED/INACTIVE every 60 s) — retry only when ACTIVE; DELETION_PENDING refused up front in French (`writeRefusedFor`) + tests.
  - `[medium]` `patch` A: modules unknown → `syncSales` returned silently, sync marked complete — `markSyncFailure('sales')`.
  - `[medium]` `patch` A: font-size reload empties the in-memory POS cart (comment claimed otherwise) — reload only with an empty cart (`shouldReloadForFontScale`) + test.
  - `[medium]` `patch` A: device label = raw Android model code (« 23108RN04Y ») — `Device.deviceName` first (« Redmi 13C ») + test.
  - `[medium]` `patch` A: `heldFor` persistence and `needsPrefs` only tested by source text — pure `blockedEntry`, `needsLeaderboardPrefs` + tests; every `OUTBOX_KINDS` entry now partitioned drop/block by test (update-product, update-invoice, delete-shop block by design).
  - `[low]` `patch` A: `invalidateQueries` cancelled in-flight account reads — `cancelRefetch: false`.
  - `[low]` `patch` A: JSDoc of `submitOrQueue` displaced; new imports above side-effect imports in `_layout` — moved back.
  - `[low]` `reject` A: rerun only if the in-flight sync started offline — `onlineManager` reports online at launch even when offline (the K02 case), so the flag cannot tell; one extra sync on a tap during a sync is acceptable.
  - `[low]` `reject` A: `lib/` importing `features/` — existing pattern (`sync.ts` already did), no cycle at runtime (setter used where needed).
  - `[low]` `reject` A: `[PushNotif]` log not under `__DEV__` — same as the other push logs; it is the K21 bench evidence.
  - `[low]` `reject` A: invoice toggle hidden while modules unknown — deliberate safe default for V1 tenants (K28); modules persisted 24 h.
  - `[low]` `reject` A: change-password sends no device label — server DTO ignores it; the next refresh carries the label.
  - `[false]` A: suspension refused per sync operation — the server refuses the whole HTTP request (filter 403 `ACCOUNT_SUSPENDED`), verified in `JwtAuthFilter`.
  - `[false]` A: Settings « Ventes » heading orphaned — it still heads « Mes modules ».
  - `[medium]` `patch` B: seller opened on a past day saw today's preview and close button — the requested day applies to the owner only.
  - `[medium]` `patch` B: audit shows « Vente · Vente de 4 500 FCFA » — `objectText` never repeats the type; amount fallback for sales only; empty string not read as 0 + tests.
  - `[medium]` `patch` B: expired trial hid the prices; « Date de début : Non définie » for paid plans; « jusqu'au Non définie » — prices shown once the trial is over, start row only when known, name alone without end date.
  - `[low]` `patch` B: midnight with the closure screen open, unvalidated `params.storeId`, `initialClosureDate` untested — date follows the proposed days, store validated, helper + test.
  - `[low]` `patch` B: invisible « Partiel/En retard » filter, chips rebuilt each render — memoised, hidden filter reset.
  - `[low]` `patch` B: `boundToLocalDay` NaN, `toFinanceParams` untested — guard + test.
  - `[low]` `patch` B: keyboard listeners on closed dialogs, full-screen dialogs not lifted, OTP value « (s) » and uncontrolled length — listener only when open, padding also full screen, plural keys, own length.
  - `[low]` `reject` B: dialog intercepts overlay/cancel taps while the keyboard is open — the delete dialog buttons call their own handlers; a first tap closing the keyboard is acceptable.
  - `[low]` `reject` B: notification list / push DAY_CLOSED still open Report history — P04 routing played OK (campaign 26); K01 concerns the Home notice.
  - `[low]` `reject` B: header total limited to the rows on the phone — the partial-list notice already says so; total of the listed documents is the K05 decision.
  - `[low]` `reject` B: duplicate local-day helpers, MCP clean-up narrow, server-search rows, roles modal inset, list chip counts full scan (pre-existing) — negligible or pre-existing, no user harm found.
  - `[medium]` `patch` C: empty shop list zeroed every total, hid the shop cards — no filter until shops load.
  - `[medium]` `patch` C: `stockLines` capped at 20 pages silently → unknown (catalogue figure) past the cap.
  - `[medium]` `patch` C: saved store-stock copy not updated; new rows ignore the threshold — written back; BAS/isLow by threshold.
  - `[medium]` `patch` C: create product awaited an extra read — fire and patch.
  - `[medium]` `patch` C: stock value counted buy price 0 as known; shop page used the product threshold vs Stock page per-store threshold — skipped and counted; `level.threshold ?? product` + tests.
  - `[medium]` `patch` C: PromoteSheet default chosen before shops load; guessed field aliases — effect default, server names only, store name shown.
  - `[medium]` `patch` C: profitability « 0,0 % » for null margin, hero margin when buy price missing, detail without server flag — fixed; backend adds the flag on the detail.
  - `[medium]` `patch` C: transfers screen offered deactivated shops — `activeShops` + test.
  - `[low]` `patch` C: exports prefill of a deactivated shop, `restockCountOf` untested, dead `noThreshold` key, fragile source slicing in `shop-rules` test — fixed.
  - `[low]` `reject` C: exports should keep deactivated shops for history — K27 explicitly asks to stop offering them; `formatNumber` ≥ 1e21 — not reachable for FCFA amounts.
  - `[high]`→ counted above. `[medium]` `patch` BE: MIN over the OR window scans the store history — two bounded branches + index; PostgreSQL test with cancelled and other-employee sales; LocalDateTime handled.
  - `[medium]` `patch` BE: combined multi-store report without the period line (the report the campaign read) — added + test.
  - `[medium]` `patch` BE: closure POST could 500 after saving when the period read fails; GET lost its role list; DAY_CLOSED metadata without `closedAt` — guarded, roles re-added, `closedAt` added.
  - `[medium]` `patch` BE: store overview low-stock counts drafts (Home vs Stock) — drafts excluded there too.
  - `[medium]` `patch` BE: cascade checks each line alone (same product twice) — summed per product/variant + test.
  - `[medium]` `patch` BE: manual validation floor note « … à la synchronisation » and double report — validation note, no duplicate event.
  - `[medium]` `patch` BE: buy-price-0 products still ranked best margins; detail and 7-day curve without the flag — neutral margin, flag on detail.
  - `[medium]` `patch` BE: generated reference collision reported as « déjà utilisée » — regenerated.
  - `[low]` `patch` BE: pending-sale audit label untested, retry attempts unasserted, empty-day wording, V5 index key unused (V6 better index), regex compiled per call, wrong comment — fixed.
  - `[low]` `reject` BE: fold report queries / dashboard double scan / closure POST re-read (bounded single aggregates), existing SENT-0 rows (history not rewritten), Jackson on a port record (architecture test green), notes-label casing, audit label space, dead ObjectProvider guard, trial `startedAt` caveat (documented), CSV import improvement untested — negligible.
  - `[false]` BE: Lagos vs Douala zones diverge — both UTC+1 without DST; late offline sale « stretches » the period — it is counted by that closure, so the period is accurate; SKU race gives a 500 — no unique constraint on `sku` (race gives a duplicate, pre-existing).
  - `[low]` intent-alignment observations (all parts): acceptance lives on the device; covered by the filmed replay (videos/P05.md); K21 evidence recorded in the story; no code action.

### 2026-11-29 — Re-review of the device-replay fixes and of the backend review patches

Two reviewers (edge cases + FUS-NFR11): app diff `c985c0b..caea7dd` and backend diff `b763e892..95cf9eb1`.

- verdicts: 32 findings — high 0, medium 9, low 15, false 6, maybe-false 2
- findings:
  - `[medium]` `patch` app: `activeShops(...)` not memoised (new array each render, effects re-run) — `useMemo` on the 7 screens.
  - `[medium]` `patch` app: a member assigned to a deactivated shop showed the raw id — name read from all shops.
  - `[medium]` `patch` app: store page hid every product when the company stock lines were empty — no filter without lines; lines re-read on pull-to-refresh.
  - `[low]` `patch` app: customers deep link to a deactivated shop; prefs focus refetch cancelling an in-flight read; keyboard height ignoring the caller's ratio — fixed.
  - `[low]` `reject` app: dialog body taller than the space above the keyboard — no such dialog (delete dialog verified on device); reconnect resets back-off for 5xx entries — one retry per reconnect transition, bounded; late network error after the online event — first back-off is 5 s; closure deep link to a deactivated shop, literal default threshold 5 in `stockStateOf` (import cycle), « hors catalogue » on an older server (app and server ship together), report filters hiding deactivated shops (K27 asks it).
  - `[false]` app: 200 px floor taller than the space in landscape — the app is portrait-only.
  - `[medium]` `reject` app: store page pulls the company stock lines (FUS-NFR11) — same cached query as the Stock page (60 s, shared key), pages of 1 000 lines, bounded at 20; no per-row request.
  - `[medium]` `patch` BE: STOCK_FORCED_ZERO audit no longer written on manual validation — event published again (`9524efd6`), product listed once in `forcedProducts`.
  - `[medium]` `patch` BE: profitability detail loaded the whole catalogue — `findRawByProductAndPeriod` (`9524efd6`).
  - `[medium]` `reject` BE: non-concurrent `CREATE INDEX (store_id, created_at)` at deploy — project migration convention (`lock_timeout`), small tenants; the V6 pending-id partial index only covers pending rows (negligible write cost).
  - `[low]` `reject` BE: V1 sees LOW margin badge for buy price 0 (less wrong than the previous 100 %); cascade floor note under a race; duplicate branch in `StockCommandAdapter`; per-tenant loop of the retry job without provider (bounded, every 5 min); period read back from the stored store-report text (formatter and parser tested together); 10 colliding generated references (practically unreachable).
  - `[false]` BE: `closedAt` in UTC opens the wrong day — the app converts it to the local day; GET role list already present at class level (the triage row « roles re-added » is a no-op duplicate, harmless).
  - `[maybe-false]` BE: `LocalDateTime` read as UTC if the JDBC session zone is not UTC — settle by checking `hibernate.jdbc.time_zone` on prod; replay showed the right day; would be low.

### 2026-11-30 — Review pass (reopened item, P08 DEV1)
Layers: blind hunter, edge-case hunter, verification gap, intent alignment, FUS-NFR11 (5th). Diff `c94363e..b949802` (app); patches in `e9be171`.
- verdicts: 27 findings — high 0, medium 2, low 14, false 9, maybe-false 2
- findings:
  - `[low]` `[reject]` NFR1 `stockBadgeLabelKey` dead code — duplicate of BH7, patched there.
  - `[low]` `[reject]` NFR2 POS `StockTag` still a hand-made pill with its own sold-out / low rule — pre-existing POS rule (labels `pos.inStock` / `pos.available`, font 10 / lh 13 do not fit the kit pill); the wrap defect is fixed there with `numberOfLines={1}` as the spec allows; unifying the POS stock rule adds surface for no user-visible harm.
  - `[false]` `[reject]` NFR3 role → colour written by hand instead of `tone` — intentional: the kit `error` tone is `dangerSoft`/`onDangerSoft`, the badge must keep its 00daac2/P06 colours (`error`+1F / `errorText`); switching would move Bref pixels.
  - `[low]` `[reject]` IA1 item's prescribed cache read and patch-path test not done — the cause was settled another way: on the Redmi the accessibility text read « Stock : 177 » while the drawn pill showed « Stock : », reproduced on emulator-5554 at the Redmi display, and a diagnostic build showed the wrap (six variants, Spec Change Log); the data path is correct, so no patch-path fix exists to test.
  - `[low]` `[reject]` IA2 the layout cause is checked only statically — the repo has no render harness (`node --test` only); the layout fix is verified on both devices (clips P05-27, P05-28, screens/P05) and locked by the design guard (`numberOfLines={1}` on the kit pills).
  - `[medium]` `[patch]` IA3 / VG-other / BH4 / BH5 / EC4 coercion of a missing quantity to 0 shows a false « Rupture » and disagrees with the chips and counters (`stockStateOf` callers) — coercion removed; the badge passes the quantity as is (same as `stockStateOf` everywhere).
  - `[false]` `[reject]` IA4 scope beyond the item (MarginBadge, POS StockTag) — the spec's 2026-11-30 change log asks for the same-pattern scan; both are the same wrap defect.
  - `[medium]` `[patch]` VG1 label assembly and role → colour choice untested; a regression to `t(key)` without count passes every test — `stockBadgeLabel(view, t)` moved to the pure layer, test with a fake `t` asserts `product.stockQty:177`, `stockLow:5`, `stockOut:0`, `stockUntracked`.
  - `[low]` `[patch]` VG-other2 normalisation should live in `stockStateOf` — moot after the coercion is removed (same rule everywhere).
  - `[false]` `[reject]` EC1 POS `StockTag` « Stock : NaN » — `PosProduct.stock` comes from `pos-catalog-mapper.ts:42` (`storeStockQuantity` number or `stockQuantity ?? 0`), never NaN.
  - `[low]` `[reject]` EC2 narrow POS tile at large font: `numberOfLines={1}` ellipsizes — previously the same label wrapped into a clipped line; an ellipsis is the lesser outcome and only at font scales far above the bench (K29 covers font changes); fixing needs auto-fit logic.
  - `[low]` `[reject]` EC3 product detail row without `flexWrap` can shrink the stock pill — two short pills on a full-width row; not met at 0.81–1.3 scales on the Redmi; adding guards for a non-observed case.
  - `[maybe-false]` `[reject]` EC4 Infinity / invalid server quantity shown as « Rupture » — moot after the coercion removal (IA3 patch).
  - `[maybe-false]` `[reject]` EC5 K29: ellipsis at large font counts as clipping — would only be low (labels ≤ 14 characters); settle with a font-scale 1.3 pass on the POS grid; same answer as EC2.
  - `[low]` `[reject]` BH1 kit `tone` ignored — duplicate of NFR3 (false).
  - `[false]` `[reject]` BH2 error colours differ from the kit, `'1F'` suffix breaks on non-6-digit tokens — intentional colour preservation (NFR3); tokens are 6-digit hex and locked by the P06 snapshot test.
  - `[low]` `[reject]` BH3 « jamais coupée » not guaranteed, pill without `flexShrink: 0` — same as EC2/EC3.
  - `[false]` `[reject]` BH4 badge and rest disagree on missing quantities — duplicate of IA3 (patched).
  - `[false]` `[reject]` BH5 « Rupture » for unknown data hides the cause — duplicate of IA3 (patched).
  - `[low]` `[reject]` BH6 POS `StockTag` half migrated, `null` for missing stock — duplicate of NFR2; the `null` branch is pre-existing.
  - `[low]` `[patch]` BH6b MarginBadge has no guard — design guard extended to `margin-badge.tsx`.
  - `[low]` `[patch]` BH7 `stockBadgeLabelKey` dead code — deleted, the test uses `stockBadgeView(...).key`.
  - `[low]` `[reject]` BH8 design-guard body slicing / regex fragile, no `ds` re-export check — every source file ends with a newline; a broken slice fails loudly; `@/components/ds` re-export is checked by tsc (the badges import from it).
  - `[false]` `[reject]` BH9a no test for numeric strings / '' / Infinity — moot after the coercion removal; the type is `number`.
  - `[false]` `[reject]` BH9b no render-level test of « Stock : 177 » — covered by the VG1 patch (pure label with a fake `t`).
  - `[low]` `[reject]` BH9c `count: number | undefined` should be a union keyed on state — typing nicety, no harm named.
  - `[false]` `[reject]` BH9d versionCode not bumped — `android/` is git-ignored; the build used for the devices has versionCode 9.

## Mobile (React Native — dépôt AI/bref)

**Statut** : livré.
- App : `feat/parite-keevo-v1`, commits `dc6a92f` … `caea7dd`.
- API : `refonte/modulaire` `1944f416` … `95cf9eb1`.

**Ce qui est fait côté API** (ajouts seulement, compatibles avec la V1 2.0.1) :
- `GET /products`, `GET /products/{id}` : `pendingSaleStoreId` et `pendingSaleStoreName`, pour un brouillon dont les ventes à valider sont dans une seule boutique.
- Mouvements de stock : `notesLabel`, la note sans identifiant.
- Référence produit :
  - doublon → 422 `VALIDATION_ERROR` « Cette référence est déjà utilisée par <nom> », avec `details.reason` `PRODUCT_SKU_ALREADY_EXISTS` ;
  - mauvais format → 422 « La référence doit respecter le format KEV-XXXXXX », avec `details.reason` `PRODUCT_SKU_INVALID_FORMAT`.
- Clôtures `GET` et `POST /day-closures` : `periodStart` et `periodEnd`. Un membre lit la clôture de sa boutique ; une autre boutique → 403 « Vous ne pouvez consulter que la clôture de votre boutique. »
- Notification `DAY_CLOSED` : ajout de `closedAt`.
- Rapports :
  - ligne « 🗓 Période : du … au … » quand la clôture rattrape des jours (multi-boutiques compris) ;
  - `IN_APP_ONLY` sans fournisseur WhatsApp réel ;
  - renvoi manuel refusé « WhatsApp n'est pas configuré : le rapport reste consultable dans l'app ».
- Audit : « Vente de 4 500 FCFA ».
- `GET /subscription/me` : `startedAt` (essai seulement).
- `GET /dashboard/summary` : `restockLineCount`.
- Rentabilité :
  - résumé : `revenueWithoutBuyPrice` et `missingBuyPriceLines` ;
  - produits et détail : `buyPriceMissing`.
- Validation d'une vente en attente : sortie de stock pour chaque ligne.

**À utiliser / à implémenter côté mobile** : fait dans ce lot.
- Code : voir le Code Map.
- Seller-readable `GET /tenant/preferences` déjà en place, aucun ajout côté API.

**Scénarios** : `_bmad-output/test-artifacts/parite-v1-bref-2026-11-28/videos/P05.md` (25 clips).

**Clé de suivi mobile** : `mp05-corrections-campagne`.

## Design Notes

- **Pattern — outbox outcome as a policy table:** the drop/block decision stays in the pure `failureTransition`, now keyed by kind (`SCREEN_WAITS_FOR_ANSWER` allow-list; unknown kinds block by default) and by a `hold` reason read from the server `domainCode`. Held rows are retried by an observer on the profile query (Observer pattern), not by polling the server per row.
- **Complexity:** `retryHeldEntries` scans the in-memory map O(n) on a profile refresh only when `heldCount > 0`; the profile is re-read every 60 s only while held rows exist (one GET). Account-state refresh = 3 GETs at cache restore and at offline→online, none otherwise. K22: one GET `/tenant/preferences` per minute at most, seller only. K27/K07: filters on already-loaded lists (O(n)). Backend: K10a draft store = one batched query per product page (`product_id = ANY(?)`), no per-row query; K19 label built from the event (no read).

## Verification

**Commands:**
- `cd /var/tmp/keevo-e2e/bref-parite && pnpm exec tsc --noEmit && pnpm lint` -- expected: no error.
- `node --test scripts/<area>.test.mjs` for each touched area -- expected: all pass.
- `cd keevo/backend && mvn -q test -Dtest=<Class>` per touched class -- expected: green.

**Manual checks:**
- Replay every K scenario on the Redmi (emulator for share/multi-device), videos `videos/P05-<nn>-<appareil>-<slug>.mp4`, index `videos/P05.md`, DB checks with `psql keevo_e2e`.

## Auto Run Result

Status: done (2026-11-29).

**Summary**: the 30 defects of the 2026-11-29 phone campaign are fixed, reviewed and replayed on the Redmi (emulator for multi-device and sharing).
- K25: a refused write is never dropped. Suspension writes are held, then re-sent automatically on reactivation; the POS refuses up front.
- K22: the seller reads the leaderboard preference from the server.
- Plus account-state refresh, sync rerun, sales list and reports, stock and catalogue rules, closure, backend additive fixes and French formatting.

**Commits**:
- App (AI/bref `feat/parite-keevo-v1`, pushed to origin): `dc6a92f`, `5107b3f`, `c985c0b`, `34e2ba0`, `4f5e67f`, `e871c9b`, `caea7dd`, `0992002`.
- Backend (`refonte/modulaire` + `develop`, pushed to origin and origin2):
  - implementation: `1944f416`, `2c971d8d`, `2f9ceb66`, `8857c5f3`, `cbd78642`, `58b8b805`, `f9c978b9`, `7eb53a46`, `0d03ce4f`, `b763e892`;
  - first review: `073ff01e`, `a515cff5`, `185668e2`, `51a6d3ae`, `5f1903f4`, `7c4277d3`, `95cf9eb1`;
  - re-review: `9524efd6`.

**Files**: see the Code Map, plus new pure helpers:
- `lib/account-status/account-watch.ts`, `account-hold.ts`, `lib/sync-trigger.ts`, `lib/font-scale.ts`, `lib/device-label.ts`, `lib/format-number.ts`;
- `features/invoice/utils/card-labels.ts`, `features/governance/utils/closure-view.ts`, `features/shop/utils/shop-rules.ts`;
- `components/ui/app-flash-message.tsx`, `hooks/use-keyboard-height.ts`, `hooks/use-font-scale-reload.ts`;
- outbox schema v23 (`held_for`).

**Review**:
- First pass: 20 layers (4 parts × 5), 135 findings — 5 high, 44 medium patched.
- Re-review of the replay fixes and backend patches: 32 findings, 9 medium (6 patched, 3 rejected with reasons).
- Nothing deferred. Rejected findings are listed with their reasons in the triage log.

**Verification**:
- App: `pnpm test` 442/442; `tsc` 42 errors (baseline, none in changed files); `pnpm lint` 5 problems (baseline).
- Backend: every touched class run alone, green.
- Device replay: `videos/P05.md`, 27 clips (P05-01 to P05-26, plus P05-19a for the first failed try).
  - K01–K30: 30/30 OK (K21 = bench limit with logcat evidence).
  - Non-regression: 5/5.
  - Campaign items not played before: A1.4, A1.1, C9.4/C9.5.
  - 9 replay defects (R1–R9) fixed, re-reviewed and replayed.

**Follow-up review recommended**: true. The first pass patched high entries. Named residual risks:
- the push-notification tap (D11) is still unplayed (no token on the emulator, personal notifications on the Redmi);
- the LocalDateTime/JDBC zone question on prod (maybe-false above).

**Residual risks / not played**:
- D11 push tap;
- B6.3 (cancel a pending sale: same flow as P05-24);
- D6.12–D6.14 (export > 5 000 lines);
- A1.3, A1.9, C4.6/C4.7, accented search (as in the campaign).

### 2026-11-30 — Reopened item (P08 DEV1, empty « Stock : »)

Status: done (2026-11-30).

**Summary.** Root cause found and reproduced: not a cache. On the Redmi (font 0.81, density 2) the stock pill's label « Stock : 177 » wrapped after « : » inside a hand-made pill one line high, so « 177 » was clipped (accessibility text still « Stock : 177 », server 177). Reproduced on emulator-5554 set to the Redmi display; a diagnostic build showed the wrap and which variants fix it. Fix: `StockBadge` renders through the kit `StatusPill` (one line), same colours; pure rule `stockBadgeView` + `stockBadgeLabel` (tested with a fake `t`); same defect fixed on `MarginBadge` (→ `StatusPill`) and the POS `StockTag` (`numberOfLines={1}`); design guard extended.

**Commits (AI/bref `feat/parite-keevo-v1`, pushed).** `b949802` (fix), `e9be171` (review patches).

**Files.** `features/product/components/stock-badge.tsx` (kit pill), `features/product/utils/stock-badge-view.ts` (new pure rule and label), `features/product/components/margin-badge.tsx` (kit pill), `features/pos/screens/pos-screen.tsx` (`StockTag` one line), `scripts/stock-badge.test.mjs` (new), `scripts/design-guard.test.mjs` (badges on `StatusPill`, kit pills one line).

**Review.** 5 layers (blind, edge case, verification gap, intent alignment, FUS-NFR11): 27 rows — medium 2 (patched: label built in the pure layer and tested; no invented « Rupture » for a missing quantity), low 14 (2 patched: dead helper, margin guard; 12 rejected with reasons), false 9, maybe-false 2 (rejected as moot or low). Nothing deferred.

**Follow-up review recommended: true** — two medium entries patched. Named risk: the Android wrap of short auto-width texts with a fixed `lineHeight` at font scale < 1 was fixed on pills only; other one-line labels with `lineHeight` and no `numberOfLines` (outside pills) were not scanned.

**Verification.** `pnpm test` 516/516 (stock-badge, design guard, P06 contrast snapshot green); `tsc` 42 errors, `pnpm lint` 5 problems (baselines). Release APK `versionCode 9` (the implementation pass installed 9 on the Redmi, a release build cannot go back to 8 without uninstalling) installed in place on the Redmi and on emulator-5554. Redmi, product list, pill numbers equal to the database (sum over active stores / store row): all stores Huile 177, Riz 269, Allumettes 12, Savon noir 15, Lait concentré 12, Sucre 3, Biscuits Tango 4; Ma Boutique Huile 178, Riz 211, Savon noir 14, Lait 12, Tango 4, Allumettes and Sucre « Rupture » (no row); Boutique Akwa Huile −1 « Rupture », Riz 30, Savon noir 1, Sucre 2. Capture `screens/P08/suivi-redmi-stock-huile-177.png`, clips P05-27 / P05-28, screens/P05. Non-regression on the Redmi: online sale 1 550 CASH COMPLETED; offline sale 950 → app killed → online → sent once (75 sales, one 950); Awa V1 login by phone + password (username still null).

**Residual risks.** See the named risk above. Margin pill side padding 8 → 7 (kit value).

### Deferred items routed 2026-11-29
- [x] [Deferred-from: P08 device pass, 2026-11-29] Product list « Toutes les boutiques » showed « Stock : » with no number for « Huile Mayor 1L » on the Redmi after a session of stock writes (entry, adjust, inventory, transfer), while the server and a fresh emulator install show « Stock : 177 » [features/product/hooks/use-product-catalog.ts:94 `patchCatalogCaches` spread / features/product/utils/stock-cache.ts `planStockPatch`] — `stockQuantity` reaches `StockBadge` undefined (i18next prints an empty count only for undefined); settle by reading the `['catalog','products']` cache on the device when it shows, find the patch that writes `stockQuantity: undefined`, add a pure test in scripts/stock-movements or a stock-cache test.
