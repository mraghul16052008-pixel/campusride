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
