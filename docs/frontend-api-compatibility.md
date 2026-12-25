# Frontend API compatibility

The React client uses same-origin `/api/v1` requests. Vite proxies them to loopback for native development. Protected Vercel Preview builds proxy through an authorized HTTPS staging gateway. Student and Admin use the baseline session cookie and CSRF endpoint. The server remains responsible for role and college authorization.

| Recovered surface | Windows baseline API | Behavior |
| --- | --- | --- |
| Student sign-in, activation and recovery | `POST /auth/login`, `/auth/activate`, `/auth/forgot-password`, `/auth/reset-password` | Original requests and error handling. Create account redeems a college-issued invite. Local outbox links and raw invite codes are accepted. |
| Admin sign-in, activation and recovery | `POST /staff/auth/login`, `/staff/auth/activate`, `/staff/auth/forgot-password`, `/staff/auth/reset-password` | Uses the transport-admin role. Preview blocks activation and recovery through the staging proxy. |
| Session, logout and CSRF | `GET /auth/session`, `GET /auth/csrf`, `POST /auth/logout` | Retains the Windows baseline session provider, cross-tab revalidation and staff session-bound mutation safeguards. |
| Parent and driver sign-in, invitation and account | No matching endpoints on the Windows baseline | Recovered pages show unavailable states and disable credential submission. Personnel records do not create driver accounts. |
| Institution management and membership | Existing college scope in student/staff services. No public registration or institution-management API | Deferred until roles, invitation and suspension lifecycle, institution permissions and isolation are implemented and verified. |
| Student profile, vehicle assignment, route and stops | `GET /students/me`, `/students/me/assignments`, `/students/me/route?direction=…` | Dashboard and journey presentation consume real assignment data. |
| Planned schedules | `GET /students/me/schedules`, `/staff/schedules` and schedule lifecycle endpoints | Uses published planned schedules. Vehicle motion on the landing page is illustrative. |
| Digital bus pass | `GET /students/me/pass`, `POST /students/me/pass/credentials` | Preserves time-limited pass credentials and server authority. |
| Notifications and fees | `GET /students/me/notifications`, `POST /students/me/notifications/{id}/read`, `GET /students/me/fee-status` | Reads and acknowledges existing notices. Fee status is read-only. |
| Complaints, feedback and lost reports | `GET` and `POST /students/me/{complaints,feedback,lost-reports}` and existing detail endpoints | Existing forms, validation and history remain available. |
| Staff fleet, routes, assignments, schedules, personnel and trips | `/staff/{fleet/buses,routes,assignments,schedules,personnel,trips}` | Keeps baseline route guards, cursor pagination and reviewed commands. Trip and personnel mutations retain session binding and idempotency. |
| GPS, live ETA, attendance and emergency workflows | No authorized production service in this baseline | Distinguish planned schedule information and illustrative map content. See the [modernization roadmap](modernization.md). |
| Support and privacy | Static information | Support directs users to their college. The recovered privacy page describes the preview and requires an approved live-deployment policy before public rollout. |

API paths in the table are relative to `/api/v1`.
