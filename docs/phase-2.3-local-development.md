# Phase 2.3 local development

This identity implementation is **local development only**. It requires the `local` profile by itself, a loopback server address, a loopback PostgreSQL connection, and a private local outbox. It is not a production deployment configuration. No public provisioning endpoint or production mail service is provided.

## Prerequisites and database

Install Java 21, Node 24/npm, and PostgreSQL independently. Create a new, empty PostgreSQL database named `campusride_demo_...` and a dedicated database user through your local PostgreSQL administrator. Do not point these commands at a database containing other applications or real data. The backend applies versioned Flyway migrations on startup; Hibernate does not create or update tables. Use a **separate empty database** for tests: the tests insert fictional records and do not delete the test database.

Set the following environment variables in the backend terminal (values are environment-specific; do not commit them):

```sh
export SPRING_PROFILES_ACTIVE=local
export CAMPUSRIDE_DB_URL='jdbc:postgresql://127.0.0.1:5432/YOUR_EMPTY_DATABASE'
export CAMPUSRIDE_DB_USER='YOUR_LOCAL_DATABASE_USER'
# Enter your local database password without putting it in shell history:
read -r -s CAMPUSRIDE_DB_PASSWORD; export CAMPUSRIDE_DB_PASSWORD
export CAMPUSRIDE_COOKIE_SECURE=false
export CAMPUSRIDE_OUTBOX_DIR='/absolute/path/to/private/campusride-outbox'
# Optional; must be the exact loopback origin used by your frontend (default shown):
export CAMPUSRIDE_FRONTEND_ORIGIN='http://localhost:5173'
```

The outbox must be owned by the current user, not be a symbolic link, and have directory mode `0700`; files are created with mode `0600`. Create its parent directory if necessary. Keep it outside the project and do not share or commit it. It contains live, single-use activation and reset links. Delete generated messages through your normal local file management when no longer needed. The local server is bound to `127.0.0.1`; access it only from the same machine.

Start the backend from `backend`:

```sh
./mvnw spring-boot:run
```

On Windows, use the [PowerShell setup and verification guide](windows-development.md). The outbox verifies an owner-only Windows ACL before writing any credential. Run the frontend from `apps/student-web` with `npm ci` followed by `npm run dev`. The Vite proxy sends `/api` to the local backend. Open the address Vite prints. `CAMPUSRIDE_COOKIE_SECURE=false` is only for local HTTP; HTTPS requires Secure cookies.

## Provision a fictional student

Provisioning is a local-profile startup action, not an HTTP endpoint. First start the backend without any provisioning flag to migrate the dedicated fictional database, then stop that backend. Provisioning refuses a database with pending migrations before writing anything. Set these variables using fictional values: `CAMPUSRIDE_DEMO_EMAIL` (must end in `.test`), `CAMPUSRIDE_DEMO_COLLEGE_CODE` (must start with `FICTIONAL`), `CAMPUSRIDE_DEMO_COLLEGE_NAME`, `CAMPUSRIDE_DEMO_NAME`, and `CAMPUSRIDE_DEMO_STUDENT_NUMBER`. Do not use real student data. Then, from `backend`:

```sh
./mvnw spring-boot:run -Dspring-boot.run.arguments=--campusride.provision
```

The command starts the server and provisions once. Open the activation link in the private outbox, set a password of 12–1024 characters, and sign in. Stop the server and subsequently start it **without** the provisioning argument; repeating the provisioning command with the same email fails its uniqueness constraint. Existing fictional college codes are reused only when all college accounts use `.test` emails; student numbers are unique within a college.

A recovery request writes another link to the local outbox. Responses are generic. Links are valid for 24 hours for activation and 30 minutes for reset, are single-use, and must be treated as secrets. The frontend removes the token query string from the current address after loading the form; treat browser history, logs, and outbox files as sensitive regardless.

## Tests

Point the same environment variables at a separate empty local test database and private test outbox. From `backend`, run `./mvnw test`; tests insert fictional records and require PostgreSQL. From `apps/student-web`, run `npm run test`, `npm run typecheck`, `npm run lint`, and `npm run build`.

## Security boundaries and limitations

- Session cookies are HTTP-only and SameSite=Lax; local HTTP disables Secure explicitly. The inactivity timeout is 30 minutes. Sessions and the session registry are in memory and do not survive restart or work across backend instances.
- Every authenticated request checks the account, college, role, eligibility and session version in PostgreSQL. Password reset invalidates locally registered sessions after commit and increments the session version. Database triggers increment versions when college/account access, role grants, or profile eligibility changes; a revoked session is rejected on its next request.
- Login, activation, reset, and recovery are limited to five POST attempts per IP and endpoint per 60-second fixed window, up to 10,000 tracked keys. This local, in-memory limiter resets on restart, is not distributed, and uses the connection address rather than trusting forwarded headers. It is insufficient as a multi-instance production abuse defense.
- A protected route rechecks the session on navigation or reload; the current placeholder view is not actively polled for expiry while idle. Future API clients must handle 401 responses.
- Only the `STUDENT` college role is modeled. No platform-level access is created. The current health and system-status endpoints are public locally and require a security review before deployment.
- No production provisioning, delivery provider, multi-instance session store, proxy trust policy, production rate limiting, or complete security review exists. The local outbox refuses nonlocal profiles, non-loopback server binding, and non-loopback PostgreSQL URLs; the application fails closed without it. This does not replace deployment security controls.
