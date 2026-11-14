# Phase 2.20 — local planned schedule administration

This milestone adds staff-managed drafts, version-checked draft updates and explicit publication to the existing route-direction schedule inventory. Students remain read-only. A publication is a plan, never evidence that a bus operated, arrived, or carried a student.

## Database identities and setup

Use only initialized dedicated fictional `campusride_demo_...` PostgreSQL databases over loopback. Do not use shared or production records. Existing Phase 2.19 setup remains authoritative for migration/runtime/lifecycle roles.

For a new fictional database, run the reviewed V19 role bootstrap before migrations. For an existing V19 fictional database, do **not** rerun that bootstrap. In either case, before V20 run `tools/database/bootstrap-local-schedule-writer.sql` as the explicit local database operator, connected over loopback TCP. It creates/checks the NOLOGIN, NOINHERIT `campusride_schedule_writer` and grants membership only to the non-inheriting migration identity for function ownership transfer. It refuses a database already migrated to V20 and does not reassign existing object ownership. Configure any authentication passwords outside scripts with interactive PostgreSQL tooling.

Request datasource: `CAMPUSRIDE_DB_USER=campusride_runtime`. Flyway datasource: `CAMPUSRIDE_MIGRATION_USER=campusride_migrator`. Supply their passwords externally through the existing corresponding configuration. Never use the migration identity for normal HTTP requests. No dependencies or additional migration beyond V20 are required.

V20 grants the writer only reads, immutable-key locking rights, college/route guard rights required by existing triggers, the needed schedule columns and child INSERT/DELETE, and event/request INSERT. It owns only `manage_planned_schedule(uuid,uuid,bigint,uuid,text,uuid,jsonb)`, not tables or schema. Runtime has EXECUTE on that signature and SELECT on new history tables; no direct schedule, child, audit or request mutation rights, writer membership or schema CREATE. The internal snapshot helper is not PUBLIC executable. Trigger functions cannot be invoked as ordinary SQL functions.

During V20, the migrator revokes PUBLIC execution and grants the runtime signature before transferring ownership; temporary writer schema CREATE is removed in the same transaction. Inspect ACLs after fresh and upgrade runs. Startup rejects direct schedule rights and writer membership.

Spring Security supplies staff and college context. The function rechecks active college, activated staff, unrevoked TRANSPORT_ADMIN grant and exact session version under locks before idempotent replay. Shared DB credentials do not independently attest a human; trusted application, migration owner and superuser compromise remain outside the audit guarantee.

## Definitions and publication

New managed schedules require an active same-college route with explicit matching direction and active referenced stops. Route and direction remain fixed after draft creation. There is no bus field; official assignments determine student buses.

Both date bounds are finite and inclusive. Drafts may be incomplete, but publication needs a start date today or later in the college timezone, at least one selected ISO weekday occurring in the interval, and at least one explicitly timed stop. New times use HH:mm and strictly increase in route-stop order on one day. Duplicate weekdays/stops, foreign stops, equal/decreasing times, 24:00 and overnight rollover are rejected. Untimed stops stay untimed; no interpolation. Legacy second-precision values remain readable.

The existing exclusion constraint prevents all overlapping published intervals for college/route/direction, even with disjoint weekday selections. There is no background publication job: publishing a future interval records it now but makes it applicable only on its dates/days.

Persisted states remain DRAFT/PUBLISHED. Future/effective/expired are derived labels. They do not describe actual operation. Legacy records remain readable and unmanaged with version zero, without invented staff attribution. They cannot be adopted or edited through this API. Existing closures and special/cancellation exceptions retain precedence and historical definitions.

Publication requires a reason and confirmation of the entire saved definition. **Phase 2.20 cannot correct, close, withdraw, supersede or delete an incorrect publication.** No action for these operations is provided. New managed publications are also protected against end-date changes; legacy trusted setup closure semantics remain unchanged.

## Transactions and history

Creation, editing and publication atomically persist the schedule changes, immutable event snapshot and actor-scoped idempotency result. Reasons for updates/publication contain 3–500 printable characters. Management version increments once per action; V8's independent detail_guard continues protecting child-edit/publication races.

A UUID Idempotency-Key is scoped to actor and college. An identical authorized retry returns its committed result; changed action/target/payload conflicts. Authorization is checked before replay. JSON object key order does not affect equality; clients preserve the exact submitted arrays when retrying.

Lock sequence: request advisory key, college row FOR NO KEY UPDATE (avoiding a publication guard lock upgrade), staff grant then account, route row then V17 route advisory lock, stops in UUID order, then schedule parent. Date is captured with clock_timestamp after locks and validation immediately before mutation. Accepted pre-midnight operations may commit after midnight. Revocation-first rejects; a valid operation holding its authorization locks may finish before a later revocation.

All writes use new READ COMMITTED transactions, bounded statement/lock timeouts and at most three whole attempts for 40P01/40001 with the same idempotency key. Exhaustion and lock timeout produce safe retryable errors. No statement is retried inside an aborted transaction. Existing V17/legacy paths still have differing lock orders; global deadlock freedom is not claimed. College-level serialization intentionally limits throughput and may briefly block assignment operations.

Student schedule resolution now uses a read-only REPEATABLE READ transaction: assignment and schedule queries see one consistent committed snapshot. The existing response shape, exception precedence, canceled-assignment exclusion and manual refresh remain. Publication does not change assignment/pass eligibility, send notifications or create trips, attendance or payments.

## APIs and local verification

Staff namespace `/api/v1/staff/schedules`: list, detail, `/events`, `/choices/routes`, `/choices/routes/{id}/stops`, POST create, POST `/{id}/draft-update`, POST `/{id}/publication`. Writes require existing CSRF, UUID request key, strict action-specific fields and expected management version where applicable. Private responses use no-store; errors expose stable safe codes, never SQL details. Pagination is bounded with strict UUID/version cursors.

Use the existing fictional provisioners only in their guarded local trusted-setup process (migration identity, acknowledged setup flag, loopback and port zero, then automatic exit). No public provisioning endpoint or new fixture API exists. Published fictional schedule provisioning remains separate from real staff attribution.

Run complete backend tests with the restricted runtime datasource and separate owner fixture datasource; include real PostgreSQL races, direct tampering attempts, rollback, fresh/upgrade comparisons and existing portal regressions. The existing deterministic V17 test needs only the explicitly temporary isolated detector-timing grant documented in Phase 2.19; revoke it afterward. Run complete frontend tests, typecheck, lint and build, then fictional real-browser desktop/mobile checks through Vite. Actual results are in the separate verification report.
