# Phase 2.23 Checkpoint D — personnel and trip operations

Checkpoint D adds college Transport Admin pages to the existing staff shell. It reuses the accepted Checkpoint C REST APIs and V22 writers. These are local fictional development workflows, not deployment, independently verified vehicle movement, professional qualification checks or driver/conductor login accounts.

## Staff routes and decisions

- `/staff/personnel`: bounded status/duty filters and opaque pagination.
- `/staff/personnel/new`: reviewed registration of a stable personnel code, display name and approved duties.
- `/staff/personnel/:personId`: reviewed versioned name/duty/status updates and immutable paginated event history. No code/college editing or deletion.
- `/staff/trips`: state, route, direction and service-date filters with opaque pagination. Ten summaries per page are supplemented with bounded detail reads to show historical bus/route/crew labels without new endpoints.
- `/staff/trips/new`: explicit route/direction and college-local date, authoritative non-reserving occurrence preview, source provenance/fingerprint/version, active bus selection/version and reviewed creation. Changing route/date invalidates the preview.
- `/staff/trips/:tripId`: original source, ordered timed/untimed stops, publication/SPECIAL provenance, immutable service date/timezone, reviewed scheduled versus staff-recorded timestamps, crew, management version and paginated history.

PLANNED records offer reviewed crew allocation, start or cancellation. ACTIVE records offer completion or abortion (early termination). Terminal records cannot reopen. The UI does not shift timetables, backdate decisions, infer missing conductor choices or automatically cancel overdue records. V22 decides transitions, operating windows, source validity, resource reservations and turnaround; browser controls are advisory.

Each command sends the existing exact body, required reason, explicit confirmation, current expected versions and a UUID `Idempotency-Key`, using a freshly obtained CSRF token and the HttpOnly session. START preserves the server-issued source fingerprint. ASSIGNED sends conductor ID/version and JSON null absence reason; NO_CONDUCTOR sends both conductor JSON nulls and an explicit absence reason. Actual timestamps and ownership/session fields are never command inputs. Safe API conflict codes remain distinguishable; raw database errors are not displayed. See [REST contracts](phase-2.23-trip-api.md).

## Authorized session-binding exception

The original frontend-only boundary could not safely resolve an uncertain committed response across automatic revalidation. The prior component-local command disappeared when the staff guard unmounted the page. Name/college/role equality cannot establish continuity across account changes. A separately authorized narrow auth response change resolves this blocker; no operational backend service or database contract changed.

Staff login, `/api/v1/auth/session` for staff, and `/api/v1/staff/me` now include `sessionBinding`: the existing `LocalSessionRegistry` per-session random UUID v4. It remains stable for the same live authenticated session and changes on every new login, even to the same account. Missing, foreign or invalidated registry sessions cannot produce a staff profile. Responses remain `Cache-Control: no-store`. Student profiles are unchanged and do not include this field.

The binding is a correlation value, not a bearer credential. It is never submitted as command ownership, authorization or CSRF, and is not a cookie, URL parameter or persisted browser value. Cookies, current server authorization/session-version checks and CSRF remain mandatory. Registry generation, timeout, Digital Pass, role and cookie policies are unchanged.

One in-memory command vault survives protected component remounts within the SPA. It freezes the original domain/action/target path, serialized JSON (including array order/nulls), UUID key, review title and description under the authenticated binding. Only one unresolved command can be offered at a time. Navigation and new decisions are blocked while it is pending; sign-out remains available. A review dialog shows the immutable original details and an explicit identical-request retry, including when refreshed lifecycle state no longer offers the original action.

Revalidation hides protected content and quarantines the vault. A matching validated binding restores the command; a different binding, anonymous/unauthorized/revoked session, staff/student switch or explicit logout clears it. A temporary authentication network error retains inaccessible quarantined memory until continuity is proven. Missing/malformed staff bindings fail closed and clear it. Generation/attempt tickets plus abort signals reject late auth/mutation results. Focus and visibility never automatically POST a pending command. Replay success refreshes current detail/history rather than displaying its historical receipt as current state.

There is no localStorage, sessionStorage, IndexedDB, service-worker or server-side pending-command persistence. Full page reload/closing the browser loses this memory; the unload warning is advisory. No cross-session recovery or distributed-session support is claimed.

## Verification

Current results, real versus intercepted browser coverage, database safety and limitations are recorded in the [Checkpoint D verification section](phase-2.23-verification.md#checkpoint-d--staff-ui-and-session-binding-unblock).

Staff Trip Operations UI completes Checkpoint D only. Checkpoint E, GPS/ETA, boarding, attendance, passenger manifests, notifications, automatic dispatch, operational deployment and Phase 2.24 are not implemented.

## Changed-file inventory

Production backend (session-profile contract only):

- `backend/src/main/java/com/campusride/identity/AuthController.java`
- `backend/src/main/java/com/campusride/staff/StaffAuthController.java`

Adjacent backend tests:

- `backend/src/test/java/com/campusride/staff/StaffIdentityIntegrationTest.java`
- `backend/src/test/java/com/campusride/staff/StaffSessionProfileTest.java`

Frontend production:

- `apps/student-web/src/app/lazyPages.ts`
- `apps/student-web/src/app/router.tsx`
- `apps/student-web/src/features/auth/AuthProvider.tsx`
- `apps/student-web/src/features/auth/authApi.ts`
- `apps/student-web/src/features/auth/staffCommands.ts`
- `apps/student-web/src/features/staff-trips/PersonnelPages.tsx`
- `apps/student-web/src/features/staff-trips/TripPages.tsx`
- `apps/student-web/src/features/staff-trips/TripReviewGuard.tsx`
- `apps/student-web/src/features/staff-trips/TripShared.tsx`
- `apps/student-web/src/features/staff-trips/tripApi.ts`
- `apps/student-web/src/layouts/StaffHeader.tsx`
- `apps/student-web/src/layouts/StaffNavigation.tsx`

Frontend tests (existing workflow fixture changes only add the required fictional binding; auth/trip tests add behavior coverage):

- `apps/student-web/src/app/RouteChunk.test.tsx`
- `apps/student-web/src/features/auth/AuthProvider.race.test.tsx`
- `apps/student-web/src/features/auth/staffCommands.test.ts`
- `apps/student-web/src/features/fleet/FleetPages.test.tsx`
- `apps/student-web/src/features/staff-assignments/AssignmentLifecyclePanel.test.tsx`
- `apps/student-web/src/features/staff-assignments/AssignmentPages.test.tsx`
- `apps/student-web/src/features/staff-routes/RoutePages.test.tsx`
- `apps/student-web/src/features/staff-schedules/ScheduleLifecyclePanel.test.tsx`
- `apps/student-web/src/features/staff-schedules/SchedulePages.test.tsx`
- `apps/student-web/src/features/staff-trips/TripPages.test.tsx`
- `apps/student-web/src/features/staff/StaffOverviewPage.test.tsx`
- `apps/student-web/src/layouts/StaffLayout.test.tsx`

Documentation:

- `docs/phase-2.23-staff-trip-ui.md`
- `docs/phase-2.23-verification.md`
