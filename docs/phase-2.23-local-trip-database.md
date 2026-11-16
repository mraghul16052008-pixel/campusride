# Phase 2.23 Checkpoint B — trip operations database foundation

This section preserves the accepted Checkpoint B database contract. Checkpoint C adds the [personnel and trip REST APIs](phase-2.23-trip-api.md) without changing V22; statements below about deferred Java/HTTP work describe the Checkpoint B boundary.

This checkpoint supplies PostgreSQL structures and controlled SQL functions only. There are no trip REST endpoints, staff pages, driver/conductor logins or actual dispatch integrations. Records describe Transport Admin decisions, not independently verified vehicle movement or professional qualifications. Use fictional local data only. Existing assignments, schedules, Digital Pass, student workflows and V1–V21 migrations are unchanged.

## Bootstrap and migration order

For a fresh dedicated loopback `campusride_demo_...` database, follow the existing V19 lifecycle and V20 schedule-writer operator bootstrap, then run `tools/database/bootstrap-local-trip-writer.sql` as the explicit local database operator **before V22**. The new script also supports an existing V21 database after inspecting its identities. It refuses a database already migrated to V22; do not rerun ownership setup after installation.

Keep `campusride_migrator` non-superuser and NOINHERIT, with explicit writer membership for ownership transfer. Flyway must use this identity, never the request datasource. `campusride_runtime` remains the normal application identity. Keep credentials external, private and separate; use the established private outbox/local provisioning safeguards. No password belongs in SQL, documentation or source control.

Flyway applies `V22__transport_trip_operations.sql` transactionally. It requires the restricted `campusride_trip_writer`: NOLOGIN, NOINHERIT, no superuser, CREATEDB, CREATEROLE or BYPASSRLS, no role membership of its own. It owns exactly the two command functions and one authenticated occurrence inspection function. Tables and private helpers remain migration-owned. Temporary writer schema CREATE is revoked in the migration transaction. Runtime receives SELECT and exact entry-point EXECUTE only; no direct new-domain mutation or writer membership. Private helpers have no PUBLIC execution.

Lock-only UPDATE(id) rights on existing source/auth resources do not confer ordinary mutation authority: identity-key triggers reject actual key UPDATE, including no-op key UPDATE. New projection triggers require the trip writer, immutable history rejects UPDATE/DELETE/TRUNCATE, and deferred constraints verify final trip/resource/stop/audit consistency. Existing application paths do not acquire new locks or call trip functions. Startup rejects new-domain table/column mutation grants, runtime ownership, writer membership, unsafe writer flags and writer schema CREATE.

Use a bounded lock/maintenance window for migration; V22 has a two-second migration lock timeout. New FKs/triggers still acquire locks on existing objects. Do not repair checksums, silently backfill trips or weaken guards to make migration succeed.

## Stored domain

Nine tables: `transport_personnel`, `transport_personnel_events`, `transport_personnel_requests`, `transport_trip_resources`, `transport_trips`, `transport_trip_stops`, `transport_trip_resource_reservations`, `transport_trip_events`, `transport_trip_requests`.

Personnel have UUID, immutable college/code, display name, canonical nonempty DRIVER/CONDUCTOR duty array, ACTIVE/INACTIVE status and management version. Registration and reviewed updates are audited/idempotent. No person is a login account; no licence or qualification verification is implied. Inactivation/duty changes preserve history and block new allocation/start. Name corrections preserve historical trip crew snapshots. Personnel cannot be deleted.

A trip records college, bus, route/direction, immutable service date/timezone, source publication/event/exception, provenance envelope, fingerprint, exact ordered stop snapshots, bus snapshot and policy version. Planned crew may change only through reviewed CREW actions, with old reservations released and replacements acquired atomically. Every allocation is preserved in immutable event snapshots. Start requires an active approved driver and explicit `ASSIGNED` conductor or `NO_CONDUCTOR` with a reason. A missing value is never interpreted as no conductor. One person cannot occupy both duties. Current personnel versions must still match the reviewed allocation at start. Mid-trip crew changes are rejected.

Allowed transitions:

- CREATE → PLANNED.
- PLANNED → ACTIVE or CANCELLED.
- ACTIVE → COMPLETED or ABORTED.

Terminal states cannot reopen. No trip DRAFT, generic definition edit, delete, automatic expiry, automatic departure, arbitrary backdating, timetable shift or generated repeated departure exists. Corrections to a definition require cancellation and separately reviewed creation. Explicit predecessor/replacement linking is not implemented in this database checkpoint. Overdue PLANNED records remain until cancelled.

## Approved policy version 1

- First and last full-route stops must be explicitly timed; intermediate times can be NULL.
- Timetable instants are strictly increasing on one local service date. Duration is 5 minutes through 6 hours, inclusive.
- Start is on the trip's own service date, no earlier than departure−5 minutes, no later than departure+15 minutes, and strictly before scheduled arrival.
- Each reviewed scheduled resource range is half-open `[departure−10 minutes, arrival+10 minutes)`.
- Completion/abortion clears live/scheduled claims atomically and sets each allocated resource's `available_after` to at least recorded end+10 minutes.
- Cancellation releases unstarted reservations without introducing cooldown.

These are approved initial application values, not independently established transport safety or labour standards. Policy and snapshot version 1 are stored immutably. A future separately approved forward migration must add a new policy version and preserve old definitions, fingerprints and historical policy checks; do not rewrite version-1 trips or change their meaning by editing V22.

GiST excludes overlapping unreleased resource ranges. A separate partial unique ACTIVE-resource index protects a late-running trip beyond its range. Resource-control rows serialize starts/releases and hold cooldown independently. Expiry of scheduled time never clears an ACTIVE claim. Later planned bookings may exist while an earlier trip overruns, but cannot start while its live claim or turnaround remains. An early finish releases the original future reservation; an overrun never prevents terminal recording merely because a later booking exists. Reservation history is retained, not deleted. Driver/conductor conflicts use the same PERSONNEL resource identity across duties. Different buses may share a route; no route/date singleton constraint is introduced.

## Source, canonical bytes and timezone

The private occurrence resolver uses college closure → published route/direction CANCELLED → eligible SPECIAL on its original parent → applicable non-withdrawn base plus weekday → no service. Only staff-managed publications with explicit matching route direction are eligible. SPECIAL times do not inherit missing values from the base. Route/stop availability and source state are read under compatible locks; no fabricated student assignment is used.

The immutable material snapshot contains format/policy 1, college/route IDs and labels, direction, service date, configured IANA timezone, source schedule ID, exception ID/resolution, ordered route-stop/stop IDs, labels/order and explicit local times/UTC instants/nulls. Times retain six fractional-second digits; legacy precision is preserved, never interpolated. The envelope additionally records observed management version, original PUBLISH event/version, genuine exception definition, resolved endpoints and capture instant. No nonexistent SPECIAL management version or publisher is invented.

Canonicalization recursively sorts object keys with PostgreSQL C collation, preserves array order, emits JSON strings/booleans/nulls and integral domain numbers without whitespace, then hashes UTF-8 bytes with SHA-256. Material keys are ASCII; labels remain Unicode JSON strings. Java fixtures verify compatible Jackson bytes and digest with escaping, Unicode and explicit nulls. Clients must use the server's fingerprint; parsing JSONB and calling a different serializer is not a canonicalization contract.

Management version, capture time and audit reason are excluded from the material fingerprint. A later boundary change that leaves this occurrence semantically identical does not block start. A new source or exception UUID, changed effective occurrence/times/stops/zone, or loss of eligibility does. CREATE requires the reviewed source management version as well as fingerprint. START re-resolves and checks the saved/reviewed material hash, recording current validation provenance without rewriting creation history. An ACTIVE trip may end after the source becomes unavailable.

The configured college timezone is authoritative, not globally hardcoded. For a service date, PostgreSQL enumerates integral-second UTC offsets over the enclosing 72-hour UTC span, once per occurrence, then round-trips candidate instants for every explicit stop time. Zero matches rejects a nonexistent time; multiple matches rejects ambiguity. It does not rely on PostgreSQL's default normalization. This relies on integral-second IANA transitions/offsets within 24 hours; Java-facing integration must compare its ZoneRules results and fail closed on timezone-database disagreement. Tests exercise several zones, spring gaps and fall overlaps. The enumeration intentionally prioritizes correctness over throughput; assess cost before any high-volume API/deployment.

Authoritative decision time is captured after contested locks/resolution and immediately before mutation. Service date/timezone never change. Starts after local midnight are rejected; an ACTIVE trip may finish/abort afterward. A decision accepted before midnight may commit afterward. Published-history timezone guards remain authoritative. Test clock substitution is fixture-only, restored afterward; no clock override is present in production inputs.

## Controlled SQL entry points

All actor/college/session values must later come from trusted current authentication, never browser ownership fields. Shared DB credentials remain inside the existing trusted-application boundary; these functions cannot independently attest a human. They recheck active college, unrevoked TRANSPORT_ADMIN grant, active/activated staff and exact session version under locks **before idempotent replay**.

`manage_transport_personnel(cid uuid, actor uuid, sv bigint, pid uuid, action text, key uuid, body jsonb)`:

- REGISTER: NULL pid; exact fields `code`, `displayName`, `duties`, `reason`, `confirmed`.
- UPDATE: existing pid; exact fields `expectedVersion`, `displayName`, `duties`, `status`, `reason`, `confirmed`.

`manage_transport_trip(cid uuid, actor uuid, sv bigint, tid uuid, action text, key uuid, body jsonb)`:

| Action | Exact body fields |
|---|---|
| CREATE, NULL tid | busId, expectedBusVersion, routeId, direction, serviceDate, expectedSourceVersion, sourceFingerprint, reason, confirmed |
| CREW | expectedVersion, driverId, expectedDriverVersion, conductorChoice, conductorId, expectedConductorVersion, noConductorReason, reason, confirmed |
| START | expectedVersion, sourceFingerprint, reason, confirmed |
| CANCEL / COMPLETE / ABORT | expectedVersion, reason, confirmed |

NO_CONDUCTOR requires JSON null conductorId/expectedConductorVersion and a printable 3–500-character absence reason. ASSIGNED requires conductor ID/version and JSON null absence reason. Versions are nonnegative JSON integers; UUIDs/dates are strictly parsed; unknown fields are rejected. Directions and statuses use fixed enums. All mutations require printable trimmed 3–500-character review reason and `confirmed:true`. There are no supplied actual start/end timestamps or arbitrary source snapshots.

`inspect_transport_trip_occurrence(cid uuid, actor uuid, sv bigint, rid uuid, dir text, day date)` returns authoritative occurrence/provenance/fingerprint, after authorization and source locks. It is advisory inspection, not a reservation, and has no HTTP route. It does not select or reserve a bus or crew.

Command receipts contain target ID, resulting managementVersion, eventId, decisionAt, replay, and trip state where applicable. Keys are UUIDs scoped to actor/college within each command domain. Action/target/JSONB payload are saved atomically with event/projection changes. Identical currently authorized retries return the original result; key reuse with changed payload conflicts. Object key order is irrelevant; array order is preserved. Refresh current details separately after a replay. Registration/update duties are stored in sorted canonical order; clients preserve their original submitted arrays for uncertain retries.

SQLSTATE families: P2301 authorization; P2302 tenant-safe missing resource; P2303 stale reviewed version; P2304 invalid shape/review; P2305 unavailable resource/crew; P2306 key reuse; P2307 timezone setup; P2308 ineligible/incomplete source/window; P2309 changed source; P2310 ambiguous/nonexistent local time; P2311 invalid transition; P2312 date/start window; P2313 turnaround. PostgreSQL 23P01/23505 enforce conflicts; ordinary FK/check/input failures also propagate to the future API's safe error mapper. No SQL error text is an approved browser response contract.

## Locks, retries and operational recovery

Request advisory key → college NO KEY UPDATE → staff grant then account → bus and bus control → old/new personnel in UUID order with their controls → route row then existing V17 advisory → stops → source parents → trip. The private resolver locks source rows in stable order. All writers perform authoritative rechecks after waits. Personnel UPDATE uses college/auth/person ordering. Terminal commands skip source and availability eligibility; they still require current authorization and expected version.

Existing V17 stop/advisory/route inversion remains: global deadlock freedom is not claimed. Coarse college serialization can limit throughput and briefly block assignment/schedule management. No accepted writer function or service lock order is rewritten.

The later Java/API caller must use fresh READ COMMITTED transactions, lock timeout 2s, statement timeout 6s, transaction bound 8s, and at most three whole attempts for 40P01/applicable 40001 with the original key/payload and short jitter. SQL functions cannot restart their caller's transaction. Checkpoint B implements no production service/retry layer; the non-HTTP test harness verifies fresh-transaction retries. Never retry a statement inside an aborted transaction. Uncertain commits must be reconciled using the original key.

Maintenance/inactivation after start is still recordable and does not erase the trip. A currently authorized admin may end a trip despite unavailable bus/route/personnel or changed source. College/staff suspension has no bypass: preserve unresolved ACTIVE claims until authority is restored. A fresh current authorized admin may then record the outcome, retaining server recording time and an explanatory reason. Historical actual-movement assertions or backdating are not added.

## Verification and boundaries

Actual final results are recorded in the [Checkpoint B verification report](phase-2.23-verification.md). Required gates include real Flyway fresh/populated upgrade, V1–V21 history/checksum/data preservation, restricted runtime/writer ACLs, independent-session conflicts, real deadlock/fresh retry, fault rollback, timezone agreement, midnight lock waits and the existing backend suite.

No HTTP CSRF/session response handling, production Java trip service, browser workflow, operational deployment, notification, GPS/ETA, boarding, attendance, passenger manifest, Digital Pass change or staff UI is implemented or claimed by this checkpoint.
