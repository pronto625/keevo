---
title: 'P06 — Couleurs Bref d''origine (Bref theme back to the 00daac2 colours, Keevo unchanged)'
type: 'bugfix'
created: '2026-11-29'
status: 'done'
baseline_revision: '0992002ea60780322451b9bf7a010b128f7ccaea'
original_revision: '00daac21cd08b22d77bd53fc965e59758421a5c4'
review_loop_iteration: 0
followup_review_recommended: false
context:
  - '{project-root}/_bmad-output/planning-artifacts/parite-keevo-v1-bref/SPEC.md'
  - '{project-root}/_bmad-output/planning-artifacts/parite-keevo-v1-bref/stories/P01-keevo-theme-selectable-in-settings.md'
warnings: []
deferred: []
---

<intent-contract>

## Intent

**Problem:** Product owner decision 2026-11-29, verbatim: « ne touche pas aux couleurs de bref, rajoute juste les couleurs de keevo comme theme ». The parity work moved Bref pixels: P04 part P10 darkened Bref text colours for WCAG AA (yellow `#8F6600`, green `#217F39`, red `#C92333`, dark red `#E87D87`, amber/orange text, `--accent-text`, active tab label) and re-pointed some sites from the strong state colours to those text tokens; the P01 review kept 8 Bref-dark "readability" tweaks; a P04 review changed the viewer role badge ink.

**Approach:** Keep the token layer (Keevo needs it) and restore, for the Bref brand only, the colour each screen element had at `00daac2`: Bref values of the text tokens go back to the plain brand/state colours; where one shared token now serves sites whose `00daac2` colours differ, add a Bref-fidelity token (Bref = original colour, Keevo = the value the site shows today) or point the site back to its pre-P10 token when that token has the same Keevo value. Lock Bref with an explicit snapshot test; keep AA checks for Keevo only.

## Boundaries & Constraints

**Always:**
- App code in `/var/tmp/keevo-e2e/bref-parite` (branch `feat/parite-keevo-v1`), French commit messages ending with `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`, push only that branch to `origin`.
- Every Keevo colour shown on every site stays identical (Keevo light and dark tokens unchanged; a site re-pointed to another token only when both tokens have the same Keevo value in light and dark).
- Elements that did not exist at `00daac2` use the plain Bref brand and state colours (the restored token values).

**Never:**
- No layout, label, behaviour or Keevo value change; no hard-coded hex in screens; no change to invoice templates; no videos (product owner: later).
- No Redmi, no real sends, no tenant `kv_11b5zm`, no prod, no deploy, no other AI/bref branch, no `.env*` committed.

## I/O & Edge-Case Matrix

| Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----------|--------------|---------------------------|----------------|
| Bref light | theme Bref, Clair | every main screen pixel-identical in colour to the `00daac2` build (yellow `#FFBD18` text, green `#34C759`, red `#DC3545`, active tab yellow) | elements absent at `00daac2` listed separately |
| Bref dark | theme Bref, Sombre | same as `00daac2` dark (reports highlighted card / period toggle / plan toggle / popular badge / report & shop hero cards `#A3A099`, outline buttons `#484641`) | idem |
| Keevo light / dark | theme Keevo | identical to the `0992002` build | any difference = defect |

</intent-contract>

## Code Map

- `constants/theme-tokens.ts` -- `brefLight` / `brefDark` values; Keevo palettes read-only. Changed by P10: `primaryText`, `primaryTextOnFixed`, `successText`, `warningText`, `errorText`, `amberText`, `orangeText` (both modes), dark `onInfoSoft` (`#BFDBFE` → `#1E40AF`). P01-review dark tweaks: `outline` (only users: outline `AppButton` + its icons in `current-plan-screen.tsx:404,411`, all `#484641` at `00daac2`), `reportHero` (only users `report-detail-screen.tsx:477`, `shop-detail-screen.tsx:358`, both `colors.secondary` at `00daac2`), `inverseSurface` and `chipSelected` (shared with sites that were `#484641` in both modes: `app-button` secondary, `app-chip` selected, `route-error-boundary`).
- `global.css` -- `@variant light` `--accent-text: #8F6600` (P10); `00daac2` had no such variable, the labels used `text-accent` (`--accent`).
- `app/(tabs)/_layout.tsx:81` -- `tabBarActiveTintColor: colors.primaryText` (a1d94f4); `00daac2`: `colors.tabIconSelected`.
- Sites P10 re-pointed from a strong token to a text token (Keevo values equal, verified: `dangerStrong`=`errorText`, `successStrong`=`successText`, `primaryStrong`=`primaryText` in both Keevo modes): `bref-point-intro-screen.tsx`, `governance/roles-screen.tsx`, `help/linked-accounts-screen.tsx` (dangerStrong), `insights/profitability-screen.tsx` (`levelColor`, delta `%`; `00daac2` `LEVEL_COLOR` = `#DC2626/#EA580C/#CA8A04/#16A34A` for text and tint), `inventory/components/count-modal.tsx`, `inventory/screens/inventory-session-screen.tsx`, `inventory/screens/inventory-report-screen.tsx` (`RED_TEXT`/`GREEN_TEXT`; `00daac2` `RED #DC2626`, `GREEN #16A34A`), `product/screens/stock-screen.tsx`, `product/components/movement-row.tsx` (successStrong), `profile/screens/settings-screen.tsx` (primaryStrong).
- `features/user/utils/role-style.ts:23` -- viewer `textColor` = `heroInfo`/`onInfoSoft` by surface luminance (d224c36); `00daac2`: `#3B82F6` for badge and text.
- `features/dashboard/screens/reports-screen.tsx:111-157,231`, `features/user/screens/plan-screen.tsx:320,382`, `features/whatsapp-marketing/components/marketing-ui.tsx:62-63` -- `colors.secondary` at `00daac2` (dark `#A3A099`), now `inverseSurface`/`chipSelected` (`#484641` in dark).
- `scripts/contrast.test.mjs`, `scripts/fixtures/theme-tokens-before-p10.json` -- current P10 test (Bref AA); rewrite.
- Read-only evidence: `git show 00daac2:<path>`; P01 Spec Change Log lists the 8 dark tweaks.

## Tasks & Acceptance

**Execution:**
- `constants/theme-tokens.ts` -- Bref light: `primaryText`/`primaryTextOnFixed`/`warningText` `#FFBD18`, `successText` `#34C759`, `errorText` `#DC3545`, `amberText` `#CA8A04`, `orangeText` `#EA580C`; Bref dark: `primaryTextOnFixed` `#FFBD18`, `errorText` `#DC3545`, `amberText` `#CA8A04`, `orangeText` `#EA580C`, `onInfoSoft` `#BFDBFE`, `outline` `#484641`, `reportHero` `#A3A099`; add `highlightSurface` (Bref `#484641`/`#A3A099`, Keevo = its `inverseSurface`), `toggleSelected` (Bref `#484641`/`#A3A099`, Keevo = its `chipSelected`), `infoVividText` (Bref `#3B82F6`, Keevo light `#1864AB`, dark `#A5D8FF`); update comments that claim AA for Bref.
- `global.css` -- Bref light `--accent-text` = `--accent` value (`oklch(0.829 0.172 87.5)`); comments.
- `app/(tabs)/_layout.tsx` -- active tint back to `tabIconSelected`.
- Sites listed in the Code Map -- back to their pre-P10 token (`dangerStrong`, `successStrong`, `primaryStrong`); `levelColor` returns the strong tokens like `levelTint`.
- `role-style.ts` -- viewer `textColor: colors.infoVividText`, drop `isDarkSurface`.
- `reports-screen.tsx`, `plan-screen.tsx`, `marketing-ui.tsx` -- highlighted card / popular badge → `highlightSurface`; period / plan toggles and marketing choice chip → `toggleSelected`.
- `scripts/contrast.test.mjs` -- Keevo: AA on its backgrounds + equality with the pre-P06 Keevo snapshot; Bref: equality with an explicit `00daac2` snapshot (every Bref token, light and dark, and the Bref `global.css` light/dark variables), plus site guards (tab tint, levelColor, role viewer).

**Acceptance Criteria:**
- Given the `00daac2` and P06 release builds on `emulator-5554`, when the 12 main screens (login, home, sales list, POS, product list, product form, stock, modules, settings, notifications, reports, plan page) are captured in Bref light and Bref dark with each build, then colours match on every element that existed at `00daac2`; other elements use the plain Bref colours and are listed in `P06.md`.
- Given the `0992002` and P06 builds, when the same screens are captured in Keevo light and dark, then they are identical in colour.
- Given `pnpm test`, `pnpm exec tsc --noEmit`, `pnpm lint`, then tests pass and tsc/lint show no new error (baseline 42 tsc errors, 5 lint problems).

## Spec Change Log

## Review Triage Log

### 2026-11-29 — Review pass
- verdicts: 26 findings — high 0, medium 2, low 18, false 3, maybe-false 0 (+3 descriptive intent-audit observations logged below as rows)
- findings:
  - `[low]` `[reject]` NFR11: `levelColor` is a one-line wrapper of `levelTint` — superseded by the margin-level patch (both live in a pure module, behaviour-tested); wrapper kept so callers keep the "text" name.
  - `[low]` `[reject]` NFR11: `RED_TEXT = RED`, `GREEN_TEXT = GREEN` aliases — harmless names for the text role, no user or developer harm named.
  - `[low]` `[reject]` NFR11: screen guards are source regexes — same as verification-gap row below; the rendered check is the emulator screenshot comparison of this story.
  - `[maybe-false]` `[reject]` Intent: Bref fixture only partly derived from 00daac2 — verification-gap layer checked all 24 tokens that existed at 00daac2 match (dark `outline` deliberately = the button's hard-coded #484641) and the CSS variables equal 00daac2; added tokens are checked by the screenshot comparison.
  - `[false]` `[reject]` Intent: dark `outline` #484641 departs from 00daac2 `Colors.dark.outline` #7F7B75 — the token's only users (outline button, two current-plan icons) were hard-coded #484641 at 00daac2 (`app-button.tsx:44,49`, `current-plan-screen.tsx:339,346`); the screen colour is the reference.
  - `[low]` `[patch]` Intent: theme picker check (new element) took pre-P10 `primaryStrong` #B38000 instead of the plain brand yellow — now `primaryText` (#FFBD18 in Bref, Keevo value identical).
  - `[low]` `[reject]` Intent: Keevo tests are definition-level only — the rendered comparison against the 0992002 build is done on the emulator (P06.md).
  - `[medium]` `[patch]` Blind: suspended account banner still carries the P10 contrast change of 6c5f53d (onDangerSoft on dangerSoft) — restored `dangerAlert` / `dangerAlertSoft` and new fidelity token `dangerAlertBorder` (Bref #FF3B30, Keevo = its former errorText border), guard test added; Keevo values unchanged.
  - `[low]` `[reject]` Blind: Bref fixture written in the same change — duplicate of the intent row; values verified against 00daac2 by the verification-gap layer.
  - `[false]` `[reject]` Blind: fixture contradicts 00daac2 on dark `outline` — see the intent row: screen colour at 00daac2 was #484641.
  - `[low]` `[patch]` Blind: Keevo fixture has no provenance — `_note` added (exact Keevo tokens and CSS at 0992002; verification-gap layer confirmed 0 differences).
  - `[low]` `[reject]` Blind: `amberText` / `orangeText` unused — kept as token plumbing (Keevo needs the role set); values equal the strong tokens, no harm.
  - `[low]` `[reject]` Blind: redundant indirection (`levelColor`, RED_TEXT) — duplicate of NFR11 rows.
  - `[low]` `[patch]` Blind: stale token docs (`primaryText`, `primaryTextOnFixed`, dark `onInfoSoft`) — reworded: AA holds for Keevo only, Bref = original colours.
  - `[low]` `[reject]` Blind: reinstated Bref low-contrast pairs not recorded — recorded in this story's Auto Run Result (residual risks); it is the product owner's explicit decision.
  - `[low]` `[reject]` Blind: brittle regex guards — covered by the screenshot comparison; margin levels now behaviour-tested.
  - `[medium]` `[patch]` Blind: no sweep proving every P10 repoint was reverted — the planning sweep (normalised diff of 1603c3e, a1d94f4, 6c5f53d, P05 commits) missed the banner of 6c5f53d; banner fixed (row above) and the emulator comparison covers the main screens.
  - `[low]` `[reject]` Blind: new Keevo values are copied literals — the Keevo snapshot test catches any drift.
  - `[low]` `[reject]` Blind: fixture name will age when tokens are added — naming concern only.
  - `[low]` `[patch]` Verification gap: `levelColor`/`levelTint` only checked by source regex — moved to pure `features/insights/utils/margin-level.ts`, behavioural test for every level in Bref and Keevo, light and dark.
  - `[low]` `[reject]` Verification gap: screen repointing pinned only by regex (filed `defer`) — the story's acceptance is the rendered emulator comparison; no RN render harness exists.
  - `[low]` `[patch]` Verification gap (other): two different yellows for the two selection checks on Settings — fixed with the theme picker row.
  - `[low]` `[patch]` Edge: account banner comment claims Bref pairs are test-verified — reworded with the banner fix.
  - `[low]` `[patch]` Edge: `primaryStrong` doc says "(AA)" — reworded (Bref #B38000 original, no contrast guarantee; Keevo AA).
  - `[false]` `[reject]` Edge: Bref snapshot self-referential — duplicate; values tied to 00daac2 where tokens existed (verified), others covered by screenshots.
  - `[low]` `[reject]` NFR11 overall: no N+1, query or loop concern (static tokens) — no change needed.

## Design Notes

Pattern: token layer with brand × mode palettes (strategy table `Themes[brand][mode]`), unchanged; fidelity tokens are the existing "fidélité Bref" mechanism: one role per site family so Bref can carry the historical colour while Keevo keeps its value. Cost: constant-time lookups, one `useColors()` per render, no new request or loop. Example:

```ts
// brefDark
highlightSurface: Palette.secondary300, // #A3A099 : `colors.secondary` en fond à 00daac2
// keevoDark
highlightSurface: '#DEE2E6',            // = inverseSurface : Keevo inchangé
```

## Verification

**Commands:**
- `node --test scripts/contrast.test.mjs` then `pnpm test` -- all pass.
- `pnpm exec tsc --noEmit | grep -c 'error TS'` -- 42; `pnpm lint` -- 5 problems.

**Manual checks (if no CLI):**
- Screenshots under `_bmad-output/test-artifacts/parite-v1-bref-2026-11-28/screens/P06/`, pixel diff per screen, `P06.md` screen → match.

## Auto Run Result

Status: done

**Summary.** Bref light and dark render the 00daac2 colours again; Keevo is unchanged. App commit `859e88e945ba21a6f653123931ad81383f4936df` on `feat/parite-keevo-v1` (AI/bref, pushed to origin).

**Bref values restored (token: before → after).**
- light `primaryText`, `primaryTextOnFixed`, `warningText`: #8F6600 → #FFBD18; `successText`: #217F39 → #34C759; `errorText`: #C92333 → #DC3545; `amberText`: #936503 → #CA8A04; `orangeText`: #BE470A → #EA580C; CSS `--accent-text`: #8F6600 → #FFBD18 (= `--accent`).
- dark `primaryTextOnFixed`: #8F6600 → #FFBD18; `errorText`: #E87D87 → #DC3545; `amberText`: #CE9317 → #CA8A04; `orangeText`: #EF7F45 → #EA580C; `onInfoSoft`: #1E40AF → #BFDBFE; `outline`: #7F7B75 → #484641; `reportHero`: #484641 → #A3A099.
- Active tab: `primaryText` → `tabIconSelected` (#FFBD18 in Bref light, was #8F6600).
- New fidelity tokens: `highlightSurface` (reports highlighted card, plan "popular" badge; dark #484641 → #A3A099), `toggleSelected` (reports/plan period toggles, marketing choice chip; dark #484641 → #A3A099), `infoVividText` (viewer role label #3B82F6; was #1E40AF light / #93C5FD dark), `dangerAlertBorder` (suspended banner border #FF3B30).
- Sites back to pre-P10 tokens: dangerStrong (#DC2626: Bref Point delete, role delete, unlink, profitability delta/levels, inventory report), successStrong (#16A34A: count modal, inventory session, stock shop card, movement row, inventory report), suspended banner `dangerAlert`/`dangerAlertSoft` (#FF3B30 on #FFF3F0); theme picker check (new element) → `primaryText` #FFBD18.

**Files.** `constants/theme-tokens.ts`, `global.css`, `app/(tabs)/_layout.tsx`, `components/account-status-banner.tsx`, `features/insights/utils/margin-level.ts` (new, pure), profitability screens, inventory (count modal, session, report), stock screen, movement row, roles, linked accounts, Bref Point intro, settings, reports, plan, marketing chips, role style, comments in sync history and notifications; `scripts/contrast.test.mjs` rewritten (17 tests), fixtures `theme-bref-00daac2.json` and `theme-keevo-before-p06.json` (replace `theme-tokens-before-p10.json`).

**Review.** 26 findings (5 layers): patched 2 medium (suspended banner left on P10 colours; missing P10 sweep → banner) and 8 low (margin levels behaviour-tested in a pure module, theme picker yellow, token and banner comments, Keevo fixture provenance); 0 deferred; rejected 13 low/maybe-false and 3 false with reasons in the triage log. Follow-up review: false (2 medium patched, both verified by the emulator comparison; no unverified risk left).

**Verification.** `pnpm test` 437/437 (contrast test 17/17; the old P10 test had 22 cases, hence 437 instead of 442); `pnpm exec tsc --noEmit` 42 errors (baseline); `pnpm lint` 5 problems (baseline). Emulator: release APKs of 00daac2, 0992002 and P06; 12 screens × Bref light/dark (00daac2 vs P06) match in colour on every pre-existing element; 12 screens × Keevo light/dark (0992002 vs P06) pixel-identical. Index: `_bmad-output/test-artifacts/parite-v1-bref-2026-11-28/screens/P06/P06.md`.

**Residual risks.** Bref is back to its original low-contrast pairs by product-owner decision (e.g. #FFBD18 text on white 1.7:1, #DC3545 on the dark background 3.9:1, white on #A3A099, outline #484641 on #1A1917); the Bref snapshot of tokens added after 00daac2 is authored (their values were checked on screen, not derivable from 00daac2 source). Screens outside the 12 main ones were checked by code sweep only.
