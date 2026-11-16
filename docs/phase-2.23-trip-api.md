# Phase 2.23 Checkpoint C — personnel and trip APIs

These Spring Boot APIs use the accepted V22 database contract. This is fictional local-development functionality, not production deployment, automatic dispatch, independently observed vehicle movement or professional licence verification. Staff Trip Operations UI is deferred to Checkpoint D. Personnel are stable operational records, never login accounts. Existing Student Portal, assignments, planned schedule editing and Digital Pass behavior are unchanged.

## Authentication and request boundary

Every endpoint below requires an existing HttpOnly staff session for a currently active, activated TRANSPORT_ADMIN in an active college. Actor, college and session version come exclusively from `StaffPrincipal` and current server-side identity lookup. No ownership or actor field is accepted in a command body. Existing CSRF checks apply to every POST, including preview. Obtain the CSRF token from the existing `/api/v1/auth/csrf` endpoint and send `X-CSRF-TOKEN`; do not store credentials in client code.

The current account filter remains unchanged. V22 rechecks college, grant, staff status and session version under locks before replay as well as new commands. Read operations lock current authority in the same college/grant/account order and recheck it. HTTP operations additionally retain the existing local session binding and recheck validity before each transaction and immediately before commit; expiry or logout while waiting causes rollback. Authorization may change after a successfully committed decision; there is no historical-authority bypass for a suspended college. The existing single-process local session strategy is not a distributed production session design.

Successful and application-error responses use `Cache-Control: no-store`; existing security-filter responses preserve Spring Security's private cache headers. Cross-college details/history/command targets return the same missing-record response as unknown targets. Preview uses V22's unavailable-route response for both unknown and foreign route choices. No SQL messages are response contracts.

## REST endpoints

All paths have prefix `/api/v1/staff`.

| Method | Path | Behavior |
|---|---|---|
| GET | `/personnel` | Bounded personnel list; optional `status`, `duty` |
| GET | `/personnel/{id}` | Personnel identity, duties, status and version |
| GET | `/personnel/{id}/events` | Immutable reviewed personnel history |
| POST | `/personnel` | V22 REGISTER |
| POST | `/personnel/{id}/update` | V22 UPDATE |
| GET | `/trips` | Bounded list; optional `state`, `routeId`, `direction`, `serviceDate` |
| GET | `/trips/{id}` | Trip details, source/bus/crew snapshots and ordered stops |
| GET | `/trips/{id}/events` | Immutable lifecycle history and decision validation snapshots |
| GET | `/trips/choices` | Required `kind=buses` or `kind=routes`; active bounded choices |
| POST | `/trips/preview` | Authenticated authoritative occurrence inspection; no reservation |
| POST | `/trips` | V22 CREATE |
| POST | `/trips/{id}/crew` | V22 CREW |
| POST | `/trips/{id}/start` | V22 START |
| POST | `/trips/{id}/cancellation` | V22 CANCEL |
| POST | `/trips/{id}/completion` | V22 COMPLETE |
| POST | `/trips/{id}/abortion` | V22 ABORT |

Literal choices/preview mappings take precedence over `{id}`. Unsupported actions, definition edits and deletes have no route. There are no driver/conductor authentication endpoints.

Lists and history accept `limit` (default 25, range 1–100) and optional opaque `cursor`. Responses are `{items,nextCursor}`. Lists order by UUID ascending; history orders by resulting management version descending. Cursor tokens bind format/domain/college and target (or choice kind), preserve exclusive keyset ordering and are validated as untrusted input. They convey no authorization and are not signed capabilities or frozen collection snapshots. Do not interpret or synthesize them in a UI. To obtain crew choices, use the personnel list with active status and the appropriate duty filter.

## Exact command shapes and receipts

All commands require UUID `Idempotency-Key`. Preview requires no request key and has exactly `routeId`, `direction`, `serviceDate`. It returns V22's `material`, `fingerprint`, `managementVersion`, `publicationEventId`, `publicationVersion`, genuine `exception` or null, `departure`, `arrival`, plus `reservesResources:false`. It does not inspect or reserve a particular bus/crew or promise availability.

The exact REGISTER, UPDATE, CREATE, CREW, START and terminal command fields are the [committed database contract](phase-2.23-local-trip-database.md#controlled-sql-entry-points). Unknown/missing fields, malformed UUIDs/dates, nonintegral/negative/overflowing versions, unknown enums, unconfirmed reviews and untrimmed/control-character reasons are rejected. Reasons must have 3–500 Unicode characters. Personnel names have 1–200 characters. Duties are a nonempty, duplicate-free DRIVER/CONDUCTOR list; V22 stores canonical sorted duties without rewriting the original idempotency payload.

REGISTER accepts stable college-scoped code, display name, duties, reason and confirmation. UPDATE additionally requires exact expected version and allowed status; it never changes code/identity or deletes history.

CREATE accepts only bus ID/version, route ID/direction, ISO immutable service date, reviewed source version and server fingerprint, reason and confirmation. No client snapshots or scheduled/actual timestamps are accepted. Review with preview, then send its fingerprint and management version unchanged. V22 atomically resolves the source again after resource locks. A preview is not a resource reservation.

CREW requires explicit `conductorChoice`. ASSIGNED requires conductor UUID/version and JSON null `noConductorReason`. NO_CONDUCTOR requires JSON null `conductorId` and `expectedConductorVersion` plus an explicit printable absence reason. Omitted fields never mean no conductor. Driver UUID/version is always required. V22 controls active duties, crew version checks, incompatible allocations and reservations; an active trip cannot change crew.

START additionally requires the reviewed source fingerprint. Terminal operations accept only expected version, reason and confirmation. V22 owns every transition, resource window, current decision time, provenance, audit and rollback rule; Java does not implement a second lifecycle. An authorized admin can record completion/abortion after midnight or resource/source unavailability. Staff/college suspension remains an authorization failure.

Personnel receipts contain `personnelId`, `managementVersion`, `eventId`, `decisionAt`, `replay`. Trip receipts contain `tripId`, `managementVersion`, `state`, `eventId`, `decisionAt`, `replay`. New registrations/creations return 201; their identical replays return 200. Other successful commands return 200. A replay returns the original decision, not current details; fetch details separately. There are no fabricated totals, passenger counts, GPS/ETA or live activity assertions.

Read models distinguish original planned times from staff-recorded start/end times. Trip detail includes service date/timezone, source publication/exception identity and immutable captured occurrence envelope, policy/snapshot versions, bus snapshot, crew snapshot/current IDs and management version. Ordered stops preserve original labels, IDs, local times, UTC instants and null intermediate times. History includes immutable before/after and source-validation snapshots, actor ID, review reason, decision time and versions. Personnel detail/history contains no login credentials or qualification claim. Timestamp strings preserve database precision; consumers must parse offsets rather than assume browser-local time.

## Transactions, retries and uncertain responses

Each service operation starts a fresh REQUIRES_NEW READ COMMITTED transaction. Local settings are lock timeout 2 seconds, statement timeout 6 seconds and PostgreSQL transaction timeout 8 seconds; Spring also applies an 8-second transaction timeout. The accepted native PostgreSQL 18 environment supports the transaction timeout setting. An incompatible server fails closed instead of silently weakening it.

Only genuine SQLSTATE 40P01 or 40001 causes automatic replay, with at most three complete attempts and 15–50 ms bounded jitter. The original serialized JSON payload, array order, explicit nulls, target, action and UUID key remain identical. Failed transactions are completely rolled back before a new attempt. Business/authorization/input conflicts and lock/statement timeouts are not automatically retried. Interruption stops retries. Deferred commit errors are handled at the transaction boundary.

A connection failure/uncertain commit returns a safe unavailable response. Clients must reconcile by repeating the identical original request/key; they must never invent a replacement key for an uncertain result. Current authorization and session validity still apply to replays. No statement-level retry inside an aborted transaction exists.

## Safe errors

Responses contain only `{code}` for mapped failures; raw SQL text/messages, table names and configuration are not exposed.

| SQLSTATE | HTTP | Code |
|---|---:|---|
| P2301 | 401 | UNAUTHENTICATED |
| P2302 | 404 | NOT_FOUND |
| P2303 | 409 | STALE_MANAGEMENT_VERSION |
| P2304 / invalid input casts | 400 | INVALID_REVIEW_REQUEST |
| P2305 | 409 | RESOURCE_UNAVAILABLE |
| P2306 | 409 | IDEMPOTENCY_KEY_REUSED |
| P2307 | 409 | TIMEZONE_NOT_CONFIGURED |
| P2308 | 409 | SOURCE_NOT_ELIGIBLE |
| P2309 | 409 | SOURCE_CHANGED |
| P2310 | 409 | LOCAL_TIME_NOT_UNIQUE |
| P2311 | 409 | INVALID_TRANSITION |
| P2312 | 409 | SERVICE_DATE_OR_START_WINDOW |
| P2313 | 409 | RESOURCE_TURNAROUND |
| 23P01 / 23505 | 409 | RESOURCE_CONFLICT |
| 23503 / 23514 | 409 | REVIEW_CONFLICT |
| exhausted 40P01 / 40001, 55P03 / 57014 | 409 | RETRYABLE_CONFLICT |
| other database / connection failures | 503 | OPERATIONS_UNAVAILABLE |

Java/PostgreSQL disagreement produces 409 TIMEZONE_RULES_MISMATCH and rollback. Invalid cursor/limit errors are 400 INVALID_CURSOR / INVALID_LIMIT. Existing authentication, role and CSRF filters retain their established 401/403 codes. A uniqueness error does not reveal which private resource/code conflicted.

## Timezone agreement and verification

Preview validates every explicit stop against Java ZoneRules: exactly one valid offset and an exactly matching database-resolved instant are required. CREATE and START validate their actual V22 event validation snapshot in the same transaction, after the controlled writer has made its locked decision and before commit. A mismatch rolls back projection, stops, reservations, events and request receipt. This avoids changing V22 lock order or substituting a Java operating-window decision. Missing intermediate stop times remain null. Ambiguous/nonexistent local times are never normalized. The college's configured timezone is used; there is no global college timezone assumption.

Tests use actual PostgreSQL, restricted runtime credentials, real HTTP session/CSRF authentication with ephemeral fictional credentials held in memory, and independent JDBC sessions. Independent loopback client addresses keep the existing per-client authentication throttle enabled without aggregating all fictional test clients into one bucket. Fixture-only clock/fault instrumentation is restored after tests; there is no production clock override or client-supplied decision timestamp. Detailed final results and limitations are in the [verification report](phase-2.23-verification.md).

Use the accepted role bootstrap order on a separately authorized isolated loopback `campusride_demo_...` database. Never migrate the established V21 browser database implicitly. Runtime has SELECT and exact controlled entry-point EXECUTE, no protected direct writes or writer membership. Real deadlock tests need temporary parameter-specific SET permission solely for the fixture identity, with verified revocation afterward. Existing Flyway tests deliberately require their dedicated fresh/upgrade database names; a new isolated cluster may use those names without touching any established database. Do not clean/reset an unknown database or repair migration checksums.

Throughput under college-wide serialization and occurrence offset enumeration, distributed sessions, real operations and deployment remain unestablished. UI, GPS/ETA, boarding, attendance, passenger manifests, notifications, automatic dispatch and later phases remain excluded.
