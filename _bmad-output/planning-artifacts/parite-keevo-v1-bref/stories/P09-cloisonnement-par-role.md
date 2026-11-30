---
title: 'P09 — Cloisonnement par rôle (each member sees and does only what their role allows, screens and API)'
type: 'feature'
created: '2026-11-30'
status: 'done'
baseline_revision: 'e385540cf8701f7eecd150f5bd3760c2b9781508'
backend_baseline_revision: 'e529c2619b37aebaf976432ed9a7cc3a55638d89'
review_loop_iteration: 0
followup_review_recommended: true
context:
  - '{project-root}/_bmad-output/planning-artifacts/parite-keevo-v1-bref/SPEC.md'
  - '{project-root}/_bmad-output/planning-artifacts/parite-keevo-v1-bref/stories/design-bref-reference-P08.md'
warnings: ['oversized', 'multiple-goals']
deferred: []
---

<intent-contract>

## Intent

**Problem:** Product owner, 2026-11-30: everyone must see and do only what their role allows, on screens and on the API. The 2026-11-30 audit (API probes + Redmi as employee Awa, tenant `kv_6s0qob`, store Akwa) found the API mostly tight but: (1) the app honours custom-role (19-14) permissions only for `PURCHASE_PRICE_VIEW`, `PRODUCT_MERGE`, `INVENTORY_SESSION_MANAGE` — `EXPENSE_VIEW/CREATE/DELETE`, `FINANCE_VIEW`, `SALE_CANCEL`, `TEAM_MANAGE`, `STORE_SALES_VIEW`, `SALE_CREATE` are ignored (owner-only tiles, cancel button shown to every non-viewer, team list empty for a delegate, store sales never re-read when the right changes); (2) `/roles/me` is kept 10 min and persisted, so stale rights can be shown and even granted; (3) reserved pages opened by direct link (`bref-point://roles`, `/audit`, `/expense`…) render for an employee; (4) backend `SupplierController` and the supplier sync ops accept writes from any role (an employee archived a supplier); (5) `GET /sync/devices` lists every device of the company to any member.

**Approach:** One pure access module in the app computes every right from (role, permissions) where permissions come from a `/roles/me` read made in this app session (a persisted copy can only narrow the built-in defaults, never widen them); tiles, buttons, tab bar, sync and a `withAccess` route guard all read it. Permissions are re-read on foreground, network return, cache restore, any 403, and on opening a guarded screen. Backend: supplier writes (REST + sync) for OWNER and MANAGER only, `/sync/devices` limited to the caller's own devices for non-owners.

## Boundaries & Constraints

**Always:**
- App in `/var/tmp/keevo-e2e/bref-parite`, branch `feat/parite-keevo-v1` (only branch pushed). Bref design (`components/ui/bref-kit.tsx`, `AppButton`, `ScreenHeader`, `AppScreen`), colours untouched, French labels, no technical data on screen, `scripts/design-guard.test.mjs` green. Pure logic in `.ts` without React Native imports, tested in `scripts/*.test.mjs` (Node 24 type stripping, `scripts/alias-hooks.mjs`).
- Rights = exactly the server rules: owner = everything; member = built-in defaults of its role, or its custom role's codes, always limited to its store (the server forces the store; the app never offers another store to a member).
- Built-in defaults mirror `keevo/backend/src/main/resources/keevo/modules/*/module.json` `rolePermissions`: MANAGER `SALE_CREATE, SALE_CANCEL, STORE_SALES_VIEW, PURCHASE_PRICE_VIEW, PRODUCT_MERGE, INVENTORY_SESSION_MANAGE, TEAM_MANAGE, INVOICE_VIEW, INVOICE_CREATE, INVOICE_SEND, DOCUMENT_STORE_VIEW`; EMPLOYEE `SALE_CREATE, INVOICE_VIEW, INVOICE_CREATE, INVOICE_SEND`; VIEWER `STORE_SALES_VIEW, INVOICE_VIEW, DOCUMENT_STORE_VIEW`.
- Effective member permissions: fresh `/roles/me` (fetched after app start) → that list; otherwise persisted copy → defaults ∩ persisted; otherwise defaults. Offline keeps the V1 employee functions (POS etc.).
- Backend additive and V1 2.0.1 compatible: reads unchanged; V1 employees never had the supplier screen (V1 `_ownerOnlyPrefixes`). Tests run per package. Push origin + origin2, fast-forward `develop`. Never deploy.
- FUS-NFR11: no per-row request loops; `/sync/devices` filtered in SQL; permission reads deduplicated by react-query.

**Never:**
- Change product create/edit/archive/price rights of an employee (V1 behaviour, owner decision pending).
- Grant any right from a persisted `/roles/me` copy; change Bref colours; open share sheets / WhatsApp on the Redmi; touch tenant `kv_11b5zm` or prod; touch other branches of AI/bref.
- Change REST `POST /sales/{id}/cancel` (owner, earlier day) or the V1 role mapping.

## I/O & Edge-Case Matrix

| Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----------|--------------|---------------------------|----------------|
| Plain employee | Awa EMPLOYEE, no custom role | Modules: catalogue, stock, transfers, inventory, day closure, report history; no Dépenses / Finance / Équipe / Fournisseurs; no « Annuler la vente » | — |
| Custom role on Akwa | EXPENSE_VIEW/CREATE, FINANCE_VIEW, SALE_CANCEL, STORE_SALES_VIEW, TEAM_MANAGE, PURCHASE_PRICE_VIEW | Dépenses (Akwa, add, no delete), Finance (Akwa only, no store picker), Équipe (Akwa employees/viewers, add seller/viewer, no role/store change), cancel on today's completed sale, Ventes shows all Akwa sales, buy prices | server refusal shown in French |
| Right removed | owner removes the custom role | on next foreground / screen open / reconnect / 403 the tiles and buttons disappear; store sales of others purged and own sales re-read | — |
| Stale cache | app restarted offline with a persisted list wider than defaults | only defaults ∩ persisted apply | — |
| Direct link | `bref-point://roles`, `/audit`, `/exports`, `/user/<id>`, `/expense`, `/finance`, `/profitability`, `/advanced-reports`, `/reports`, `/alerts`, `/company-profile`, `/plan`, `/connected-tools`, `/messages`, `/marketing`, `/shops` tab, `/shop/add`, `/suppliers` as employee | Bref « Accès réservé » screen with reason and « Retour » button; no request of the reserved screen fires | permission read pending → loader; offline and not owner → denied unless defaults allow |
| Supplier write | EMPLOYEE/VIEWER `POST/PATCH/DELETE /suppliers`, sync `CREATE/UPDATE/ARCHIVE/UNARCHIVE_SUPPLIER` | 403 FORBIDDEN / REJECTED `FORBIDDEN` « Seuls le propriétaire et le gérant gèrent les fournisseurs » ; OWNER/MANAGER unchanged ; GET unchanged | — |
| Devices | EMPLOYEE `GET /sync/devices` | only rows with `userId` = caller; OWNER sees all | — |

</intent-contract>

## Code Map

App (`/var/tmp/keevo-e2e/bref-parite`):
- `features/authentication/hooks/use-my-permissions.ts` -- `/roles/me` query (10 min, persisted). Add freshness (`dataUpdatedAt >= APP_STARTED_AT`), `staleTime` 30 s, `refetchOnWindowFocus`, export `ensureFreshPermissions()` (non-hook, for sync) and `invalidateMyPermissions()`.
- NEW `features/authentication/utils/access-rules.ts` -- pure: `PERMISSIONS`, `ROLE_DEFAULTS`, `effectivePermissions(role, fresh, persisted)`, `accessRights(role, permissions)` (canSell, canCancelSaleToday, canSeeStoreSales, canSeeExpenses/canCreateExpense/canDeleteExpense, canSeeFinance, canManageTeam, canManageSuppliers, isOwner), `canManageMember(actor, target)`, `ROUTE_RULES` + `routeDecision(rule, ctx)`, `salesScopeKey`.
- NEW `features/authentication/hooks/use-access.ts` -- hook: current user + stored role + permissions → rights + status (`ready | pending`).
- NEW `components/access-guard.tsx` -- `withAccess(Screen, rule)` + `AccessDenied` (AppScreen, ScreenHeader, `EmptyState` from bref-kit, AppButton « Retour »).
- `app/**` route files listed in ROUTE_RULES -- wrap default export with `withAccess`.
- `features/dashboard/hooks/use-module-items.ts:226-290` -- expense / finance / users / suppliers tiles from `accessRights`.
- `features/dashboard/utils/tab-rules.ts:38` + `app/(tabs)/_layout.tsx:49` -- `canSell` also needs `SALE_CREATE`.
- `features/invoice/screens/invoice-detail-screen.tsx:223` -- `canCancelPos`: owner as today; member needs `SALE_CANCEL` and a sale of today.
- `features/expense/screens/expense-list-screen.tsx:58,91`, `expense-form-screen.tsx:33,126,131`, `features/expense/hooks/use-can-see-expenses.ts` -- owner-only → rights; member store = `currentUser.shopId`.
- `features/finance/screens/finance-screen.tsx:41,61,83` -- owner-only → `canSeeFinance`.
- `features/user/screens/users-screen.tsx:69`, `user-detail-screen.tsx:58-61,368`, `user-form-screen.tsx:44,77,104-119,162-168` -- `isAdmin` → team delegate (`canManageTeam` && !owner): add seller/viewer in own store, edit profile/password/deactivate of own-store seller/viewer, no role/store/custom-role change.
- `lib/database/sync.ts:610-640` (`currentUserScope`, `syncUsers`) -- team pulled for owner or delegate; `syncSales` (~:495) scope key includes the store-sales right; a change purges synced POS sales rows without pending writes then re-reads from scratch.
- `lib/account-status/account-watch.ts:71` -- add `MY_PERMISSIONS_KEY` to `ACCOUNT_STATE_KEYS`.
- `lib/sdk/api/api.interceptor.ts:26-35` (`setErrorResponseListener`) -- 403 without module/suspension code → `invalidateMyPermissions()` (throttled 5 s).
- `features/supplier/screens/suppliers-screen.tsx:23`, `supplier-detail-screen.tsx:25` -- keep owner/admin, read from rights.
- `features/product/hooks/use-catalog-rights.ts` -- uses the effective permissions.

Backend (`keevo/backend/src/main/java/com/keevo`):
- `crm/contact/adapter/in/web/SupplierController.java:49,95,110` -- method-level `@PreAuthorize("hasAnyRole('OWNER','MANAGER')")` on POST/PATCH/DELETE.
- `crm/contact/adapter/in/sync/SupplierSyncHandler.java`, `CreateSupplierSyncHandler.java` -- refuse non OWNER/MANAGER with `DomainException(ErrorCode.FORBIDDEN, …)` (pattern: `sync/sync/application/handler/CategorySyncHandler.java:109`, `CurrentActor.isOwner()/isManager()`).
- `sync/sync/adapter/in/rest/SyncController.java:317-344` + `sync/sync/domain/port/out/UserSyncStateRepository.java:67` + `adapter/out/persistence/impl/UserSyncStateRepositoryAdapter.java:54,107` -- `findAllByTenantIdAndUserId` (index `idx_user_sync_state_user`), used when the caller is not owner.
- Tests: `src/test/java/com/keevo/crm/contact/adapter/in/sync/*SupplierSyncHandlerTest`, `crm/contact/adapter/in/web/` (new `SupplierControllerSecurityTest`, pattern `catalog/category/adapter/in/web/CategoryControllerSecurityTest`), `sync/sync/adapter/in/rest/SyncControllerDevicesTest`, `UserSyncStateRepositoryAdapterTest`.

Tools: `/tmp/claude-1000/…/scratchpad/k.py` (`login`, `login_emp`, `call`), `probe1-3.py`; matrix goes to `_bmad-output/test-artifacts/parite-v1-bref-2026-11-28/roles-matrix/`.

## Tasks & Acceptance

**Execution:**
- `keevo/backend/.../SupplierController.java` -- writes OWNER/MANAGER -- V1 owner-only screen, Bref manager manages suppliers (SPEC rule 3).
- `keevo/backend/.../SupplierSyncHandler.java`, `CreateSupplierSyncHandler.java` -- same rule before any read; tests for EMPLOYEE/VIEWER rejected, MANAGER applied.
- `keevo/backend/.../SyncController.java` + repository port/adapter -- own devices for non-owners; tests.
- `features/authentication/utils/access-rules.ts` + `scripts/access-rules.test.mjs` -- pure rules, I/O matrix, route table coverage (every rule-mapped route file wraps `withAccess`).
- `features/authentication/hooks/use-my-permissions.ts`, `use-access.ts`, `lib/account-status/account-watch.ts`, interceptor listener -- freshness.
- `components/access-guard.tsx` + route files -- guard.
- Tiles, tab rules, invoice detail, expense, finance, users, supplier, catalog rights screens -- read `accessRights`.
- `lib/database/sync.ts` -- team pull for delegate, sales scope key + purge.
- i18n `lib/i18n/locales/{fr,en}/*.json` -- « Accès réservé » texts.
- `_bmad-output/test-artifacts/parite-v1-bref-2026-11-28/roles-matrix/matrix.py` + `MATRIX.md` -- replayable API matrix (plain employee, custom role per right, manager), no secrets.

**Acceptance Criteria:**
- Given Awa without custom role, when she opens Modules / a POS sale / each reserved direct link on the Redmi, then only her V1 functions show, no cancel button, and every reserved link shows « Accès réservé » (screens/P09/a-*).
- Given a test custom role on Akwa with EXPENSE_VIEW/CREATE, FINANCE_VIEW, SALE_CANCEL, STORE_SALES_VIEW, TEAM_MANAGE, PURCHASE_PRICE_VIEW assigned while Awa's app is open, when she brings the app to the foreground, then each module/action appears limited to Akwa without waiting 10 min (screens/P09/b-*).
- Given the role removed, when the app returns to the foreground, then all of it disappears and Ventes shows only her own sales (screens/P09/c-*).
- Given the owner, when he walks the same screens, then nothing changed (screens/P09/d-*).
- Given the API matrix replayed after the change, then each right opens exactly its resource on Akwa, supplier writes are 403 for EMPLOYEE, `/sync/devices` returns only the caller's devices, everything else unchanged.
- Given the end of the tests, then test data is restored (Awa without custom role, test roles deleted, no test product/supplier/expense left) and the Redmi is logged in as the owner.

## Spec Change Log

## Review Triage Log

### 2026-11-30 — Review pass
- verdicts: 44 findings — high 0, medium 9, low 18, false 15, maybe-false 2
- findings:
  - `[low]` `[patch]` (FUS) owner/member device lists load every tenant/user row then filter the 30-day window in Java — window pushed into SQL for both queries.
  - `[low]` `[patch]` (FUS) purgeMirroredSales loads every POS row then filters the skip set in JS — skip set moved into the query (Q.notIn), one batch destroy.
  - `[low]` `[patch]` (FUS) syncUsers/syncExpenses resolve the role twice — one currentRights() per function with pure gates.
  - `[low]` `[reject]` (FUS) supplier writer rule written twice (SpEL + SupplierWriteAccess) — both documented as the same P09 rule and pinned by SupplierControllerSecurityTest and both handler tests; unifying needs a new shared bean (more than a direct correction).
  - `[low]` `[patch]` (FUS nit) user-detail canSeeActivity bypasses accessRights — now rights.isOwner || rights.isTeamDelegate (canDelete stays owner-only, same as the server).
  - `[false]` `[reject]` (FUS nit) withAccess refresh redundant with refetch-on-mount — it also covers a restored copy younger than 30 s; harmless join (cancelRefetch false).
  - `[false]` `[reject]` (Intent a) /leaderboard and /stock-movements not wrapped — both already refuse in-screen in Bref style (leaderboard « Classement non partagé » EmptyState on 403, stock-movements ownerOnly EmptyState); settings/modules read-only for members.
  - `[false]` `[reject]` (Intent b) no server « access changed » signal consumed — the backend has none for custom roles (only SESSION_REVOKED on built-in role change, already handled by logout); re-read on foreground (30 s), reconnect, restore, permission-type 403 and guarded-screen open covers it.
  - `[false]` `[reject]` (Intent c) bounded reading of « never grant from a stale copy » — a persisted copy can only narrow the role's built-in defaults; the defaults are what the server grants the base role, needed offline for V1 employee functions (SPEC rule 2).
  - `[false]` `[reject]` (Intent d) STORE_SALES_VIEW not on the Ventes screen — the Ventes screen reads the local mirror; the right is enforced by the sync scope + purge, verified on the Redmi (14 → 18 → 14 sales).
  - `[medium]` `[patch]` (Intent e / VG1) useAccess status formula untested — extracted to pure accessStatus() and tested; component render deferred-free: no RN render tooling, covered by Redmi scenarios a–d.
  - `[false]` `[reject]` (Intent f) manager on suppliers undocumented — SPEC.md product rule 3 (« Owner-only V1 functions stay owner (+ admin where the API allows) ») and the Bref app already let the manager manage suppliers.
  - `[false]` `[reject]` (Intent g) scope additions (marketing, messages, plan, shops…) — consistent with the open-ended « réglages propriétaire… » and with the existing owner-only tiles and server rules.
  - `[medium]` `[patch]` (Blind) CREATE_SUPPLIER replay after losing MANAGER returns REJECTED instead of idempotent APPLIED — check moved after the idempotency read, before any write; replay test added.
  - `[low]` `[reject]` (Blind) suppliers decided by role, not permission — no SUPPLIER_* code exists on the server; intent asked for owner (+ manager).
  - `[low]` `[patch]` (Blind) superadmin treated as supplier writer in the app but refused by the server — canManageSuppliers = owner or admin.
  - `[false]` `[reject]` (Blind) app hides supplier read screens from members — intent: V1 supplier screen owner-only, only the API reads stay open for V1 2.0.1.
  - `[medium]` `[patch]` (Blind) owner-only app/shop/[id]/edit not guarded — wrapped with withAccess('owner'), added to ROUTE_RULES. invoice/[id]/validate and edit are quote screens (invoicing), not owner-only: false for those.
  - `[medium]` `[patch]` (Blind / Edge E9) mirrored expenses stay after EXPENSE_VIEW removal — local expenses purged when a non-owner may not pull them. Team rows: low, own-store names also shown on sales, route guarded — not purged.
  - `[low]` `[patch]` (Blind) purgeMirroredSales loads every row — same fix as FUS #2. DOCUMENT_STORE_VIEW: invoicing disabled for V1 tenants and documents are not pulled by syncSales — false for that part.
  - `[false]` `[reject]` (Blind) forced sync misses rights changed while the app was closed — the sales scope key is persisted in salesPullState, so the first sync after start detects the flip and purges.
  - `[medium]` `[patch]` (Blind) expense form: member shopId from the URL; view-only member gets editable fields — shopId forced to the member's store, fields read-only without EXPENSE_CREATE. (Server PUT requires EXPENSE_CREATE — that part false.)
  - `[false]` `[reject]` (Blind / Edge) tabRules ignores a VIEWER custom role with SALE_CREATE — the server keeps only *_VIEW codes for a VIEWER custom role (ModulePermissions.permissionsOf).
  - `[low]` `[patch]` (Blind) user-detail canSeeActivity raw role — same fix as FUS nit.
  - `[low]` `[reject]` (Blind) delegate shown buttons for a member holding TEAM_MANAGE — rare (a second delegate in the same store), server refuses with a French message; fixing needs the target's custom role in the list.
  - `[false]` `[reject]` (Blind) /sync/devices restricts managers too — intent: « un non-propriétaire ne voit que ses propres appareils »; team devices stay available through /employees/{id}/sessions (team rule).
  - `[low]` `[reject]` (Blind) test-code duplication / missing OWNER PATCH and SUPER_ADMIN cases — cosmetic; owner paths are exercised by the existing controller tests and the API matrix (owner phase).
  - `[low]` `[reject]` (Blind) 403 listener registered at module import — the module is imported by features/authentication/index.ts at app start (root layout), before any request.
  - `[low]` `[reject]` (Blind) « today » from the device clock for cancel — the server stays the arbiter (SALE_CANCEL_NOT_SAME_DAY shown in French); a timezone-aware rule would add complexity for a midnight edge.
  - `[medium]` `[patch]` (Edge E1 / E12) clock moved back makes a restored copy count as fresh — freshness now tracks reads done in this session (pure permissionsFromCache, tested), not wall-clock timestamps.
  - `[false]` `[reject]` (Edge E2) pending status but stale rights satisfy the rule → screen mounts — stale rights are defaults ∩ copy, never wider than the base role the server grants.
  - `[medium]` `[patch]` (Edge E3) delegate deep-link to edit an unmanageable member gets the form — edit mode renders AccessDenied when canManageMember is false.
  - `[low]` `[reject]` (Edge E4) delegate with null shopId — every store member has a store (employees.store_id NOT NULL).
  - `[false]` `[reject]` (Edge E5) delegate edit sends role — PATCH /employees/{id} DTO has no role; the same storeId passes requireNoStoreChange.
  - `[false]` `[reject]` (Edge E6) viewer custom role SALE_CREATE — see above.
  - `[low]` `[reject]` (Edge E7) finance member before profile loads shows empty state — sub-second flash, profile is cached.
  - `[low]` `[reject]` (Edge E8) purge then pull failure leaves history empty until next sync — transient, next sync re-reads from scratch; rollback adds a second store of rows.
  - `[medium]` `[patch]` (Edge E9) mirrored team/expenses after right removal — see Blind row (expenses purged).
  - `[maybe-false]` `[reject]` (Edge E10) profile not cached → permissions key null → defaults — sync runs online and ensureFreshPermissions re-reads before gating; would only be low (defaults are the base role's server rights).
  - `[false]` `[reject]` (Edge E11) « any 403 » claim — module/suspension/device/plan/quota refusals say nothing about permissions; excluded on purpose.
  - `[medium]` `[patch]` (VG2) freshness classification untested — permissionsFromCache extracted and tested (same as E1).
  - `[low]` `[patch]` (VG3) sync gates untested — pure canPullTeam/canPullExpenses tested; purge decision already pure (salesScopeFlipped).
  - `[maybe-false]` `[reject]` (VG4) ROLE_DEFAULTS can drift from the server manifests (other repo) — matches today (checked by hand); a cross-repo check needs CI infrastructure; would be low.
  - `[low]` `[reject]` (VG other) super-admin on /sync/devices — endpoint not open to SUPER_ADMIN.

## Design Notes

Pattern: **policy object** (one pure `accessRights` function = single source of truth, mirrors the server's `ModulePermissions.permissionsOf`) + **guard decorator** (`withAccess` HOC per route, declarative table checked by a test so a new reserved route cannot be forgotten). Freshness uses react-query's own cache: `dataUpdatedAt` versus a module-level `APP_STARTED_AT` distinguishes a read of this run from a restored one, without a second store; invalidation sources are focus, reconnect, restore, 403.

Cost: permission read = 1 small GET, deduplicated, at most every 30 s per foreground; route guard O(1); `/sync/devices` one indexed SQL query (`tenant_id`, `user_id`); sales purge = one batch over the local `sales` rows of the account (no network loop), only when the store-sales right flips; team pull = one `GET /employees` page as today.

## Verification

**Commands:**
- `cd /var/tmp/keevo-e2e/bref-parite && pnpm test` -- expected: all pass (baseline 547 + new).
- `pnpm exec tsc --noEmit | grep -c 'error TS'` -- expected: ≤ 42; `pnpm lint` -- ≤ 5 problems.
- `cd keevo/backend && mvn -q test -Dtest='com.keevo.crm.contact.**.*Test'` then `-Dtest='SyncControllerDevicesTest,UserSyncStateRepositoryAdapterTest'` -- expected: green.
- `python3 _bmad-output/test-artifacts/parite-v1-bref-2026-11-28/roles-matrix/matrix.py` -- expected: every line OK.

**Manual checks:**
- Release APK versionCode 13 on the Redmi: scenarios a–d with screenshots in `screens/P09/`.

## Auto Run Result

Status: done

**Summary.** Role-based partitioning on screens and API. Backend: supplier writes (REST + sync) OWNER/MANAGER only, `/sync/devices` own devices for non-owners with the 30-day window in SQL. App: one pure access policy (`access-rules.ts`) driving tiles, tab « + », cancel button, expenses, finance, team delegation, suppliers, sync gates and a `withAccess` guard on 37 reserved routes; permissions re-read on foreground / reconnect / restore / 403 / guarded-screen open, a copy from an earlier session can only narrow the role defaults; store-sales right flips purge and re-read the sales mirror; expenses mirror purged when the right is lost.

**Commits.** Backend (Keevo `refonte/modulaire`): `2b59da7d` (impl), `e3af8dc0` (API matrix + Redmi captures), `59734afc` (review). App (AI/bref `feat/parite-keevo-v1`): `6a1c2da` (impl), `0c081cb` (review), `3b26e74` (Redmi-found defect: « Modifier le membre » by link for a member absent from the delegate's team showed an empty form — now « Accès réservé »).

**Files.** Backend: `SupplierController` (method-level PreAuthorize), `SupplierWriteAccess` (new) + `SupplierSyncHandler` / `CreateSupplierSyncHandler` (check after idempotency read), `SyncController` + `UserSyncStateRepository(Adapter)` (`findActiveByTenantId[AndUserId]`), tests (`SupplierControllerSecurityTest` new, supplier handler tests, `SyncControllerDevicesTest`, `UserSyncStateRepositoryAdapterTest`, `EmployeeScopePullPostgresIntegrationTest`). App: `features/authentication/utils/access-rules.ts` (new), `hooks/use-access.ts` (new), `hooks/use-my-permissions.ts`, `components/access-guard.tsx` (new), 37 route files, `use-module-items.ts`, `tab-rules.ts`, `(tabs)/_layout.tsx`, `invoice-detail-screen.tsx`, expense list/form + `use-can-see-expenses.ts`, `finance-screen.tsx`, users/user-detail/user-form screens, supplier screens, `lib/database/sync.ts`, `account-watch.ts`, `api.interceptor.ts`, i18n fr/en, `scripts/access-rules.test.mjs` (new), `scripts/module-state.test.mjs`.

**Review.** 44 findings (5 layers incl. FUS-NFR11): 0 high, 9 medium, 18 low, 15 false, 2 maybe-false. Patched: 9 medium entries and 9 low (see triage log). Rejected: 15 false and 9 low / 2 maybe-false with recorded reasons. Deferred: none (nothing routed). Plus one defect found on the Redmi after review, fixed in `3b26e74`.

**Follow-up review recommended: true** — 9 medium entries patched on a first pass. Specific unverified risk: the session-read freshness set (`permissionsFromCache`) and the local expenses purge were verified by pure tests and the role add/remove replay, but the offline-restart-with-wider-copy case (scenario c-03) was not replayed on the review build.

**Verification.** App: `pnpm test` 566/566, `tsc` 42 errors (baseline 42), `lint` 5 problems (baseline 5), design guard green. Backend: `com.keevo.crm.contact.**` and `SyncController*`/`UserSyncState*`/`SupplierControllerSecurityTest` green (per package). API matrix `roles-matrix/matrix.py --manager` 358/358 OK on the review backend. Redmi versionCode 13 (review build): `screens/P09/revue-01…12` all OK; earlier a–d captures on the first build. Test data restored (no P09 role, Awa without custom role, no test expense/supplier, manager hash restored), Redmi logged in as the owner.

**Residual risks.** First sync after the update re-reads each member phone's sales history once (scope key now in the sync state). Supplier management stays role-based (no server permission code). Employees still create/edit/archive products and change prices (V1 behaviour, owner decision pending).
