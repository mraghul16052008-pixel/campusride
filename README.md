# CampusRide

CampusRide provides a locally developed student portal for official college buses. Students can view college-controlled assignments, routes and **planned** schedules, a short-lived digital pass, notices, fee status, complaints, feedback, lost reports, and their read-only profile. Schedules do not establish that a trip is operating. The QR pass is not proof of boarding; Attendance History remains unavailable until trusted trip and authorized scanner data exist. Fee status is informational and payments occur outside CampusRide. Complaint and Lost & Found office updates are fictional local demonstrations, not a real staffed service.

This setup is for local development with fictional data, not production deployment. It has no live GPS, production email delivery, scanner, attendance, online payments, or operational staff-management interface.

## Local prerequisites and startup

The [frontend recovery notes](docs/frontend-recovery.md) record the approved source and Windows startup procedure. The [API compatibility matrix](docs/frontend-api-compatibility.md) tracks backend support for each recovered screen, and the [performance report](docs/performance-optimization.md) records measured verification.

On Windows, follow the [PowerShell setup and verification guide](docs/windows-development.md). It covers native Java 21, Node.js 24, PostgreSQL 18 and Chrome, as well as isolated test databases, recovery tools and startup logs.

The application uses a React/Vite portal and a modular Spring Boot backend with PostgreSQL and Flyway. The portal is under `apps/student-web`, the backend and migrations are under `backend`, and restricted database bootstrap scripts are under `tools/database`. The [trip API contract](docs/phase-2.23-trip-api.md) documents the operational endpoints. See the [production roadmap](docs/modernization.md) for the remaining work before a college deployment.

Install Java 21, Node.js 24/npm, PostgreSQL with the `btree_gist` extension available, and use a **dedicated fictional database** named `campusride_demo_...`. Use a separate isolated database for tests: tests write fictional records. Never use real student data. The local identity setup in [Phase 2.3 local development](docs/phase-2.3-local-development.md) explains database creation, fictional account activation and the private outbox.

Set backend environment values for `SPRING_PROFILES_ACTIVE=local`, `CAMPUSRIDE_DB_URL` (loopback PostgreSQL), `CAMPUSRIDE_DB_USER`, `CAMPUSRIDE_DB_PASSWORD`, `CAMPUSRIDE_COOKIE_SECURE=false` for local HTTP only, and `CAMPUSRIDE_OUTBOX_DIR` (an owned private `0700` directory outside the repository). Set `CAMPUSRIDE_FRONTEND_ORIGIN` to the exact loopback HTTP origin used by Vite, such as `http://localhost:5173`; this is also the default. Choose a port from 1024–65535, without a path, credentials, query, or fragment. Outbox messages contain sensitive activation and recovery links.

Start the backend from `backend` with `./mvnw spring-boot:run` and the frontend from `apps/student-web` with `npm ci` followed by `npm run dev`. Vite proxies `/api` to the local backend. Follow the linked local setup for fictional provisioning; its guards require a fictional college code beginning `FICTIONAL` and exclusively `.test` accounts. The backend applies Flyway migrations on ordinary startup. Start it once without any provisioning flag before running a fictional provisioner; provisioning refuses databases with pending migrations.

For verification, run `npm run test`, `npm run typecheck`, `npm run lint`, and `npm run build` from `apps/student-web`, and `./mvnw test` from `backend` with a **separate dedicated fictional test database and outbox**. See [development notes](docs/development.md) for additional context. Never commit credentials or outbox messages.

### Phase 2.8: local fictional notifications

Notifications are read-only for students, except for marking their own notices read. Delivery recipients are captured when a notice is published; refreshing or opening a pass does not record attendance. Attendance History remains unavailable until an authorized scanner and actual-trip source exist.

The optional notice provisioner runs only with the guarded `local` profile, a loopback backend and PostgreSQL connection, and a dedicated database whose name begins `campusride_demo_`. It also requires an active college with a code beginning `FICTIONAL`, and every account in that college must use a fictional `.test` email. It publishes only a fixed, non-sensitive fictional message. It must never be used with real student data.

With a dedicated local database and a fictional, active, approved student already set up as described in the local development documentation, run the backend with the existing local environment variables and these additional values:

```sh
export CAMPUSRIDE_DEMO_EMAIL='student@example.test'
export CAMPUSRIDE_NOTICE_AUDIENCE='COLLEGE' # COLLEGE, ROUTE, or STUDENT
export CAMPUSRIDE_NOTICE_KEY='fictional-notice-001'
cd backend
./mvnw spring-boot:run -Dspring-boot.run.arguments=--campusride.provision-notice
```

For `ROUTE`, the selected student must have a current assignment; the provisioner uses the first current route. The same key and parameters may be retried without duplicating the notice; a conflicting use of the key is rejected. Use a new key for a separate notice. No public publishing endpoint, administrator interface, automatic delivery, or production notification system is provided. Manual Refresh fetches new notices. Published notices and recipient snapshots are permanent; read timestamps preserve the first read.

### Phase 2.9: fictional local fee status

Transport Fees displays only official status information recorded by the college. Payments are handled directly by the college; CampusRide does not collect payments or issue receipts. Missing records are shown as unavailable, and missing amounts are not treated as zero. INR is the supported currency. A zero-fee record may be marked paid; a known zero total cannot be marked unpaid or partially paid. For partial status, any supplied paid or outstanding amount must be positive, and amounts must agree when sufficient values are supplied.

The optional local provisioner requires the existing guarded `local` profile, loopback database and server, a dedicated database named `campusride_demo_...`, a college code beginning `FICTIONAL`, and exclusively fictional `.test` college accounts. It writes fixed fictional data only. After preparing an active fictional student in such a database, set `CAMPUSRIDE_DEMO_EMAIL`, `CAMPUSRIDE_DEMO_FEE_STATUS` (`PAID`, `PARTIALLY_PAID`, `UNPAID`, or `NOT_AVAILABLE`), and `CAMPUSRIDE_DEMO_FEE_KEY`, then start the backend with `--campusride.provision-fee-status`. An identical retry with the same key is idempotent. For a replacement use a new key and set `CAMPUSRIDE_DEMO_FEE_REASON`; history is retained. No public status-recording endpoint is provided.

The recording service validates original amount strings before PostgreSQL stores `NUMERIC(19,2)` values. PostgreSQL can round over-precise values submitted directly to a typed numeric column, so database owners and direct SQL writers are trusted administrative identities; an owner can also bypass database history protections. A future college-controlled integration must provide its own authorization and protect its original input. This local foundation is not a finance-system integration.

### Phase 2.10: complaints and local demonstration replies

Students can submit and view their own college-scoped transport complaints. Complaint descriptions and replies are plain text; history is append-only. The local workflow is not an emergency response or continuously monitored service. For urgent safety concerns, contact the appropriate college transport office or emergency services. Avoid including unnecessary sensitive personal information. No student or public endpoint can create an official reply or change a complaint status.

Submissions require the normal session and CSRF token. A student may create at most five new complaints per rolling ten minutes; identical accepted retries using the same idempotency key do not consume another place. New complaints start OPEN. CLOSED is terminal in this local version. No email, push delivery, staff interface, or production support workflow is provided.

To add a fictional local demonstration event, use the guarded `local` profile and loopback configuration, a dedicated database named `campusride_demo_...`, a college code beginning `FICTIONAL`, and only fictional `.test` accounts. Set `CAMPUSRIDE_DEMO_EMAIL`, `CAMPUSRIDE_DEMO_COMPLAINT_REFERENCE`, `CAMPUSRIDE_DEMO_COMPLAINT_ACTION` (`REPLY`, `IN_PROGRESS`, `RESOLVED`, or `CLOSED`), and `CAMPUSRIDE_DEMO_COMPLAINT_KEY`, then start the backend with `--campusride.provision-complaint-event`. A new event needs a new key; an identical retry is idempotent. Replies are fixed fictional text and visibly marked “Local demonstration.” These events do not represent an authenticated staff member.

Complaint data must not be used with real students in this local workflow. The database owner and direct SQL administrators are trusted identities who can bypass application protections; production operation requires separately approved staff authorization, retention, moderation, and secure logging policies.

### Phase 2.11: student feedback

The protected Feedback page accepts a category and a plain-text suggestion, and shows only the current student's submission history. Feedback is associated with the student's college-approved account; it is not anonymous. Submitting feedback does not create a complaint or guarantee review or a reply. For actionable concerns use Complaints & Support; for urgent safety concerns contact the appropriate college transport office or emergency services. Do not include unnecessary sensitive personal information.

Feedback is append-only and has no rating, staff reply, status, attachment, or automatic notification. Submissions use the existing session and CSRF protections and an in-memory idempotency key. A student can create at most five new submissions per rolling ten minutes; an identical accepted retry does not count again. If a page reload interrupts an uncertain submission, check personal history before submitting again. This is local development only; there is no staff review interface, production retention policy, or moderation workflow.

A database owner or direct SQL administrator is a trusted identity who can bypass application protections. Future college staff access requires separately approved college-scoped authorization, privacy, retention, and audit rules. Use fictional accounts and data for local verification.

### Phase 2.12: lost reports

The protected Lost & Found page lets a student privately submit and view their own lost-item reports. Reports are not a monitored service. Contact the college transport office directly for assistance, and avoid unnecessary sensitive information. “Possible match” is a demonstration status; it does not establish ownership, collection, or return. There are no found-item reports, attachments, or staff interface.

Submissions use the existing session and CSRF protections. A student may submit five new reports per rolling ten minutes; an identical retry with the same in-memory key does not consume another place. If a reload interrupts an uncertain submission, check personal history before submitting again. Status history is append-only; closed reports cannot be reopened in this version.

For a fictional status event only, use the guarded `local` profile, loopback server and database, a dedicated `campusride_demo_...` database, a college code beginning `FICTIONAL`, and exclusively fictional `.test` college accounts. Set `CAMPUSRIDE_DEMO_EMAIL`, `CAMPUSRIDE_DEMO_LOST_REFERENCE`, `CAMPUSRIDE_DEMO_LOST_STATUS` (`UNDER_REVIEW`, `FOUND`, or `CLOSED`), and `CAMPUSRIDE_DEMO_LOST_KEY`; start the backend with `--campusride.provision-lost-status`. An identical retry with the same key is safe; a new event requires a new key. Events are labeled “Local demonstration” and do not represent authenticated college staff.

This local mechanism must not be used with real student data. Database owners can bypass application-level and trigger protections. Production staff access, retention, moderation, and secure handling require separate design and approval.

### Phase 2.13: student profile and settings

The Profile page displays read-only information from the authenticated college-controlled account. Ask the college office to correct official details; approval for student access does not imply a bus assignment. Settings provides the existing sign-out and password recovery flows. Recovery in local development uses the guarded local outbox and is not production email delivery.

The optional “Reduce interface animations” preference is saved only in the current browser on this device. It contains no account or student information. When browser storage is blocked, the selection applies until reload. The operating system's reduced-motion preference is always respected.

### Phase 2.15: fictional local staff authorization

A separate college-scoped Transport Admin account can access a minimal staff landing page. Administrative transport features are not available. Staff setup, local safeguards, and limitations are described in [Phase 2.15 local staff access](docs/phase-2.15-local-staff.md).

### Phase 2.16: fictional local fleet management

An authorized fictional Transport Admin can view and register college fleet records, record current availability changes, and inspect attributable event history. Fleet codes are internal identifiers, not legal registration information. See [Phase 2.16 local fleet notes](docs/phase-2.16-local-fleet.md) for safeguards and limitations.

### Phase 2.17: fictional local route management

An authorized fictional Transport Admin can inspect college routes and create a new direction-specific route with ordered college stops. Creation does not assign students or publish schedules. See [Phase 2.17 local route notes](docs/phase-2.17-local-routes.md).

College Transport Admin assignment management and its local safety limitations are described in [Phase 2.18 local assignments](docs/phase-2.18-local-assignments.md).

Phase 2.19 role separation, guarded setup, assignment lifecycle and verification: [local assignment lifecycle](docs/phase-2.19-local-assignment-lifecycle.md). Use this setup in place of older owner-datasource examples.

Phase 2.20: see [local planned schedule administration](docs/phase-2.20-local-planned-schedules.md) for guarded schedule-writer setup before V20, publication rules and verification.

## Planned schedule lifecycle

Phase 2.21 adds inclusive current closure, irreversible future withdrawal and atomic current supersession with a reviewed saved draft. Published history and SPECIAL parent eligibility are preserved; student base schedules exclude withdrawn plans. See [local lifecycle setup and rules](docs/phase-2.21-local-planned-schedule-lifecycle.md) and [actual verification results](docs/phase-2.21-verification.md). Apply forward-only Flyway V21 with the existing non-superuser migration identity; ordinary requests continue using the restricted runtime identity.
