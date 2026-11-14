# Development notes

`apps/student-web` contains the Vite/React client. The app entry and starter page live in `src/app`, with base styling in `src/styles`. `backend` is a Spring Boot modular-monolith starting point, with the system status controller in `com.campusride.system`. Add business modules only as they are approved.

Frontend direct dependency versions are declared in `apps/student-web/package.json`, with exact resolved versions in `package-lock.json`. Backend versions are declared or managed by the Spring Boot parent in `backend/pom.xml`. Run `npm ls --depth=0` to display installed frontend versions.

The two local processes are independent. Vite forwards `/api` to the backend only while its development server is running. Neither endpoint contains student or college data. No production security, persistence, or tenant isolation is present.

The [Phase 2.1 report](phase-2.1-report.md) records verified dependency versions, checks, commands, and known limitations.

## Phase 2.2 frontend shell

The `src/app/routes.ts` inventory drives the student navigation and placeholder routes. `src/layouts` contains the responsive shell, `src/shared/ui` contains presentation-only components, and `src/features/system-status` retains the local backend status request. The foundation page at `/` contains a component showcase separate from student navigation. React Router routes are presentation-only; they are not access controls. The Vite `/api` development proxy remains unchanged. See [Phase 2.2 report](phase-2.2-report.md) for checks and limitations.

## Phase 2.3 identity

Use the [Phase 2.3 local identity setup](phase-2.3-local-development.md). Earlier Phase 2.1 setup and test notes do not include the current PostgreSQL and local outbox requirements.

The [Phase 2.3 report](phase-2.3-report.md) records the identity implementation, changed files, dependencies, commands, checks, and remaining limitations.

Phase 2.19 role separation, guarded setup, assignment lifecycle and verification: [local assignment lifecycle](phase-2.19-local-assignment-lifecycle.md). Use this setup in place of older owner-datasource examples.

Phase 2.20: see [local planned schedule administration](phase-2.20-local-planned-schedules.md) for guarded schedule-writer setup before V20, publication rules and verification.

Phase 2.21: [planned schedule lifecycle](phase-2.21-local-planned-schedule-lifecycle.md) documents V21 schema resolution, existing role setup, inclusive boundaries, SPECIAL integrity, student resolution and guarded local provisioning. [Verification](phase-2.21-verification.md) separates actual Flyway, PostgreSQL/Spring, automated frontend and real Chrome results.
