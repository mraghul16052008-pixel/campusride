# Phase 2.21 verification — 2026-11-14

Accepted baseline: `1d553ce66f32d606a368c0282f1d2d192fc7e7d5`, private `main`. Scope: current inclusive closure, future irreversible withdrawal and atomic current supersession using the existing schedule inventory, writers and staff/student surfaces. Final commit and exact remote-main SHA are reported in the completion message. No migration after V21 or new dependency was added.

## Results

| Check | Actual result |
|---|---|
| Final complete backend suite | 159 tests, zero failures/errors/skips; Maven exit 0 |
| Complete frontend suite | 138 tests across 28 files, all passed |
| TypeScript | Passed |
| ESLint | Passed |
| Production frontend build | Passed; approximately 568 kB JS chunk warning retained |
| Fresh actual Flyway installation | V1–V21 applied and validated in `campusride_demo_221_install` by non-superuser `campusride_migrator` |
| Populated actual Flyway upgrade | V1–V20, fictional legacy/managed plans, SPECIAL/CANCELLED/closure, assignments and history, then actual V21 in `campusride_demo_221_upgrade` |
| Upgrade preservation | All 12 original dataset checksums unchanged using the original session's timestamp serialization timezone |
| Schema resolution | A same-name fixture-schema guard was left untouched; original public trigger function bindings retained their OIDs |
| Checkpoint coverage | All 58 recorded independent-session races rerun successfully against the hardened, Flyway-installed V21 |
| Actual Spring retry | Genuine PostgreSQL 40P01 followed by a fresh same-key transaction and one committed supersession result |
| Privilege checks | Restricted runtime, intended function/table ownership, exact signatures/search paths, no PUBLIC controlled execution, no residual schema CREATE or new assignment-writer privileges |
| Provisioning | Positive fictional provisioner tests passed on a separately initialized native loopback PostgreSQL cluster; original safety predicates preserved |
| Real browser | Actual Chrome desktop and 390px mobile workflows passed; details below |

## Isolated environments and migrations

The existing Docker PostgreSQL checkpoint container and other CampusRide containers/databases were preserved. Testing used **new** private storage in a separately identified native PostgreSQL 18.6 (Ubuntu) cluster at `127.0.0.1:33253`, initialized from already available extracted binaries. No software was installed. TCP listens only on loopback, with SCRAM authentication, distinct private credentials and no shared data directory. This topology meets the provisioner's existing server-address guard rather than weakening it to admit Docker bridge addresses.

Dedicated fictional databases were `campusride_demo_221_fresh` (Spring suites), `campusride_demo_221_install` (clean final fresh install), `campusride_demo_221_upgrade` (populated upgrade), `campusride_demo_221_matrix` (checkpoint replay), and `campusride_demo_221_browser` (separate browser fixture). Requests used `campusride_runtime`; migrations and explicit trusted fixtures used `campusride_migrator`. Both writer roles remained non-login restricted owners. No shared or production database was used.

The final V21 was executed by **actual Flyway**, with V1–V20 source unchanged. The checkpoint's original experimental fingerprint was reviewed before adaptation; its SQL was not treated as a production migration. The final migration uses qualified public function replacements and table references, fixed trusted paths, explicit insert column lists, preserved SECURITY DEFINER ownership, and ACL changes while SET ROLE is still the writer. No accepted migration checksum was repaired.

An early V21 development run exposed the NOINHERIT ownership requirement: granting entry-point execution after RESET ROLE failed and Flyway rolled back the migration. The grant/revoke statements were moved inside the writer-role block. The corrected migration then passed the populated upgrade and a separate completely fresh V1–V21 installation. A checksum harness initially compared native Asia/Kolkata snapshots using UTC; rechecking with the original serialization timezone confirmed all twelve hashes matched. Neither correction changed original data or V1–V20.

The populated V20 fixture contained 15 schedules, 5 exceptions, 1 assignment, 20 schedule events and 1 assignment-lifecycle event. Ordered JSON hashes covered schedules, weekdays, times, exceptions, exception times, college closures, assignments, creation/lifecycle audit and requests, and schedule audit and requests. Original history was preserved without fabricated actor events.

Actual Flyway V21 requested ACCESS EXCLUSIVE behind reader PID 184028; waiting backend 184051 was observed in `pg_locks`. End-to-end measured time was 630 ms including Flyway initialization and the deliberately held lock; Flyway reported 26 ms migration execution for this small fixture. A later equivalent exclusion replacement on 115 fictional schedules (92 published), 18 exceptions and 24,576 table bytes queued behind reader 188249. DDL backend 188250 requested ACCESS EXCLUSIVE; reader 188252 and controlled writer 188253 queued for ACCESS SHARE. After release both proceeded; measured duration was 15 ms including observation/release. The constraint definition remained identical. These measurements do not predict production DDL duration or availability.

## PostgreSQL concurrency and atomicity

The preserved 58-case matrix was rerun on the hardened V21 in independent PostgreSQL backend sessions, with explicit lock holders, `pg_blocking_pids`, PIDs, isolation levels, outcomes and committed-state queries. It covers:

- Both closure-date and competing-successor winner orderings; closure versus supersession.
- Identical/concurrent keys, changed-payload conflicts, and one related predecessor/successor audit pair.
- Withdrawal releasing overlap; ordinary publication before withdrawal rejected while the original reservation remains.
- Saved successor edits, ordinary V20 publication, route and stop deactivation in relevant winner orders.
- V8 legacy publication and child-edit guards, including REPEATABLE READ serialization failures.
- SPECIAL publication versus closure, supersession and withdrawal in both orders at READ COMMITTED and REPEATABLE READ.
- A SPECIAL on the final inclusive day; later SPECIAL rejection; a college closure masking the SPECIAL without waiving protection; unchanged CANCELLED and closure precedence.
- Staff grant revocation, staff suspension and college suspension in both relevant orders; revoked replay denial.
- Existing V19 assignment replacement versus schedule supersession in both orders.
- Legacy open-ended overlap reservation, tenant-safe rejection and runtime protected-write denial.

READ COMMITTED losers returned expected domain conflicts such as P2003/P2101/P2102/P2103, overlap 23P01 or guard 23514. Applicable REPEATABLE READ losers returned 40001 and rolled back. The final checks found zero invalid overlapping applicable publications, zero invalid published SPECIAL-parent relationships and no partial predecessor/successor linkage.

The new Spring integration tests additionally exercise actual lifecycle HTTP endpoints and service calls, repeated closure, withdrawal cutoff and irreversibility, same-college wrong-route/direction rejection, future supersession denial, stale versions, immutable attributed history, idempotency, competing supersessions, SPECIAL races, tenant/CSRF/session controls, student behavior, midnight waits and faults. Concurrent same-key audit/request persistence failures both rolled back with the predecessor, draft, events and request counts unchanged. No runtime grants were expanded to make a fixture pass.

## Genuine deadlock and retries

A genuine V17 inversion was reproduced against the hardened function through the existing Spring `ScheduleManagementService` transaction/retry implementation. Runtime backend **189115** held the route row and waited on the advisory lock held by maintenance backend **189110**. Actual V17 route-stop trigger processing then waited on 189115's route row. Both wait edges were observed. PostgreSQL aborted the runtime transaction with genuine **40P01**; maintenance subsequently returned its ordinary integrity rejection 23514.

The trace recorded transaction **8356** on 189115 → 40P01 → ROLLBACK, followed by transaction **8359** on backend **189119**, using the identical request key → COMMIT. One request and one linked event pair remained. This exercised the real Spring service retry code; the later browser checks exercised the production V21 HTTP routes. The deadlock itself occurred before schedule mutation. Separate after-mutation persistence faults tested complete rollback.

Injected 40001 failures at audit persistence exercised exactly three fresh transactions (8372/8374/8376 on backends 189131/189133/189135), followed by safe `RETRYABLE_CONFLICT` and no partial state. Concurrent callers with the same key and injected first-attempt failures converged on one result/event pair. Actual lock timeout 55P03 and statement timeout 57014 also mapped to safe retryable errors, with complete rollback. No individual statement was retried in an aborted transaction. Injected failures are not presented as observed deadlocks, and global deadlock freedom is not claimed.

The existing full-suite V19 real-deadlock test also passed. Its documented temporary SET privilege on `deadlock_timeout` was required only for deterministic isolated test timing and was revoked after verification. One intermediate expanded-suite run lacked that test precondition after a separate harness had already revoked it; the final suite restored the narrow temporary test grant before execution and removed it afterward.

## Midnight, reader consistency and privileges

Test-only clock instrumentation advanced the authoritative college-local date while actual lifecycle writers waited for database locks. Withdrawal, supersession and closure rechecked the post-lock date and rejected without mutation when no longer eligible. The original V8 transaction-start helper was observed separately. Inclusive closure on the new decision date succeeded. A pre-midnight acceptance could commit after the simulated clock advanced while retaining its accepted timestamp. No real wall-clock midnight crossing or absolute commit-time cutoff is claimed. Original function definitions were restored exactly and temporary functions/tables/grants removed.

The full student resolver remains in its existing read-only REPEATABLE READ transaction. Tests covered snapshot stability while other sessions commit, current predecessor applicability, successor boundaries, withdrawn future schedules returning no base schedule, retained override precedence, missing times and unchanged official assignments/pass eligibility.

Catalog and direct SQL checks confirmed:

- Exact existing seven-argument schedule entry-point signature, SECURITY DEFINER schedule-writer ownership, fixed `pg_catalog, public, pg_temp` path and runtime EXECUTE only.
- Intended assignment entry-point ownership and unchanged assignment-writer schedule restrictions.
- Private internal snapshot helper and no unintended PUBLIC execution on replaced guards/controlled functions.
- No direct runtime protected INSERT/UPDATE (including column privileges), DELETE/TRUNCATE, schema CREATE, inherited writer membership or SET ROLE escalation.
- Migration-owned public tables, no broad default-privilege rows and no residual temporary schema CREATE, detector SET grant or test clock override.

## Actual browser verification

Chrome was launched using the already bundled Playwright runtime and installed Chrome, with browser sandbox enabled. Checks used fictional `.test` staff/student accounts and actual backend/Vite responses. No browser package or dependency was installed.

Desktop 1440×1000 and mobile 390×844 checks passed for:

- Current inclusive closure, mandatory printable reason, exact-date review and confirmation.
- A published SPECIAL conflict message, followed by an allowed closure preserving its inclusive range.
- Two tabs reviewing the same version: the second conflicted after the first committed, disabled submission and required refreshed review.
- Future withdrawal retaining PUBLISHED history, original dates and irreversible-action wording, with no remaining withdrawal action.
- Selection and full review of an existing saved successor, displayed predecessor final day/successor start, atomic supersession, history and bidirectional links.
- Mobile viewport fit, scrollable review content and controls; desktop and mobile screenshots were inspected.
- Keyboard Tab/Shift+Tab focus containment, Escape restoration and success focus on the stable refresh control.
- Empty successor eligibility messaging, sign-out clearing and protected navigation.
- Student planned-schedule refresh and staff UI/API denial. A mutation without CSRF was rejected.
- A deliberately lost response **after an actual successful server commit**: the UI froze the attempted payload, retried the same key/body, and received an identical event as an idempotent replay.

A successor-selector accessible-name issue found in Chrome was corrected with an explicit accessible label, followed by successful browser continuation and a complete frontend rerun. The network-loss check was intentionally simulated at the browser transport boundary; server writes/replay were real. Screenshots and private test logs remain outside Git. No browser test is claimed to prove real future wall-clock date passage; boundary dates are covered by database/Spring controlled-date tests.

## Provisioners, warnings and scope

Positive fictional identity/transport/schedule provisioning and fail-closed guards passed in the full native-loopback suite. The native test setup satisfies the existing policy, so the earlier Docker-bridge positive-test limitation does not block this phase's acceptance. Docker forwarding itself remains incompatible with that positive guard; no guard was disabled, broadened or bypassed.

The first full run encountered an existing Digital Pass concurrent-issuance test failure; its source was not changed in this phase, and subsequent complete successful runs did not reproduce it. This observed intermittent test remains a maintenance risk outside the lifecycle scope. The existing >500 kB frontend chunk warning remains. Local database owners/superusers and shared application credentials remain trusted; local measurements and tests do not establish production readiness.

The 58-case raw evidence is preserved locally under `~/.local/share/campusride-phase221-checkpoint/implementation/coverage/`; it is additional to the committed Spring and frontend tests. Private credentials, browser passwords and outbox contents are excluded from Git and reports.

No future atomic supersession, legacy adoption, same-day immediate replacement, generic published-plan editing/deletion, undo withdrawal, SPECIAL transfer, bulk actions, notifications, driver/conductor workflows, actual trips, GPS/ETA, attendance, boarding, payments, deployment, broad staff redesign, dependency addition or Phase 2.22 work was implemented.

## Changed-file inventory

- `backend/src/main/resources/db/migration/V21__planned_schedule_lifecycle.sql`
- `backend/src/main/java/com/campusride/schedules/ScheduleManagementController.java`
- `backend/src/main/java/com/campusride/schedules/ScheduleManagementService.java`
- `backend/src/main/java/com/campusride/students/StudentScheduleService.java`
- `backend/src/test/java/com/campusride/schedules/ScheduleLifecycleIntegrationTest.java`
- `apps/student-web/src/features/staff-schedules/ScheduleLifecyclePanel.tsx`
- `apps/student-web/src/features/staff-schedules/ScheduleLifecyclePanel.test.tsx`
- `apps/student-web/src/features/staff-schedules/SchedulePages.tsx`
- `apps/student-web/src/features/staff-schedules/SchedulePages.test.tsx`
- `apps/student-web/src/features/staff-schedules/scheduleManagementApi.ts`
- `docs/phase-2.21-local-planned-schedule-lifecycle.md`
- `docs/phase-2.21-verification.md`
- `README.md`
- `docs/development.md`
