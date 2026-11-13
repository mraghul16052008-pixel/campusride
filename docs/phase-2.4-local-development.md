# Phase 2.4 local development

Phase 2.4 adds read-only student transport assignments. Follow the [Phase 2.3 identity setup](phase-2.3-local-development.md) for PostgreSQL, authentication, the private outbox, and the frontend proxy. These instructions are for local development only; no production provisioning or administrator interface is provided.

## Database and migrations

Use a separate empty PostgreSQL database for initial verification and another for tests, with fictional data only. The database user must have permission to create the PostgreSQL `btree_gist` extension, or the local PostgreSQL administrator must install it first. Flyway applies V4 and V5 after the identity migrations on backend startup; Hibernate does not modify the schema. Review migrations before applying them to any existing database. Back up and plan upgrades separately for non-test environments. There is no fallback that weakens the overlap constraint if the extension is unavailable.

## Local fictional transport provisioning

First provision and activate a fictional `.test` student as described in the identity setup. Stop the backend. In the same configured local backend environment, set `CAMPUSRIDE_DEMO_EMAIL` to that student and `CAMPUSRIDE_DEMO_TIMEZONE` to a valid IANA timezone, such as `UTC`. Then run:

```sh
./mvnw spring-boot:run -Dspring-boot.run.arguments=--campusride.provision-transport
```

This creates one fictional bus, two routes, their stops, and current inbound and outbound assignments in one transaction. The timezone is set only if the college has none; an existing different timezone is rejected. The command requires the local profile alone and loopback PostgreSQL/server configuration enforced by the existing local outbox guard. It cannot be used as an HTTP endpoint. It is a one-shot provisioner: repeating it for a student with overlapping assignments fails and rolls back. Stop and start the backend without the provisioning argument afterwards. Use only fictional records; outbox links and database credentials must remain private and outside Git.

The service date is evaluated in the college timezone. Dates have inclusive start and end; an absent end is open-ended. Assignment inserts require an approved student, an active bus and route, stops on the route in boarding-before-alighting order, and available capacity throughout the whole interval for that direction. PostgreSQL rejects overlapping assignments for the same student and direction and prevents cross-college references. Updates can only shorten an assignment without changing past history; create a separate replacement with a non-overlapping start. Deletes are blocked. Referenced route and stop definitions and bus identity/capacity are frozen; use new identifiers for changed definitions. Bus status may change without removing assignments. There is no admin workflow to manage these records in this milestone.

## Student APIs and checks

The authenticated student can read `GET /api/v1/students/me`, `/api/v1/students/me/assignments`, and `/api/v1/students/me/route?direction=INBOUND` (or `OUTBOUND`). The server derives identity from the session. A missing direction has a null assignment, and an unconfigured timezone returns a service error. Inactive or maintenance bus assignments remain visible with a warning. The student cannot write assignments. The existing profile screen remains a placeholder; the profile API is available for a later screen.

Run backend `./mvnw test` against an isolated local test database and frontend `npm test`, `npm run typecheck`, `npm run lint`, and `npm run build` from `apps/student-web`. Tests insert fictional records. The existing local-only session, CSRF, security and deployment limitations documented for Phase 2.3 still apply. No schedules, live tracking, trips, attendance, payments, or production transport provisioning are implemented.

Provisioning also requires a dedicated `campusride_demo_...` database, an active college code starting with `FICTIONAL`, and exclusively fictional `.test` accounts in that college.
