# Phase 2.22 — Staff portal and frontend verification

This is a local-development verification record, not a production deployment or a claim of WCAG conformance. Checkpoints A–F were accepted before the route-splitting work in G.

## Completed interface checkpoints

- **A:** authenticated staff shell, responsive navigation, active section and college context.
- **B:** staff Overview and Account / Session pages using existing APIs, without invented activity or totals.
- **C:** fleet and routes presentation, including availability and ordered-stop workflows.
- **D:** student search, assignment history, creation and lifecycle reviews, including uncertainty and version-conflict handling.
- **E:** planned-schedule list and draft presentation, publication, closure, withdrawal and atomic supersession reviews. Published SPECIAL exceptions stay with their original publication.
- **F:** targeted accessibility and responsive corrections, including focus restoration, form announcements and staff-scoped form-border contrast.
- **G:** feature-route splitting, loading and failure handling, measurements and regression verification described below.

The staff shell and student portal retain their existing guards and URLs. Student and staff features remain subject to server authorization; lazy loading is not an authorization mechanism. Lifecycle request contracts and backend data rules were not changed in G.

## Route loading and recovery

React lazy imports load staff Overview, Account, Fleet, Routes, Assignments and Schedules, and major student feature pages, only when their guarded route renders. Authentication and shared layouts remain in the entry bundle. A polite status announces route loading; a route-level error boundary offers an explicit page reload when a module fails. Reload requests the application's current entry again and depends on the deployment serving fresh HTML; no automatic reload loop is used.

## Production build and route measurements

The accepted F baseline and the G build used the same local build command. Sizes below are bytes. `gzip` values in the first table are Node's default gzip compression of each generated file; they are not a statement about a production server's compression settings.

| Measure | F baseline | G |
| --- | ---: | ---: |
| Main entry, raw | 597,248 | 399,368 |
| Main entry, gzip | 163,365 | 122,064 |
| All generated JavaScript, raw | 597,248 | 611,123 |
| Sum of separately gzipped JavaScript files | 163,365 | 191,140 |
| Generated JavaScript files | 1 | 31 |

The F build's chunk-size warning applied to the single JavaScript entry. The G build emitted no chunk-size warning, without changing the threshold. Total generated JavaScript increased because features and shared code are distributed across files; this is distinct from initial transfer. The 399,368-byte shared entry remains the largest chunk and includes the application shell, React/router and shared dependencies.

Chrome Resource Timing measurements used a local production-file server with gzip and the existing local API proxy. Fresh browser contexts restored an authorized fictional session, then directly opened the stated page. These are JavaScript encoded-body bytes, excluding HTML, CSS, headers and API responses, not end-user timing or production-network measurements.

| Cold initial route | F: JS requests / encoded bytes | G: JS requests / encoded bytes |
| --- | ---: | ---: |
| Staff Overview | 1 / 163,365 | 6 / 130,949 |
| Student Dashboard | 1 / 163,365 | 7 / 128,926 |

The initial staff request included the shared entry, Overview and the small API modules needed by its previews; it did not include the Fleet, Routes, Assignments or Schedules page modules. Student initial requests included Dashboard and student shared modules, but no staff page modules. In one staff single-page navigation sequence, the additional encoded bytes were Fleet 4,107, Routes 4,471, Assignments 8,616 and Schedules 8,976; revisiting Fleet fetched no JavaScript resource. One observed in-app navigation to Fleet issued one Fleet list API request. Results depend on the navigation path and cache state.

## Verification and boundaries

- Frontend: 178 tests passed across 31 test files. TypeScript, ESLint and the production build passed. The new tests exercise loading, failed-module recovery, navigation away before resolution, session clearing, account switching and guards that prevent unauthorized feature-module loading.
- Backend: the existing suite was run against its previously established isolated fictional test database, with separate runtime and fixture identities. It ran 159 tests: 158 passed and one errored. `AssignmentLifecycleConcurrencyTest.actualV17DeadlockRollsBackAndSameKeyRetriesWholeTransaction` could not set `deadlock_timeout` because the database identity lacks permission. No privilege grant was made. This leaves that deterministic deadlock scenario unverified in this run; it is not a passing backend suite.
- Chrome: anonymous landing and protected redirects; staff and student sign-in; direct and in-app navigation; staff feature chunks and repeat navigation; a deliberately failed chunk and reload; sign-out and simulated expiry during a delayed chunk; student denial of staff access; 320px layout and actual 200% browser zoom. Representative fleet, assignment and schedule dialogs were opened without committing mutations. A future assignment status and a successor date were simulated for review-only checks.
- Checkpoint F included sampled contrast, keyboard, focus, 320–1440px reflow and Chrome accessibility-tree checks. Screen-reader testing, mobile on-screen keyboard behavior, exhaustive touch-target and contrast coverage, and complete WCAG 2.2 AA conformance remain unverified.
- The prior schedule mock defect and a separate route-option timing race were corrected in earlier checkpoints. Neither recurred in the final frontend run. The separately observed Digital Pass concurrency issue remains on the quality backlog; a passing run is not proof of permanent resolution.

No production data, deployment, backend code, database migrations, dependency manifests or lockfiles were changed as part of this frontend checkpoint. The isolated backend suite uses fictional test fixtures and may write to its dedicated test database.
