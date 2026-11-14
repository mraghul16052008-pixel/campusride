# Phase 2.19 verification — 2026-11-14

Implemented only college assignment closure, cancellation and replacement. Accepted starting commit: `7885977e0bf59ae70cf9d6391a4835b5afb6124d`. Final commit and verified remote SHA are reported in the completion message. No dependencies, deployment, CI/CD, trips, GPS, attendance, payments, undo, deletion or Phase 2.20 features were added.

## Results

| Verification | Actual result |
|---|---|
| Complete backend Maven suite, ordinary runtime datasource and separate privileged fictional fixtures | 126 tests; 0 failures, 0 errors, 0 skips; successful process exit |
| Complete frontend Vitest suite | 119 tests across 26 files, all passed |
| TypeScript | Passed |
| ESLint | Passed |
| Frontend production build | Passed; 535 kB JS chunk warning retained |
| Fresh Flyway installation | V1–V19 applied by non-superuser migrator in `campusride_demo_219_verified` |
| Upgrade | Populated V18→V19 in `campusride_demo_219_upgrade`; original columns of all four seeded assignments compared unchanged before/after |
| Accepted migrations | V1–V18 byte-for-byte identical to accepted Git baseline |
| Controlled function after tests | Writer owned; fixed search path; zero PUBLIC EXECUTE entries; no remaining simulated clock references; identical function-body checksum in fresh/upgrade databases |
| Ordinary request identity | No assignment UPDATE, even at column level; no lifecycle event INSERT; direct-write/trigger/role bypass attempts rejected |
| Startup/setup | Actual owner request startup rejected; explicit trusted local notice provisioning completed and exited; V19 bootstrap rerun refused without ownership changes |

All database work used initialized dedicated fictional loopback databases on the existing isolated PostgreSQL 18.6 container. No shared databases or real student records were touched. The empty failed draft scratch database was removed; final verification databases remain isolated. No raw credentials, session cookies, QR credentials or outbox contents are included here.

## Backend coverage

`AssignmentLifecycleIntegrationTest` and `AssignmentLifecycleConcurrencyTest` exercise real Spring services, HTTP security and PostgreSQL constraints/transactions. Existing suites run with a separate fixture datasource; application requests remain restricted.

- Current and scheduled inclusive closure; invalid/past dates; current-cancellation rejection; future cancellation preserving intended dates; repeated cancellation/stale version rejection.
- Current/future, same/different-bus replacements, changed future start/end dates, actor audit, successor creation audit and immutable links. Sequential non-overlapping replacements preserve earlier successors and detail selects the latest link safely.
- Same-student/direction/college composite FK checks, including same-college wrong-student attempts; unaffected opposite direction.
- Identical authorized replay, changed-key-payload conflict, concurrent identical/competing/conflicting requests and one committed result/event/successor.
- Old mutation/successor/audit/request rollback when successor validation, audit or request persistence fails.
- Both meaningful last-seat creation/cancellation orderings, using observed PostgreSQL blockers. Release-first creation uses the seat; creation-first full-capacity attempt rejects, followed by safe cancellation.
- Replacement versus student revocation, staff suspension/grant revocation, college suspension and maintenance, in both tested orderings. Existing V18 tests additionally cover user/role/profile/session races and creation compatibility.
- Real V17 row/advisory deadlock reproduction with deterministic test barriers; complete Spring transaction rollback and same-key retry succeeds once. Separately, three **injected** 40P01 faults verify bounded exhaustion and no partial writes. Injected faults are not reported as reproduced deadlocks.
- Simulated college midnight: waiting cancellation loses eligibility after locks; rejection rolls back. Before-midnight acceptance is held before commit while the simulated date advances, then commits successfully with the captured decision instant. No absolute commit-time cutoff is claimed.
- Principal/session/CSRF/student/cross-college denial and strict actor/tenant payload rejection; revoked sessions cannot replay private results; direct lifecycle/audit writes, identity key updates, trigger disabling and role/replication bypass denied.
- Canceled future assignments do not become effective under controlled reader dates; inclusive predecessor/successor activation, schedule NO_ASSIGNMENT and pass ineligibility use the shared reader. Existing pass issuance/verification/security tests run under the final runtime inventory.
- New route notice publication excludes canceled assignments; earlier published delivery snapshots remain unchanged. Actual fictional local notice setup uses the separate trusted identity.
- Existing fleet, routes, student authentication/sessions, profile, schedule, passes, notifications, fee status, complaints, feedback, Lost & Found and provisioning-safety regression suites passed. College-controlled fee fixtures use trusted setup transactions, not broader runtime grants.

Test-only function/clock instrumentation is confined to disposable databases and restored in `finally`. The isolated detector-timing grant used for concurrency tests was revoked afterward. Production V19 contains no clock hook or generic write function.

## Actual browser checks

Performed in the real in-app browser through Vite at loopback, with fictional `.test` accounts and the upgraded database:

| Scenario | Observed result |
|---|---|
| Staff login and assignment search | Correct college staff shell; fictional student/assignment loaded |
| Current closure | Required date/reason, original/proposed confirmation, inclusive end changed, version/audit displayed |
| Future cancellation | Original intended dates preserved; CANCELLED history; invalid actions removed |
| Current replacement | Different bus, ordered stops and changed explicit dates confirmed; original ends preceding day; future successor and reverse link displayed |
| Future replacement | Same-bus replacement with changed future start and open end; original canceled; successor remains FUTURE |
| Keyboard | Escape restored action focus; success restored stable refresh focus; native date inputs operated by keyboard |
| Stale version | Two real tabs: first committed a newer closure; older confirmation was rejected with clear refresh guidance |
| Mobile | 390×844 viewport; scrollable confirmation and usable controls; document width equaled viewport width (no horizontal page overflow); viewport reset afterward |
| Student refresh/My Bus | Canceled-only student has no current assignment; replacement student still sees original bus through its inclusive end date |
| Digital Pass | Canceled-only/no-current-assignment student shown ineligible; no QR credential displayed or recorded in evidence |
| Schedule | Honest planned-service wording and NO_ASSIGNMENT state; no fabricated operating trip |
| Role separation and switching | Student could not enter staff assignment workflow; staff/student sign-out cleared the visible private view |

Browser testing caught and corrected service-date serialization: API now explicitly returns YYYY-MM-DD and an HTTP regression asserts that contract. Successful mutation focus restoration was also checked on the real page. This is representative local browser verification, not multi-browser or production certification.

## Corrections made during verification

Draft SQL failed safely in isolated databases before final fresh/upgrade verification: an inadvertently copied existing timezone declaration was removed, and execution ACLs were applied before transferring function ownership to the NOINHERIT writer. No accepted migration or shared database was repaired/changed. Final ACLs were inspected directly.

The test harness was corrected to capture worker process IDs before starting blocking SQL, preventing the harness itself from causing lock timeouts. Fee/provisioning fixtures were separated from runtime permissions. No runtime rights were broadened to fix those setup cases.

## Limits and warnings

- Existing V17 opposite lock order remains; bounded whole-transaction retries do not make the database globally deadlock-free.
- Authentication and human attribution trust Spring/the application server. Shared DB credentials, migration owner and superuser are outside independent-human-attestation/tamper-proof claims.
- Local-only single-process session architecture remains unchanged. No production deployment/security certification.
- Mockito dynamic-agent warning remains. Frontend build has a chunk larger than 500 kB. Existing dependency audit findings were not re-audited or claimed resolved; dependency manifests and lockfile were unchanged.
- Backend Maven tests compile and run successfully offline. An optional jar-packaging attempt could not resolve uncached Maven archive-plugin artifacts offline; no dependency was installed and backend jar packaging is not claimed verified. Actual application startup was verified directly with existing dependencies.
- Future-date and midnight behavior use controlled tests; no literal real-midnight wait or extended load/soak test was performed.

## Files created or modified

- `.gitignore`
- `README.md`
- `apps/student-web/src/features/staff-assignments/AssignmentLifecyclePanel.test.tsx`
- `apps/student-web/src/features/staff-assignments/AssignmentLifecyclePanel.tsx`
- `apps/student-web/src/features/staff-assignments/AssignmentPages.test.tsx`
- `apps/student-web/src/features/staff-assignments/AssignmentPages.tsx`
- `apps/student-web/src/features/staff-assignments/assignmentApi.ts`
- `apps/student-web/src/features/staff-assignments/useAssignmentResource.ts`
- `apps/student-web/src/shared/ui/Button.tsx`
- `backend/README.md`
- `backend/src/main/java/com/campusride/assignments/AssignmentLifecycleController.java`
- `backend/src/main/java/com/campusride/assignments/AssignmentLifecycleService.java`
- `backend/src/main/java/com/campusride/assignments/AssignmentManagementService.java`
- `backend/src/main/java/com/campusride/database/DatabaseIdentityPolicy.java`
- `backend/src/main/java/com/campusride/local/LocalNotificationProvisioning.java`
- `backend/src/main/java/com/campusride/local/LocalScheduleProvisioning.java`
- `backend/src/main/java/com/campusride/students/StudentTransportService.java`
- `backend/src/main/resources/application.properties`
- `backend/src/main/resources/db/migration/V19__college_assignment_lifecycle.sql`
- `backend/src/test/java/com/campusride/ApplicationIntegrationTest.java`
- `backend/src/test/java/com/campusride/assignments/AssignmentLifecycleConcurrencyTest.java`
- `backend/src/test/java/com/campusride/assignments/AssignmentLifecycleIntegrationTest.java`
- `backend/src/test/java/com/campusride/assignments/AssignmentManagementIntegrationTest.java`
- `backend/src/test/java/com/campusride/complaints/ComplaintIntegrationTest.java`
- `backend/src/test/java/com/campusride/feedback/StudentFeedbackIntegrationTest.java`
- `backend/src/test/java/com/campusride/fees/FeeStatusIntegrationTest.java`
- `backend/src/test/java/com/campusride/fleet/FleetIntegrationTest.java`
- `backend/src/test/java/com/campusride/identity/IdentityFollowupVerificationTest.java`
- `backend/src/test/java/com/campusride/identity/IdentityIntegrationTest.java`
- `backend/src/test/java/com/campusride/identity/SessionTimeoutVerificationTest.java`
- `backend/src/test/java/com/campusride/local/LocalProvisioningSafetyTest.java`
- `backend/src/test/java/com/campusride/lostfound/LostReportIntegrationTest.java`
- `backend/src/test/java/com/campusride/routes/RouteManagementIntegrationTest.java`
- `backend/src/test/java/com/campusride/staff/StaffIdentityIntegrationTest.java`
- `backend/src/test/java/com/campusride/staff/StaffProvisioningSafetyTest.java`
- `backend/src/test/java/com/campusride/students/StudentNotificationIntegrationTest.java`
- `backend/src/test/java/com/campusride/students/StudentPassIntegrationTest.java`
- `backend/src/test/java/com/campusride/students/TransportIntegrationTest.java`
- `backend/src/test/java/com/campusride/testing/PostgresTestSupport.java`
- `docs/development.md`
- `docs/phase-2.19-local-assignment-lifecycle.md`
- `docs/phase-2.19-verification.md`
- `tools/database/bootstrap-local-lifecycle-roles.sql`
