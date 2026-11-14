# Phase 2.20 verification — 2026-11-14

Scope: college planned schedule list/detail, managed draft creation/editing, explicit saved-draft publication and attributable history. Accepted local/remote starting SHA: `193693827c0020643ab2343dd778cf05dab4bb51`. Final verified commit is reported in the completion message. No dependencies or migration beyond V20 were added.

## Actual results

| Check | Result |
|---|---|
| Complete backend suite | 144 tests, zero failures/errors/skips; Maven exit 0 |
| Complete frontend suite | 129 tests across 27 files; all passed |
| TypeScript | Passed |
| ESLint | Passed |
| Frontend production build | Passed; approximately 557 kB JS chunk warning retained |
| Actual application startup | Restricted runtime datasource, separate Flyway identity, loopback backend and working Vite proxy |
| Fresh installation | V1–V20 applied by non-superuser migration identity in `campusride_demo_220_verified` |
| Populated upgrade | V1–V19, fictional legacy publication with second-precision time, special exception and closure, then V20 in `campusride_demo_220_upgrade` |
| Legacy preservation | Original columns of schedules, weekdays, times, exceptions, exception times, closures and assignments compared by ordered JSON checksums unchanged across upgrade |
| Accepted migrations | V1–V19 byte-for-byte identical to baseline |
| Final SQL body/ACL | Identical controlled-function checksum in fresh/upgrade DB; NOLOGIN writer owner, fixed search path, no test-clock references, zero PUBLIC execution entries on controlled function/internal snapshot helper |
| Runtime boundary | No direct schedule/child/event/request mutation; no schedule-writer membership or writer schema CREATE |
| Local setup | V20 setup rerun rejected before grants; existing local provisioner and fail-closed safety regressions passed |

Only initialized dedicated fictional loopback databases on the existing isolated PostgreSQL 18.6 container were used. Existing Phase 2.19/shared databases were not migrated or modified. No private account credentials, cookies, QR tokens, outbox contents or dumps are included in this report or committed artifacts.

## Backend and PostgreSQL checks

New schedule integration/concurrency tests run application calls through the restricted datasource; owner fixture operations are explicitly separate.

- Managed draft creation, fixed route/direction, finite inclusive dates, sparse times, version-checked editing, immutable saved publication and actual staff attribution.
- Student/anonymous denial, cross-college list/detail/event/mutation isolation, session-version/revocation rejection, CSRF enforcement, no-store and strict payload/cursor checks.
- Wrong direction, unknown-direction legacy route, inactive route/stop, foreign route, malformed/null dates, duplicate weekday/stop, invalid/decreasing/overnight times and extra identity fields rejected without partial writes.
- Publication requires a weekday occurring within the interval and an explicit timed stop. College-local dates verified with Pacific/Kiritimati; future applicability and past-start rejection checked.
- Published overlap rejection; losing draft remains unchanged. Existing exclusion behavior is preserved even when weekday selections differ.
- Identical idempotent replay, changed-payload conflict, revoked replay denial and one committed event/result under competing requests.
- Draft update versus stale publication, competing publications and identical/conflicting concurrent request keys.
- Route/stop deactivation, staff suspension/grant revocation and college suspension racing publication in both tested orderings, with observed PostgreSQL waits.
- Schedule publication versus assignment replacement in both lock orderings: both valid operations commit without creating extra assignments/notices or altering each other's purpose.
- Read-only REPEATABLE READ student snapshot keeps assignment/schedule data consistent while another transaction publishes or replaces an assignment; next request sees committed changes.
- Audit and request-persistence faults roll back mutations, versions and events.
- Three injected 40001 failures verify bounded whole-transaction retry exhaustion with no partial publication. These are explicitly injected failures, not claimed reproduced deadlocks.
- Existing Phase 2.19 real V17 deadlock reproduction/retry, V8 child/publication serialization and exception-closure history races passed in the complete regression suite.
- Controlled simulated midnight: post-lock date advancement rejects a now-past start; a pre-midnight accepted publication held before audit/commit may commit afterward with its original decision timestamp. No literal midnight wait or absolute commit-time cutoff claimed.
- Direct runtime mutation, role escalation, audit modification/deletion/truncate and PUBLIC entry-point execution protections checked. Owner tampering remains outside the trust guarantee.
- Existing guarded fictional schedule provisioner creates a legacy publication through separate trusted fixture transactions, without invented staff events. Ordinary runtime gets no provisioning rights.
- Full existing identity, student transport, schedule exceptions, digital pass, notifications, fee status, complaints, feedback, Lost & Found, staff, fleet, route and assignment regression suites passed.

All temporary SQL clock/fault instrumentation was restored/removed in finally blocks. Final function hashes were inspected in both databases. The temporary isolated detector-timing grant needed by the existing V17 test was revoked after the full suite.

## Actual browser verification

Real in-app browser, fictional `.test` admin/student accounts, local Vite proxy and upgraded fictional database:

| Scenario | Observed result |
|---|---|
| Admin login/list | Same-college schedules, separate staff navigation and legacy provenance displayed |
| Draft creation | Directed route, finite dates, weekday and draft saved through form; incomplete untimed draft allowed |
| Saved draft edit | Fixed route/direction; explicit time and required reason persisted; history/version updated |
| Full confirmation | Saved route, direction, inclusive dates, weekdays, timezone, explicit/missing times and no-correction warning displayed |
| Keyboard | Escape returned focus to Review publication; successful publication returned focus to Refresh schedule |
| Two-tab conflict | Second tab saved a newer weekday definition; first tab's older confirmation rejected with stale-version guidance; refreshed detail showed new version |
| Publication | Explicit confirmation succeeded; actor/reason/version visible in history; Edit draft and publish actions removed |
| Mobile | 390×844 viewport; dialog width 366, usable scrollable controls, document no wider than viewport; override reset afterward |
| Student view | Current published 08:00 time and untimed alighting stop shown with honest planned-service wording; outbound remained no assignment |
| Draft/future visibility | Authenticated API-created overlapping unpublished 14:00 draft and nonoverlapping future 15:00 publication did not replace today's student plan after refresh |
| Role separation | Student navigating directly to staff schedules received Access denied |
| Session clearing | Staff sign-out removed protected details; student sign-out returned to empty login form |

Native browser date/time controls were operated with keyboard input where the automation fill adapter did not change segmented controls. Browser screenshot/AX snapshots of an inactive tab were not used as proof of another tab's result; DOM snapshots and the final single active tab confirmed results. This was representative local desktop/mobile verification, not multi-browser or production certification.

Fictional screenshot evidence is saved outside the repository in the sibling `phase220-verification` directory. No browser session credentials were saved in reports.

## Commands and evidence

Verification used existing cached dependencies, without installation:

- `backend/mvnw -f backend/pom.xml -o -q test`, with separate restricted runtime and migration/fixture environment configuration.
- Targeted schedule integration/concurrency runs before full regression.
- `npm --prefix apps/student-web test`.
- `npm --prefix apps/student-web run typecheck`.
- `npm --prefix apps/student-web run lint`.
- `npm --prefix apps/student-web run build`.
- Existing Flyway API runner against isolated fresh/upgrade databases, guarded setup scripts, catalog ACL queries, ordered legacy checksum comparisons, Git baseline/diff checks and secret/generated-file review.

The initial scratch setup guard incorrectly referenced a nonexistent Flyway table in a combined condition; it was corrected to nested checks. Testing also found trigger-dependent writer SELECT requirements and a timezone assumption in the simulated clock fixture. Both were corrected before final fresh/upgrade migration and passing verification. No accepted migration was edited, repaired or reapplied to existing CampusRide databases.

## Limits

- No correction, closure, withdrawal, supersession, deletion, copying, bulk management or exception/holiday administration.
- Same-day planned local wall times only; no overnight or absolute-trip/DST instant conversion.
- Finite bounds for new managed schedules; legacy open-ended publications may block overlapping new plans.
- College-level write serialization prioritizes correctness over throughput. Existing differing V17/legacy lock orders can still deadlock; bounded retries do not establish global deadlock freedom.
- Shared database credentials trust the application for human attribution; migration owners/superusers can bypass ordinary safeguards.
- Existing Mockito dynamic-agent warning and frontend chunk-size warning remain. Dependencies were unchanged; old audit findings were not re-audited or claimed resolved.
- No load/soak or production certification. Midnight uses controlled isolated tests. Backend standalone JAR packaging was not tested; actual startup and compiled full Maven tests were verified.
- No Phase 2.21, trips, GPS, attendance, scanning, payment or automatic notification work.

## Files created or modified

- `README.md`
- `apps/student-web/src/app/router.test.tsx`
- `apps/student-web/src/app/router.tsx`
- `apps/student-web/src/features/fleet/FleetPages.tsx`
- `apps/student-web/src/features/staff-schedules/ScheduleForm.tsx`
- `apps/student-web/src/features/staff-schedules/SchedulePages.test.tsx`
- `apps/student-web/src/features/staff-schedules/SchedulePages.tsx`
- `apps/student-web/src/features/staff-schedules/scheduleManagementApi.ts`
- `apps/student-web/src/features/staff/StaffPages.tsx`
- `backend/README.md`
- `backend/src/main/java/com/campusride/database/DatabaseIdentityPolicy.java`
- `backend/src/main/java/com/campusride/schedules/ScheduleManagementController.java`
- `backend/src/main/java/com/campusride/schedules/ScheduleManagementService.java`
- `backend/src/main/java/com/campusride/students/StudentScheduleService.java`
- `backend/src/main/resources/db/migration/V20__college_planned_schedule_management.sql`
- `backend/src/test/java/com/campusride/schedules/ScheduleManagementConcurrencyTest.java`
- `backend/src/test/java/com/campusride/schedules/ScheduleManagementIntegrationTest.java`
- `docs/development.md`
- `docs/phase-2.20-local-planned-schedules.md`
- `docs/phase-2.20-verification.md`
- `tools/database/bootstrap-local-schedule-writer.sql`
