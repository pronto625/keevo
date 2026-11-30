---
title: 'P10 — Filigrane logo documents (optional company logo watermark on A4 invoice, quote and credit-note PDFs)'
type: 'feature'
created: '2026-11-30'
status: 'done'
baseline_revision: '3b26e745b3691a337893c055917f0864d4cddd19'
backend_baseline_revision: '311d72c5288f79742a27046c3c2b98412a4bff06'
review_loop_iteration: 0
followup_review_recommended: false
context:
  - '{project-root}/_bmad-output/planning-artifacts/parite-keevo-v1-bref/SPEC.md'
  - '{project-root}/_bmad-output/planning-artifacts/parite-keevo-v1-bref/stories/design-bref-reference-P08.md'
warnings: ['oversized', 'multiple-goals']
deferred: []
---

<intent-contract>

## Intent

**Problem:** Product owner, 2026-11-30: owners want their company logo printed as a large, very pale watermark (about 8 % opacity) in the centre of their A4 documents (invoices, quotes, credit notes), behind the content, without hurting reading or printing. Today no such option exists: neither in the API document preferences nor in the app. Investigation found two producers of PDFs: the backend (`InvoicePdfRenderer` / `CreditNotePdfRenderer`, used by the API download, the public link and server-side sending) and the app itself (`renderInvoiceHtml` → `expo-print`, used by « Partager le PDF » / « Imprimer » and the in-app preview); the app prints the **store** logo in the header and has **no company-logo management** in « Profil de l'entreprise » (V1 had it), so « Ajoutez d'abord un logo » would point to a screen where it cannot be done.

**Approach:** One company-wide flag `logoWatermark` (default false, owner-only change) in the invoicing document preferences, read by both PDF producers. The watermark image is always the **company logo** (`CompanyIdentity.Logo`). Backend: additive column + DTO field, a pre-faded PNG (alpha × 0.08, because OpenHTMLtoPDF 1.1.22 has no CSS `opacity`) drawn as a fixed, page-centred layer behind the content of the A4 templates only. App: a « Documents » settings screen (owner, invoicing active) with the switch and a live miniature preview, a company-logo block in « Profil de l'entreprise » (choose / replace / remove), and the same watermark layer injected into the app's A4 HTML templates (CSS opacity works in the print WebView).

## Boundaries & Constraints

**Always:**
- A4 layouts only: backend Keevo standard `invoice` (template `null`), `CLASSIC`, `MODERN`, `MINIMAL`, `credit-note`; app `classic`, `modern`, `minimal`. Never on `RECEIPT` / `TICKET_*`, whatever the paper (58, 80 mm or the A4 sheet of a ticket).
- Watermark = company logo, centred on every page, large (≈ 120 mm wide max, aspect kept), ≈ 8 % opacity, behind all content (text, tables, header logo stay identical). No logo, or an undecodable one → PDF exactly as without the option.
- API `GET/PUT /api/v1/invoicing/settings/documents` stays V1 2.0.1 compatible: response gains `logoWatermark` (boolean, always present); PUT field absent = unchanged, `null` = back to default (false). Changing its value is owner-only: a non-owner (custom role with `INVOICE_MANAGE`) sending a different value → 403 `FORBIDDEN` « Seul le propriétaire peut changer le logo en filigrane »; sending the current value (full-object PUT) is accepted.
- The public link serves the same PDF (`InvoiceDocumentUseCase.pdf…` path) → watermarked too.
- App: Bref design (`components/ds`, `components/ui/bref-kit.tsx` `Notice`, `SectionCard`, `AppButton`, `ScreenHeader`, `AppScreen`), colours untouched, French (+ English) labels, no technical data on screen, `scripts/design-guard.test.mjs` green. Pure logic in `.ts` without RN imports, tested in `scripts/*.test.mjs`. Baselines: tests 566 pass, tsc 42 errors, lint 5 problems — none added.
- Backend: module migration (idempotent, README rules), tests per package only, push origin + origin2 and fast-forward `develop`; app: push only `feat/parite-keevo-v1`.
- FUS-NFR11: one extra preferences read per PDF (already read on the invoice path; one query added on the credit-note path); watermark image faded once per distinct logo (bounded content-keyed cache); app reads preferences and the company logo through react-query (cached, invalidated on change).

**Never:**
- PAYÉ / ANNULÉ / BROUILLON stamps (out of scope); per-store or per-document watermark setting; changing the header logo source of the app (store logo stays).
- Change Bref colours; deploy; touch prod or tenant `kv_11b5zm`; open a share sheet / WhatsApp / export a PDF on the Redmi.

## I/O & Edge-Case Matrix

| Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----------|--------------|---------------------------|----------------|
| Option on, logo present | `logoWatermark=true`, PNG/JPEG logo | A4 invoice / quote / credit note (Keevo, Classique, Moderne, Minimal): one extra image, centred, pale, behind content, on every page | — |
| Option off (default) | no row / `false` | PDF unchanged (same image count as before) | — |
| No logo | `true`, no company logo | PDF unchanged; app switch greyed + Notice « Ajoutez d'abord un logo » → Profil de l'entreprise | — |
| Ticket | `true`, template RECEIPT / TICKET_* (any width) | never watermarked | — |
| Bad logo bytes | `true`, logo not decodable | PDF without watermark (warn log, no failure) | logged `INVOICE_PDF_WATERMARK_UNREADABLE` |
| PUT absent field | V1 2.0.1 body `{invoiceTemplate:"CLASSIC"}` | `logoWatermark` unchanged | — |
| PUT non-owner | custom role `INVOICE_MANAGE`, `logoWatermark` different from stored | 403 FORBIDDEN, French message, nothing saved | app hides the screen anyway |
| App employee | seller / admin | no « Documents » row; `bref-point://settings/documents` → « Accès réservé » | — |
| App invoicing off | module inactive | no « Documents » row; app PDFs unchanged (setting not readable) | — |

</intent-contract>

## Code Map

Backend (`keevo/backend/src/main`):
- `resources/db/modules/invoicing/V21__document_logo_watermark.sql` -- NEW: `ALTER TABLE invoicing_document_preferences ADD COLUMN IF NOT EXISTS logo_watermark BOOLEAN NOT NULL DEFAULT false` (module script rules: `SET LOCAL lock_timeout`, idempotent; table created by V15).
- `java/com/keevo/invoicing/invoice/domain/model/DocumentPreferences.java` -- add `boolean logoWatermark` (4th component) + 3-arg compat constructor (false); `DEFAULTS` false. Used by `InvoicePresentationTest`, `InvoicePublicLinkUseCaseTest` (3-arg).
- `.../adapter/out/persistence/JdbcInvoicePresentationRepository.java:120-140` -- read/write `logo_watermark`.
- `.../adapter/in/rest/dto/DocumentPreferencesRequestDto.java` -- `Optional<Boolean> logoWatermark` (presence pattern of the other fields).
- `.../adapter/in/rest/dto/DocumentPreferencesDto.java` -- add `boolean logoWatermark` to the response.
- `.../adapter/in/rest/InvoicePresentationController.java:165-174` -- pass `request.logoWatermark()`; javadoc.
- `.../application/usecase/InvoicePresentationUseCase.java:202-218` -- new `Optional<Boolean> watermark` arg; owner check when the value changes (`CurrentActor.isOwner()`), event carries it.
- `java/com/keevo/shared/event/catalog/invoicing/DocumentPreferencesUpdatedEvent.java` + `shared/infrastructure/web/AuditEventListener.java:1327` -- additive `Boolean logoWatermark` (+ 6-arg ctor), audit detail « — logo en filigrane » when on. `RegistryEventSerializationTest:109` sample.
- `.../domain/port/out/InvoiceDocumentRenderer.java` -- `RenderRequest` gains `boolean logoWatermark` + 9-arg ctor (tests use it).
- `.../application/usecase/InvoiceDocumentUseCase.java:113` -- pass `preferences.logoWatermark()`.
- `.../domain/port/out/CreditNoteDocumentRenderer.java`, `.../adapter/out/pdf/CreditNotePdfRenderer.java`, `.../application/usecase/CreditNoteQueryUseCase.java:52` -- watermark flag from `presentations.preferences()`.
- NEW `.../adapter/out/pdf/LogoWatermark.java` -- `static String dataUri(Logo)`: ImageIO decode, downscale longest side ≤ 1200 px, ARGB alpha × 0.08, PNG data URI; null when undecodable; bounded LRU (32) keyed by SHA-256 of the bytes.
- `.../adapter/out/pdf/InvoicePdfRenderer.java:83-104`, `BrefLayoutView.java` -- put `watermark` for template `null` or `!narrow()` only.
- `resources/pdf/templates/invoice.html`, `invoice-classic.html`, `invoice-modern.html`, `invoice-minimal.html`, `credit-note.html` -- first child of `<body>`: `<div class="watermark" th:if="${watermark != null}"><img th:src="${watermark}" alt=""/></div>`; CSS `position: fixed`, page-centred, `z-index: -1`.
- Tests: `src/test/java/com/keevo/invoicing/invoice/adapter/out/pdf/` (`InvoiceTemplatesRenderingTest` pattern, `images()` helper, `KEEVO_PDF_PREVIEWS`), new `LogoWatermarkTest`, `InvoicePresentationUseCase` / controller tests in `invoicing/invoice/application/usecase` and `adapter/in/rest`.

App (`/var/tmp/keevo-e2e/bref-parite`):
- NEW `features/invoice/utils/logo-watermark.ts` -- pure: `WATERMARK_TEMPLATES`, `watermarkApplies(template)`, `withLogoWatermark(html, logoDataUri)` (insert fixed layer after `<body…>`, opacity 0.08), `watermarkState({ isOwner, invoicingActive, hasLogo, enabled })`.
- `features/invoice/utils/invoice-template-data.ts:166` -- `renderInvoiceHtml(data, template, width, { watermark })`.
- Callers: `features/invoice/screens/invoice-detail-screen.tsx:547`, `invoice-create-screen.tsx:240`, `components/add-invoice/step-recap.tsx:166-205` -- pass the company logo when the option is on.
- NEW `features/invoice/hooks/use-document-preferences.ts` -- GET/PUT `/invoicing/settings/documents` (enabled when invoicing active), `useLogoWatermark()` → company logo data URI or undefined.
- NEW `features/authentication/hooks/use-company-logo.ts` + `auth.api.ts` -- GET (arraybuffer → data URI) / PUT multipart / DELETE `/account/company/logo`; invalidates company profile + logo queries.
- NEW `features/authentication/components/company-logo-field.tsx` -- in `company-profile-screen.tsx` (edit mode): logo, « Choisir un logo » / « Retirer » (`expo-image-picker`, pattern `features/shop/screens/shop-form-screen.tsx:86-106`).
- NEW `features/invoice/screens/document-settings-screen.tsx` + `app/settings/documents.tsx` (`withAccess(…, 'owner')`) -- switch, Notice without logo, miniature A4 preview.
- `features/profile/screens/settings-screen.tsx:236-245` -- « Documents » row in the owner section when `invoicingActive === true`.
- `features/authentication/utils/access-rules.ts:197` -- `ROUTE_RULES['app/settings/documents.tsx'] = 'owner'`.
- `lib/i18n/locales/fr|en/*.json` -- labels.

## Tasks & Acceptance

**Execution:**
- [x] Backend migration, model, repository, DTOs, controller, use case (owner rule), event + audit -- the setting.
- [x] Backend `LogoWatermark` + renderers + 5 A4 templates; credit-note path reads the preference -- the rendering.
- [x] Backend tests (package by package): rendering with/without/no logo/ticket for each A4 layout + credit note, `LogoWatermark` (alpha, downscale, undecodable, cache), use case (absent unchanged, null → false, non-owner change refused, same value accepted), DTO JSON, event serialization; visual check via `KEEVO_PDF_PREVIEWS` + `pdftoppm`.
- [x] App pure module + `scripts/logo-watermark.test.mjs`; `renderInvoiceHtml` option; callers.
- [x] App company-logo block, document settings screen, settings row, route rule, i18n fr/en.
- [x] App checks: `pnpm test` (≥ 566 + new, 0 fail), `pnpm exec tsc --noEmit` (≤ 42), `pnpm lint` (≤ 5).
- [x] Device: release APK versionCode 14 on the Redmi; captures in `screens/P10/` (with logo, without logo, employee no access, in-app preview of an A4 template); API-downloaded PDFs rendered to PNG (Classique, Moderne, Minimal, Keevo, quote, credit note, ticket) with and without watermark; test data restored.
- [x] P09 follow-up: replay c-03 on versionCode 14, record in `screens/P09/P09.md`, restore.

**Acceptance Criteria:**
- Given the option on and a company logo, when an A4 invoice, quote or credit note PDF is downloaded (API or public link), then the logo appears centred, pale and behind the content on every page, and all texts remain extractable and identical.
- Given the option on, when a ticket or receipt PDF is produced (server or app), then no watermark is drawn.
- Given a V1 2.0.1 PUT without `logoWatermark`, when it is applied, then the stored flag is unchanged.
- Given the owner on the Redmi, when he opens Paramètres › Documents, then he can switch « Logo en filigrane » and sees the preview; without logo the switch is greyed with « Ajoutez d'abord un logo » leading to Profil de l'entreprise, where he can choose a logo.
- Given an employee, when he opens Paramètres or the direct link, then the option is not offered.

## Spec Change Log

- 2026-11-30 (implementation) — Moderne (backend): the page sheet `.page` paints its own grey background, which hid a
  `z-index: -1` layer entirely; with the watermark the sheet becomes transparent (`see-through`, body has the same
  colour) so the logo shows on the grey page and stays under the white cards. App: the layer goes inside the `.page`
  sheet when the template has one (`.page` made a stacking context), else right after `<body>` — same reason.
- 2026-11-30 — `useFreshCompanyProfile` (profile re-read when the logo block / Documents screen opens): without it, a
  logo uploaded elsewhere stayed invisible for an hour (persisted profile cache).
- 2026-11-30 — P09 follow-up found a defect: after an offline restart, the rights re-read on network return did not
  re-render the Modules screen (same data as the restored copy), so the « Dépenses » tile came back only at the next
  restart; fixed in `use-my-permissions.ts` (`dataUpdatedAt` tracked).
- 2026-11-30 — backend PDF tests still expected « XAF » amounts (drift from P07 « FCFA »): expectations updated so the
  touched packages are green; invoicing migration count tests moved to V21.

## Review Triage Log

### 2026-11-30 — Review pass
- verdicts: 43 findings — high 0, medium 6, low 17, false 17, maybe-false 3
- findings:
  - `[false]` `[reject]` (Intent) owner rule enforced per field (when the value changes), not on the whole PUT — the intent reads "modifiable par le propriétaire seulement" for the option; making the whole PUT owner-only would remove INVOICE_MANAGE custom roles' existing rights (V1 2.0.1 compatibility); tests cover the field rule.
  - `[low]` `[reject]` (Intent) app rendering path tested only through pure functions — the CSS layer was checked on the Redmi in-app preview (captures 07–09); no WebView harness exists.
  - `[low]` `[reject]` (Intent) company-logo upload flow untested beyond pure helpers — upload/remove exercised through the API and the block shown on the Redmi (03, 04); the picker is not opened on the personal Redmi by rule.
  - `[false]` `[reject]` (Intent) settings row hand-built instead of kit components — identical to its sibling « Mes modules » row of the same section; design guard ran green inside `pnpm test` (573/573).
  - `[low]` `[reject]` (Intent) tests do not assert the watermark is centred / large — checked visually on the 6 API renders (screens/P10/api-*); a geometric assertion would add brittle layout code.
  - `[false]` `[reject]` (Intent + Blind) XAF → FCFA test expectations without production change — `PdfFormats.xaf` already printed « FCFA » at baseline 311d72c5 (P07); the tests were stale and failing before this story.
  - `[false]` `[reject]` (Intent) P09 permissions fix bundled — explicitly requested in this run (c-03 replay), recorded in the Spec Change Log and P09.md.
  - `[medium]` `[patch]` (FUS-NFR11 M1 + Blind + Edge) watermark memo: static synchronized LRU bounded by count, non-atomic get/put, transient failure memoized — replaced by a Caffeine cache weighed by data-URI length (8 MB), atomic `get(key, loader)`, only « not an image » remembered (backend 739e5561).
  - `[medium]` `[patch]` (FUS-NFR11 M2 + Edge + Verification other) logo replaced elsewhere printed for up to 1 h, setting propagated after up to 30 min — both staleTimes 5 min (app 3145cbc).
  - `[low]` `[patch]` (FUS-NFR11 L1) MAX_SIDE_PX 1200 dead (logos ≤ 600 px upstream) — set to 600 (739e5561).
  - `[maybe-false]` `[reject]` (FUS-NFR11 L2) image possibly embedded once per page — if true only `low` (PDF size); multi-page test exists; would be settled by counting XObjects.
  - `[low]` `[reject]` (FUS-NFR11 L3) logo embedded twice when on — inherent to the option; faded PNG ≤ 600 px.
  - `[low]` `[reject]` (FUS-NFR11 L4) base64 string concatenation — linear on Hermes; logos ≤ 2 MB once per 5 min.
  - `[low]` `[reject]` (FUS-NFR11 L5 + Blind) compat constructors / overloads without deprecation — needed by existing tests and old event deserialization; all production call sites pass the flag.
  - `[low]` `[reject]` (FUS-NFR11 L6) logo fetched on every device when the option is on — one cached query per 5 min, not per document.
  - `[false]` `[reject]` (Blind) application layer imports CurrentActor — existing convention of the invoicing use cases (e.g. DocumentAccess / sync handlers); no harm named.
  - `[medium]` `[patch]` (Blind) API 403 test used an employee refused upstream — added a custom role with INVOICE_MANAGE: 403 on change, 200 when resending the current value (739e5561).
  - `[low]` `[reject]` (Blind + Edge) stale full-object PUT by a non-owner refused — only custom roles hold INVOICE_MANAGE; the app sends only the changed field; a clear French 403 is the specified behaviour.
  - `[low]` `[patch]` (Blind) ticket integration check `<= 1` weak — compared with the same ticket before the option (739e5561).
  - `[low]` `[patch]` (Blind + Edge) turning the option off left no audit trace — detail ends « logo en filigrane : oui / non » (739e5561).
  - `[low]` `[patch]` (Blind) migration test only bumped the version — asserts `logo_watermark` NOT NULL default false (739e5561).
  - `[low]` `[reject]` (Blind) `class="page"` regex brittle — the app templates are fixed files; falls back to `<body>` safely.
  - `[false]` `[reject]` (Blind) app misses the Keevo standard layout and credit notes — the app has no local template for either (only classic/modern/minimal/receipt/tickets).
  - `[low]` `[patch]` (Blind) upload size stated as 200 Ko — server accepts 2 MB raw and re-encodes; comment corrected (3145cbc). Picker quality matches the existing shop-logo picker.
  - `[low]` `[reject]` (Blind + Edge) print before the queries resolve / offline first print without watermark — graceful degradation, never wrong content; queries are cached.
  - `[false]` `[reject]` (Blind) « Documents » row visible to non-owners — the row sits inside the `isOwner &&` « Ventes » section of settings-screen.tsx; capture 10 shows the employee has no row.
  - `[false]` `[reject]` (Blind + Verification) `dataUpdatedAt` fix ineffective — the c-03 replay on the Redmi failed before 11683c0 and passed after (P09.md rows d, f), so the bad outcome does not occur.
  - `[maybe-false]` `[reject]` (Verification) no hook-level test of the permissions fix — if true only `low` (device-verified); the app has no hook harness.
  - `[maybe-false]` `[reject]` (Edge) OOM on a huge-dimension logo — logos are normalized to ≤ 600 px at upload (ImageIoCompanyLogoNormalizer); if true `low`.
  - `[low]` `[reject]` (Edge) documents screen shows « off » when the GET fails — toggling then sets an explicit value (harmless); adding an error branch not worth it.
  - `[medium]` `[patch]` (Verification) credit-note use case hand-off untested — API test fetches /credit-notes/{id}/pdf before/after enabling (739e5561).
  - `[medium]` `[patch]` (Verification) Moderne visibility untested — `modernVisible` rasterizes page 1 on/off; fails when `see-through` is removed (739e5561).
  - `[medium]` `[patch]` (Verification) app A4 guard untested — guard moved to pure `watermarkDocument`, tested on template-shaped HTML for every template (3145cbc).
  - `[false]` `[reject]` (Verification other) document preferences 30 min staleness — merged into the staleTime patch above.
  - `[false]` `[reject]` (Blind) the app may not cover every server document — same as the Keevo-standard/credit-note row: no such local template.
  - `[false]` `[reject]` (Intent) app credit notes not watermarked — the app does not print credit notes locally.
  - `[false]` `[reject]` (Intent) R7 receipt on an A4 sheet — excluded by family as the intent says (« jamais sur les formats reçu/ticket »).
  - `[false]` `[reject]` (Intent) `null` = false reading — matches the existing DTO convention (`null` = back to default).
  - `[false]` `[reject]` (Intent) design guard not shown as run — it runs in `pnpm test` (green).
  - `[false]` `[reject]` (Intent) logo upload outside the intent — needed for the specified « Ajoutez d'abord un logo » link (the RN « Profil de l'entreprise » had no logo); recorded in the spec Intent.
  - `[false]` `[reject]` (Edge) migration on prod tenants with an existing row — `ADD COLUMN … NOT NULL DEFAULT false` fills existing rows.
  - `[false]` `[reject]` (Blind) fade recomputed concurrently — fixed by the atomic cache load (same root as M1).
  - `[low]` `[patch]` (found at triage on the API renders) payment method printed raw on server PDFs (« mobile_money ») — `BrefLayoutView.methodLabel` prints French labels, free text kept; `PaymentMethodLabelTest` (backend 3ed1c35b).

## Design Notes

Pattern: **strategy per layout** already used by `InvoicePdfRenderer` — the watermark is one more template variable, decided once in the renderer from (flag, logo, layout); templates stay dumb (`th:if`). Image fading is a small **pure transformer with a content-addressed memo** (key = SHA-256 of the logo bytes, so a new logo is a new key: invalidation is implicit; bounded to 32 entries). App: same split — pure `withLogoWatermark` string transform, hooks only fetch.

Why a pre-faded PNG on the backend: OpenHTMLtoPDF 1.1.22 has no `opacity` (checked: no `opacity` in `CSSName`); PDFBox keeps PNG alpha as an SMask, so the faded image is truly transparent over coloured areas. The app uses CSS `opacity: .08` (Chromium print WebView).

Cost: per PDF +0 queries on invoices (preferences already read), +1 on credit notes; fading O(pixels) once per distinct logo (≤ 1200 px side). App: preferences and logo cached by react-query (logo key includes `hasLogo` and is invalidated on upload/delete), no request per document.

Placement: `position: fixed` repeats on every page in both engines; `z-index: -1` paints it under in-flow content; on Moderne the sidebar/table backgrounds may cover part of it — acceptable (behind the content, never above).

## Verification

**Commands:**
- `cd keevo/backend && mvn -q test -Dtest='com.keevo.invoicing.invoice.adapter.out.pdf.*Test'` -- green (then each touched package separately).
- `cd /var/tmp/keevo-e2e/bref-parite && node --test scripts/logo-watermark.test.mjs && pnpm test && pnpm exec tsc --noEmit | grep -c 'error TS' && pnpm lint` -- tests green, tsc ≤ 42, lint ≤ 5.

**Manual checks:**
- PNG renders of the downloaded PDFs in `screens/P10/`; Redmi captures of the settings screen (with / without logo), the company-logo block, the employee view and the in-app A4 preview.

## Auto Run Result

Status: done

**Summary.** Optional « Logo en filigrane » (owner only, off by default): the company logo, faded to 8 %, centred on every page behind the content of A4 invoices, quotes and credit notes (server Keevo / Classique / Moderne / Minimal / credit note, app Classique / Moderne / Minimal); never on receipts or tickets. Public link and server sending serve the same PDF. App: Paramètres › Documents (switch, A4 miniature, « Ajoutez d'abord un logo » → Profil de l'entreprise) and a company-logo block (choose / replace / remove).

**Commits.** Backend (`refonte/modulaire`, origin + origin2, develop): `068c57b7` (feature), `07413254` (docs, captures, RAPPORT), `739e5561` (review), `3ed1c35b` (payment method label). App (`feat/parite-keevo-v1`): `088c31a`, `11683c0` (device fixes + P09 c-03), `3145cbc` (review).

**Files.** Backend: `V21__document_logo_watermark.sql`, `DocumentPreferences`, `JdbcInvoicePresentationRepository`, request/response DTOs, `InvoicePresentationController`, `InvoicePresentationUseCase` (owner rule), `DocumentPreferencesUpdatedEvent` + `AuditEventListener`, `InvoiceDocumentRenderer.RenderRequest`, `InvoiceDocumentUseCase`, `CreditNote*` renderer/use case, new `LogoWatermark`, `InvoicePdfRenderer`, `BrefLayoutView`, 5 A4 templates; tests `LogoWatermarkTest`, `LogoWatermarkRenderingTest`, `InvoicePresentationPreferencesTest`, `PaymentMethodLabelTest`, full-context and migration tests. App: `logo-watermark.ts`, `company-logo.ts`, `use-document-preferences.ts`, `use-company-logo.ts`, `company-logo-field.tsx`, `document-settings-screen.tsx`, `app/settings/documents.tsx`, settings row, route rule, invoice screens/recap, `use-my-permissions.ts` (P09 c-03), i18n fr/en, `scripts/logo-watermark.test.mjs`.

**Review.** 43 findings (5 layers incl. FUS-NFR11): 0 high, 6 medium, 17 low, 17 false, 3 maybe-false. Patched: 6 medium entries + 7 low (incl. one found at triage). Rejected: 17 false, 10 low, 3 maybe-false (reasons in the log). Deferred: none.

**Follow-up review recommended: false** — no high; the medium patches are tests and a cache swap, each verified by a test that fails without it (Moderne pixel test, A4 guard test, credit-note API test, custom-role 403).

**Verification.** App: `pnpm test` 573/573 (design guard included), tsc 42 (baseline 42), lint 5 (baseline 5). Backend: `adapter.out.pdf` package 69/69, `InvoiceTemplatesLinksFullContextTest` 18/18, `InvoicingMigrationPostgresIntegrationTest` 6/6, audit tests, `BrefSalesImportFullContextTest` 4/4 — package by package. API PDFs rendered with/without watermark (screens/P10/api-*), Redmi versionCode 14 captures 01–11, P09 c-03 replayed (defect found and fixed). Test data restored (option off, logo removed, invoicing off, test role deleted, owner on the Redmi).

**Residual risks.** Company-logo picker not exercised on a device (personal Redmi gallery). Tenants without the invoicing module (all migrated V1 tenants, V50) do not see the option and their app PDFs are unchanged. The review build was not reinstalled on the Redmi (5-minute staleTimes, pure guard refactor only).
