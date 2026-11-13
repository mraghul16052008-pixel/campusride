> For the current transport foundation and local setup, see [Phase 2.4 local development](docs/phase-2.4-local-development.md). The foundation instructions below are historical.

> Phase 2.3 changes the prerequisites and startup process. Follow the [current local identity setup](docs/phase-2.3-local-development.md); the Phase 2.1 instructions below are historical and do not start the current backend by themselves.

# CampusRide — local development

A minimal local foundation for the future college transportation student website. It contains a React starter page and Spring Boot service. It does not implement authentication, tenant isolation, a database, student accounts, transport services, or production deployment.

## Prerequisites

- Java 21 JDK (`java -version`).
- Node.js 24 and npm (verified with Node 24.20.0 and npm 12.2.0).
- Internet access for first-time dependency and Maven Wrapper downloads.

No separate Maven or PostgreSQL installation is required. The Maven Wrapper uses Maven 3.9.16. The frontend lockfile records exact installed npm versions; Spring Boot 4.0.9 manages backend dependency versions through its parent POM.

## Run locally

In one terminal:

```sh
cd backend
./mvnw spring-boot:run
```

On Windows use `mvnw.cmd spring-boot:run`. The backend listens on http://localhost:8080. The non-sensitive status endpoint is http://localhost:8080/api/v1/system/status and the basic health endpoint is http://localhost:8080/actuator/health.

In another terminal:

```sh
cd apps/student-web
npm ci
npm run dev
```

Open the local address printed by Vite (normally http://localhost:5173). The starter page displays whether it can reach the backend. Vite proxies `/api` requests to `localhost:8080` during development. The proxy is development-only; a production integration has not been configured. If the backend is down, the page reports it as unavailable. Refresh after restarting the backend.

## Verify

From `apps/student-web`:

```sh
npm run test
npm run typecheck
npm run lint
npm run build
```

From `backend`:

```sh
./mvnw test
```

The health endpoint reports application health only; it does not check a database. The status and health endpoints are intentionally unauthenticated for this local foundation and must be reviewed before any deployment. The starter page loads Inter from Google Fonts with a system-font fallback; it works without a network connection but falls back to the local font.

See [development notes](docs/development.md) for structure and dependency details.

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
