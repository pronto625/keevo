# Bref design reference (derived from the original app at `00daac2`)

Source: `git show 00daac2:<path>` in `/var/tmp/keevo-e2e/bref-parite` (components/ui, components/ds, constants/theme*,
global.css and every screen that existed at 00daac2). Visual reference: `screens/P06/base-bref-{light,dark}-*.png`
(release APK of 00daac2) and `screens/P08/ref-*.png`. Colours are **not** part of this reference: they stay exactly as
P06 locked them (tokens only, `scripts/contrast.test.mjs`). This file describes **shapes, sizes, spacing, type, icons**.

Bref has few shared components; most of its look lives in recurring inline patterns. P08 turns those patterns into
reusable pieces (`components/ui/bref-kit.tsx`, exported from `@/components/ds`) with the exact 00daac2 values, so
new screens cannot drift again.

## Global

- Font: Outfit only. Icons: Ionicons only (outline set; filled for state), sizes 24 header/back/close, 18 search and
  row icons, 16 chevron, 11–13 meta icons, 20–22 tinted round icons, 28 (in circle) / 40 (bare) empty-state icons.
- Screen horizontal padding **20** (`px-5`). Gaps: 8 between chips, 10–12 between tiles, 12 (`mb-3`) between list cards,
  16 (`mb-4`) between form fields and detail section cards.
- Type scale: page title Outfit_700 28–30 · header title Outfit_600 17 · detail name Outfit_700 20–22 · tile value
  Outfit_700 18–20 · row title Outfit_600 15–16 · body Outfit_400 14 · subtitle Outfit_400 12–13 · badge Outfit_600 11 ·
  section label Outfit_600 12–13 uppercase, letterSpacing 0.5–0.8, `textSecondary`.

## Headers

- Stack screens: `ScreenHeader` (36 px round `surfaceVariant` back button, centred title Outfit_600 17, overflow
  actions → sheet, `summary` for the action sheet). Never a hand-made back row.
- Modal forms (create/edit): `AppText.Subtitle` left + 36 px round close button right + `AppDivider` (shop/user/profile
  form), or `close` 24 + title `text-lg` Outfit_600 (product/supplier form).
- Tab roots: big left title Outfit_700 `text-3xl` (Sales) or the Dashboard greeting header.

## Buttons

- `AppButton` only (HeroUI, full width, `rounded-xl`, Outfit_600). `secondary` (dark) = main save/submit/CTA;
  `outline` = Cancel/Reset and secondary actions; `primary` (yellow) = payment/confirm flows and filter Apply;
  `danger` = destructive. Side-by-side pair: row gap 10–12, each `flex:1`, outline Cancel left, Save right.
- Inline small actions inside a card/row: `AppButton size="sm"` (outline / danger), not ad-hoc pills.
- Text link: Outfit_600 13–14 `primaryText` (photo change, "Ajouter un produit").
- Round icon button: 36–40 px circle, `surfaceVariant` (header) or `surface`+border (dashboard).
- Floating add: `AddFab`.

## Fields

- `AppTextField` / `AppPhoneField` / `AppDatePicker`: label above (Outfit_500 14) + red `*`, 1.5 px `border`,
  radius 12, min height 52, padding 12, `surface` background, Outfit_400 15, error text under the field.
- Search: `AppTextField` with `leftSlot` `search-outline` 18, optional `close-circle` 18 clear in `rightSlot`,
  wrapped `paddingHorizontal 20, paddingBottom 8`. Filter button beside it: 52×52, radius 12, border.
- Exceptions allowed raw `TextInput` (Bref-native at 00daac2): chat composers, compact in-list search rows (radius 14,
  border, paddingV 10, Outfit_400 14), count entry, invoice line quantity/price, payment form, OTP primitive.

## Chips, toggles, options

- Filter chips: one **horizontal scroll row** (height ~44, `paddingHorizontal 20`, gap 8), pill radius 999,
  paddingH 14 / V 7, border 1; active `secondary` fill + `background` text, inactive `surface` + `border` +
  `secondary` text, Outfit_500 13; counts inside the label ("Tous · 22"). Never wrapped into several rows.
- Shop chip with icon: paddingH 12 / V 6, `storefront-outline` 13, Outfit_500 12.
- Form choice chips: `AppChip selected`.
- Dropdown selector (Customers list: shop, sort; Dashboard: « Toutes les boutiques »), kit `DropdownSelect`: pill
  `bg-surface border border-border rounded-xl px-3 py-2.5`, leading Ionicon 15–16, label Outfit_500 `text-sm`,
  `chevron-down` / `chevron-up` 13 toggling; opens an **inline menu** under the pill (pill width, 4 px below, `bg-surface border border-border
  rounded-xl overflow-hidden`, height capped ~280 with scroll; drawn in a transparent `Modal` layer at the pill's
  measured position so it scrolls and stays on top everywhere — above the pill near the bottom of the screen), rows
  `px-4 py-3`, selected row `bg-surface-secondary` + Outfit_600, others Outfit_400; closes on select, on a tap outside or on back. Two
  selectors side by side = two `flex: 1` pills in a row (gap 8). All-stores option label « Toutes les boutiques ». Use it instead of a chip row when the options are many
  (shops, employees, actions) and only one is chosen at a time.
- Known original exception: the Day closure screen (00daac2) wraps its shop chips on several rows; keep it, do not copy
  it to new screens.
- Segmented toggle: `surfaceVariant` container radius 14, padding 4, gap 4; segment paddingV 10 radius 11; active
  `secondary` fill Outfit_600 13 `background` text; inactive Outfit_400 `textSecondary`.
- Radio option card: row gap 12, padding 12, radius 14, border 1.5, active border `secondary` + `secondary`0D fill,
  icon 22, title Outfit_600 14, hint Outfit_400 12, `radio-button-on/off` 20 right.
- Switch: `trackColor {false: border, true: primary}` (settings theme switch `secondary`/`primary`).
- Multi-select rows (exports): `ProfileRow`-like row with `checkbox`/`square-outline` 22 Ionicons at right.

## Cards and rows

- List card: `surface`, border 1, radius 16 (`rounded-2xl`), padding 12–16, `mb-3`; left 44–52 px thumb/avatar
  (radius 12 thumb, round avatar `accent-soft`), title Outfit_600 15–16, meta `text-xs` Outfit_400 `textSecondary`
  (joined with " · "), right amount Outfit_700 14 + `chevron-forward` 16.
- Grouped menu lists: `SectionTitle` + `SectionCard` (radius 22) + `ProfileRow` (44 px tinted round icon).
- Detail section card: `surface` radius 16 border padding 16 `mb-4`; heading = icon 18 + uppercase Outfit_600 12–13
  `textSecondary` letterSpacing 0.5 `mb-3`; key/value rows `flex-row justify-between`, muted 14 label / Outfit_600–700
  value.
- Stat tiles: radius 12–14, paddingV 10 / H 12 (stock) or padding 16 (dashboard), value Outfit_700 18–20, label
  Outfit_500 11 `textSecondary`; tinted variants (error 14 %, notice) without border, neutral with border.
- Dark hero card: `heroCard` radius 16 padding 20, label 13, amount Outfit_700 28 `primary`.

## Badges

- Status pill: radius 6, paddingH 7 / V 2, Outfit_600 11 lineHeight 14, tint background (~12 %) + strong text.
- Tag pill (plan / type): radius 999, paddingH 8–10 / V 2–3, Outfit_600–700 10–12.

## Feedback

- Empty state: centred `py-16 gap-3`, 64 px circle `surface-secondary` with icon 28 `textSecondary`, title Outfit_600
  16 muted, subtitle Outfit_400 14 muted, optional `AppButton secondary` CTA.
- Loading: `ActivityIndicator color={primary}` marginTop 24–40 (lists in `ListHeaderComponent`), `RefreshControl` for
  pull-to-refresh. `AppSkeleton` is not used by Bref screens.
- Banners: notice (amber `noticeSoft`/`noticeBorder`/`onNoticeSoft`) radius 12 padding 12/8, icon 16, Outfit_500 12.5,
  link Outfit_700 12.5; info radius 12 padding 14 icon 20; error card = `surface` radius 16 with `error` border,
  `close-circle-outline` 18, Outfit_600 13.
- Confirmations: `confirmDialog` (radius 20, two 48 px buttons radius 14); forms in `AppBottomSheet` (Header +
  ScrollView, fields `mb-4`) or the stock-modal sheet (radius 20, padding 20, title Outfit_700 18, description 13,
  label Outfit_600 12 above chips, footer outline Cancel + secondary Save).
- Toasts: `react-native-flash-message` `showMessage`.
