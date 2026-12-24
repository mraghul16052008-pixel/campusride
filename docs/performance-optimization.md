# CampusRide performance and verification

## Measurement conditions

The Windows modernization baseline is `ddb3e406`. The approved frontend reference is the ordinary production build of `dbf34d7f`. Both source revisions and the integrated Vite build were served on loopback in Codex Cloud. Lighthouse used headless Google Chrome on Linux and its simulated mobile network and CPU profile. Results describe the local public homepage. The protected Vercel deployment adds network, hosting and authentication behavior that the loopback measurements do not cover. Interaction to Next Paint is a field metric and remains unmeasured.

## Frontend changes

- The main landing page keeps its original inline map art and lazy Three.js scene. Scroll handling reads geometry before applying transforms and CSS variables, and the 3D renderer stops scheduling frames while offscreen or while the document is hidden. The poster remains visible when WebGL is unavailable or reduced motion is active.
- The hero and next-ride images are the original WebP payloads extracted byte-for-byte from their base64 SVG wrappers. The hero reserves its intrinsic dimensions and is loaded with high fetch priority. The below-fold dashboard illustration stays lazy.
- Student and Admin feature routes retain baseline code splitting. The optional 3D chunk is separate from the entry. The verified commit retains the original artwork, including files exclusive to the earlier fixture entry.
- Preview responses use a same-origin CSP with a hash for the theme bootstrap, a no-referrer policy and noindex. Fingerprinted asset URLs have one-year immutable cache headers. The static public metadata adds a description, branded favicon and Open Graph text. Configure an approved canonical production hostname, sitemap and sharing image before public rollout.

## Measured homepage results

| Metric | Approved source build | Integrated build |
| --- | ---: | ---: |
| Lighthouse Performance | 71 | 75 |
| Accessibility | 96 | 96 |
| Best Practices | 96 | 96 |
| SEO | 83 | 100 |
| Largest Contentful Paint | 2.30 s | 2.23 s |
| Cumulative Layout Shift | 0.00 | 0.00 |
| Total Blocking Time | 1,654 ms | 1,210 ms |

These are single-run Lighthouse 13.9.1 observations on headless Chrome 159 with 150 ms simulated RTT, about 1.6 Mbps throughput and 4× simulated CPU slowdown. Lighthouse reported different host benchmark indices (950 and 1426.5), so the timings are directional. LCP and CLS met their targets in this sample. The Performance score remained below 90. The SEO score applies to the loopback public build. Vercel deliberately sends noindex.

| Build asset, minified raw kB | Windows baseline | Approved source build | Integrated build |
| --- | ---: | ---: | ---: |
| Entry JavaScript | 411.07 | 474.06 | 472.34 |
| Entry CSS | 29.46 | 102.36 | 102.31 |
| Deferred shuttle scene | — | 596.27 | 596.36 |
| Two recovered image payloads | — | 54.73 | 40.80 |

The integrated entry JavaScript is 145.41 kB gzip, the entry CSS is 21.77 kB gzip and the optional shuttle scene is 151.86 kB gzip as reported by Vite. The recovered design adds code, styles and artwork compared with the simpler Windows baseline.

## Backend and database

The production Java sources, SQL migrations, runtime roles and native Windows scripts are carried forward from PR #16. The identity integration fixture isolates its real per-address rate limiter from other Spring test classes. The initial suite hit a shared login quota. Production rate limiting is kept in force. The dependency audit found two critical matches on the baseline classpath. The integration moves Spring Boot to 4.0.10 and aligns the embedded Tomcat modules at 11.0.29, the respective patched releases. [Spring Boot advisory](https://github.com/advisories/GHSA-qrf8-rpgm-gx6r) · [Tomcat advisory](https://github.com/advisories/GHSA-hjgg-fgrg-v37h)

Fresh and populated-upgrade verification use an isolated PostgreSQL 18.7 cluster. The existing Flyway test applies V1–V22 to a fresh fixture, seeds a separate V21 fixture, upgrades it to V22 and validates both. Chrome smoke runs connect to a separate fresh local app and database. A 30-request loopback sample per endpoint, after five warm-up requests, measured median / p95 responses of 3.73 / 27.03 ms for health and 3.04 / 8.71 ms for unauthenticated session rejection. These paths do not characterize authenticated transport queries. No backend performance changes were justified by this sample. Representative tenant query plans, sustained load, production delivery and real-user Core Web Vitals remain release validation work.

## Automated verification

The Windows frontend baseline passed 228 tests. The integration passed 258 Vitest tests, four preview configuration and proxy checks, TypeScript, ESLint, the protected preview build and two Playwright Google Chrome checks against the local API. Chrome visited 72 route and viewport combinations with zero horizontal overflow. Axe found zero issues for the tested rules on the eight public routes at 390px and 1440px and in three open role dialogs. npm reported zero advisories for the installed frontend dependency tree at audit time.

The original local backend run completed 223 tests with one shared rate-limit fixture failure. After isolating the test context, Linux CI passed the complete backend job and the local identity and Flyway rerun passed all seven targeted tests. The Windows workflow also runs the existing native setup and Chrome smoke option on this branch. See the [PR checks](https://github.com/mraghul16052008-pixel/campusride/pull/17/checks) for the current head.

## Remaining release checks

- Review the deployed preview with Vercel Authentication and verify the staging gateway on the exact deployment. Cloud could verify GitHub's Vercel Ready status and local header behavior.
- Run device checks on native iOS and Android and complete manual assistive technology review. Browser viewport and automated WCAG checks report the exercised layouts and rules.
- Confirm the deployed staging backend uses the patched dependencies and complete service-level security and privacy review on its final hosting configuration. Local PostgreSQL and the Windows backend stay loopback-only.

## Follow-up authenticated layout splitting

Student and staff layouts now load only after their guarded routes are selected. The initial JavaScript entry fell from 472.33 kB to 324.24 kB minified, and from 145.41 kB to 98.67 kB gzip. The existing route error boundary covers layout chunk failures.

A follow-up Lighthouse 13.9.1 mobile simulation on loopback measured Performance 94, Accessibility 96, Best Practices 96, SEO 100, LCP 1.92 seconds, total blocking time 289 ms, and CLS 0. The host benchmark index was 1630.5, compared with 1426.5 for the previous integration measurement. A concurrent test run measured Performance 69 and is retained as evidence of environment variability. These laboratory samples do not establish real-user performance.

The Cloud proxy returned HTTP 403 CONNECT for the Vercel branch preview. The deployed gateway and protected pages require verification from a network and Vercel session with access.

## Shuttle recovery and rendering cost

The canvas now becomes visible after a successful render. It pauses while offscreen, while the tab is hidden, or during WebGL context loss. On restoration, it redraws from the latest scroll position. The image remains visible during startup and recovery. The scroll route and access controls also work without WebGL.

Opaque coach parts with the same material share geometry batches. The coach uses a deferred, prefiltered copy of its existing studio reflections so the browser can upload the texture directly. This avoids generating the same reflection map on every mount, a significant bottleneck in software WebGL. The copy uses 64-pixel cube faces and retains all six roughness levels. If the baked data cannot load, the scene can generate the original reflections. This asset and the Three.js chunk remain separate from the initial route bundle.

To regenerate the lighting from the source in `coachStudio.ts`, run `node scripts/bake-coach-lighting.mjs` from `apps/student-web` after `npm ci`, using Chrome. Set `CAMPUSRIDE_CHROME_PATH` if the browser is installed at a custom path.
