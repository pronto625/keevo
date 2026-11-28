---
title: 'P03 — POS sales history and POS parity without the invoicing module (V1 companies)'
type: 'feature'
created: '2026-11-28'
status: 'done'
baseline_revision: 'c5400dc4173575379ab7a65392861eaa47df5b4a'
backend_baseline_revision: '4a2e55bb97f453ef0255e41a2a5964778bc57a7d'
review_loop_iteration: 0
followup_review_recommended: true
context:
  - '{project-root}/_bmad-output/planning-artifacts/parite-keevo-v1-bref/SPEC.md'
  - '{project-root}/_bmad-output/test-artifacts/parite-v1-bref-2026-11-28/lot-B-caisse.md'
warnings: ['multiple-goals', 'oversized']
deferred:
  - summary: >-
      Sales mirror IO paths (writeSaleRows, bridged POS-row cleanup in syncInvoices, recordAcceptedSale) have no automated test.
    evidence: |-
      Only the pure planMirror/saleToRow are tested; the repo has no WatermelonDB harness. Routed to mp04-parite-restante (Part P09) (local store and sync).
    location: >-
      lib/database/sync.ts writeSaleRows, syncInvoices
    severity: medium
  - summary: >-
      Sales mirror pages /sales/history by offset on a non-unique sort instead of the existing keyset delta.
    evidence: |-
      GetSalesHistoryService sorts on occurredAt only; SaleDeltaProvider (updated_at + id keyset, idx_sales_store_employee_sync) already serves deltas. A sale inserted while paging can be skipped until the next refresh. Routed to mp04-parite-restante (Part P09).
    location: >-
      lib/database/sync.ts syncSales / fetchSalesPage
    severity: medium
  - summary: >-
      Local invoices table (with mirrored POS rows) is observed whole by several consumers, without bounded queries or pruning.
    evidence: |-
      useLocalInvoices feeds dashboard (3 consumers), POS best sellers and closure preview; bounded sale_date queries or one shared subscription would cut the work. Routed to mp04-parite-restante (Part P09).
    location: >-
      hooks/use-local-data.ts useLocalInvoices
    severity: medium
---

<intent-contract>

## Intent

**Problem:** The RN app reads sales only as invoices (`GET /invoices`), but V50 disabled invoicing for every V1 company: for a V1 tenant the Sales tab, home figures, sale detail, receipt and cancel are empty or broken, V1 history (`/sales/history`) is invisible, and `GET /invoices` answers 403 `MODULE_DISABLED_BY_OWNER` (failure banner). The POS also lacks V1 functions (change due, % discount, price negotiation, typed quantity, categories, clear/kept cart, best sellers), older-sale cancel and line correction, pending sales, and the seller can no longer close his day or see his day's sales (lot B 1–9, 13–16, 18–19; lot D 8).

**Approach:** Mirror POS sales from `GET /sales/history` into the local `invoices` table as rows marked `source='pos'` (one row per sale; a sale whose automatic invoice is local is shown once, as its invoice, when invoicing is active; as the sale when it is not), so every existing list/detail/receipt/offline path works. Revenue figures come from a new additive endpoint `GET /api/v1/sales/summary` on the single revenue source (20-9: sales ∪ invoices − credit notes, a bridged sale counted once), local computation only offline. POS and closure gaps are filled in the app.

## Boundaries & Constraints

**Always:**
- App code in `/var/tmp/keevo-e2e/bref-parite` (branch `feat/parite-keevo-v1`); backend `keevo/backend` on `refonte/modulaire`, additive only, V1 2.0.1 compatible.
- Server rules stay: CANCEL_SALE (sync, offline-capable) only cancels a sale of the same business day (`SALE_CANCEL_NOT_SAME_DAY`); `POST /sales/{id}/cancel` (owner, online, justification ≥ 10 chars) cancels any COMPLETED or pending sale — that is the V1 route, used for an earlier day; `POST /sales/{id}/correct` (owner, online, quantities only, ≥ 10 chars). Refusals show the server's French message.
- French labels (fr + en keys), FCFA, no ids/codes on screen. Tenant `kv_6s0qob` keeps invoicing disabled at the end; Awa stays without username.
- No double counting: never two local rows for one sale; revenue online from `/sales/summary`.

**Never:**
- No business-rule change server-side; no change to other AI/bref branches; no `.env*` commit.
- Not here: draft products created by a seller at the POS with pending validation (P06 drafts), durable outbox (P09), home charts/per-store status (P07), module activation UI (P04).

## I/O & Edge-Case Matrix

| Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----------|--------------|---------------------------|----------------|
| V1 tenant, invoicing off | sales in `/sales/history` | Sales tab lists them (client, seller, total, MoMo ref, status); home CA/count from `/sales/summary`; no invoices call | `/invoices` not called → no failure banner |
| Invoicing on | sale X with automatic invoice local | one line (the invoice); sale-only rows (V1 history) listed too | POS row of X destroyed when its invoice arrives |
| Invoicing off | local bridged invoice of sale X | replaced by the POS row of X | — |
| New POS sale | CREATE_SALE applied | POS row inserted at once (deterministic item ids) | refused → no row, existing error path |
| Cancel same day | owner/admin | CANCEL_SALE queued (offline ok), row "Annulée" at once | server refusal → row restored + server message |
| Cancel earlier day | owner, online, reason ≥ 10 | `POST /sales/{id}/cancel` then row "Annulée" | offline → "connexion requise"; non-owner → server message "Une vente ne s'annule que le jour même" |
| Correct a line | owner, online, POS row COMPLETED | `POST /sales/{id}/correct {justification, itemQuantities{itemId:qty}, correctionId}`; row totals updated | qty < 1, reason < 10, discount > new subtotal → French error before sending |
| Pending sale | `PENDING_VALIDATION` in history | shown "À valider", not counted in revenue; owner: Valider / Annuler | server message |
| Change due | cash, received 10 000, total 7 500 | "Monnaie à rendre : 2 500 FCFA"; received < total → warning, sale still allowed | — |
| Discount | 10 % of 7 500 | discount 750 sent as `discountAmount` | > 100 % or > subtotal → French error, not applied |
| Price negotiation | applied 4 000 vs catalogue 4 500 | `appliedUnitPrice` 4 000, badge "modifié" | ≤ 0 → error |
| Typed quantity | 50 typed | quantity 50 | > stock → stock message, kept at max |
| Seller closure | seller, today | preview (sales, revenue, cash, MoMo, pending, top) then confirm → `POST /day-closures` | 409 already closed → server message |

</intent-contract>

## Code Map

Backend (`keevo/backend/src/main/java/com/keevo`):
- `commerce/sale/adapter/in/rest/SaleHistoryController.java` -- `/sales/history` (storeId required, page size ≤ 100, sorted `occurredAt` desc, items with `id`, `mobileMoneyRef`, `status`); pattern for scope + DTO.
- `commerce/sale/adapter/in/SalesReadScope.java` -- owner: any store or null; member: own store, own sales unless `STORE_SALES_VIEW`.
- `shared/capability/revenue/RevenueQueryPort.java` -- `current()` / `storeScoped()` relations with `store_id, employee_id, occurred_at, total_amount, doc_count, paid_amount`; pattern `crm/contact/adapter/out/persistence/JdbcClientPurchaseStats.java` (+ its Mockito SQL-shape test).
- New: `commerce/sale/domain/port/out/SalesSummaryPort.java`, `commerce/sale/adapter/out/persistence/JdbcSalesSummary.java`, `commerce/sale/adapter/in/rest/SaleSummaryController.java` (`GET /api/v1/sales/summary?from&to&storeId&employeeId`, any role, `@RequiresEntitlement(pos, READ)`, scope via `SalesReadScope`, WAT day bounds like `/sales/history`, response `{amount, count, paidAmount}`), tests in `src/test/java/com/keevo/commerce/sale/...` and a PostgreSQL case on the real relations (bridged sale once).
- `commerce/sale/adapter/in/rest/PendingSaleController.java` -- cancel/correct/validate (owner) routes used as is.

App (`/var/tmp/keevo-e2e/bref-parite`):
- `lib/database/schema.ts` (v18 → 19), `lib/database/migrations.ts`, `lib/database/models/invoice.model.ts` -- add `source`, `sale_status`, `mobile_money_ref` to `invoices`; `toInvoice` exposes them; `features/invoice/types/invoice.types.ts` Invoice/InvoiceItem (`productId?`).
- `lib/database/sale-mirror.ts` (new, pure) -- sale DTO → row fields, local-day helpers, dedup decision, best-seller ranking, closure preview, cancel route decision; tested by `scripts/sale-mirror.test.mjs`.
- `lib/database/sync.ts` -- new `syncSales()` (per shop, paged, incremental window, batched writes), `syncInvoices` skipped when invoicing inactive and destroys POS rows of synced bridged invoices; `syncAll` runs it.
- `features/dashboard/hooks/use-module-access.ts` -- export `fetchTenantModules`, `useInvoicingActive()`.
- `features/pos/services/sale-writes.ts`, `lib/sdk/mutation-defaults.ts` (`create-sale` onSuccess) -- local POS row after the server applied the sale.
- `features/invoice/hooks/use-sales-stats.ts` (new) -- `/sales/summary` online, local `computeInvoiceStats` offline; `lib/database/report-aggregations.ts` excludes pending-validation POS rows.
- `features/invoice/screens/invoices-screen.tsx` -- `useSalesStats`, "Cette semaine", server search only with invoicing, empty-state button → POS without invoicing.
- `features/dashboard/screens/dashboard-screen.tsx` -- "Cette semaine", CA/count from `useSalesStats`, pending/overdue tiles only with invoicing; members: card "Mes ventes du jour" + "Clôturer la journée".
- `features/invoice/screens/invoice-detail-screen.tsx` + `features/invoice/hooks/use-sale-actions.ts` (new) -- POS row: MoMo ref, no payment/send actions, cancel route (sync same day / REST earlier day), correction sheet, pending validate/cancel.
- `features/pos/screens/pos-screen.tsx`, `features/pos/hooks/use-pos-cart.ts` (new, module-level store), `features/pos/utils/pos-cart.ts` (new, pure: totals, discount %, change due) -- POS gaps; `scripts/pos-cart.test.mjs`.
- `features/product/screens/product-form-screen.tsx` -- `name` param prefill (create from POS search).
- `features/governance/screens/day-closure-screen.tsx` -- preview before confirm, seller access.
- `lib/i18n/locales/{fr,en}/*.json` -- keys.

## Tasks & Acceptance

**Execution:**
- Backend summary port/adapter/controller + tests (controller scope, SQL shape, PostgreSQL figures) -- revenue for any role/store/period without invoicing.
- App schema/model/types + `sale-mirror.ts` + test -- one row per sale, mapping and decisions pure.
- `sync.ts` `syncSales` + invoices gating + create-sale local row -- V1 history and new sales visible.
- `use-sales-stats` + Sales tab + home -- figures and "Cette semaine".
- Detail screen actions (MoMo ref, cancel routes, correction, pending) -- V1 sale management.
- POS cart store + screen (change due, % discount, price edit, typed qty, categories, clear, kept cart, best sellers, create product from search) + test.
- Closure preview + seller access + "Mes ventes du jour".
- Build APK, play and film scenarios, DB checks.

**Acceptance Criteria:**
- Given `kv_6s0qob` (invoicing off) on the emulator, when the owner makes a cash sale, then it appears in Ventes (with V1 historical sales) and in the home CA/count, and no failure banner shows.
- Given invoicing temporarily enabled, when the owner makes a sale, then the Sales tab shows it once and the home CA equals `/dashboard/summary` today figure (no double count); invoicing is disabled again afterwards.
- Given a sale dated the previous day, when the owner cancels it online with a reason ≥ 10 characters, then `kv_6s0qob.sales.status = 'CANCELLED'` and stock is restored; a seller gets the server's French refusal.
- Given the POS, when the cashier sets 10 % discount, edits a line price, types a quantity, pays cash with an amount received, then the change due is shown and the server sale carries the discount and applied price.
- Given the seller (paul.vendeur or Awa), when he opens the home, then "Mes ventes du jour" shows his sales and "Clôturer la journée" shows the preview then closes the day (`day_closures` row).
- Given each scenario above, then videos `videos/P03-*.mp4` and `videos/P03.md` exist and DB effects are checked.

## Spec Change Log

- 2026-11-28 (implementation, found on the emulator): owner REST actions on a sale (`/cancel`, `/correct`, `/validate`)
  run with `networkMode: 'always'`, no retry — with the default `offlineFirst` an earlier-day cancel started while the
  probe still said "online" was paused and would have fired on reconnect; now it fails at once ("Pas de connexion au
  serveur") and the cancel sheet stays open until the server accepts.
- 2026-11-28: a refused sync operation (`/sync/push`) shows `conflictData.message` (server's French text), never the
  raw reason code — the seller's refused cancel showed "FORBIDDEN".
- 2026-11-28: the cancel action is shown on POS rows to every non-viewer role (the server decides: owner, manager,
  custom roles holding `SALE_CANCEL`); a seller gets the server's refusal, as the AC requires.
- 2026-11-28: `useInvoiceStats` / `useTopProducts` no longer call `/invoices/stats` / `/invoices/top-products` when
  invoicing is inactive (local figures, POS rows included) — avoids 403 on shop/user/report screens of V1 companies.

## Review Triage Log

### 2026-11-28 — Review pass
- verdicts: 61 findings — high 0, medium 28, low 25, false 8, maybe-false 0 (5 layers: blind 17, edge 17, verification 10, intent 8, NFR11 9)
- findings:
  - `[medium]` `[patch]` Blind: unknown module list treated as "invoicing off" → local automatic invoices destroyed, /invoices skipped — `isInvoicingActive` returns undefined when unknown; unknown = previous behaviour (invoices read, invoice wins in the mirror).
  - `[false]` `[reject]` Blind: new sale recorded COMPLETED although the server may put it PENDING_VALIDATION — the app never sends `requestedStatus`; `RecordSaleService:84` defaults to COMPLETED.
  - `[medium]` `[patch]` Blind: home figures now need the `pos` entitlement; an invoicing-only tenant (Documents path) silently lost server figures — `/invoices/stats` kept as server source when pos is inactive.
  - `[medium]` `[patch]` Blind: closure preview counts unpaid invoices/quotes and card/transfer/no-method as cash — only revenue sales, cash only for `cash`; test added.
  - `[low]` `[patch]` Blind: seller without STORE_SALES_VIEW previews his own sales while the closure covers the store — preview labelled as his own sales.
  - `[medium]` `[patch]` Blind: one failing shop forces a full 365-day re-read at every sync — offline-created shops skipped, stamp rules fixed.
  - `[medium]` `[patch]` Blind: history cut at 20 pages (prod pilot store: 2 032 sales in 2 months) and short window limited to one page — first read 365 days / 100 pages, 12 h refresh 31 days, short window paged to the end (cap 10).
  - `[low]` `[patch]` Blind: rowChanged ignores MoMo ref, payment mode, client phone, day, shop… — compares every field written.
  - `[low]` `[patch]` Blind: "Toutes" chip count from the server, other chips local — sum of local status counts.
  - `[low]` `[reject]` Blind: "Depuis le début" = 10 years — no Keevo data is older than 2025; app 3 650 < server 3 660; a missing-from branch would be new surface.
  - `[low]` `[reject]` Blind: phone time zone ≠ WAT shifts day bounds — Cameroon phones are WAT; fixing needs a time-zone layer for every local date (more than a direct fix).
  - `[low]` `[patch]` Blind: REST cancel writes an empty `cancelledBy` — current user id passed.
  - `[low]` `[patch]` Blind: doc comment says pending sales cancel by REST, code uses sync — comment fixed (sync path accepts pending sales: `ValidateSaleService.cancelPendingSale` PENDING branch).
  - `[false]` `[reject]` Blind: `recordAcceptedSale` reads another cache key — `CURRENT_USER_QUERY_KEY` is `['auth','me']`.
  - `[low]` `[patch]` Blind: untranslated texts — plural keys for the day's sales count; "Mobile money" / " F" pre-exist in the closure screen, FCFA / % are units (kept).
  - `[medium]` `[patch]` Blind: several new helpers untested — tests added (see verification rows).
  - `[false]` `[reject]` Blind: correction refuses qty 0 / negotiated price unbounded — the server refuses qty ≤ 0 (`CorrectSaleService`), and accepts an applied price for every seller (V1 allowed negotiation; override audited by `SalePriceOverriddenEvent`).
  - `[medium]` `[patch]` Edge: concurrent `writeSaleRows` create the same id → batch failure — writes serialized through a promise chain.
  - `[medium]` `[patch]` Edge: modules fetch failure destroys invoices — same fix as the first Blind row.
  - `[medium]` `[patch]` Edge: short window > 100 sales — paged to the end.
  - `[medium]` `[patch]` Edge: > 2 000 sales or offset shift — cap raised and refresh window narrowed; offset-vs-keyset part deferred to mp04-parite-restante (Part P09) (see NFR11 row).
  - `[medium]` `[patch]` Edge: offline-created shop errors every sync — skipped.
  - `[medium]` `[patch]` Edge: cart survives logout / account switch — cleared in `clearLocalUserData`.
  - `[low]` `[reject]` Edge: kept cart with stale price/stock — the server re-checks stock; a stale catalogue price is recorded as an override; rebinding is new logic, rare.
  - `[low]` `[reject]` Edge: clampQuantity forces 1 when stock dropped to 0 — the server refuses beyond stock with its message; extra branch for a rare case.
  - `[low]` `[reject]` Edge: absurdly long numbers — needs new guards, nobody types 10-digit quantities.
  - `[low]` `[patch]` Edge: category filter kept after shop switch — reset when absent.
  - `[medium]` `[patch]` Edge: closure preview counts quotes/unpaid invoices — same fix as the Blind row.
  - `[low]` `[reject]` Edge: closure screen open across midnight — reopening refreshes; guard for a rare case.
  - `[low]` `[patch]` Edge: quote view stuck when invoicing resolves off — reset to sales.
  - `[low]` `[patch]` Edge: "Toutes" chip mismatch — same fix as the Blind row.
  - `[low]` `[reject]` Edge: custom period > 3 660 days / time zone — date pickers stay in recent years; time-zone row above.
  - `[low]` `[reject]` Edge: extreme years give 500 — needs a new range guard; only reachable by hand-made requests.
  - `[low]` `[patch]` Edge: rowChanged — same fix as the Blind row.
  - `[medium]` `[patch]` Verification: `invoicingActiveIn` untested — extracted and tested.
  - `[medium]` `[patch]` Verification: `countsAsRevenue` adoption in `computeInvoiceStats` / `computeTopProducts` untested — tested.
  - `[medium]` `[patch]` Verification: `weekStartIso` untested — Sunday / Monday / month boundary tested.
  - `[medium]` `[patch]` Verification: `refusalText` untested — extracted and tested.
  - `[medium]` `[patch]` Verification: `MAX_DAYS` untested — 3 650 days → 200, beyond → 422 added.
  - `[medium]` `[defer]` Verification: `writeSaleRows` / bridged cleanup in `syncInvoices` untested (no WatermelonDB harness) — routed to mp04-parite-restante (Part P09).
  - `[medium]` `[patch]` Verification: cart store shop change untested — tested.
  - `[medium]` `[patch]` Verification (other): error → "invoicing off" — same fix as the first Blind row.
  - `[low]` `[patch]` Verification (other): dead mutation key `correct-sale` — removed.
  - `[low]` `[reject]` Verification (other): negotiated price mapping untested — played and checked in DB (video P03-02, `applied_unit_price` 4 000); extraction is refactoring.
  - `[false]` `[reject]` Intent: `/sales/summary` instead of `/dashboard/summary` — the intent says "prefer"; `/dashboard/summary` is owner-only with fixed periods; the new endpoint reads the same revenue source and the PostgreSQL test asserts equality with `todayCA`.
  - `[low]` `[reject]` Intent: local summing offline and in the closure preview — product rule 2 (offline-first) needs local figures offline; online figures come from the server.
  - `[medium]` `[defer]` Intent: dedup IO paths untested — same as the verification row, mp04-parite-restante (Part P09).
  - `[false]` `[reject]` Intent: price negotiation / closure not gated by permission — the server has no such permission (any seller may override a price, any member may close his store's day); V1 allowed both to employees.
  - `[low]` `[patch]` Intent: history only partly loaded — same fix as the history row (365 days, 10 000 per shop).
  - `[medium]` `[patch]` Intent: tests only on pure helpers — same group as the verification rows.
  - `[false]` `[reject]` Intent: receipt not specific — POS rows use the same ticket templates/print/PDF as invoices (`renderInvoiceHtml` reads the row).
  - `[false]` `[reject]` Intent: additions beyond the list — consequences of the intent (no failure banner, French messages), not defects.
  - `[medium]` `[patch]` NFR11: `useLocalInvoices` not memoised → every derived memo recomputes per render — `useMemo` on the query data.
  - `[medium]` `[defer]` NFR11: whole `invoices` table observed by several consumers, no bounded queries / pruning — routed to mp04-parite-restante (Part P09) (local store and sync).
  - `[medium]` `[defer]` NFR11: offset paging on a non-unique sort instead of the existing keyset delta (`SaleDeltaProvider`, `idx_sales_store_employee_sync`) — routed to mp04-parite-restante (Part P09); short-window paging patched here.
  - `[medium]` `[patch]` NFR11: `syncSales` called outside the single-flight guard — writes serialized (same fix as the Edge row).
  - `[low]` `[patch]` NFR11: per accepted sale the whole users table is read — sellers map from the current user only.
  - `[medium]` `[patch]` NFR11: `['sales','summary']` not invalidated by invoice writes — key moved under the `invoices` prefix.
  - `[low]` `[reject]` NFR11: shops synced one after another — bounded by shops (2–7), parallelism adds complexity.
  - `[low]` `[patch]` NFR11: pending-writes scan per page — computed once per sync.
  - `[false]` `[reject]` NFR11: `localeCompare` in comparators — p ≤ a few hundred products per shop; no measurable cost.

## Design Notes

Patterns. **Read-model mirror** (CQRS-style): the server's sales are projected into the existing local read model (`invoices`), so screens stay on one query path and work offline; the projection is a **pure mapper** (`sale-mirror.ts`) plus a thin IO sync. **Strategy by module state** for dedup (invoicing active → invoice wins; inactive → sale wins). **Ports and adapters** backend: a read port on the shared revenue capability, scope decided once by `SalesReadScope`. POS cart: a **module-level store** (survives leaving the screen, like V1's provider) with pure total/discount/change functions.

Costs. Sales sync: per shop, one page of 100 for the incremental window (yesterday → today) at each opportunistic sync; a full window (365 days, pages of 100, ≤ 2 000 rows per shop) at most every 12 h or on first run. Writes per page: 3 local queries (`id IN`, `sale_id IN`, customers/users `id IN`) and one `database.batch` — no per-row lookup. `/sales/summary`: one aggregate statement on the revenue relations, predicates on `occurred_at`/`store_id`/`employee_id` pushed into each branch (`idx_sales_store_occurred`-style indexes already used by the dashboard); react-query cached 30 s. Best sellers: one O(rows × items) pass over local rows in a memo, then sort O(p log p). Closure preview: one pass over today's local rows.

Example row (sale → `invoices`): `{id: sale.id, source:'pos', sale_id: sale.id, type:'sale', status: COMPLETED→'paid' | CANCELLED→'cancelled' | PENDING_VALIDATION→'pending', sale_status, total: totalAmount, discount: discountAmount, subtotal: Σ item.subtotal, initial_payment: total, payment_method: cash|mobile_money, mobile_money_ref, items: [{id: item.id, productId, name, quantity, unitPrice: appliedUnitPrice, total: subtotal}], sale_date: local YYYY-MM-DD of occurredAt}`.

## Verification

**Commands:**
- `cd keevo/backend && mvn -q test -Dtest='SaleSummaryControllerTest'` then `-Dtest='JdbcSalesSummaryTest'` then the PostgreSQL test -- expected: pass (one class at a time).
- `cd /var/tmp/keevo-e2e/bref-parite && pnpm test` -- expected: all pass.
- `pnpm exec tsc --noEmit` -- expected: no error in changed files (42 pre-existing); `pnpm lint` -- no new problem (baseline 5).

**Manual checks (if no CLI):**
- Release APK on `emulator-5554`, backend restarted with messaging off, scenarios filmed (`videos/P03-*.mp4`, index `videos/P03.md`), DB effects checked, screenshots read.

## Auto Run Result

**Summary.** POS sales of a V1 company (invoicing disabled by V50) are visible again in the RN app: `/sales/history` is mirrored into the local `invoices` table as `source='pos'` rows (one row per sale; invoicing on → the automatic invoice wins, off → the sale wins; unknown module state → previous behaviour), V1 history included (first run 365 days / up to 10 000 sales per shop, 31-day refresh every 12 h, today/yesterday at each sync). Revenue figures come from the new additive `GET /api/v1/sales/summary` (single revenue source, 20-9: bridged sale counted once), local only offline. Sale detail: Mobile Money reference, cancel (sync same day; owner online REST `/sales/{id}/cancel` for an earlier day, reason ≥ 10), quantity correction (owner, `/correct`), pending sales validate/cancel. POS: kept cart (cleared at logout), best sellers first, category chips, typed quantity, negotiated price with "modifié", discount FCFA or %, amount received + change due, "Vider", "Créer « … »" from the search (owner/admin). "Cette semaine" period (Ventes and Accueil). Members: "Mes ventes du jour" card and "Clôturer la journée" with a preview (cash / mobile money / pending / top) before confirming; sync refusals show the server's French message.

**Commits.**
- Backend (`refonte/modulaire`, pushed origin + origin2, develop fast-forward): `51344bb4` (GET /sales/summary), `aee5148c` (review: period bound tests); docs `74e5e56f`.
- App (AI/bref `feat/parite-keevo-v1`, pushed origin): `57f3028` (implementation), `feeb3ce` (review fixes).

**Files changed (main).**
- Backend: `commerce/sale/domain/port/out/SalesSummaryPort`, `adapter/out/persistence/impl/JdbcSalesSummary`, `adapter/in/rest/SaleSummaryController` + `dto/SaleSummaryDto`; tests `SaleSummaryControllerTest` (9), `JdbcSalesSummaryTest` (2), `RevenueSourceAcceptancePostgresIntegrationTest.salesSummaryBridgedOnce`.
- App: schema v19 + migration + model (`source`, `sale_status`, `mobile_money_ref`); `lib/database/sale-mirror.ts` (pure mapping/dedup/ranking/preview/cancel route/correction); `lib/database/sync.ts` (`syncSales`, serialized `writeSaleRows`, invoices gating and bridged cleanup); `features/dashboard/utils/module-state.ts`, `use-module-access.ts`; `features/invoice/hooks/use-sales-stats.ts`, `use-sale-actions.ts`; Sales tab, home, sale detail, day closure, POS screen + `use-pos-cart.ts` / `pos-cart.ts`; `lib/sdk/sync-refusal.ts`; product form `name` prefill; fr/en keys; tests `sale-mirror`, `pos-cart`, `pos-cart-store`, `module-state`, `report-aggregations` (+ `scripts/alias-hooks.mjs`).

**Review findings.** 61 rows (high 0, medium 28, low 25, false 8): patched — unknown module state no longer destroys invoices, history windows/caps and paging, offline-created shops skipped, serialized writes, field-by-field row comparison, revenue key under `invoices`, `/invoices/stats` kept for a pos-less tenant, memoised local rows, closure preview (paid sales, cash only for cash, seller label), cart cleared at logout, category/quote resets, "Toutes" count, cancelledBy, plurals, tests (module state, refusal text, week start, local aggregates, cart store, closure preview, period bounds). Deferred → `mp04-parite-restante` Part P09: mirror IO untested (no WatermelonDB harness), offset paging vs the existing keyset delta, whole-table local observation. Split-off goal → Part P06: seller draft product created at the POS with pending validation (lot B item 9 second half). Rejected with reasons in the triage log (10-year "all time", phone time zone, stale kept-cart prices, rare guards, `/sales/summary` vs `/dashboard/summary`, permission gates the server does not have, false claims on pending status / cache key / correction).

**Follow-up review recommendation: true.** More than two medium entries patched (28 medium rows, 0 high). Unverified risk: the mirror's IO paths (concurrent sync + accepted-sale writes, bridged-invoice cleanup) rest on device runs only, and the 100-page first read was not exercised on a shop with thousands of sales (prod pilot store: 2 032 sales in 2 months).

**Verification.**
- Backend, one class at a time: SaleSummaryControllerTest 9/9, JdbcSalesSummaryTest 2/2, RevenueSourceAcceptancePostgresIntegrationTest green (subagent run).
- App: `pnpm test` 53/53; `tsc` 42 errors (baseline, none in changed files); `pnpm lint` 5 problems (baseline).
- Device: release APK of `feeb3ce` on emulator-5554, backend `51344bb4` code with messaging noop. Clips P03-01…08 (pre-review build) and P03-09…12c (review build), index `test-artifacts/parite-v1-bref-2026-11-28/videos/P03.md`, all OK: V1 history from 23/11 + new sale in Ventes and home (= `/sales/summary` = `/dashboard/summary` todayCA), invoicing on → one line per sale then off → sale rows again without duplicate, earlier-day owner cancel (`CANCELLED`, stock restored), correction, pending sale validated, % discount / negotiated price / typed quantity / change due (DB: discount 8 550, applied price 4 000), Awa's refused cancel (French message), Awa and paul.vendeur "Mes ventes du jour" + closure preview + closure row, cart emptied after logout. Screenshots read.
- Fixtures at the end: invoicing `activated=false`, Awa `username` NULL and password unchanged, paul.vendeur deactivated again with his original password hash; test sales/closures documented in `videos/P03.md`.

**Residual risks.** Closure preview = sales known to the phone for today; the server closure also catches up earlier unclosed days (unchanged server rule). The module list is cached 10 min (one `/invoices` 403 right after switching invoicing off; module switching is P04). A sync started before login shows the "Certaines données…" banner for ~1 min (pre-existing, P09 durable sync). The preview card still reads "1 vente(s)" (existing closure key). Not filmed: "Créer « … »" from the POS search, typed quantity above stock (unit-tested). iOS not tested.
