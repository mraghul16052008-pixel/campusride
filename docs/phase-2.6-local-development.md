# Phase 2.6 local planned schedules

Use the [Phase 2.4 local setup](phase-2.4-local-development.md) to create an isolated PostgreSQL database, fictional student, and official fictional assignments. The new Flyway V6, V7, and V8 migrations are applied on backend startup. Review them before applying them to any existing database. They rely on PostgreSQL `btree_gist`, which was introduced by V4. The application does not use Hibernate to change the schema.

The Route & Stops and Transport Schedule pages are read-only. The schedule endpoint `GET /api/v1/students/me/schedules` uses the authenticated identity and the current date in the college's configured IANA timezone. Local stop times are planned wall-clock times, not proof of actual operation or absolute trip instants. No schedules, trips, or times are inferred when records are absent.

## Fictional local provisioning

Stop the backend, configure the local environment and private outbox as described in the earlier setup, and set `CAMPUSRIDE_DEMO_EMAIL` to an activated fictional `.test` student with current fictional assignments. Start the backend with:

```sh
./mvnw spring-boot:run -Dspring-boot.run.arguments=--campusride.provision-schedule
```

This one-shot action creates fictional published weekly schedules and explicitly configured times for each current assignment. `CAMPUSRIDE_DEMO_SCHEDULE_MODE` may be `NORMAL` (default), `SPECIAL`, `CANCELLED`, or `CLOSURE`; the latter modes create the corresponding current-date fictional example. The special and cancellation examples apply to inbound only, while closure applies to the college. The provisioner requires the guarded local profile and loopback server/database; no HTTP provisioning API exists. Run it once against a disposable local database: a conflicting published schedule causes the transaction to fail rather than overwriting existing history. Stop the backend and start normally afterward.

## Rules and limitations

Published schedules require at least one service day and one explicitly provided stop time. Timed stops must strictly increase in route order; equal or decreasing times and `24:00` are rejected. Only same-day times are supported. Untimed stops remain visible as **Time not provided**. Published route and stop definitions and schedule details are immutable; schedule end dates may only be shortened without changing past effective dates. Published exceptions and closures cannot be edited or deleted. Closing a schedule is blocked if doing so would invalidate an already-published special schedule. The college timezone is frozen once schedules or exceptions are published.

Resolution order is college closure, route-direction exception, normal weekly schedule, then no service. Special schedules require an applicable published version and may apply on a normally non-service day. A closure takes precedence over any exception. No actual-trip records, live status, GPS, ETAs, or student-controlled service date are provided. Daylight-saving ambiguity is not resolved to an instant; displayed values are planned local wall times.

Run backend `./mvnw test` against an isolated test database, and `npm test`, `npm run typecheck`, `npm run lint`, and `npm run build` in `apps/student-web`. Tests insert fictional records. The prior local-only authentication, session, and security limitations still apply.

Provisioning also requires a dedicated `campusride_demo_...` database, an active college code starting with `FICTIONAL`, and exclusively fictional `.test` accounts in that college.
