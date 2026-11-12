# Phase 2.3 implementation report

## Scope and dependencies

A local-only PostgreSQL-backed student identity foundation was added. It uses Spring Boot 4.0.9, Spring Security 7.0.8, Spring Data JPA 4.0.8, Hibernate ORM 7.2.25.Final, Flyway 11.14.1 with its PostgreSQL module, and PostgreSQL JDBC 42.7.14. Java 21 and PostgreSQL 18.6 were used for verification. Spring's JDBC support is used alongside Spring Data JPA for atomic token updates and provisioning. Hibernate DDL is disabled; Flyway owns schema changes. No frontend dependencies were added.

## Files created

```text
backend/src/main/java/com/campusride/identity/
  AuthController.java
  IdentityStore.java
  LocalOutbox.java
  LocalProvisioning.java
  LocalSessionRegistry.java
  PrincipalState.java
  RateLimitFilter.java
  SecurityConfig.java
  TokenService.java
  UserEntity.java
  UserRepository.java
backend/src/main/resources/application-local.properties
backend/src/main/resources/db/migration/V1__identity_foundation.sql
backend/src/main/resources/db/migration/V2__invalidate_sessions_on_access_changes.sql
backend/src/main/resources/db/migration/V3__invalidate_sessions_for_profile_and_role_changes.sql
backend/src/test/java/com/campusride/identity/IdentityIntegrationTest.java
apps/student-web/src/features/auth/AuthPages.tsx
apps/student-web/src/features/auth/AuthProvider.tsx
apps/student-web/src/features/auth/ProtectedRoute.tsx
apps/student-web/src/features/auth/authApi.ts
apps/student-web/src/features/auth/authContext.ts
apps/student-web/src/features/auth/auth.test.tsx
docs/phase-2.3-local-development.md
docs/phase-2.3-report.md
```

Modified: `backend/pom.xml`, `backend/src/main/resources/application.properties`, `apps/student-web/src/app/main.tsx`, `apps/student-web/src/app/router.tsx`, `apps/student-web/src/app/router.test.tsx`, `apps/student-web/src/layouts/Header.tsx`, `apps/student-web/README.md`, `backend/README.md`, `docs/development.md`, and `README.md`. No transport-domain implementation was added.

## Database and authentication

V1 creates `colleges`, `users`, `roles`, `user_roles`, `student_profiles`, `account_activation_tokens`, and `password_reset_tokens`; Flyway also owns `flyway_schema_history`. College/user composite foreign keys enforce college-consistent role grants and student profiles; normalized login emails are globally unique and student numbers are college-scoped. V2 and V3 install session-version triggers for access, role, and profile changes. The exact migrations were inspected before execution. They were applied only to newly created isolated local test databases.

A local-profile startup command provisions fictional `.test` accounts, with no public signup or provisioning endpoint. It issues a single-use activation link to a private filesystem outbox. Activation verifies control of the approved email and separately requires approved student eligibility. The account can then sign in, access protected placeholders, sign out, and request a recovery link. Reset/activation credentials are random, stored as SHA-256 hashes, and redeemed under a PostgreSQL row lock. Passwords use Spring Security PBKDF2 and accept 12–1024 characters. Session cookies are HTTP-only, SameSite=Lax, and Secure by default; local HTTP explicitly disables Secure. Sessions expire after 30 minutes of inactivity. CSRF protects state-changing requests. Account, college, role, eligibility and session version are checked on every authenticated request. Password reset invalidates locally registered sessions after commit and advances the session version. Access changes advance the session version through database triggers.

Login, activation, reset and recovery use a single-process limiter: five POST attempts per IP per endpoint per fixed 60-second window. The implementation does not trust forwarded IP headers. This and the in-memory session registry are local/single-instance only. Platform roles and super-admin functionality are not implemented.

## Verification actually performed

- PostgreSQL 18.6: migrations V1–V3 applied to a new empty database, and integration tests used separately created test databases. No pre-existing database was modified.
- Backend: `./mvnw -B -ntp test` passed **7 tests**. They exercise migration/startup, cross-college composite foreign-key rejection, self-only current-session data, password hashing, CSRF, activation and reset, expired activation/reset credentials, concurrent single-use activation and reset redemption, session-ID rotation, logout, invalidation after reset, account suspension, eligibility and role restoration, local outbox restrictions, rate limiting, and status/health endpoints. The tests do not prove isolation for transport domains that are not implemented.
- Frontend: `npm run test` passed **12 tests**; `npm run typecheck`, `npm run lint`, and `npm run build` passed. Tests include login, CSRF header, protected routes, session-ended messaging, generic recovery, and existing navigation/components.
- Browser: confirmed unauthenticated redirect, fictional account login, protected placeholder, sign-out, recovery request and generic confirmation; confirmed the foundation status through the Vite proxy. Activation and reset forms were inspected without completing their password submission in the browser. Activation and reset submission were exercised through HTTP/backend integration tests; the local demonstration account was activated through a local HTTP request. The actual 30-minute wait for idle expiry was not performed.
- An early backend startup emitted Spring Boot’s automatically generated, unused development password; form login and HTTP Basic were disabled, and the auto-configuration was subsequently disabled. No user password was logged. Existing Mockito dynamic-agent warning remains. The previously tracked 10 moderate frontend development-dependency audit findings were not remediated or re-audited in this phase. No complete security or accessibility audit was performed.

## Commands and environment changes

Inspection used `cat`, `ls`, `rg`, `command -v`, `apt-cache policy`, `id`, `printenv` (variable names only), `ldd`, `jar tf`, and version checks. To provide a private test PostgreSQL without Docker or a system install, `apt-get download postgresql-18 postgresql-client-18` and `dpkg-deb -x` extracted packages under the workspace `work/` directory. `initdb`, `pg_ctl`, and `createdb` created and started an isolated test cluster and new test databases; initial starts failed because the default socket path was unavailable or too long, then TCP loopback-only startup succeeded. This disposable test cluster used trust authentication for its localhost-only test session; it is not a recommended developer or production database configuration. The cluster was stopped afterward. No destructive command targeted an existing database.

Implementation used `mkdir`, shell heredocs, and Python file edits. One initial Python edit used an incorrect working-directory path and failed without editing the target file. Maven dependency resolution, compilation, `dependency:tree`, `spring-boot:run`, and `test` were run; the provisioning startup used `-Dspring-boot.run.arguments=--campusride.provision` with fictional values in local environment variables. Frontend commands were `npm run test`, `npm run typecheck`, `npm run lint`, `npm run build`, and `npm run dev -- --host 127.0.0.1`. `curl` checked unauthenticated, CSRF, status, and health behavior. A local Python HTTP client redeemed the fictional activation without printing the token or password. Browser interactions used the in-app browser. During development, an initial frontend test run failed because old route tests lacked an authentication provider; the tests were updated and the final run passed. The backend and frontend servers and isolated PostgreSQL server were stopped after verification. Generated local outbox test messages were removed; no generated links were committed.

## Limitations

This is a local-only identity foundation, not production-ready. Production activation/recovery delivery, production provisioning, distributed sessions and rate limiting, deployment/proxy configuration, and independent security review remain open. The outbox is only supported on a POSIX filesystem and enforces a local-only profile, loopback binding and PostgreSQL URL. Revoked access is rejected on the next request; the frontend checks for expiration on route navigation or reload rather than polling while idle. Full browser submission of the activation and reset forms and a real 30-minute idle-expiry wait remain unverified. Local status and health endpoints are public and require the previously planned pre-deployment review.
