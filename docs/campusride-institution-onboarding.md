# Personal accounts and institution workspaces

## What the user should see

- **Student, Parent, or Driver:** create an account with name, email, and password. Verify email. A college invite code is optional. Without a valid code, go to the signed-in page: **“You’re not linked to a college or institution”**, with an **Add invite code** button. The same account can use a valid role-matched code at sign-up or later.
- **Admin:** choose **Create institution**, not **Enter an invite**. The first admin becomes owner of a new private workspace after verifying their email. They do not have to obtain a code from a college already on CampusRide. Verify the institution separately before enabling real student data, live tracking, or active invites. An email domain alone must not give someone control of an existing institution.
- **Inside the workspace:** the owner can manage buses, Students, Parents, and Drivers, and add **Staff** or additional **Admins**, like managing members of a group. Staff and delegated Admin are workspace roles, not public signup choices. They use their own accounts. Staff default to no management permissions until assigned; delegated Admin permissions do not include ownership transfer. Never share the owner's login.
- **Removal:** immediately remove institution access, not the personal account. Clear that workspace's cached information and return to the unlinked screen if no other active institution remains. A fresh invite is required to rejoin. Do not restore transport assignments or guardian links merely because a member rejoins.

## Boundaries

Account identity and institution membership are different. A join code is single-use, expires, and is assigned to a verified email, an institution, and exactly one of Student, Parent, or Driver. It cannot grant Admin or Staff access. A Parent receives no student data until the institution separately confirms a specific guardian relationship. A Driver gets only the authorized institution and assigned routes/trips; no default access to the student roster. Requests re-check current membership and, for sensitive operations, fine-grained permissions on the server. Frontend navigation and a cached role are not authorization.

New workspaces are private and unverified by default; they cannot import student records or issue active invitations. Institution verification is a separate CampusRide operations step, not an invite from the institution itself. No one can claim an existing workspace just by signing up with a similar name.

## Status and delivery order

1. **This change:** additive Postgres foundation for global accounts, private workspaces, scoped memberships, and single-use invites. The migration does not alter existing account rows or grant request-time access to new tables and functions.
2. Next: real verified-email signup, personal sign-in, workspace creation, and a signed-in Add invite code flow. Connect each handler to verified session identity and purpose-specific DB permissions before any release. Do not grant the web process direct access to the database-owner routines.
3. Then: add staff permission controls, scoped management screens, person-to-record linking, and audited ownership/verification operations. Add recipient-bound invite issuance inside the verified workspace.
4. Use a forward-only, reviewed transition for the existing Student, Parent, Driver and Admin namespaces; the same email can appear in different old namespaces, so do not auto-merge accounts by email. Keep existing auth routes stable until compatibility and removal behavior are tested with fictional records.

No hosted authentication or UI changes ship with the database foundation. Do not use real student or parent records in review environments.
