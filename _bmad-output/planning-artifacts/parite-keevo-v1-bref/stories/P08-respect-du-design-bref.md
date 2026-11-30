---
title: 'P08 — Respect du design Bref (Bref design language on every screen added or restyled in P01–P07)'
type: 'refactor'
created: '2026-11-29'
status: 'done'
baseline_revision: 'e17ed232482832eae369fbeb14b2d2e01c0136f4'
original_revision: '00daac21cd08b22d77bd53fc965e59758421a5c4'
review_loop_iteration: 0
followup_review_recommended: false
context:
  - '{project-root}/_bmad-output/planning-artifacts/parite-keevo-v1-bref/SPEC.md'
  - '{project-root}/_bmad-output/planning-artifacts/parite-keevo-v1-bref/stories/design-bref-reference-P08.md'
  - '{project-root}/_bmad-output/planning-artifacts/parite-keevo-v1-bref/stories/P06-couleurs-bref-origine.md'
warnings: ['oversized', 'multiple-goals']
deferred:
  - summary: >-
      Empty « Stock : » count for one product in the « Toutes les boutiques » product list after on-device stock writes.
    evidence: |-
      Seen once on the Redmi (Huile Mayor 1L) during the P08 pass; server 177, fresh emulator install shows 177. stockQuantity undefined reaches StockBadge. Routed to P05 (stock cache owner), settle by reading the catalog cache on the device.
      Resolved 2026-11-30 under P05 (app b949802, e9be171): not a cache — the label wrapped and was clipped in a one-line pill (font 0.81).
    location: >-
      features/product/hooks/use-product-catalog.ts:94
    severity: medium (unverified)
---

<intent-contract>

## Intent

**Problem:** Product owner, 2026-11-29: « il semble que tu aies rajouté les écrans de keevo, tous les écrans, mais j'ai l'impression que tu n'as pas respecté l'esprit de design de bref, sur la forme des boutons, des champs, etc. ». P01–P07 added ~108 files and restyled ~80 screens/components with ad-hoc shapes: chips wrapped on several rows, small hand-made pill buttons (« Réessayer », « Déconnecter »), checkbox lists, custom headers, banners, badges and empty states that do not exist in Bref. Two tutorial defects too: a warehouse creation refused by the server (`WAREHOUSE_ALREADY_EXISTS`) is silently turned into a blocked operation after the form closed, and the blocked-operation count must read the same on Profil and in « Historique des synchronisations ».

**Approach:** Derive the Bref design language from `00daac2` (reference file in context), turn its recurring inline patterns into a small reusable kit with the exact 00daac2 values (`components/ui/bref-kit.tsx`, exported from `@/components/ds`), and refactor every P01–P07 UI addition onto `AppButton` / `AppTextField` / `ScreenHeader` / `SectionCard`+`ProfileRow` / `AppBottomSheet` / `confirmDialog` and the kit. Add a guard test. Shop form: never offer a second warehouse; refusal stays explained in French.

## Boundaries & Constraints

**Always:**
- App code in `/var/tmp/keevo-e2e/bref-parite` (branch `feat/parite-keevo-v1`), French commit messages ending with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`, push only that branch to `origin`.
- Only code added or changed since `00daac2` is restyled (`git diff 00daac2 HEAD -- <file>`); code identical to 00daac2 is Bref by definition and stays.
- Behaviour, data, labels (fr/en keys), `accessibilityLabel`/`accessibilityRole`/`accessibilityState`, `testID`, navigation and offline logic unchanged.
- Colours only through existing tokens (`useColors()`, uniwind classes); no token value change; P06 snapshot test green; Keevo keeps its colours with Bref shapes, light and dark.
- A new element adopting a Bref pattern takes that pattern's colour roles (e.g. active chip = `secondary` fill), through tokens.

**Never:**
- No change to `constants/theme-tokens.ts` values, `global.css` colour values, invoice templates, backend, behaviour or copy; no new dependency; no hard-coded hex in screens; no videos.
- No Redmi share sheet / WhatsApp / dialer / export, no real sends, no tenant `kv_11b5zm`, no prod, no deploy, no other AI/bref branch, no `.env*` committed.

## I/O & Edge-Case Matrix

| Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----------|--------------|---------------------------|----------------|
| Second warehouse | owner opens « Nouvelle boutique », company already has a warehouse (any state) in the local shops | « Entrepôt » choice disabled with French hint naming the existing warehouse; « Boutique » selected | none |
| Warehouse refused anyway | stale cache, server answers 409 `WAREHOUSE_ALREADY_EXISTS` | French message « Vous avez déjà un entrepôt… » visible (blocked operation reason + flash when it blocks); never a silent return | entry lands in « Opérations bloquées » with French reason |
| Blocked count | 1 blocked op | Profil row « Opérations bloquées (1) » and Historique card « 1 opération bloquée » at the same moment | both from `useOutbox().blockedCount` |
| Theme | Bref light/dark, Keevo light/dark | same shapes, theme colours | none |

</intent-contract>

## Code Map

Reference values: `stories/design-bref-reference-P08.md`. Primitives (read-only unless noted): `components/ui/app-button.tsx`, `app-text-field.tsx`, `app-phone-field.tsx`, `app-card.tsx`, `app-chip.tsx`, `app-bottom-sheet.tsx`, `app-dialog.tsx`, `confirm-dialog.tsx`, `grouped-list.tsx` (`SectionTitle`, `SectionCard`, `ProfileRow`, `TINT`), `screen-header.tsx`, `add-fab.tsx`, `components/ds/index.ts` (add kit exports). Existing Bref-conform helpers to reuse: `features/product/components/filter-chips.tsx` (move into kit, keep re-export), `features/insights/components/module-header.tsx` (`ChoiceChips` → kit), `features/product/components/form-sheet.tsx` (stock-modal sheet pattern, keep), `features/product/components/stock-badge.tsx` (status pill values).

Deviation inventory (mechanical scan of lines added since 00daac2: hand-made `Pressable` buttons/chips, raw `TextInput`, off-scale radii 3/6/8/9/10/15/17/23/24/40, wrapped chip rows, checkboxes, custom banners/empty states):

- **G1 sync, account, system** — `features/sync/screens/blocked-operations-screen.tsx` (pill buttons « Réessayer/Supprimer/Rattacher », raw TextInput, Modal, radii 10/12), `devices-screen.tsx` (red pill « Déconnecter »), `sync-conflicts-screen.tsx`, `sync-history-screen.tsx` (nav cards → `SectionCard`/`ProfileRow`), `components/sync/sync-status-banner.tsx`, `components/account-deletion-banner.tsx`, `components/account-status-banner.tsx`, `components/module-lock-sheet.tsx`, `components/plan-gate.tsx`, `components/terms-acceptance.tsx` (checkbox radius 6), `components/ui/update-required-screen.tsx`, `components/ui/app-update-overlay.tsx`, `features/profile/screens/profile-screen.tsx`, `settings-screen.tsx` (theme/appearance pickers radii 8/9/10/14), `features/help/screens/feedback-screen.tsx`, `features/authentication/screens/{forgot-password,change-password,login-by-credentials}-screen.tsx`.
- **G2 insights, governance, dashboard** — `features/governance/screens/{audit,audit-detail,day-closure}-screen.tsx`, `features/insights/screens/{exports,leaderboard,product-profitability,profitability,report-history,report-history-detail,advanced-reports}-screen.tsx` (wrapped shop chips, checkbox list in exports), `features/insights/components/{period-picker,report-badges,time-choice}.tsx`, `features/dashboard/screens/{dashboard,my-modules,report-detail,reports}-screen.tsx`, `features/dashboard/components/{owner-overview,seven-day-chart}.tsx`.
- **G3 catalogue, stock, inventory, transfer** — `features/product/screens/{product-list,product-detail,product-form,product-import,categories,stock,stock-movements}-screen.tsx`, `features/product/components/{movement-row,product-tag,filter-chips,form-sheet}.tsx`, `features/inventory/screens/{inventories,inventory-report,inventory-session}-screen.tsx`, `features/transfer/screens/transfers-screen.tsx`, `features/transfer/components/new-transfer-modal.tsx`.
- **G4 sales, POS, contacts, shops, team, plan, notifications** — `features/pos/screens/pos-screen.tsx`, `features/invoice/screens/{invoice-detail,invoices}-screen.tsx`, `features/invoice/components/{invoice-card,add-invoice/step-articles,add-invoice/step-infos}.tsx`, `features/customer/screens/{customer-list,customer-detail,customer-edit}-screen.tsx`, `features/supplier/screens/{suppliers,supplier-detail,supplier-form}-screen.tsx`, `features/supplier/components/product-picker.tsx`, `features/shop/screens/{shops,shop-detail,shop-form}-screen.tsx`, `features/shop/components/warehouse-badge.tsx`, `features/user/screens/{users,user-detail,user-form,current-plan,plan,plan-payment}-screen.tsx`, `features/user/components/user-card.tsx`, `features/notification/screens/notification-screen.tsx`.
- Defect 1: `features/shop/screens/shop-form-screen.tsx:265-291` (type picker), `features/shop/hooks/use-shops.ts` (local shops incl. `storeType`), `lib/outbox/outbox-policy.ts:419` (French reason), `lib/outbox/outbox.ts` (block transition; flash on block for `create-shop`). Backend rule: `keevo/backend/.../CreateStoreService.java:67` (`existsByType(WAREHOUSE)`, any state).
- Defect 2: `features/profile/screens/profile-screen.tsx:58,197-200` and `features/sync/screens/sync-history-screen.tsx:53,153-157` both read `useOutbox()` (`lib/outbox/use-outbox.ts`) — verify on device, keep one source, add a test asserting both screens use it.
- Tests: `scripts/contrast.test.mjs` (P06 lock, must stay green), new `scripts/design-guard.test.mjs`.

## Tasks & Acceptance

**Execution:**
- `components/ui/bref-kit.tsx` -- create `FilterChips`, `SegmentedToggle`, `EmptyState`, `ListCard`, `StatusPill`, `TagPill`, `SearchField`, `Notice`, `DetailCard`+`KeyValueRow`, `SectionLabel`, `StatTile`, `OptionCard`, `ButtonRow`, `LoadingBlock` with the reference values, token colours, a11y props passthrough; export from `components/ds/index.ts`; `features/product/components/filter-chips.tsx` and `ChoiceChips` re-export/forward to the kit -- one source per pattern.
- G1–G4 files above -- replace hand-made buttons by `AppButton` (sizes/variants per reference), raw `TextInput` by `AppTextField`/`SearchField` (except the reference's allowed exceptions), headers by `ScreenHeader`, wrapped chip rows by one horizontal `FilterChips` row, checkbox lists by `OptionCard`/`ProfileRow` rows, ad-hoc cards/rows/badges/banners/empty states/loaders by kit pieces, off-scale radii/paddings/fonts to the reference scale; delete the ad-hoc components that become unused -- Bref look.
- `features/shop/screens/shop-form-screen.tsx` -- type picker as `OptionCard`s; disable « Entrepôt » when a local shop has `storeType === 'WAREHOUSE'` with hint `shop.type.warehouseExists` (fr/en, names it) -- defect 1.
- `lib/outbox/outbox.ts` -- when a queued `create-shop` (or any kind) becomes blocked while the app is in the foreground, show a French flash with the reason (`showMessage`, type danger) once -- defect 1 visible.
- `scripts/design-guard.test.mjs` -- fail on `<TextInput` or button-like `<Pressable` (inline style with `borderRadius` and (`backgroundColor` or `borderWidth`) plus a `<Text` child) in `features/**` and `components/**` files added/changed since 00daac2, unless the line above carries `// bref-design: <reason>`; plus a check that profile and sync-history read `useOutbox` -- guard.
- `lib/i18n/locales/{fr,en}/shop.json` -- `shop.type.warehouseExists`.

**Acceptance Criteria:**
- Given the P08 release APK in Bref light, when each screen of groups G1–G4 is opened, then buttons, fields, chips, cards, rows, headers, sheets, dialogs, badges, banners and empty states match the reference (side-by-side before / after / nearest original screen in `screens/P08/`, `P08.md` row « conforme oui »), also in Bref dark and Keevo light for the main ones.
- Given the same build, when the functional non-regression set (online sale, offline sale → kill → online, Awa V1 login, theme switch, sale cancel, POS change, product with free reference, stock entry, inventory, transfer + reception, day closure, audit list/detail, blocked operation, member edit, account deletion then cancel) and every form whose fields changed are played on the Redmi (exports on the emulator), then each works as in P07 and the DB shows the expected rows.
- Given `pnpm test`, `pnpm exec tsc --noEmit`, `pnpm lint`, then tests pass (contrast + design guard included) and no new tsc/lint error (baseline 42 / 5).

## Spec Change Log

### 2026-11-30 — Follow-up: Bref dropdown menu on the 7 other screens
- Trigger: Auto Run Result named risk (inline `DropdownSelect` checked on the audit screen only). Checked on the Redmi and emulator-5554 in Bref light, plus Bref dark and Keevo light: transfers, stock movements, leaderboard, profitability, report history, exports (online and phone/offline), and the audit screen again.
- Found:
  - Transfers (and every call site where the menu overflows its block above a list: stock movements, report history, profitability in a `FlatList` header): the menu was drawn on top and a tap on an option worked, but Android did not deliver the swipe to the menu, so the list behind scrolled instead. The stores after the 7th (Bonamoussadi, Bepanda, Magasin Logbaba, Boutique Akwa…) could not be reached.
  - Leaderboard, profitability, exports ×2: the pill read « Toutes » (`insights.profit.allStores`) where every other selector, and Bref's Dashboard, say « Toutes les boutiques ».
- Amended (app `8990a42`, `60488f6`, pushed):
  - `components/ui/bref-kit.tsx` `DropdownSelect`: same Bref look (pill, chevron 13, rows `px-4 py-3`, selected `bg-surface-secondary` + Outfit_600, radius 12, border, cap 280). The menu is now drawn in a transparent `Modal` layer, placed under the pill measured on screen (the status-bar height is added: `measureInWindow` counts from below it). It scrolls everywhere, always sits above the content, opens above the pill when there is less than 160 px below (exports at the bottom of the screen), and closes on a tap outside or on back.
  - `components/ui/dropdown-placement.ts`: pure placement rule, tested by `scripts/dropdown-placement.test.mjs` (4 tests).
  - The 4 pills use `common.allShops` (« Toutes les boutiques »).
- Verification: `pnpm test` 516/516, `tsc` 42, lint 5 (baselines). Release APK versionCode 9 on both devices. Screens `screens/P08/suivi-*` (`P08.md` « Suivi du 30/11 »).
- KEEP: the inline-menu look of the reference (no bottom sheet; VC6).

### 2026-11-30 — Closing pass: review of the dropdown fix and one-line text sweep
- Trigger: the dropdown fix (`8990a42`, `60488f6`) had not been through the build-auto review; the P05 « Stock : 177 » cut (label wrapped after « : » in a one-line pill on the Redmi, font 0.81, density 2) was fixed for the stock/margin badges only.
- Amended (app `7bf79ec6e929a30f6a13896f005a202263f39331`, `5ddec4db0ac127d2eac68de653a4a44ec8d4e615`, pushed):
  - `DropdownSelect`: status-bar offset moved to a pure tested rule (`pillTopInLayer`); placement bounded by the system bars (`useSafeAreaInsets`, the layer runs under the navigation bar); menu drawn only once the layer height is known; frame and layer height dropped when the window changes; keyboard closed before measuring; a touch on the menu itself no longer closes it; backdrop read « Fermer le menu »; dead `zIndex`/`elevation` wrappers removed on 6 screens; dead key `insights.profit.allStores` removed. Tests 4 → 8.
  - One-line text sweep over every `.tsx` changed since 00daac2 (184 files): 36 pill/counter containers (37 labels) given `numberOfLines={1}`; no colour change. Design guard extended: in code added since 00daac2, the text of a pill (`borderRadius` + `paddingVertical` 0–4, or `rounded-…` + `py-0…1`) or of a fixed-height counter (`minWidth` + `height` ≤ 24) must carry `numberOfLines` (detector tested; proven to flag the unfixed screens).
- KEEP: the Modal layer placed under the measured pill (scrolls everywhere, opens above at the bottom, closes on outside tap / back); the inline-menu look (VC6).


## Review Triage Log

### 2026-11-29 — Review pass
Layers: blind hunter, edge-case hunter, verification gap, intent alignment, FUS-NFR11 (5th), visual consistency vs the Bref reference (6th, owner-requested; screenshots avant/apres/ref in screens/P08).
- verdicts: 61 findings — high 1, medium 21, low 31, false 6, maybe-false 2 (7 descriptive intent-audit observations and 1 orchestrator device observation included)
- findings:
  - `[low]` `[patch]` BH1 SearchField clear button hard-coded « Effacer » — i18n key.
  - `[low]` `[patch]` BH2 ChoiceChips pills without radio role / checked state — role radio + radiogroup.
  - `[medium]` `[patch]` BH3 notifyBlocked shows `lastError` unfiltered — same presenter as the blocked-operations screen.
  - `[medium]` `[patch]` BH4 empty flash for unknown kind with null reason, no way to act — fallback label + tap opens Opérations bloquées.
  - `[medium]` `[patch]` BH5 outbox flash and warehouse rule only checked by source regex — pure helpers + executed tests (same root as VG1/VG2).
  - `[false]` `[reject]` BH6 functional changes bundled in a design story — the intent itself asks for both defect fixes; the WAREHOUSE→STORE reset only happens when the option becomes unavailable, the disabled card explains why.
  - `[low]` `[patch]` BH7 guard ignores className-styled hand-made buttons — detector extended to `rounded-` + `bg-`/`border` classes.
  - `[low]` `[reject]` BH8 guard skipped when 00daac2 is missing (shallow clone) — the repo has no CI; local clones carry the commit; making it fail would break any shallow checkout for no user harm.
  - `[false]` `[reject]` BH9 raw ActivityIndicator / bare cube empty state left — `ActivityIndicator color=primary` and the bare-icon empty state are the 00daac2 patterns themselves (reference « Loading », « Empty states (b) »); the product-list default branch is 00daac2 code.
  - `[medium]` `[patch]` BH10 drafts banner lost its chevron; sync banner chevron hack — Notice gets `onPress` + chevron (same as VC7).
  - `[medium]` `[patch]` BH11 KeyValueRow lost the row dividers of product-profitability / report-history detail — `divider` prop; audit-detail right-aligned values kept (Bref key/value style).
  - `[low]` `[patch]` BH12 DropdownSelect announces only its value — label « <titre> : <valeur> ».
  - `[false]` `[reject]` BH13 e2e selectors not updated — the replay tools are ad-hoc bench scripts driven by on-screen text, not a test suite; P08 device pass drives the new selectors.
  - `[medium]` `[patch]` BH14 three sm buttons forced into one row (blocked operations) — pair + full-width third (same as VC4).
  - `[low]` `[patch]` BH15 AppButton spinner colour on outline can vanish on Keevo dark — outline uses `outline` token.
  - `[medium]` `[patch]` BH16 product-import column mapping options moved to a clipping horizontal scroll — back to wrapped ChoiceChips (small fixed set).
  - `[low]` `[patch]` BH17 kit leftovers (no-op marginHorizontal, ButtonRow index keys, redundant filter) — removed / keyed by child key; `${color}0D` and `style as ViewStyle` rejected (tokens are 6-digit hex, no array styles passed); time-choice Apply `primary` is the reference's filter-Apply rule.
  - `[high]` `[patch]` EC1 Notice/pill tone info unreadable in Bref dark (onInfoSoft #BFDBFE on infoSoft #EFF6FF, locked by P06) — info tone moved to surfaceVariant/border/text tokens.
  - `[low]` `[patch]` EC2 duplicate of BH1.
  - `[medium]` `[patch]` EC3 burst of blocked entries overwrites flashes — one aggregated flash (same root as NFR1).
  - `[medium]` `[patch]` EC4 duplicate of BH4.
  - `[low]` `[patch]` EC5 warehouse option offered while local shops are still loading — disabled until loaded.
  - `[low]` `[patch]` EC6 guard misses untracked / renamed files — ls-files --others + --no-renames.
  - `[low]` `[patch]` EC7 duplicate of BH7.
  - `[low]` `[reject]` EC8 nested self-closing Pressable can widen the scanned body — only a false positive (loud, never silent), fix adds parsing complexity.
  - `[low]` `[patch]` EC9 DropdownSelect shows « — » when the value is not in the options — placeholder label.
  - `[low]` `[patch]` EC10 duplicate of BH2.
  - `[maybe-false]` `[reject]` EC11 a soft-deleted warehouse is not seen locally — would need the server to count soft-deleted stores (`existsByType` on the JPA entity's restriction); shops are deactivated, not deleted, in the app; if true only low (server refusal still explained by the new flash).
  - `[low]` `[patch]` EC12 duplicate of EC6.
  - `[medium]` `[patch]` VG1 notifyBlocked rules never executed by a test — pure helper in outbox-policy + outbox-runner tests.
  - `[medium]` `[patch]` VG2 one-warehouse rule never executed by a test — `existingWarehouseOf` in shop-rules + tests.
  - `[low]` `[reject]` VG3 duplicate of BH8.
  - `[low]` `[reject]` VG4 English title over French reason — refusal reasons are French by design (fr is the reference language, SPEC); other languages fall back.
  - `[false]` `[reject]` IA1 tests live at source-text level, intent at rendered level — rendered conformity is verified on devices (screens/P08, P08.md), the guard only prevents regressions.
  - `[false]` `[reject]` IA2 colour roles change (terms checkbox, sync banner, reattach chips, module sheet) — no token value changes, P06 snapshot green; new elements take the colour roles of the Bref pattern they adopt (spec Always).
  - `[low]` `[patch]` IA3 a11y of ChoiceChips — duplicate of BH2.
  - `[low]` `[patch]` IA4 warehouse rule based on the local list — duplicate of EC5/VG2.
  - `[medium]` `[patch]` IA5 blocked count logic unchanged — both already read `useOutbox().blockedCount`; the tutorial screenshots were taken 1 h 17 apart (20:55 vs 22:12) before and after the refused warehouse became blocked; checked on the device in the same minute after the fix (see Auto Run Result).
  - `[low]` `[reject]` IA6 verification artefacts outside the diff — they live in the Keevo repo (screens/P08, P08.md), produced by the device pass.
  - `[low]` `[reject]` IA7 ChoiceChips vs FilterChips a11y depends on call site — covered by BH2.
  - `[medium]` `[patch]` NFR1 O(N) flashes per replay burst — aggregated flush (same root as EC3).
  - `[low]` `[patch]` NFR2 ButtonRow index keys — duplicate of BH17.
  - `[low]` `[patch]` NFR3 POS draft-sheet chips lost keyboardShouldPersistTaps — prop on FilterChips.
  - `[medium]` `[patch]` VC1 Appareils connectés: five solid red full-width buttons, bare icon — outline sm + 44 px round thumb.
  - `[medium]` `[patch]` VC2 Journal d'audit: employees open list as chip row, hand-made actions selector — two DropdownSelects side by side.
  - `[medium]` `[patch]` VC3 Stock: shop cards row clipped at the bottom — flexShrink 0.
  - `[medium]` `[patch]` VC4 Opérations bloquées: card in card, three buttons in a row, bare icon — inline reason line, pair + full-width Rattacher, round thumb.
  - `[medium]` `[patch]` VC5 Rentabilité: 2-way view switch as chips, period row clipped at content edge — SegmentedToggle, edge-to-edge PeriodPicker.
  - `[medium]` `[patch]` VC6 DropdownSelect opens a bottom sheet with chevron 16 while Bref's selector is an inline menu with chevron 13 up/down — inline menu; reference doc corrected.
  - `[medium]` `[patch]` VC7 Notice not tappable — duplicate of BH10.
  - `[low]` `[patch]` VC8 module-lock-sheet upsell « Voir les offres » secondary while Bref's upsell is primary — back to primary.
  - `[low]` `[patch]` VC9 Conflits: coloured kind text, run-on details, bare icon — StatusPill, KeyValueRow, round thumb.
  - `[low]` `[patch]` VC10 Paramètres theme cards: dark border with a yellow tick — radio mark like OptionCard.
  - `[low]` `[patch]` VC11 Catégories: bare 18 px icons — 44 px round thumb.
  - `[low]` `[patch]` VC12 Product detail draft notice holds a full-height button — button under the notice.
  - `[medium]` `[patch]` VC13 disabled OptionCard dims the hint that explains the refusal — hint kept at full opacity.
  - `[low]` `[patch]` VC14 FormSheet gaps/scrim differ from the stock modal — gap 10, mt 14, scrim token, mb-4 fields.
  - `[low]` `[patch]` VC15 Audit detail sections without heading icons — icons added.
  - `[false]` `[reject]` VC16 Clients selector shows « — » — identical to 00daac2 (`customer-list-screen.tsx` 00daac2:130, opened without shopId); not a P08 change.
  - `[low]` `[patch]` VC17 Profil grace-period box hand-made — Notice notice.
  - `[maybe-false]` `[defer]` DEV1 (device pass, orchestrator) product list « Stock : » without number for Huile Mayor 1L under « Toutes les boutiques » on the Redmi — server data correct (177), fresh emulator shows « Stock : 177 »; cause not found in the patch round (suspect: `patchCatalogCaches` spread writing `stockQuantity: undefined`); not caused by P08 (catalog stock cache, P05 K16); if true medium (unverified) — routed to stories/P05 « Deferred items routed 2026-11-29 », mp05 back to in-progress.

### 2026-11-30 — Review pass (follow-up, scoped to app 8990a42 + 60488f6)
Layers: blind hunter (BH), edge-case hunter (EC), verification gap (VG), intent alignment (IA), FUS-NFR11 (N). Diff e9be171..60488f6 (15 kB).
- verdicts: 32 findings — high 0, medium 7, low 18, false 7, maybe-false 0
- findings:
  - `[false]` `[reject]` BH1 status-bar offset rests on one measurement; with `edgeToEdgeEnabled` another device could count twice — RN Android `measureInWindow` subtracts the window's visible display frame top (below the status bar) whatever the edge-to-edge mode, the app is edge-to-edge on every Android version (`app.json`), and both bench devices (Redmi and emulator, API 35) measured the same 34 offset; the offset is now a tested pure rule (VG1).
  - `[medium]` `[patch]` BH2 placement ignores the navigation bar (layer is `navigationBarTranslucent`): last rows of a downward menu can sit under 3-button navigation — `dropdownPlacement(pill, h, insets)` subtracts `useSafeAreaInsets()` top/bottom; test « barre de navigation ».
  - `[medium]` `[patch]` BH3 first open placed against `useWindowDimensions().height` before the layer's `onLayout`, then jumps — menu drawn only once `layerHeight` is known.
  - `[low]` `[patch]` BH4 keyboard open (Exports search) → menu may open under it — keyboard dismissed first, pill measured on `keyboardDidHide`.
  - `[low]` `[reject]` BH5 0-height menu / zero measure swallows touches — app is portrait-locked and the pill is on screen when tapped (≥ 160 px on one side); guarding needs extra branches for a case not met in use.
  - `[low]` `[patch]` BH6 frame stale after rotation/resize while open — effect on window size closes the menu and forgets the layer height.
  - `[low]` `[reject]` BH7 selected option not scrolled into view — lists are a few shops/actions; would need offset computation.
  - `[low]` `[patch]` BH8 backdrop announced with the select's own name — labelled `common.closeMenu` « Fermer le menu »; option role/announcement parts rejected (rows keep the kit's `button` + `selected` convention used everywhere).
  - `[low]` `[patch]` BH9 a touch on the menu border/padding reaches the backdrop and closes it — `onStartShouldSetResponder` on the menu view.
  - `[medium]` `[patch]` BH10 tests miss the risky parts (offset, `above <= below`) — 4 tests added (see VG1, VG2); sub-claim « alias-hooks.mjs missing » false (`scripts/alias-hooks.mjs` exists, `pnpm test` runs `scripts/*.test.mjs`).
  - `[low]` `[patch]` BH11a dead `zIndex`/`elevation` wrappers left by the old in-place menu — removed (leaderboard, profitability, transfers, audit, report history, stock movements).
  - `[false]` `[reject]` BH11b expense-list and finance still use in-place menus « with the same bug » — they are 00daac2's own menus without an inner `ScrollView` or height cap: every row renders and the page scroll reaches it; the Transferts defect was the capped menu's own scroll being taken by the list.
  - `[low]` `[patch]` BH12a dead key `insights.profit.allStores` — removed (fr, en).
  - `[low]` `[patch]` BH12b trailing blank line at the end of `bref-kit.tsx` — removed.
  - `[false]` `[reject]` BH12c option text without `numberOfLines` clips long names — rows have auto height, a long name wraps on two lines and stays readable (Bref 00daac2 rows do the same).
  - `[false]` `[reject]` EC1 status bar counted twice on edge-to-edge devices — same as BH1.
  - `[medium]` `[patch]` EC2 first open before `onLayout` — same fix as BH3.
  - `[low]` `[patch]` EC3 rotation/keyboard while open leaves stale coordinates — same fix as BH6 (+ BH4 for the keyboard).
  - `[false]` `[reject]` EC4 `measureInWindow` returns 0 size — the pill is laid out and visible when it receives the tap.
  - `[false]` `[reject]` EC5 empty options open an empty box — every call site passes an « all » option first or is guarded by `length > 1` / `> 2`.
  - `[low]` `[reject]` EC6 neither side has room — same as BH5.
  - `[low]` `[patch]` EC7 unlabeled backdrop when no title/placeholder/value — same fix as BH8 (fixed label).
  - `[medium]` `[patch]` VG1 status-bar offset untested — moved to `pillTopInLayer(y, platform, statusBarHeight)` in `dropdown-placement.ts`, tested with the Redmi numbers (114 + 34 = 148, nothing on iOS).
  - `[medium]` `[patch]` VG2 `above > below` condition untested — test « peu de place dessous et encore moins au-dessus » (stays below, 140).
  - `[low]` `[patch]` VG3 dead key `insights.profit.allStores` — same as BH12a.
  - `[medium]` `[patch]` IA1 the « just under the pill » claim rests on the untested inline correction — same fix as VG1.
  - `[false]` `[reject]` IA2 label edits not in the requester's summary — intended and stated in 8990a42 (« Toutes les boutiques »).
  - `[low]` `[patch]` IA3 per-screen behaviour implied, not exercised — Transferts, Rentabilité and Exports en ligne opened on the Redmi after the fixes (screens/P08/fin-*).
  - `[low]` `[patch]` N1 cached `layerHeight` never invalidated — reset with the window-size effect (BH6).
  - `[low]` `[reject]` N2 closed `Modal` kept mounted — negligible cost; mounting on open would change the measurement lifecycle.
  - `[low]` `[patch]` N3 leftover `zIndex`/`elevation` — same as BH11a.
  - `[low]` `[reject]` N4 option arrays rebuilt inline — no effect, `DropdownSelect` is not memoised.

## Design Notes

Pattern: **design-system extraction** — Bref's look lived in repeated inline styles; P08 promotes them to small presentational components (props in, no data access) so every screen shares one implementation (Single Source of Truth, composition over per-screen styling). Screens keep their containers/hooks; only JSX/style changes. Cost: rendering only; no new query, effect or subscription; `FilterChips` keeps a horizontal `ScrollView` (O(n) chips, n ≤ shops count); the warehouse check is one `Array.some` over the already observed local shops (no extra query); the blocked-flash hooks into the existing outbox transition (O(1) per transition).

## Verification

**Commands:**
- `cd /var/tmp/keevo-e2e/bref-parite && pnpm test` -- all green incl. `contrast.test.mjs` and `design-guard.test.mjs`
- `pnpm exec tsc --noEmit 2>&1 | grep -c "error TS"` -- 42 ; `pnpm lint` -- 5 problems

**Manual checks:**
- Release APK versionCode 7 on emulator-5554 and Redmi (update in place); screenshots `screens/P08/` before/after/reference; non-regression on the Redmi.

## Auto Run Result

Status: done

**Summary.** Bref design reference written from 00daac2 (`design-bref-reference-P08.md`, reference screenshots `screens/P08/ref-*`). The recurring inline patterns of the original app became a presentational kit (`components/ui/bref-kit.tsx`: FilterChips, ChoiceChips, SegmentedToggle, DropdownSelect = Bref inline menu, EmptyState, LoadingBlock, ListCard, IconThumb, StatusPill, TagPill, SearchField, Notice, SectionLabel, DetailCard, KeyValueRow, StatTile, OptionCard, ButtonRow), exported from `@/components/ds`; ~60 P01–P07 screens/components moved onto it and onto AppButton / AppTextField / SectionCard+ProfileRow; ad-hoc duplicates deleted; design guard test. Defect 1: « Entrepôt » closed when the company already has a warehouse (pure rule `existingWarehouseOf`, tested), French red flash when any queued write becomes blocked (pure rule `shouldFlashBlocked` / `blockedFlashText`, tested, aggregated, never technical, tap → Opérations bloquées). Defect 2: both screens already read `useOutbox().blockedCount` (guard test); verified equal on the Redmi in the same minute — the tutorial screenshots were 1 h 17 apart.

**Commits (AI/bref `feat/parite-keevo-v1`, pushed to origin).** b8336f5 (kit + screens + defects + guard), dd3ff8e (review patches), 9586db3 + c94363e (account-deletion dialog: scrollable body, buttons fully visible).

**Files.** components/ui/bref-kit.tsx (new kit); components/ds/index.ts (exports); components/ui/app-button.tsx (spinner colour outline/ghost); components/ui/app-dialog.tsx (scrollable body shrinks); lib/outbox/outbox.ts + outbox-policy.ts (blocked flash, isTechnicalText moved); features/shop/utils/shop-rules.ts + shop-form-screen.tsx (warehouse rule); scripts/design-guard.test.mjs (new), outbox-runner / shop-rules / contrast tests; i18n fr/en (common.clear, common.operationBlocked, shop.type.warehouseExists); ~55 screen/component files restyled (sync, account banners, profile, settings, feedback, audit + detail, day closure, exports, leaderboard, profitability ×2, report history ×2, period picker, time choice, dashboard owner overview, my modules, catalogue, product detail/form/import, categories, stock, stock movements, movement row, form sheet, inventory ×3, transfers, new transfer, POS, invoice detail, customers, suppliers, shops, shop detail, users, user detail, notifications, plan gate, module lock sheet, terms).

**Review.** 6 layers (blind, edge case, verification gap, intent alignment, FUS-NFR11, visual consistency vs the Bref reference). 61 rows: high 1 (patched), medium 21 (20 patched, 1 = the blocked-count intent row verified on device), low 31 (22 patched, 9 rejected with reasons), false 6, maybe-false 2 (1 rejected, 1 deferred → P05). Patched by verdict: high 1, medium 20, low 22. Rejected: BH6, BH8, BH9, BH13, BH17-part, EC8, EC11, VG3, VG4, IA1, IA2, IA6, IA7, VC16 (reasons in the triage log). Deferred: DEV1 (empty « Stock : » count after on-device stock writes, not caused by P08) → stories/P05 « Deferred items routed 2026-11-29 », mp05 back to in-progress.

**Follow-up review recommended: true** — patched counts high 1, medium 20. Named risk: the inline DropdownSelect menu (absolute, z-index) was checked on the audit screen only; its layering above following content on the 7 other call sites (transfers, stock movements, leaderboard, profitability, report history, exports ×2) is unverified on device. Settled 2026-11-30: see Spec Change Log « Follow-up: Bref dropdown menu » — menu scroll fixed, labels aligned, all 8 screens checked on both devices.

**Verification.** `pnpm test` 504/504 (contrast P06 snapshot and design guard green); `pnpm exec tsc --noEmit` 42 errors (baseline); `pnpm lint` 5 problems (baseline). Release APK versionCode 7 installed on emulator-5554 and on the Redmi (in place). Screens: 30 before/after pairs + reference + Bref dark ×12 + Keevo light ×12 in `test-artifacts/parite-v1-bref-2026-11-28/screens/P08/` (`P08.md`: every screen « conforme oui »). Non-regression on the Redmi 15/15 OK with DB checks (sale online + change, offline sale → kill → online, Awa V1 login, theme switch, sale cancel, free reference product, stock entry + adjust, partial inventory, transfer + reception, day closure after midnight as Awa, audit list + detail, blocked operation, member edit, account deletion + cancel); forms on the emulator (category create/rename/deactivate, customer, shop, feedback, report hour, export with share) OK in DB.

**Residual risks.** In Bref dark the outline buttons (« Déconnecter ») use the original `outline` #484641, locked by P06, so they are faint on the dark background — same as the original app's outline buttons in dark. Several new elements changed colour role when adopting a Bref pattern (blocked banner, account banner buttons, amber notices) — tokens unchanged.

### 2026-11-30 — Follow-up review pass (dropdown fix) and one-line text sweep

**Summary.** Build-auto review of app `8990a42` + `60488f6` (dropdown drawn in a layer under the pill), then a sweep of every `.tsx` changed since 00daac2 for the P05 « Stock : 177 » defect class (one-line text that can wrap and be clipped).

**Commits (AI/bref `feat/parite-keevo-v1`, pushed to origin).** `7bf79ec6e929a30f6a13896f005a202263f39331` (review patches), `5ddec4db0ac127d2eac68de653a4a44ec8d4e615` (one-line texts + design guard).

**Files.** components/ui/bref-kit.tsx (DropdownSelect: insets, layer height, keyboard, menu touch, backdrop label, window-size reset); components/ui/dropdown-placement.ts (`pillTopInLayer`, insets); scripts/dropdown-placement.test.mjs (4 → 8 tests); scripts/design-guard.test.mjs (one-line box rule + detector test); i18n fr/en (`common.closeMenu`, `insights.profit.allStores` removed); 6 dropdown screens (dead zIndex/elevation removed); 24 screen/component files (37 pill/counter labels `numberOfLines={1}`: dashboard, modules, sales list, notifications, POS, WhatsApp inbox, products, stock, plan gate, customer detail, coming soon, report detail, client portal invoice, profitability, inventory report, new invoice, invoice detail, profile, transfers, user card, current plan, plans, user detail, campaigns).

**Review.** 5 layers, 32 rows: high 0, medium 7 (all patched), low 18 (12 patched, 6 rejected: BH5, BH7, EC6, N2, N4, and the role/announcement part of BH8), false 7 (BH1, BH11b, BH12c, EC1, EC4, EC5, IA2), maybe-false 0. Nothing deferred. Patched by verdict: medium 7, low 12.

**Follow-up review recommended: false** — follow-up pass, no high patched.

**Verification.** `pnpm test` 521/521 (516 + 5: placement ×4, guard detector ×1; contrast and design guard green; guard proven to flag the unfixed screens); `pnpm exec tsc --noEmit` 42 (baseline); `pnpm lint` 5 problems (baseline). Release APK versionCode 10 installed in place on the Redmi and on emulator-5554. Redmi (Bref light, font 0.81): 29 captures `screens/P08/fin-*` (`P08.md` « Fin d'epic du 30/11 »): Transferts, Rentabilité, Exports en ligne menus (opened only), plus every reachable touched screen — no clipped label.

**Residual risks.** Pills not reachable on the bench (remaining-amount button, instalment / client-portal status, coming soon, locked module gate and locked « by store » tag, new invoice) were changed the same mechanical way and are covered by the guard only.

