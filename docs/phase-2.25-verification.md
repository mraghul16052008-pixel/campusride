# Phase 2.25B verification

The release owner approved the refined visual direction. This checkpoint establishes the public homepage and shared design foundation for later frontend work. It uses accepted main baseline `6012f73a9cd92f2c28f3484d61ff93583b66e215`.

## Approved design and implementation

- The homepage pairs a CampusRide wordmark and a local campus shuttle illustration with concise portal rows. Student Login goes directly to `/login` and Staff Login to `/staff/login`. On mobile both actions appear before the illustration. The footer identifies the fictional local environment, and the not-found page links back home.
- The refinement uses neutral black and charcoal in Dark, preserves the light surfaces in Light and uses blue selectively for branding, focus and selected states. Primary actions are blue in Light and off-white in Dark. Shared components use semantic tokens for surfaces, readable text, control boundaries and status colors.
- The document carries `data-appearance` for the selected preference and `data-theme` for the resolved palette. Inline startup applies the preference and native color scheme before first paint. System is the default and follows `prefers-color-scheme` changes. Explicit Light and Dark persist across reloads and navigation. The app stores only the appearance preference under `campusride.appearance`. Invalid or blocked storage defaults to System, and the control can still apply a preference for the current document when writes are blocked.
- The compact appearance selector uses a named radio group in a keyboard-accessible dialog and shows the current mode in its trigger. The selector is available on the public, sign-in, student and staff layouts. Switching appearance updates presentation without remounting authentication or issuing an API request.

## Semantic tokens

The [stylesheet](../apps/student-web/src/styles/index.css) defines the palette, shared component styling and compatibility rules for existing views. Grouped values below follow the order in the token column.

| Token | Light | Dark |
| --- | --- | --- |
| Canvas / shell / panel / secondary surface / elevated and dialog | `#F8FAFC` / `#FFFFFF` / `#FFFFFF` / `#F1F5F9` / `#FFFFFF` | `#09090B` / `#121214` / `#18181B` / `#1C1C1F` / `#222225` |
| Primary / secondary / muted text | `#111827` / `#475569` / `#526174` | `#FAFAFA` / `#A1A1AA` / `#90909A` |
| Decorative divider / essential control border | `#CBD5E1` / `#64748B` | `#303036` / `#71717A` |
| Brand / brand foreground / selected surface / focus | `#1D4ED8` / `#FFFFFF` / `#EAF2FF` / `#2563EB` | `#60A5FA` / `#09090B` / `#172331` / `#93C5FD` |
| Primary action / foreground / hover / pressed | `#1D4ED8` / `#FFFFFF` / `#1E40AF` / `#1E3A8A` | `#F4F4F5` / `#18181B` / `#E4E4E7` / `#D4D4D8` |
| Disabled surface / text / skeleton / backdrop | `#E2E8F0` / `#475569` / `#E2E8F0` / `#02061777` | `#303036` / `#A1A1AA` / `#303036` / `#000000B3` |
| Info text / surface / border | `#1E40AF` / `#EFF6FF` / `#BFDBFE` | `#BFDBFE` / `#172331` / `#3D5E86` |
| Success text / surface / border | `#166534` / `#F0FDF4` / `#BBF7D0` | `#BBF7D0` / `#162920` / `#3B6F55` |
| Warning text / surface / border | `#92400E` / `#FFFBEB` / `#FDE68A` | `#FDE68A` / `#30261A` / `#816438` |
| Error text / surface / border | `#991B1B` / `#FEF2F2` / `#FECACA` | `#FECACA` / `#372226` / `#8E4E58` |

## Verification evidence

- **Visual refinement record.** The release owner reviewed Light and Dark desktop and mobile homepage screenshots, the appearance selector and representative frontend views. The refinement run reported 237 tests passing across 34 files, clean TypeScript and ESLint checks, a successful production build and passing Chrome checks.
- **Finalization rerun.** `npm run test` passed all 237 tests across 34 files. `npm run typecheck`, `npm run lint`, `npm run build` and `git diff --check` passed. The rebuilt production files matched the reviewed refinement build byte for byte.
- **Browser scope.** Finalization repeated the refinement checks. Native Chrome 155 exercised the homepage, not-found page and selector in both themes at 1440, 1024, 768, 390 and 320 CSS pixels. Native 200% zoom reduced a 1440 CSS-pixel viewport to 720 CSS pixels. Checks covered document reflow, both login links, keyboard navigation, radio selection, visible focus, Escape, focus restoration, reduced motion, first paint, reload persistence, device synchronization and sign-in draft preservation. Student Dashboard, Staff Overview, navigation drawers, Fleet review and Digital Pass presentation used fictional frontend fixtures. No usable QR was captured.
- **Sampled contrast, Light / Dark.** Primary action text 6.70:1 / 16.12:1, supporting text 7.24:1 / 7.76:1, input boundaries 4.76:1 / 3.67:1, staff dialog select boundary 4.76:1 / 3.28:1, and dialog focus 5.17:1 / 8.80:1. The evidence is limited to the views and states exercised. Application-wide visual acceptance and full WCAG conformance remain unverified.

## Remaining work and release boundaries

- **C** is the authentication redesign and requires separate references and authorization. **D** covers student navigation and transport pages. **E** covers student services and account pages. **F** covers the staff shell, overview and workflows. **G** covers broader frontend acceptance. Carry the approved tokens and appearance behavior into each checkpoint.
- **Phase 2.24 is paused and unaccepted.** The original checkout retains its two unstaged Digital Pass backend files. Their tracked diff fingerprint was verified during finalization. Backend source, tests, migrations, dependencies and security controls match the accepted baseline on the frontend branch.
- **Phase 2.23 retains its fictional-local acceptance only.** Before a real-college pilot, obtain independently reviewed evidence for the exact original post-fix cross-session Chrome regression, including zero wrong-college writes and receipts, and obtain live browser chunk-error recovery evidence. Deployment-specific authentication, session, tenant and database-security checks and explicit pilot approval are still required. Production requires a separate security and operational review and explicit approval. [Phase 2.23 release record](phase-2.23-verification.md#release-owner-acceptance-gate-amendment-2026-11-20)
