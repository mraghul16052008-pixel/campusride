# CampusRide frontend recovery

The approved Vercel deployment is [CampusRide Beta](https://campusride-beta-cbb0bdxtz-raghul21.vercel.app/). The project owner supplied its Vercel Source values, `codex/campusride-role-sheet-motion-preview` at `dbf34d7fa0321ebd300d684dbd5c92f7b2eb0738`. GitHub resolved the branch to that SHA and recorded a successful [Vercel deployment status](https://vercel.com/raghul21/campusride-beta/9nLCCFqeU939C2GWywwJ75qAE5De). The Cloud proxy blocked direct access to the approved deployment. Visual verification uses the exact source's ordinary production build, the build mode configured by its committed Vercel file.

The integration is based on `ddb3e4068798a089332dc29e3ea4da3902bed37c` from [Windows modernization PR #16](https://github.com/mraghul16052008-pixel/campusride/pull/16). The original workspace checkout and both source branches were preserved. The change brings across the public landing, navigation, footer, map illustration, shuttle SVG and Three.js scene, role sheets, access screens, support and privacy pages, and recovered student and staff presentation. It retains the native Windows scripts, baseline API proxy, secure outbox, backend, migration history and existing protected routes. The older fixture entry and its intercepted network layer stay out of the integrated app.

Parent and driver pages use the approved role layouts with disabled credential fields and an explicit service status. The Create account screen redeems Student and Admin invites through the real API. It accepts the intentionally loopback-only HTTP URLs issued by the Windows local outbox while running locally. Cross-role and institution work remains in the [roadmap](modernization.md). See the [API compatibility matrix](frontend-api-compatibility.md).

## Start on Windows

Install PowerShell 7, the Java 21 JDK, Node.js 24, PostgreSQL 18 with `btree_gist`, and Google Chrome. Run the following in PowerShell from a checkout of the integration branch. Run setup with `-CreateDatabase` once for a new local database. For an already configured database, omit the switch.

```powershell
Set-Location C:\Projects\campusride
pwsh -NoProfile -File scripts/setup.ps1 -CreateDatabase
pwsh -NoProfile -File scripts/start.ps1
pwsh -NoProfile -File scripts/health-check.ps1
```

`start.ps1` opens Chrome after health checks. Use `pwsh -NoProfile -File scripts/stop.ps1` to stop the stack. Use `pwsh -NoProfile -File scripts/verify-postgres.ps1 -PostgresBin "C:\Program Files\PostgreSQL\18\bin" -WindowsSmoke` for isolated database and browser verification. See the [Windows guide](windows-development.md) for existing database, backup and outbox procedures.

## Visual verification

| Surface | Approved source build | Integrated build |
| --- | --- | --- |
| Mobile landing | [390px screenshot](frontend-recovery-images/approved-home-390.png) | [390px screenshot](frontend-recovery-images/integrated-home-390.png) |
| Mobile role chooser | [390px screenshot](frontend-recovery-images/approved-role-chooser-390.png) | [390px screenshot](frontend-recovery-images/integrated-role-chooser-390.png) |
| Desktop landing | [1440px screenshot](frontend-recovery-images/approved-home-1440.png) | [1440px screenshot](frontend-recovery-images/integrated-home-1440.png) |

Chrome checked eight public routes at nine widths from 320px to 1920px, with zero horizontal overflow. Student and Admin sign-in, Student Create account, support and privacy screenshots matched pixel-for-pixel at 390px and 1440px under reduced motion. The hero now uses its intrinsic-size image and the same WebP pixels directly. Parent and Driver pages explicitly show that credential submission is unavailable. Keyboard focus returns to the chooser trigger after Escape. The sign-in and account role sheets expose their visible labels to assistive technology.

The [draft integration PR](https://github.com/mraghul16052008-pixel/campusride/pull/17) targets the Windows modernization branch. GitHub's Vercel integration publishes a [branch preview](https://campusride-beta-git-codex-frontend-recovery-int-ed14fa-raghul21.vercel.app) for it. Opening it and verifying its live staging gateway require access to the protected Vercel deployment.

## Motion inventory and recovery

The comparison used the exact approved source, `dbf34d7f`, and the integration baseline, `a3174ff`. Both implement the same scroll-driven coach, route and camera orbit, pickup/route/campus phases, chapter reveals, role-card transitions, sign-in chooser, account role sheet, and access-page entry and exit motion. The small-screen header uses its Sign in button and compact navigation. The source has no separate animated hamburger menu or clickable stops in the shuttle canvas. The route atlas and phase label illustrate planned travel. Loading and form feedback come from the existing portal components.

The integration baseline could fade out the poster before the first WebGL frame. Context loss also permanently disabled the scene for the current visit. The poster now stays visible until a frame renders, returns during context loss, and gives way to the same canvas after WebGL restores and draws the current scroll position. The visible route chapters and sign-in controls remain available with the poster. The browser motion preference and CampusRide's **Reduce interface animations** preference both retain the static poster and the “Pickup to campus” label. The sign-in chooser now eases hover feedback and gives immediate pressed feedback.

The manifest and lockfile agree on Three.js r187, whose package exports resolve `three/addons/geometries/RoundedBoxGeometry.js` after a clean install. The previous Windows resolution error requires local confirmation. The [Windows guide](windows-development.md) covers reinstalling a locked dependency tree, verifying the import, and checking the settings that affect motion.
