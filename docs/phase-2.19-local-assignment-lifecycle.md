# Phase 2.19 — Local assignment lifecycle

CampusRide staff can close current assignments, cancel future assignments and atomically replace current or future assignments. Students retain read-only access. This milestone does not create trips, cancellations of planned service, boarding records, attendance or delivered notifications.

## Database identities and setup

Use only a dedicated fictional `campusride_demo_...` PostgreSQL database on loopback. PostgreSQL must support `btree_gist`; do not weaken overlap protection if it is unavailable. Preserve V1–V18; apply the forward-only `V19__college_assignment_lifecycle.sql` through Flyway.

Three identities are required:

| Identity | Purpose |
|---|---|
| `campusride_migrator` | Trusted schema/table owner and Flyway user; NOINHERIT, non-superuser. Has controlled-writer membership for ownership transfer. Never ordinary HTTP requests. |
| `campusride_runtime` | Ordinary application datasource. No assignment UPDATE/DELETE, lifecycle audit/request writes, schema CREATE, or writer membership. |
| `campusride_lifecycle_writer` | NOLOGIN owner of the exact lifecycle function. Explicit reads, key-lock privileges, bus/route guard updates, bounded assignment writes and audit/result inserts. No table/schema ownership, role creation, superuser or BYPASSRLS privileges. |

An operator first creates the disposable database and runs the guarded bootstrap **before V19**:

```sh
psql -h 127.0.0.1 -p "$CAMPUSRIDE_LOCAL_DB_PORT" -U "$CAMPUSRIDE_LOCAL_OPERATOR" \
  -d campusride_demo_219_review -f tools/database/bootstrap-local-lifecycle-roles.sql
```

The script refuses sockets, non-loopback servers, non-fictional database names, unexpectedly privileged roles and already-installed V19 databases. For a V18 upgrade it transfers only that database's public objects to the migration owner. It does not use cluster-wide `REASSIGN OWNED`. Do not run it against shared databases. It does not set or store passwords; use interactive psql `\password` and external environment configuration where password authentication is used.

Configure these externally (never commit their values):

- `CAMPUSRIDE_DB_URL`: loopback JDBC URL for the dedicated database.
- `CAMPUSRIDE_DB_USER=campusride_runtime` and `CAMPUSRIDE_DB_PASSWORD`.
- `CAMPUSRIDE_MIGRATION_USER=campusride_migrator` and `CAMPUSRIDE_MIGRATION_PASSWORD`.
- `SPRING_PROFILES_ACTIVE=local`, private `CAMPUSRIDE_OUTBOX_DIR`, and `CAMPUSRIDE_COOKIE_SECURE=false` for local HTTP only.

`spring.flyway.user/password` are mandatory separate properties; they do not fall back to the request credentials. An application initialization check rejects owner/broad request identities and unacknowledged provisioning. Flyway may initialize or validate the schema before this check; ensure the URL is the intended fictional database before starting anything.

V19 temporarily grants schema CREATE to the writer to support non-superuser function ownership transfer, revokes PUBLIC execution and grants the exact runtime signature while the migrator still owns it, transfers ownership, then removes the temporary CREATE right, all transactionally. Do not reorder these statements: a NOINHERIT migrator cannot silently rely on writer privileges after transferring ownership.

## Permission inventory and trust boundary

Normal runtime has application-table SELECT, existing student token/password operations, complaint/feedback/lost-report submissions, notification `read_at`, pass issuance/cleanup, and existing staff fleet/route/assignment creation writes. College-controlled fee recording, notice publication, schedule provisioning and staff grants remain outside request permissions. See the explicit V19 grants for the complete table/column manifest.

PostgreSQL locking SELECT needs UPDATE privilege on a column. The proven approach grants UPDATE on immutable identity keys and adds triggers rejecting actual key UPDATE, including no-ops. It also covers complaint/report rows locked by existing event guards. No identity-lock helper or reordered Phase 2.18 authorization sequence is introduced. Ordinary runtime still has no UPDATE on any assignment column. Creation INSERT is limited to original creation columns and cannot inject cancellation/version fields.

Spring Security authenticates the staff member and supplies actor, college and session version server-side. The database function revalidates current college, student where needed, active staff/grant and session version under locks. Its fixed trusted search path and qualified references prevent caller-controlled object resolution. There is no clock or identity override in production SQL.

A shared service credential is not proof of a particular human. Compromise of the trusted application, migration owner or superuser is outside the audit guarantee. Owners can alter schema or disable protections. V19 preserves trusted owner's legacy V5 shortening for controlled setup/regression SQL; that path is not an ordinary staff operation and cannot attest human audit. Use the controlled function for every real staff lifecycle action.

## Explicit fictional provisioning

Existing provisioners keep their local-profile, loopback, dedicated-database, FICTIONAL-college and `.test` safeguards. Use a separately invoked **trusted setup process**, never ordinary runtime grants:

1. Initialize migrations without provisioning flags first.
2. Set `CAMPUSRIDE_DB_USER=campusride_migrator`, set its external password, and set `CAMPUSRIDE_TRUSTED_SETUP=true` only for this process.
3. Invoke the existing desired provisioning flag with `--server.address=127.0.0.1 --server.port=0`. The setup guard requires an ephemeral loopback port and migration identity.
4. The application closes its context after provisioners finish. Restore ordinary runtime configuration for interactive use.

For example, after supplying the fictional input environment variables documented in previous milestones:

```sh
backend/mvnw -f backend/pom.xml spring-boot:run \
  -Dspring-boot.run.arguments="--server.address=127.0.0.1 --server.port=0 --campusride.provision"
```

Do not leave the trusted setup identity serving normal traffic. Local activation/reset outbox contents are credentials: mode 0700 directory, private files, never screenshots, logs, Git or reports. No production email/deployment is configured.

## Lifecycle rules

- Closure is inclusive and end-of-day. A current assignment may genuinely shorten to today or later; its student/bus/route/stops/direction/start/creation identity remain fixed.
- Cancellation applies only to a future assignment. It retains intended dates and identity, adds a one-way marker, releases overlap/capacity reservations and cannot be restored.
- Current replacement starts tomorrow or later. The old interval ends the preceding inclusive date, followed by the explicitly reviewed successor interval.
- Future replacement cancels the old interval and creates a future successor, potentially with different future dates/end date. Student and direction remain fixed; the other direction is untouched.
- A successor needs an active bus, approved active student, compatible active route, correctly ordered route stops, no overlap and available seating capacity. No capacity override.
- Authorized cleanup of subsequently ineligible students is allowed for closure/cancellation; replacement/new creation still require eligibility.

One server wall-clock instant is captured **after authoritative locks, immediately before mutation**, converted using the locked college's valid IANA timezone. A request waiting beyond the future start boundary is rejected. A request accepted before midnight may commit afterward. This is operation-time eligibility, not an absolute commit-time guarantee.

Lifecycle version protects against stale requests. Before/after snapshots, actor, reason, decision instant, successor link and actor-scoped idempotency result commit with the old mutation and successor creation audit. Any failure rolls back all of them. Historic provisioning is not backfilled with fictitious staff actors.

## API contracts

All endpoints are authenticated TRANSPORT_ADMIN-only, college-scoped and `Cache-Control: no-store`. Mutations require CSRF and UUID `Idempotency-Key`; actor/college/student/direction fields are never accepted in mutation payloads.

- `POST /api/v1/staff/assignments/{id}/closure`: `expectedVersion`, `reason`, `confirmed:true`, `lastValidDate`.
- `POST /api/v1/staff/assignments/{id}/cancellation`: `expectedVersion`, `reason`, `confirmed:true`.
- `POST /api/v1/staff/assignments/{id}/replacement`: common fields plus `busId`, `routeId`, `boardingRouteStopId`, `alightingRouteStopId`, `validFrom`, nullable `validThrough` (explicitly reviewed).
- `GET /api/v1/staff/assignments/{id}/events?beforeVersion=...`: newest-first pages of 25 with `items` and optional `nextVersion`.

Mutation response: `assignmentId`, nullable `successorId`, `eventId`, `lifecycleVersion`, `decisionAt`, `replay`. Identical authorized retries return the original result with `replay:true`; changed payloads conflict. Current authorization is checked before replay. A revoked session cannot retrieve prior private results. Refresh details after a conflict; SQL details are never returned.

Detail links to the latest successor; immutable paginated events retain every historical successor if separately confirmed finite intervals fill a non-overlapping gap. Earlier successors are never silently canceled or changed.

Detail/history include CANCELLED state, version, cancellation time, college service date as `YYYY-MM-DD`, timezone and predecessor/successor IDs. UI reasons are plain text. Confirmation displays old and proposed records, fixed identity/direction and inclusive dates. Modal dialogs use existing Radix focus trapping/background exclusion; Escape restores focus. Success focuses the stable refresh action when the original action disappears. No automatic polling or sensitive browser persistence is added.

## Concurrency and retries

V18's identity sequence is preserved: request advisory → college → profile → student role → user → staff grant → staff account. Lifecycle operations then lock distinct old/new bus capacity guards in PostgreSQL UUID order, successor route row/advisory, then original assignment row before mutating. V5/V17 successor insertion safeguards remain active.

The known V17 opposite route-stop advisory/row ordering remains; do not claim global deadlock freedom. SQLSTATE 40P01 and applicable 40001 retry at most three **whole fresh transactions**, with the same request key and short jitter. Each attempt rechecks current authorization and date eligibility. Lock/statement/transaction timeouts bound waiting. Exhausted retries and lock timeouts return safe `RETRYABLE_CONFLICT`; domain conflicts are not blindly retried. An uncertain commit outcome must be reconciled with the same key.

## Student readers and notifications

For date D, an effective assignment is in the authenticated college/student, `cancelled_at IS NULL`, starts on/before D, and has no end or ends on/after D. Dashboard, My Bus, Route & Stops, schedules and pass issuance/verification consume that source. Staff history deliberately retains canceled rows. The V18 overlap precheck and fictional schedule/notice selectors omit canceled reservations.

A student with neither current direction remains pass-ineligible. An issued QR is short-lived and revalidated, never proof of boarding or actual operation. Bus availability does not silently cancel a planned schedule. V19 changes only new route-audience publication selection; previously published delivery snapshots are untouched. Lifecycle actions publish no notices automatically.

## Verification

Run backend tests with request identity **runtime**, Flyway/setup identity **migrator**, a private outbox and an isolated migrated database. Integration fixtures explicitly use a separate setup JdbcTemplate/transaction manager; real service and HTTP operations use runtime. College-controlled fee fixtures use setup transactions rather than expanding runtime grants.

```sh
backend/mvnw -f backend/pom.xml test
npm --prefix apps/student-web test
npm --prefix apps/student-web run typecheck
npm --prefix apps/student-web run lint
npm --prefix apps/student-web run build
```

For deterministic **isolated concurrency tests only**, the operator grants `SET ON PARAMETER deadlock_timeout TO campusride_migrator`, then revokes it after testing. Runtime never receives that grant. Tests temporarily instrument only disposable database functions/clocks and restore originals in `finally`; production SQL has no simulation hook. Genuine V17 deadlock reproduction is reported separately from injected retry-exhaustion faults.

Verify fresh V1–V19 and populated V18→V19 upgrade, compare original assignment fields, role/ACL ownership, direct-write rejection, actual Spring/HTTP authorization and CSRF, date/version/overlap/capacity integrity, competing requests/revocations/maintenance, rollback at every persistence stage, reader/pass/schedule/notification regressions and real desktop/mobile browser flows. Full regression and sensitive-file review must pass before commit/push.

Limits: local development, single-process existing sessions, trusted server/operator boundary, possible bounded deadlocks, and decision-time midnight semantics. No deployment, scanning, actual trips, attendance, payments, bulk transfers, undo or Phase 2.20 features.
