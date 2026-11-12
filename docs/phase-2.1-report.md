# Phase 2.1 implementation report

## Versions verified

Java 21.0.12.1; Node 24.20.0; npm 12.2.0; Spring Boot 4.0.9; Maven Wrapper 3.3.4 and Maven 3.9.16. Direct npm dependencies resolved in the lockfile: React and React DOM 19.3.1; Vite 8.3.8; TypeScript 6.0.3; Tailwind CSS and @tailwindcss/vite 4.3.5; @vitejs/plugin-react 6.3.0; Vitest 5.1.0; jsdom 31.0.0; @testing-library/react 16.3.3; @testing-library/jest-dom 7.0.1; ESLint 10.14.0; @eslint/js 10.0.1; typescript-eslint 8.72.2; eslint-plugin-react-hooks 7.1.1; eslint-plugin-react-refresh 0.5.7; @types/node 24.19.2; @types/react and @types/react-dom 19.3.0. The package lock records the full dependency tree; Spring Boot manages backend transitive versions.

## Verification

- Frontend: two Vitest tests passed; typecheck, ESLint and production build passed.
- Backend: one integration test passed, checking both status and health over HTTP on a random port; application started on port 8080.
- Vite started on port 5173. An HTTP request to its `/api/v1/system/status` proxy returned `{"service":"CampusRide","status":"UP"}` from the backend; direct health returned `UP`. The frontend's connected and unavailable states were tested with mocked fetch. No interactive browser test was performed.
- `npm audit --omit=dev` reported zero vulnerabilities. Full `npm audit` reported 10 moderate findings in the development-only ESLint/typescript-eslint dependency chain involving minimatch; no forced or breaking audit fix was applied. The backend test emitted a Mockito dynamic-agent warning on Java 21.

## Commands and operations

Read-only environment checks: `node --version`, `npm --version`, `java -version`, `mvn -version`, `ls`, `rg`, `ps`, `tail`, and `cat`.

Project setup: `npm create vite@latest outputs/campusride/apps/student-web -- --template react-ts --no-interactive`; `npm install`; `npm install -D tailwindcss @tailwindcss/vite vitest jsdom @testing-library/react @testing-library/jest-dom`; `mvn -N wrapper:wrapper -Dmaven=3.9.16`; `npm install -D typescript@~6.0.0 eslint @eslint/js typescript-eslint eslint-plugin-react-hooks eslint-plugin-react-refresh`; and `npm uninstall oxlint`. An earlier attempt to install ESLint without changing TypeScript failed with a peer-dependency conflict; the compatible TypeScript 6 installation succeeded. Directories and project files were created and edited using `mkdir`, Python, and shell heredocs; unused newly generated scaffold assets were removed with Python. A proposed `rm -f` cleanup command was rejected by the command runner and did not execute.

Verification and runtime: `./mvnw -B -ntp test`; `npm run test`; `npm run typecheck`; `npm run lint`; `npm run build`; `npm audit --omit=dev`; `npm audit`; `npm ls --depth=0`; `./mvnw -B -ntp spring-boot:run`; `npm run dev -- --host 127.0.0.1`; and `curl -fsS` against the Vite root, Vite-proxied status endpoint, and backend health endpoint. Both running servers were stopped after verification. The `npm install` and Maven commands downloaded dependencies into standard local caches and the project dependency directory.

## Scope and limitations

No Git repository, database, migrations, authentication, student accounts, transportation features, deployment, or infrastructure configuration was created. The status and health endpoints are unauthenticated and intended for local development; they need review before deployment. Inter is loaded from Google Fonts with a system-font fallback. The system status is not a database or full readiness check.
