# Phase 2.23 Checkpoint B — database foundation verification

Checkpoint C backend API acceptance is recorded [below](#checkpoint-c--backend-api-acceptance); the Checkpoint B evidence remains unchanged historical context.

Verified against implementation baseline `0bfc4ed910ad4ae644e310610e234c30f6bafb23` on private main. This is local database acceptance only, not actual transport operation, HTTP/browser functionality or production deployment. The [database contract](phase-2.23-local-trip-database.md) describes the implemented policy, SQL functions, bootstrap and remaining Java integration.

## Scope

Added forward-only V22, restricted trip-writer bootstrap, startup privilege checks, fictional JDBC/Flyway tests and documentation. No REST endpoint, production trip Java service, staff/student UI, dependencies, lockfiles, assignment/pass rules, notification or migration beyond V22 was added. All 21 accepted migration files were compared byte-for-byte with the baseline and remain unchanged.

V22 introduces nine tables: personnel, personnel events/requests, concrete bus/personnel resource controls, trips, immutable trip stops, reservation history, trip events/requests. GiST interval exclusion and partial ACTIVE-resource uniqueness serve separate purposes. Deferred commit checks reject contradictions between trip state, unreleased/live resources, stop inventory and latest audit version. Terminal outcomes release claims without rejecting an overrun against a later booking; ten-minute cooldown is checked independently before the next start.

## Environment and actual Flyway execution

Used a separately initialized native PostgreSQL **18.6 (Ubuntu 18.6-0ubuntu0.26.04.1)** cluster listening on **127.0.0.1:48569**, private storage outside the repository. New databases:

- `campusride_demo_223_b_fresh`: actual empty-schema Flyway V1→V22 installation.
- `campusride_demo_223_b_upgrade`: actual Flyway V1→V21 installation, populated fictional assignment, managed publication, SPECIAL and audit fixtures, then V21→V22 upgrade.

All Flyway execution used `campusride_migrator`, verified non-superuser and NOINHERIT. Role creation/bootstrap used the isolated local operator; credentials remained external/private. The final reviewed bootstrap was executed before the final fresh/upgrade run. No accepted database, existing backend/browser service or earlier cluster was migrated or restarted. Earlier development-attempt databases were retained only in this isolated cluster; checksums were never repaired.

The fresh/upgrade verification passed. Successful history versions are 1–22 in both databases. V1–V21 history rows/checksums and the populated legacy table snapshots were unchanged across upgrade; new trip tables were empty immediately afterward. Public function bodies, ownership, configurations and ACLs matched fresh versus upgrade after all tests. Later reruns validate the prepared databases; new empty databases are required to reproduce installation evidence. Tests never clean/drop a database automatically.

## Backend tests

Final offline Maven backend run completed with **BUILD SUCCESS** in 4 minutes 55 seconds:

| Group | Tests | Failures / errors / skips |
|---|---:|---:|
| Existing accepted backend suite | 159 | 0 / 0 / 0 |
| TripFoundationIntegrationTest | 33 | 0 / 0 / 0 |
| TripFlywayVerificationTest | 1 | 0 / 0 / 0 |
| Total | **193** | **0 / 0 / 0** |

The focused targeted verification also passed. Initial development name-resolution errors and incorrectly targeted negative-test assertions were corrected before the final run; earlier failed runs are not counted as success.

The final trip class recorded **36 ordered races with observed blocking PIDs**. Two additional lock gates tested simulated midnight ordering/commit timing, and a third gate established the genuine V17 deadlock cycle. These are database session observations, not a browser performance measurement.

Observed cases include:

- Conflicting bus, driver and optional-conductor reservations: 23P01 with full rollback.
- Different buses on one route; later nonoverlapping resource reuse.
- Active bus/driver/conductor protection beyond the old window: 23505; no timestamp-based automatic release.
- Completion against a waiting later start: P2313 during turnaround, successful start at the exact ten-minute boundary. Early finish and overrun both retain history and release claims atomically.
- Competing starts and cancellation/start in both orders: one transition, stale loser P2303.
- Maintenance, route/stop/personnel deactivation, staff suspension/grant revocation and college suspension in both orders; current restored authorization is required to reconcile an active trip.
- Actual V21 closure/supersession and actual V8 SPECIAL/CANCELLED/college-closure publication in both orders. Changed/ineligible sources reject without mutation; start-first retains original history and permits terminal recording.
- SPECIAL original-parent/event provenance, published exception immutability, unmanaged source rejection and closure precedence. A management-version-only change preserves the material fingerprint and is recorded separately at start.
- Same-key concurrent replay commits one result; changed payload conflicts. Revoked authority cannot replay a prior result.
- Audit failure rollback; injected 40001 request-write failures retry at most three fresh transactions with one final event/result. This injected serialization test is distinct from the real deadlock evidence below.
- Cross-college resource rejection, FK 23503, immutable history/snapshot protection, direct-write 42501, startup rejection of a column-only INSERT grant and temporary-schema shadowing resistance.
- Explicit NO_CONDUCTOR, personnel versions/audit, prohibition of active crew edits and deferred rejection of contradictory live claims at commit.
- Timed endpoints, null intermediate times, preserved legacy microsecond precision, duration/start boundaries, canonical Unicode/escaping/null bytes and SHA-256 agreement with Java.
- Java/PostgreSQL instant agreement for UTC, Asia/Kolkata, Pacific/Kiritimati, America/New_York and Australia/Lord_Howe. PostgreSQL and Java reject tested spring gaps/fall overlaps; Java-facing code must still fail closed on timezone-database disagreement.

## Genuine deadlock and fresh retry

The final trip test reproduced the existing V17 route-row/advisory inversion with real independent sessions. JDBC observed literal **40P01**. Runtime PID **92074**, fixture PID **92075**; aborted transaction **10324**, retry transaction **10326**; original request key `e04f5054-7caf-493b-88e9-e3c32c981e51`. Exactly one trip event and request remained. The conflicting route-stop change was rejected with 23514. The database deadlock counter increased **0→2** during the full run, which includes the accepted assignment deadlock test and this new trip test. No global deadlock-freedom claim is made.

The production functions do not restart transactions. A future authorized service must implement the documented bounded READ COMMITTED whole-transaction retry/uncertain-commit contract. The non-HTTP tests verify fresh transactions and preserved keys; no production API/service layer was silently added.

## Privilege and fixture cleanup

Final inspection of both databases confirmed:

- `campusride_trip_writer` is NOLOGIN/NOINHERIT with no superuser, CREATEDB, CREATEROLE or BYPASSRLS flags, no table/schema ownership, and exactly three owned functions: personnel command, trip command and authenticated occurrence inspection.
- Runtime has no writer membership, no schema CREATE and zero direct mutation privileges on the nine new tables, including column-level grants and TRUNCATE. Writer cannot execute existing assignment/schedule lifecycle entry points.
- PUBLIC has no new helper/entry-point execution grants. Trusted search paths and qualified references remain in place.
- Temporary writer schema CREATE was revoked. The negative-test runtime column INSERT grant was revoked and startup checks passed afterward.
- The fixture-only parameter-specific `deadlock_timeout` SET permission was revoked immediately after each test process. Final ACL has no parameter row, and both migrator/runtime report SET=false. Runtime never received this permission; cluster-wide detector settings were not changed.
- Private fixture clock/schema, audit/request fault triggers and temporary helper references were removed. Public function definitions/owners/ACLs match the untouched upgraded installation. No inconsistent active/terminal reservation remained.

Midnight tests used a private fixture clock installed/restored in the disposable database. They prove post-lock decision ordering and accepted-before-midnight commit behavior, not a real wall-clock midnight crossing. No clock input or override exists in the production SQL contract.

## Limits and next gate

Database foundation: **GO for separately authorized Checkpoint C API implementation**. HTTP role/CSRF/no-store/error mapping, production retry service, minimum-data read models and browser workflows remain unimplemented and unverified for trips. Existing backend regression coverage passed, but this is not certification of distributed operation or permanent absence of unrelated races.

Timezone offset enumeration and college-wide serialization prioritize correctness; high-volume latency/throughput and production migration lock impact are not established by fictional fixtures. No real personnel, trip, passenger, GPS or operational data was used. The experimental cluster was stopped normally after final inspection, retaining private evidence and disposable data. A read-only check confirmed the established browser database remains at V21. Existing local V21 environments require the reviewed writer bootstrap before a future V22 startup; they were deliberately left unchanged here.

Local detailed logs and final audit are outside version control under `/tmp/campusride-phase223-b/`. Do not publish that directory wholesale: it also contains private generated test credentials and disposable database storage. Only reviewed code, tests and this documentation belong in Git.

# Checkpoint C — backend API acceptance

Implemented and verified from accepted Checkpoint B `305635c6d310a9705236f59c11246b3ef8028d75`. The preceding Checkpoint B sections are preserved historical evidence. Checkpoint C adds the [REST contracts and caller behavior](phase-2.23-trip-api.md), not a replacement database lifecycle or Staff Trip Operations UI.

## Final execution results

A newly initialized, separate PostgreSQL 18.6 cluster listened only on 127.0.0.1:58919. It used the deliberately isolated `campusride_demo_223_b_fresh` / `campusride_demo_223_b_upgrade` names required by the existing guarded Flyway test, on this new port. No established browser database or shared service was migrated, restarted or used for writes. Role bootstraps ran in the accepted lifecycle → schedule → trip order before migrations. Migration connections were non-superuser `campusride_migrator`; application and production-caller connections were restricted `campusride_runtime`. Generated credentials and disposable storage remained outside source control.

Actual empty fresh V1→V22 and populated V21→V22 Flyway migration/validation passed. Later validation during the complete suite passed again, preserving accepted legacy history/checksums/data. All V1–V22 files were compared byte-for-byte with Checkpoint B: **22 unchanged**. No dependency, lockfile, configuration, frontend, older lifecycle or migration source changed.

| Verification | Tests | Failures / errors / skips |
|---|---:|---:|
| New `TripOperationApiIntegrationTest` focused run | **24** | **0 / 0 / 0** |
| Existing accepted backend tests, including 33 database foundation tests and one fresh/upgrade test | **193** | **0 / 0 / 0** |
| Final complete backend run, including the 24 new tests | **217** | **0 / 0 / 0** |

The final full offline Maven process exited 0 with BUILD SUCCESS in **2 minutes 38 seconds**. The new API class took 29.94 seconds in that full run. Earlier development runs exposed fixture rate-limit aggregation, missing student profile, stale session reuse, invalid successor coverage and an incorrect expected logout status; these fixture/assertion issues were corrected before final passing runs. Authentication throttling, CSRF, session checks and existing assertions were not disabled or weakened.

## HTTP, authorization and read models

Verified real HTTP staff authentication using ephemeral fictional credentials held only in test memory. Anonymous access returns 401, fictional student access 403, missing CSRF 403, revoked sessions cannot read or replay, and cross-college trip details/history/commands/personnel references remain inaccessible. Protected successes and mapped errors carry no-store. Registration, canonical duties, exact-version updates, bounded/opaque list and history pagination, literal choices/preview routing and strict unknown-field/version/key validation passed.

Personnel REGISTER/UPDATE use only `manage_transport_personnel`; trip CREATE/CREW/START/CANCEL/COMPLETE/ABORT use only `manage_transport_trip`; preview calls only `inspect_transport_trip_occurrence`. Actual PostgreSQL catalog signatures and jsonb receipts were checked. No new privileges were needed for bounded bus/route choices. Creation/start source, stops, crew and audit snapshots remain database-owned. Read models expose immutable provenance and original planned versus recorded timestamps without fabricated movement, passenger, activity or tracking metrics.

Session invalidation while an HTTP START waited on an observed college lock returned 401 and rolled back the attempted transition. A separate test shortened the actual server-side HTTP session timeout to one second, observed the lock wait, let the session expire and confirmed 401 with PLANNED state and only the original CREATE/CREW events. Logout's established 204 response clears subsequent protected access. These guards use the existing local session registry and recheck immediately before commit; they do not introduce a suspension bypass or a new authentication mechanism.

## Lifecycle, idempotency and concurrent callers

New HTTP tests exercised preview without any reservation, reviewed creation, crew assignment, explicit NO_CONDUCTOR, missing/inactive crew, completion, cancellation, abortion, terminal immutability, source change and genuine SPECIAL provenance. They verified same-bus overlap, active overrun across a later service date, turnaround rejection followed by acceptance at the exact ten-minute boundary, and after-midnight terminal recording despite bus maintenance. Cross-college bus/personnel references fail safely.

Concurrent independent authenticated HTTP sessions submitted an identical UUID key and received one 201 and one replay 200 with the same event ID. Changed-payload reuse returns 409 IDEMPOTENCY_KEY_REUSED. Repeating a completed request while treating its first result as lost returns its original receipt and leaves one event. This is response-loss replay modeling, not a claim of network-partition or process-crash certification.

The new production-service tests recorded **16 ordered races with observed blocking PIDs**: bus/route/stop availability, staff suspension, grant revocation, college suspension, actual V21 closure and supersession, each in both orders. Source-first/unavailable-first rejects without a trip transition; start-first preserves the original source history and permits the later management change. Current authorization is rechecked after the wait. The full run also repeated the **36 existing foundation ordered races**, including personnel allocations, source exception/closure publication, competing transitions, cooldown and immutable resource guarantees. HTTP mappings and production transaction orchestration are newly covered; the 33 accepted SQL foundation tests remain a distinct database coverage group.

The genuine V17 inversion was reproduced through the actual production `TripOperationService`, with test-only JDBC lock gates and independent real PostgreSQL sessions, not a mocked deadlock. The complete run observed literal **40P01**, runtime PID **25241**, competing fixture PID **28640**, aborted transaction **8370**, fresh retry transaction **8372**. The competing route-stop insert failed 23514. The service reused the original request key/payload and committed exactly one trip event and one matching request receipt. Reuse of a physical pooled connection is allowed; distinct transaction IDs prove the new transaction boundary. The separately rerun foundation deadlock used runtime **27135**, fixture **27136**, aborted transaction **6996** and retry **6999**, also literal 40P01.

Injected 40001 request-write failures exercise the same production caller: two failures then one successful fresh attempt, or three failures followed by RETRYABLE_CONFLICT with no trip/event committed. Audit-trigger failure rolls back START and all active claims. This injected serialization evidence is separate from the real deadlock. Test tracing checks READ COMMITTED and actual local 2s lock / 6s statement / 8s transaction settings for each production command attempt. Spring additionally applies the 8s transaction timeout. No individual-statement retry or automatic business-conflict retry exists.

## Timezone and decision evidence

New HTTP preview tests compare Asia/Kolkata midnight/fractional-second times and null intermediate stops with Java ZoneRules; a normal America/New_York summer midnight occurrence resolves to the exact expected UTC microseconds. Tested 2027 New York spring-forward gaps and fall-back overlaps return LOCAL_TIME_NOT_UNIQUE rather than normalization. CREATE/START inspect the actual database event occurrence in the same transaction. An injected Java/database disagreement after the writer returned caused TIMEZONE_RULES_MISMATCH and zero committed trip, stops, reservations, event or request rows.

Production-caller midnight lock gates prove both orderings: a START waiting until the next local service date rejects, while a decision accepted before midnight can commit afterward with its original recorded instant. These are controlled fictional-clock tests, not a wall-clock midnight observation. The full suite also repeats the accepted UTC, Asia/Kolkata, Pacific/Kiritimati, America/New_York and Australia/Lord_Howe database/Java agreement and gap/overlap checks. Authoritative operating-window/resource decisions remain in V22 after locks.

## Final privileges, restoration and remaining scope

Final catalog inspection in both dedicated databases confirmed:

- All 22 successful Flyway versions remain installed; runtime has **zero** protected direct mutation privileges across all nine new tables, including column grants and TRUNCATE, and no trip-writer membership.
- Trip writer retains exactly the three approved entry points returning jsonb, NOLOGIN/NOINHERIT and no elevated flags or public-schema CREATE.
- Public function definitions, named owners and ACLs match the untouched upgraded installation after testing. Fixture clock/schema and fault triggers/functions were removed. No terminal trip retained an active/unreleased claim.
- The operator revoked fixture-only SET on deadlock_timeout in a finally block after each test process. Final fixture/runtime privileges are **false / false**. Runtime never received that grant. No cluster-wide detector setting was changed.
- V19/V20/V21 and the entire accepted backend regression remain passing; no old assertion or rule was weakened. Secret review found no generated credential in reviewed source/docs, and no generated artifact belongs in the commit.

Checkpoint C: **GO for separately authorized Checkpoint D frontend implementation**. No staff trip UI was implemented. Real operations, driver/conductor login, GPS/ETA, boarding/attendance, passenger manifests, automatic dispatch, notifications, payments, deployment and Phase 2.24 remain excluded. Existing single-process local sessions, college-wide serialization, timezone enumeration throughput and real operational availability remain non-production limitations. No permanent deadlock-freedom or distributed-failure guarantee is claimed. The isolated experimental cluster is stopped normally after final inspection; its private disposable data is retained outside the repository.

## Checkpoint D — staff UI and session-binding unblock

Implemented from accepted private-main baseline `5180103130f94aad3e53d0e8c91b48cc4e614251`. The [staff UI contract](phase-2.23-staff-trip-ui.md) documents routes, exact API reuse, review/retry behavior and the explicitly authorized narrow session-binding exception. Historical Checkpoint B/C evidence above remains intact.

### Scope and session security

Added personnel list/register/detail/update/history and trip list/filter/preview/create/detail/crew/lifecycle/history pages, lazy staff routes and navigation. Protected pages reuse Transport Admin guards and current college/session authorization. Student styling and workflows are unchanged. The only backend production changes are staff profile composition in `StaffAuthController` and `AuthController`; adjacent tests cover the new contract. LocalSessionRegistry itself, trip services, SQL writers, V1–V22, dependencies, lockfiles, configuration, roles, CSRF, cookie and timeout policies remain unchanged.

The reproduced original blocker was real: a committed personnel registration with a deliberately dropped response lost its pending command when focus revalidation unmounted its component. The fix exposes the existing authenticated UUID v4 `sessionBinding`, and quarantines an in-memory frozen command across remounts until that exact binding is revalidated. A different session (including the same staff logging in again), student/anonymous role, authorization failure or explicit logout destroys it. Temporary network failure does not establish continuity or enable retry. Missing/malformed bindings fail closed. No command or binding is persisted in browser storage. Cookies and CSRF remain required; possession of the binding provides no authorization.

### Isolated environment and backend regression

The previously reported temporary Checkpoint D directory/cluster was absent and no PostgreSQL or application listeners were running. A separately owned native PostgreSQL 18.6 cluster was created at **127.0.0.1:37725**, with a new fictional browser database `campusride_demo_223_d_unblock_20261118` and distinct fresh/upgrade verification databases. No old browser/shared database was migrated or recreated. The documented V19/V20/V22 bootstrap order preceded non-superuser Flyway migration. All three environments reached V22; actual Flyway fresh/populated-upgrade validation ran in the backend suite.

Full backend regression: **220 tests passed, zero failures/errors/skips** (217 accepted plus three new session-profile tests). Focused adjacent auth/registry rerun after the final test refinement: **8 passed**. The initial focused trip run was blocked by missing fixture permission to set `deadlock_timeout`; this was an environment permission error, not accepted as a pass. A temporary parameter-specific grant to the fixture migrator allowed the full real-deadlock suite to run, then was revoked. Final migrator/runtime SET privilege checks are both false, and the parameter ACL row count is zero.

Real database and production API retry regressions observed SQLSTATE **40P01**, rollback and new transaction IDs (database fixture 4078→4080; production API 5456→5458), retaining one committed event. Existing V19/V20/V21 and trip authorization, resource, source, timezone, lifecycle, idempotency and rollback tests passed unchanged. Runtime retains no new-domain direct table mutation rights, no trip-writer membership; trip writer owns exactly its three entry functions and has no schema CREATE. All writer roles remain NOLOGIN without elevated role flags. V1–V22 were compared byte-for-byte with the accepted baseline.

### Frontend regression and browser evidence

Full frontend suite: **226 tests passed**. TypeScript, ESLint and production build passed. The main bundle is approximately **410.69 kB / 126.70 kB gzip**; trip/personnel pages are separate lazy chunks. No large-chunk build warning was emitted. New frontend tests cover exact reviewed bodies, versions/fingerprints, explicit conductor nullability, safe conflicts, lost-response identical-key retry, protected component remounts, auth refresh races/quarantine, malformed binding, role switch, logout and late mutation rejection. Test selectors were corrected to wait for asynchronously loaded crew options; assertions were not weakened.

Actual installed Google Chrome, using private local credential reads inside the established automation process, verified:

- Authenticated staff shell and active Personnel/Trip Operations navigation.
- Real personnel REGISTER commit with only its response dropped, actual tab/focus/visibility revalidation with matching binding, no automatic POST, then explicit replay with byte-identical JSON and identical UUID key. Final database evidence: **one personnel row, one REGISTER event, one registration request**.
- Real authoritative occurrence preview, CREATE, explicit NO_CONDUCTOR CREW, START, and COMPLETE. START committed before its response was dropped; after same-binding revalidation its original action remained recoverable even though the refreshed trip was ACTIVE. Explicit identical-body/key replay produced **one START event and one START request**; the final trip is COMPLETED with immutable history.
- Real same-display-name/same-college staff switch discards a committed pending UPDATE without replay. Explicit sign-out also clears pending UPDATE state; a fresh login cannot recover it. The shared session endpoint returns 401 after logout, and protected navigation redirects to staff sign-in.
- Fictional student login, staff trip UI denial and HTTP 403 on the staff trip API, plus Student Portal rendering at 320px and native 200% zoom.
- 320px trip reflow, mobile drawer Escape and trigger focus restoration. Native Chrome page zoom was set to **200% using Chrome's own settings API**, independently measured as devicePixelRatio 2 and approximately half the native window width in CSS pixels, with no document overflow. CSS zoom, pinch/device scale emulation and failed keyboard shortcuts were not counted as zoom evidence.

Only response-loss interception followed a real committed mutation; it did not fabricate the successful server result or bypass authentication. No production data or credentials were used. Credentials, cookies and private provisioning paths are absent from repository changes. Supplemental review-only simulated flows are identified separately below if used.

### Limits and next checkpoint

This is local fictional development acceptance. No production deployment, full WCAG certification, verified professional qualifications or live vehicle tracking is claimed. Native browser full-page screenshots at page zoom can crop incorrectly; DOM bounds and direct viewport capture are used to distinguish capture behavior from layout. Pending requests intentionally do not survive full reload or a new authenticated session. Trip lists use at most ten additional detail reads per page for immutable labels; higher-volume performance and distributed sessions remain unestablished. No automatic mutation replay occurs on focus.

Supplemental actual Chrome checks passed for existing fleet/routes/assignment/schedule pages and their supported read APIs, a second-bus CREATE with real ASSIGNED-conductor crew, real CANCEL, keyboard dialog entry/Tab containment/Escape/focus restoration, and 768px tablet layout. ABORT review/Escape used an explicitly intercepted ACTIVE detail read on a dedicated terminal fictional trip; **no abortion mutation was sent in Chrome**. Actual abortion, terminal immutability, tenant and suspension races remain covered by the unchanged real PostgreSQL backend suite. A direct Chrome viewport capture and DOM bounds confirmed native 200% layout after the full-page capture limitation was identified.

## Checkpoint E — historical final integration NO-GO

Acceptance baseline: private main `b747116a846650b9c7dc608d3109ef323b11ee0f`, verified equal locally/remotely with a clean tree before this checkpoint. Checkpoints A–D remain historical accepted local-development work: A establishes the trip contract; B implements V22 and restricted writers; C supplies personnel/trip APIs, current authorization and whole-transaction retries; D adds staff UI and the authenticated session-binding response/recovery contract. Checkpoint E introduces no new operational feature or Phase 2.24 work.

**The initial Checkpoint E review ended in a NO-GO for final Phase 2.23 acceptance.** The original Chrome finding blocked release acceptance. The later, separately authorized defensive repair stabilization is recorded below.

### Critical cross-session request-intent blocker

In a historical Chrome check with disposable fictional fixtures, staff registration committed in college A and its response was lost. The browser retained the reviewed command across a change to a staff session for college B. Recovery returned **HTTP 201** and created a second personnel identity in college B.

Independent database inspection confirms **two personnel rows in two different colleges, with two REGISTER events and two request receipts** for this reproduction. No session binding, cookie, password or token was logged/persisted as evidence. Records remain in the dedicated fictional browser database for investigation.

The SQL writers correctly authorized the currently authenticated staff and tenant. The original HTTP command contract lacked a precondition tying the reviewed command to the request's authenticated session. Actor-scoped idempotency treated the request as new in college B. Browser session-change notifications could arrive after a command had already been sent.

The NO-GO review proposed a server-enforced expected-session precondition. The later repair retains HttpOnly authentication, current authorization, college scoping and CSRF, and compares the reviewed binding against the registered request session.

### Narrow CSRF-retry regression found and fixed locally

A separate failing frontend test and actual Chrome reproduction showed that CSRF rejection of an uncertain retry discarded the original frozen command. CSRF rejected the retry before receipt lookup, so this did not establish whether the original request committed. The local `TripReviewGuard` fix retains that command and revalidates authentication; only the same confirmed session may recover it. Actual Chrome then completed a third identical-body/key attempt with HTTP 200 replay after real HTTP 403 CSRF rejection. Only the CSRF-token response was deliberately made invalid; the server's CSRF protection remained enabled.

The added frontend regression initially failed with the pending command becoming null and passed after the handler fix. This CSRF change preceded the server-side session precondition.

### Environment, Flyway, privileges and concurrency

Verified and reused the existing dedicated PostgreSQL 18.6 browser cluster at **127.0.0.1:37725**, database `campusride_demo_223_d_unblock_20261118`, owned by non-superuser `campusride_migrator`, with V22 and private credential handling intact. Existing D rows/history were preserved; E provisioned new fictional colleges, accounts, buses, publication and crew in that database. Backend/frontend development servers remained the existing dedicated services.

A separately initialized acceptance-only PostgreSQL 18.6 cluster at **127.0.0.1:47827** supplied new guarded `campusride_demo_223_b_fresh` and `campusride_demo_223_b_upgrade` databases, respecting the committed verification-name guard. No old database was reset, dropped or implicitly migrated. Actual fresh V1→V22 and populated V21→V22 Flyway migration/validation passed, preserving V1–V21 history and historical assignment/schedule snapshots. Both installations have 22 successful versions. All 22 migration source files match the accepted D baseline byte-for-byte.

Runtime direct protected-table mutation rights remain zero, including the accepted column-grant/startup checks. Runtime has no trip-writer membership; the trip writer owns exactly three controlled functions, has no schema CREATE and retains NOLOGIN/NOINHERIT without elevated flags. Final public function definitions, owners and ACLs match between fresh and upgrade. Fixture clock overrides/fault instrumentation were restored; `trip_test` is absent and terminal unreleased/active reservation count is zero in both verification databases. Browser E's COMPLETED, ABORTED and CANCELLED trips also have zero unreleased/active claims.

The full unchanged backend suite passed **220 tests, zero failures/errors/skips**, including real independent-session resource/source/auth races, both relevant orderings, timezone precision/gaps/overlaps, source provenance, idempotency, rollback and midnight decisions. Genuine **40P01** was observed with database sessions 44366/44367 (aborted transaction 2962, fresh retry 2964), and production API service session 41801 versus fixture session 46236 (transaction 4356→4358, one committed event). No global deadlock-freedom claim is made.

Temporary parameter-specific SET on `deadlock_timeout` was granted only to the verified acceptance fixture migrator and revoked in the runner's finally block. Final fixture/runtime SET privileges are **false/false**, with **zero parameter ACL rows**. Runtime never received the grant. Existing browser-cluster identities did not receive it.

### Actual Chrome integration findings

- Real staff login, personnel REGISTER/UPDATE/history with long names and review reasons.
- Existing staff assignment creation through its reviewed UI, with capacity checks/history; existing Fleet, Routes and Schedules pages remained accessible.
- Real authoritative route/date/source preview, bus selection and trip CREATE.
- Real ASSIGNED conductor CREW → START → COMPLETE on one bus.
- Real explicit NO_CONDUCTOR CREW → START → ABORT on a separate bus/driver.
- A third separate PLANNED → CANCELLED flow.
- All starts used actual wall-clock service-date/start windows. No browser clock override, backdating, fake lifecycle result or intercepted ACTIVE detail was used for these E mutations.
- All 17 source/route/stop/assignment/publication/history table snapshots for the E college were unchanged across the trip operations. Recorded trip history remains immutable and terminal claims are released.
- Staff sign-out returned session HTTP 401 and cleared protected content. Fictional student staff UI denial and staff API HTTP 403 passed.
- Student Digital Pass issued/rendered privately after trip terminal recording, and My Bus, Route Stops, Schedule, Profile, Settings and Dashboard pages rendered. QR credentials/tokens were not captured in screenshots/logs.
- Trip detail/history reflow at 1440, 1024, 768, 390 and 320 CSS pixels, mobile drawer containment, Shift+Tab, Escape and focus restoration passed.

Response loss, a deliberately invalid CSRF-token response, and notification-free session replacement were controlled fault inputs; database mutations and resulting HTTP receipts were real. Checkpoint D's historical native 200% zoom evidence remains valid historical evidence, but E's new native/higher-zoom audit, complete remaining auth matrix, additional dialog coverage and production cold-route observations were **not completed after the critical blocker was found**. Manual screen-reader, on-screen keyboard and physical touch-target auditing remain unverified. No full WCAG certification is claimed.

### Regression/build results and remaining work

Baseline frontend rerun passed **226 tests**. After adding the CSRF-retry regression and narrow fix, the full frontend suite passed **227 tests**, zero failures; the count increase is exactly the new regression test. TypeScript, ESLint and production build passed. Main JavaScript is approximately **410.75 kB raw / 126.70 kB gzip**, compared with D's 410.69/126.70. No warning threshold, dependency, lockfile, configuration, migration or backend source was changed. Existing lazy personnel/trip modules remain separate chunks; E did not complete a fresh production-route network/cache audit or claim that static/build evidence proves it.

The Digital Pass concurrency concern remains on the quality backlog despite the passing backend run and successful single browser issuance. Distributed sessions, college-wide lock throughput, timezone resolver performance, real transport operations and deployment remain unestablished. No GPS/ETA, boarding, attendance, passenger manifests, notifications, driver login or Phase 2.24 feature was added.

The work at this point was local and uncommitted. The NO-GO decision remained in effect pending the expected-session repair and final acceptance evidence.

### Checkpoint E repair follow-up (2026-11-19)

The earlier NO-GO evidence above records the original behavior. The repair requires exactly one `X-Expected-Staff-Session` header on personnel and trip mutation requests. The value is the canonical session UUID from the staff profile when the review opens. The client freezes it with the original path, serialized body and idempotency key. Preview and reads retain their existing contracts.

All eight mutation routes pass the actual HTTP request to the service. The service compares the header with the live registry binding for the authenticated staff principal and the existing HTTP session before opening a write transaction. A missing, malformed or mismatched header returns HTTP 409 with `SESSION_CONTEXT_CHANGED` and `Cache-Control: no-store`. A missing or invalid registered session returns 401. The server checks the same authenticated session and binding before each transaction attempt and again before commit. Authentication, CSRF, tenant checks and V22 authorization still apply. A later session change cannot retroactively invalidate a decision that already committed.

The pending-review UI discards a command on `SESSION_CONTEXT_CHANGED` and refreshes the session. A CSRF rejection instead quarantines the uncertain command while the application checks session continuity. An explicit retry in a confirmed matching session preserves the original binding, body and key.

The defensive HTTP integration tests cover all eight routes with missing, malformed and unrelated bindings, legitimate same-session replay, and rejection of the old binding for a fresh session, a same-name colleague and another college. Negative checks also cover anonymous, student and missing-CSRF requests. The original cross-session Chrome case remained unverified after the repair.

Actual Chrome against the production frontend build verified a legitimate same-session replay after dropping only a committed response. The replay returned the original receipt, with one personnel row, registration event and request in PostgreSQL. Chrome verified that the cold student dashboard did not fetch the staff Personnel or Trip pages, that the student was denied the staff route, and that the staff trip deep link loaded its own page chunk. The list reflowed at 1440, 1024, 768, 390 and 320 CSS pixels and at native Chrome 200% zoom.

The full frontend suite passed 228 tests, including the preserved CSRF regression and a new mismatch test. TypeScript, ESLint and the build passed. The initial Java run compiled an intermediate handler and exposed a fixture setup issue when requesting a CSRF token from an invalidated client. The final suite uses the explicit controller path and a fresh client for that case.

The final backend run passed 222 tests with zero failures, errors or skips, including 26 trip API tests. The new tests added two cases to the accepted 220-test suite. Rejection cases preserved the original one registration and one request and created no other-college registration. The existing suite also covered revoked staff and invalidated or expired sessions. Flyway validation passed on both retained acceptance databases. A genuine API deadlock (SQLSTATE 40P01) retried in a fresh transaction, with transaction IDs 16257 and 16259 and one committed event.

The two acceptance databases and browser database each report V22, zero runtime direct mutation grants on the nine protected tables, exactly three functions owned by the trip writer, no runtime writer membership, and no writer schema CREATE. The acceptance runner revoked its fixture grant. Both runtime and migrator lack SET permission on `deadlock_timeout`, the parameter ACL is absent, and no trip-test schema remains. All 22 migration sources match the accepted baseline byte for byte. Dependencies, lockfiles and role configuration have no changes.

The production main asset measured 411.07 kB raw and 126.79 kB gzip. Personnel and Trip pages loaded as separate chunks, at 7.35 kB and 18.47 kB raw. At the end of that run the repair was local and uncommitted. Full Checkpoint E release acceptance remained open.

Repair file inventory. Backend: `TripOperationController.java`, `TripOperationService.java`, `TripOperationApiIntegrationTest.java`. Frontend: `tripApi.ts`, `TripShared.tsx`, `TripReviewGuard.tsx`, `TripPages.tsx`, `TripPages.test.tsx`. Documentation: this report.

### Defensive stabilization verification (2026-11-20)

Local and private GitHub `main` both started at Checkpoint D commit `b747116a846650b9c7dc608d3109ef323b11ee0f`. Review covered the nine-file working diff. All eight mutation routes check exactly one `X-Expected-Staff-Session` value against the authenticated request's live registry entry before opening a write transaction. The same session is checked at the start of each transaction attempt and before commit. Spring Security still requires CSRF and the Transport Admin role. The V22 writers still enforce current authority, college ownership and idempotency.

The HTTP regressions exercised missing, malformed and mismatched bindings on all eight routes, and rejected an old binding under a fresh login, a same-name colleague and a different college. The original registration and receipt were preserved, and a same-session replay returned the original event. The tests also checked anonymous and student denial and mandatory CSRF.

The full backend suite passed **222 tests, with zero failures, errors or skips**, including all **26 trip API integration tests**. The genuine PostgreSQL `40P01` service test rolled back transaction 4332, retried in transaction 4334 and committed one event.

The focused trip UI and auth suite passed **40 tests**. It verified that explicit retry keeps the original binding, serialized body and idempotency key, that CSRF rejection of an uncertain retry retains the command pending session revalidation, and that session mismatch discards it. Auth regressions checked protected-content clearing and pending-command invalidation on logout and account changes. The full frontend suite passed **228 tests across 33 files**. TypeScript, ESLint and the production build passed.

Verification used a newly initialized loopback PostgreSQL 18.6 cluster with dedicated fictional fresh and upgrade databases. Flyway passed fresh V1–V22 and populated V21-to-V22 migration and validation, including preservation of the earlier history and fixture data. Both databases had 22 successful versions, zero runtime write or ownership privileges on the nine protected tables, exactly three functions owned by the restricted trip writer, and zero terminal resource claims. The runtime had no trip-writer membership and the writer had no schema CREATE or elevated role attributes. The fixture schema was absent after testing. The parameter-specific `deadlock_timeout` grant was revoked and verified absent before the temporary cluster was stopped.

All 22 migration files matched Checkpoint D byte for byte. Dependency manifests, lockfiles, role definitions, database writers and unrelated application code were outside the repair diff. Review found no embedded credentials or database artifacts in the changes.

The original cross-session Chrome case remains unverified after the fix. This stabilization ran automated defensive checks and recorded no new live-browser evidence. **Checkpoint E release acceptance remains pending.** CampusRide remains limited to fictional local development.

### Release-owner acceptance gate amendment (2026-11-20)

**Phase 2.23 is ACCEPTED FOR FICTIONAL LOCAL DEVELOPMENT ONLY** at security-fix baseline `d11a3f288ca28445822a81598a33e573660914ce`. The release owner approved this limited decision based on the recorded defensive and ordinary UI evidence. The historical NO-GO and its findings remain part of the record. The original direct browser requirement carries forward as a mandatory pilot gate. Authentication, the expected-session precondition, CSRF, authorization, tenant isolation, and restricted database writer controls remain required.

**Accepted evidence**

| Evidence type | Recorded result |
|---|---|
| Automated backend and frontend | 222 backend tests and 228 frontend tests passed. TypeScript, ESLint, and the production build passed. Defensive HTTP tests covered the expected-session precondition on all eight mutation endpoints. Personnel registration tests rejected an old binding under replacement authenticated sessions, including another college, and preserved the original record and receipt. Existing tests covered same-session idempotency, CSRF, role checks, and college isolation. Frontend tests covered pending-command handling on session mismatch and CSRF rejection. |
| PostgreSQL integration and privileges | Fresh and upgrade Flyway validation through V22 passed on PostgreSQL 18.6. The runtime held zero direct mutation grants on the nine protected tables. The restricted writer owned exactly three functions, and temporary fixture grants were removed. A genuine deadlock rolled back and retried in a fresh transaction, committing one event. |
| Codex in-app browser | Ordinary Staff and Student Portal checks covered navigation, role separation, sign-out, and protected-content clearing. Populated Personnel and Trip Operations checks covered detail views, crew assignment, and recorded history. |
| Human-observed native Chrome | Manual 200% visual observations covered Trip Operations, Trip Details, and Personnel Details. Ordinary College Two UI observations showed Staff C in the correct college with empty Personnel and Trip lists. |

This documentation amendment records prior evidence. Test suites and browser checks were not rerun for this amendment.

**Outstanding browser evidence**

- **UNVERIFIED — Exact original post-fix cross-session Chrome regression.** Direct browser evidence of safe pending-command handling and corroborating tenant-scoped database records and receipts remains outstanding.
- **UNVERIFIED — Live browser chunk-error recovery.** The automated test covers the Reload action after a failed module load. Successful recovery in a live browser remains outstanding.

**Residual risk and operating limits.** A browser defect in pending-command recovery during a session change could still produce unsafe behavior. A wrong-college write or disclosure would have high impact. This limited decision applies exclusively to isolated fictional local development with loopback-only services and fictional accounts and data. External or public exposure, real-college operations, and production deployment are outside the approved scope.

**Mandatory deployment gates**

- **Before a real-college pilot:** Obtain independently reviewed post-fix browser evidence for the original cross-session scenario. Verify safe browser pending-command behavior and corroborate zero wrong-college database writes and zero wrong-college receipts. Obtain live browser chunk-error recovery evidence, pass deployment-specific authentication, session, tenant, and database-security checks, and secure explicit pilot approval.
- **Before production:** Complete a separate security and operational readiness assessment on the intended release candidate. Review monitoring, incident response, and rollback, then obtain explicit production approval.

**Immediate suspension.** Any known wrong-tenant write or disclosure, failed authentication, CSRF, authorization, or writer control, invalidated acceptance evidence, use of real data, or exposure outside loopback immediately suspends this limited acceptance pending review.
