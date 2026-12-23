# Windows 11 development

Install PowerShell 7, Java 21, Node.js 24 or later with npm, PostgreSQL 18 with `btree_gist`, and Chrome. Put Java and Node.js on PATH or set `JAVA_HOME` for Java. Run the following from the repository root in PowerShell. Ports 8080 and 5173 must be free.

```powershell
pwsh -NoProfile -File scripts/setup.ps1 -CreateDatabase
pwsh -NoProfile -File scripts/start.ps1
pwsh -NoProfile -File scripts/health-check.ps1
pwsh -NoProfile -File scripts/stop.ps1
```

`-CreateDatabase` asks the local PostgreSQL operator to create a fresh `campusride_demo_local` database and install its restricted roles. It fails if the named database already exists. Omit the switch on later runs. Use `-Port`, `-Database`, and on setup `-PostgresBin` or `-Operator` to select a different local installation. PostgreSQL role passwords are set interactively only when unset. The application prompts for the runtime and migration passwords separately. Run the scripts in a child PowerShell as shown so their environment exists only for that invocation and its child services. `.env.example` lists settings for manual configuration.

Setup installs npm dependencies, builds the Spring Boot JAR, then starts it long enough for Flyway and the health check. Startup checks the backend and the Vite API proxy before opening Chrome. `-NoBrowser` is available for terminal-only checks. Logs are under `work/windows`. Outbox messages live in a private, database-specific directory under LocalAppData and contain single-use activation or recovery links. Use an owner-only ACL on filesystems that support Windows access control. An existing directory with additional entries or a linked path is rejected.

The database starts empty. For a fictional student or staff account, see [local student provisioning](phase-2.3-local-development.md) and [local staff provisioning](phase-2.15-local-staff.md). Follow the current [restricted bootstrap and trusted provisioning notes](phase-2.19-local-assignment-lifecycle.md) for the migrator-only provisioning mode. Use only fictional `.test` identities.

For the automated backend suite, use a fresh PostgreSQL cluster on a separate loopback port. The verification script provisions its own restricted identities, applies V1–V22 through Spring Boot, and stops its temporary PostgreSQL server on exit. It grants and revokes the documented fixture-only `deadlock_timeout` permission inside the isolated cluster.

```powershell
pwsh -NoProfile -File scripts/verify-postgres.ps1 -PostgresBin "C:\Program Files\PostgreSQL\18\bin"
```

`-WindowsSmoke` also exercises setup, startup, the Playwright portal smoke test in Chrome, health, and stop. Alternatively, run `scripts/test.ps1` with preconfigured `campusride_demo_223_b_fresh` and `campusride_demo_223_b_upgrade` databases on an isolated cluster. See the [test fixture privilege instructions](phase-2.19-local-assignment-lifecycle.md) for that approach. From `apps/student-web`, `npm ci`, `npm run lint`, `npm run build`, and `npm test` verify the frontend. Run `npm run test:e2e` while the local stack is healthy to verify the portal in Chrome.

If startup fails, check the backend logs for Flyway, database identity, and outbox errors. Validate the operator bootstrap before attempting to fix a failed migration. For a custom PostgreSQL install, pass its `bin` path to setup. Java and Node versions can be checked with `java --version` and `node --version`.

Outbox paths must use their physical location, without a symlink or junction in the path. The hosted test runner resolves JUnit's temporary parent for its private fixture. The application still rejects configured paths that traverse a link or otherwise differ from their canonical location.

The Vercel project root is `apps/student-web`. This branch's `vercel.json` builds the ordinary portal only when both Vercel environment indicators say Preview. The repository config supersedes the old dashboard command that called `npm run build:beta`, which belonged to a separate fixture branch.

Keep Vercel Authentication enabled for the Preview and use an isolated, authorized CampusRide staging gateway. Set `CR_STAGING_API_ORIGIN` to the HTTPS Railway staging origin and `CR_STAGING_PROXY_KEY` to the gateway key in Vercel's Preview environment only. These are server-side variables. The proxy rejects requests if staging is not configured, preserves CSRF and session handling, and disables activation and recovery in Preview. Run `npm run test:preview` from `apps/student-web` for the proxy tests. The Windows startup scripts and loopback-only Java profile are for local use.

For a failed deployment, inspect the exact commit's Build Logs from an authorized Vercel account or run `vercel inspect <deployment-url> --logs`. Redact secret values before sharing logs.

Before upgrading an existing development database, take an authorized PostgreSQL logical backup with `pg_dump --format=custom` and keep its access restricted. Document cluster roles and memberships separately. Practice recovery with `pg_restore` into a separate database and check Flyway history and application behavior before considering a restore of the original. Do not run fixture tests or local provisioning against backups of real student data.
