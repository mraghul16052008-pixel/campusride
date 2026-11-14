# Phase 2.21 — safe planned schedule lifecycle

Transport Admins can close a current managed publication, withdraw a future publication, or supersede a current publication with an existing reviewed draft. These operations change recorded plans, not actual trips, assignments, boarding, attendance, notifications, or Digital Bus Pass eligibility. Legacy unmanaged records retain their genuine provenance and remain read-only through staff lifecycle APIs.

## Dates and retained history

The authoritative date D is captured in the locked college's timezone **after required locks and immediately before mutation**. The original inclusive interval is F through E.

- **Closure:** F ≤ D ≤ E; choose a final inclusive date L with D ≤ L < E. The plan applies through L. A later separately version-checked closure is possible while still eligible. Retroactive shortening is rejected.
- **Future withdrawal:** D < F. Withdrawal is irreversible. Status stays PUBLISHED; original dates, route, direction, weekdays, stops and times remain recorded. `withdrawn_at` excludes the publication from overlap reservations and student base-schedule selection.
- **Current supersession:** predecessor is current and managed; successor is an existing managed DRAFT in the same college, route and direction. Its start S satisfies D < S ≤ E and its end equals the predecessor's current E. Exact versions of both records are required. One transaction closes the predecessor through S−1, publishes the saved successor, links the records, records both events and stores one idempotency result.

A request accepted before college-local midnight may commit afterward with its accepted decision instant. There is no absolute commit-time cutoff. Dates are checked again after waiting for locks; the client display is advisory.

No published weekdays or stop times can be edited. There is no publication deletion, undo withdrawal, future atomic supersession, same-day immediate replacement, arbitrary route/direction change, or adoption of a legacy publication.

## Published exceptions and student resolution

Published SPECIAL exceptions keep their original parent. A SPECIAL on the predecessor's final inclusive day remains valid; one after that date blocks closure/supersession. Any published SPECIAL reference blocks withdrawal. A college closure masking a SPECIAL does not waive protection. Draft SPECIAL records are not transferred and cannot later publish against an ineligible or withdrawn parent. The controlled writer, parent guards, college serialization and V8 detail guard enforce this in PostgreSQL.

The existing read-only REPEATABLE READ student resolution keeps this order: effective official assignment, college closure, CANCELLED exception, eligible SPECIAL on its original parent, applicable non-withdrawn base publication and weekday, then no schedule. The predecessor applies through its final day; the successor starts on its saved start date. Missing times stay missing and legacy second precision is preserved. No response-contract or assignment/pass-eligibility change is introduced.

## Migration and identities

V1–V20 remain immutable. Flyway applies `V21__planned_schedule_lifecycle.sql` transactionally. Before a fresh install, follow the [V19 role bootstrap](phase-2.19-local-assignment-lifecycle.md) and [V20 schedule-writer setup](phase-2.20-local-planned-schedules.md). For an already initialized V20 database, inspect the existing roles rather than rerunning those bootstrap scripts. There is no new V21 login role.

- `campusride_runtime`: restricted ordinary request datasource.
- `campusride_migrator`: trusted non-superuser, NOINHERIT schema owner, Flyway and explicit fictional fixture/setup identity.
- `campusride_schedule_writer`: NOLOGIN/NOINHERIT owner of the existing seven-argument schedule management function. The signature is unchanged.
- `campusride_lifecycle_writer`: existing assignment writer; receives no new privileges.

Use only a dedicated fictional loopback `campusride_demo_...` database, external private credentials, the `local` profile and an owned private outbox. Keep migration/setup credentials separate from requests; never put credentials or outbox messages in source control. The accepted bootstrap and environment variable names remain unchanged.

V21 explicitly qualifies replaced functions and table references in `public` and sets a fixed trusted search path. The controlled entry point remains SECURITY DEFINER; the trigger guards remain SECURITY INVOKER. Function ownership is preserved. PUBLIC execution is revoked from the controlled entry point and replacement guards; the internal snapshot helper remains private. EXECUTE grants are made while acting as the writer owner, before RESET ROLE, so the NOINHERIT migrator need not receive broader privileges. Temporary schema CREATE is revoked in the same transaction. Runtime gains no direct protected table or column mutation privileges or writer membership. Default privileges are not broadened.

Nullable metadata, a composite same-college/route/direction successor foreign key, self-link rejection and unique successor linkage retain tenant integrity. The API derives the predecessor from the unique reverse link. Original events are not rewritten or backfilled. Supersession records one predecessor SUPERSEDE event and one related successor PUBLISH event with the same actor and decision instant. Audit and request records remain append-only.

Replacing the GiST exclusion constraint requires ACCESS EXCLUSIVE on the schedule table and blocks readers/writers. V21 uses a two-second lock timeout; failure rolls the migration back. Plan an explicitly reviewed maintenance window for any non-disposable deployment. Local fixture measurements are not production guarantees. Do not repair accepted checksums or silently weaken the exclusion predicate to get a migration through.

## Staff APIs and review workflow

All endpoints stay under `/api/v1/staff/schedules`, require active TRANSPORT_ADMIN authorization and return private responses with `Cache-Control: no-store`.

| Endpoint | Additional fields |
|---|---|
| `POST /{id}/closure` | `lastEffectiveDate` |
| `POST /{id}/withdrawal` | none |
| `POST /{id}/supersession` | `successorDraftId`, `expectedSuccessorVersion` |

Every mutation requires a UUID `Idempotency-Key`, CSRF, `confirmed: true`, a nonnegative integer `expectedVersion`, and a trimmed printable reason of 3–500 characters. Unknown/identity fields, malformed dates and identifiers are rejected. Actor and college come from the current authenticated staff account. Authorization and session version are rechecked under locks before replaying a prior result. Changed payloads with a reused key conflict.

Listings/detail expose withdrawal time and predecessor/successor links while preserving status and versions. History exposes related publication links and recorded snapshots. Stable tenant-safe codes include `STALE_SCHEDULE`, `STALE_SUCCESSOR`, `LIFECYCLE_NOT_ELIGIBLE`, `LIFECYCLE_DATE_CONFLICT`, `PUBLISHED_SPECIAL_CONFLICT`, `IDEMPOTENCY_KEY_REUSED`, and `RETRYABLE_CONFLICT`.

The existing schedule pages show only context-eligible actions. Review dialogs display the saved publication, timezone and inclusive boundaries. Supersession loads and compares an existing saved draft rather than accepting an invented replacement definition. Reasons and explicit confirmation are mandatory. Conflicts require renewed review. An uncertain response freezes the attempted versions/payload and offers an identical-key retry. Escape restores trigger focus; success moves focus to the stable refresh control. Staff/session or schedule navigation clears private dialog state. No browser storage of reasons, payloads or credentials is added.

## Transactions, retry and local provisioners

The tested ordering remains request advisory key → college NO KEY UPDATE → staff grant/account → route row/advisory → ordered stops when applicable → ordered schedule parents. SPECIAL publication and the V8/V17/V19/V20 guards retain their serialization roles. The known V17 inversion can still deadlock. 40P01 and applicable 40001 failures retry at most three whole fresh READ COMMITTED transactions with the same key. Lock, statement and transaction timeouts bound waits. Individual statements are never retried inside an aborted transaction. An uncertain commit is reconciled using the original key.

Owners/superusers and trusted application credentials remain inside the trust boundary. Database service credentials alone do not attest an individual human independently of the application.

The existing provisioner loopback predicate is unchanged. A Docker bridge-forwarded connection can be host-loopback-only yet have a non-loopback `inet_server_addr()` inside PostgreSQL; that guard must reject it. Positive verification used a separately initialized disposable native PostgreSQL 18.6 cluster with SCRAM authentication, loopback-only listening, distinct private storage and credentials, using already available binaries. This satisfied the existing policy without host networking or guard changes. No package or dependency installation was needed. See the [verification report](phase-2.21-verification.md) for actual results and limitations.
