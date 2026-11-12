# Student website

See the [root README](../../README.md) and [local transport setup](../../docs/phase-2.4-local-development.md) for prerequisites, fictional account provisioning, startup, and the development proxy.

The authenticated dashboard shows the student's profile name, college, and official morning and evening assignment summaries, using the existing student read APIs. My Bus shows the full assigned route. Both are read-only. The Profile link and other future services lead to labeled placeholders. No operational schedules, trips, tracking, or arrival predictions are provided.

Dashboard and My Bus data remain in memory only. Requests are cancelled or ignored when a student session changes; an authorization failure hides the dashboard's student data and refreshes the session. As in the existing application, session expiry or revocation while a page is idle is detected on the next server request or protected navigation, not instantly.

Run `npm test`, `npm run typecheck`, `npm run lint`, and `npm run build` from this directory. The mobile navigation and dialogs support keyboard dismissal and focus restoration.

## Planned schedules (Phase 2.6)

Route & Stops shows the signed-in student's assigned route and ordered stops. Transport Schedule shows college-provided planned times and date-specific closures or exceptions for the college-local current date. A planned schedule does not confirm an operating trip. See the [local schedule setup](../../docs/phase-2.6-local-development.md).

## Digital bus pass (Phase 2.7)

Eligible students can view a short-lived QR rendered locally. The pass does not confirm boarding or bus operation, and no scanner or offline verification exists. See the [local pass notes](../../docs/phase-2.7-local-development.md).
