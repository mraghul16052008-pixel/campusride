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
