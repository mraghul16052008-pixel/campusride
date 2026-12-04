# CampusRide private Vercel beta

This read-only static frontend uses deterministic fictional fixtures. The Student and Transport Admin demos reuse the student dashboard, My Bus, Transport Schedule, and Transport Admin overview. The landing and both sign-in layouts reuse the redesign. Demo entry uses links and has no credential fields. Demo navigation is a presentation choice. Access to the deployed site relies on Vercel Deployment Protection.

The beta has no Spring Boot or PostgreSQL connection. Its build uses a separate entry and serves fixture responses locally in the browser. The beta transport rejects writes, external origins, authentication endpoints, and unsupported reads. A beta-only Content Security Policy blocks network connections and form submissions. Unimplemented routes show an explicit beta message.

## Local checks

From `apps/student-web` with Node.js 24:

```sh
npm ci
npm run test
npm run typecheck
npm run lint
npm run build
npm run build:beta
```

`npm run build` emits the ordinary app to `dist`. It uses the original main entry and normal auth. `npm run build:beta` emits the static beta to `dist-beta`. To check the beta privately, run `npm run preview -- --mode beta --host 127.0.0.1` from the app root. Keep the preview on loopback. Verify direct navigation and reloads at `/dashboard`, `/my-bus`, `/schedule`, and `/staff`, along with both demo sign-ins and an unsupported route.

## Protected Preview handoff

1. Complete independent review of the exact candidate commit on `codex/campusride-white-redesign`. Confirm the worktree is clean and the reviewed commit contains the whole candidate. When an authorized operator pushes the branch, compare its remote tip with that exact commit before proceeding.
2. Use a dedicated private Vercel beta project. Set the root directory to `apps/student-web`, Node.js to 24, framework to Vite, build command to `npm run build:beta`, and output directory to `dist-beta`. Leave environment variables and secrets empty. Use a project without Git auto-deploys. For a manual Preview, leave the project disconnected from Git and deploy from the verified local checkout. If the project is already connected, verify project-level automation is disabled for every branch, including `main`, before pushing or deploying. The candidate config also disables Git auto-deploys.
3. Enable **Standard Protection** for Preview in Deployment Protection before deploying. Verify reviewer access and protection settings. If the project cannot provide protected Preview access within the existing plan, stop. Keep production and public domains unused.
4. Deploy only the verified candidate to a **Preview** target using the authenticated Vercel workflow. For CLI deployment, confirm the linked beta project, then use `vercel deploy` from the repository root with Preview as the target. Do not use `--prod`, production aliases, or shareable bypass links. Verify that an unauthenticated visitor sees the protection gate before sharing the Preview with authorized reviewers.
5. Within the protected Preview, exercise the two demo entry paths, switch roles, reload deep links, and verify that unsupported routes show the beta message. The filesystem route serves built assets first. The SPA fallback serves deep links, and the API path returns 404.

This source handoff authorizes no deploy, account creation, environment permission change, or GitHub write. Nami coordinates those actions after review.
