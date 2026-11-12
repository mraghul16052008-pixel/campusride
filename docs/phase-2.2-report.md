# Phase 2.2 implementation report

## Scope

Added an Apple-inspired design token layer and reusable Button, Input, Card, Badge, Alert, Dialog, Skeleton and EmptyState components. The foundation page contains the component showcase and existing backend status. The student shell provides 14 clearly labeled student placeholders, four account-access placeholders, and a not-found route. Desktop navigation is expanded, tablet navigation is compact, and mobile uses a modal drawer. There are no operational student, authentication, or transport features.

## Dependencies

Added React Router DOM 7.18.5 for routes; Radix UI React Dialog 1.3.1 for accessible modal behavior; Lucide React 1.72.0 for navigation and interface icons; and Testing Library user-event 14.6.9 for interaction tests. Exact transitive versions are recorded in the npm lockfile. The existing full npm audit reported 10 moderate development dependency findings when installing packages; those findings were previously tracked and were not remediated in this phase.

## Verification

- `npm run test`: 4 test files and 8 tests passed, including every defined student and authentication route, keyboard navigation, active route state, mobile modal background accessibility hiding and Escape/focus restoration, dialog Escape/focus restoration, input association and status states.
- `npm run typecheck`, `npm run lint`, and `npm run build`: passed.
- Browser verification: the actual foundation page displayed “Backend connected” while the Spring Boot backend and Vite development proxy were running. The desktop shell, tablet layout at 800×900, and mobile layout at 390×844 were inspected. The mobile drawer opened, hid background content from the accessibility tree, closed on Escape with focus returned to its trigger, and closed after selecting My Bus. The example dialog opened and returned focus on Escape. Mobile layout and tablet layout were visually inspected.
- Browser tests covered representative pages and interactions, not every route, device, screen reader, zoom level, or a complete WCAG audit. Automated route tests covered the full placeholder inventory. Frontend status failure behavior was tested with a mocked request.
- The previously tracked Mockito dynamic-agent warning and pre-deployment review of unauthenticated status/health endpoints remain outside this phase. Google Fonts supplies Inter with a system font fallback.

## Files

Created: `src/app/routes.ts`, `src/app/router.tsx`, `src/app/router.test.tsx`, `src/features/system-status/SystemStatus.tsx`, `src/layouts/Header.tsx`, `src/layouts/MobileNavigation.tsx`, `src/layouts/Sidebar.tsx`, `src/layouts/StudentLayout.tsx`, `src/layouts/PublicLayout.tsx`, `src/layouts/navigation.test.tsx`, `src/pages/FoundationPage.tsx`, `src/pages/PlaceholderPage.tsx`, `src/pages/NotFoundPage.tsx`, `src/shared/ui/Button.tsx`, `Input.tsx`, `Card.tsx`, `Badge.tsx`, `Alert.tsx`, `Dialog.tsx`, `Skeleton.tsx`, `EmptyState.tsx`, `components.test.tsx`, and this report. Paths beginning `src/` are relative to `apps/student-web`.

Modified: `apps/student-web/package.json`, `package-lock.json`, `src/app/App.tsx`, `src/app/App.test.tsx`, `src/styles/index.css`, `apps/student-web/README.md`, and `docs/development.md`. No backend source files were changed.
