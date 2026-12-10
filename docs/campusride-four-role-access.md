# Four-role CampusRide account access

The public sign-in chooser and Create account flow expose **Student**, **Parent**, **Driver**, and **Admin**. Choose the role matching the invitation. Existing Student and Transport Admin account issuance and activation still use their original systems; the browser never grants roles.

The Parent and Driver endpoints accept only a pre-issued, unexpired, role-matched invite. Redemption is single-use and atomic. They use the same server-side session and CSRF mechanism. Neither role grants access to an existing Student or Admin account or to trip, location, personnel or student data. Their signed-in screens currently provide account status and sign-out, not transport dashboards or live tracking.

## Verify in an isolated workspace

Use the restricted local roles described in [the local setup](phase-2.19-local-assignment-lifecycle.md), apply the migrations and use an empty fictional database. Keep the private outbox on that machine. With the local PostgreSQL connection set to the fictional college database and a trusted database operator identity, run:

```sh
python3 tools/database/issue-local-portal-invite.py parent FICTIONAL-SAMPLE parent@example.test /path/to/private/outbox
python3 tools/database/issue-local-portal-invite.py driver FICTIONAL-SAMPLE driver@example.test /path/to/private/outbox
```

Use each code from the local outbox on the corresponding Create account screen, set a unique fictional test password, and sign in. Do not paste codes or passwords into chat, issues or logs. Account recovery for the new roles is not a self-service flow; use the college transport office support link.

Private visual previews do not enable real authentication. The existing hosted staging gateway deliberately blocks activation; do not bypass it. A hosted functional rollout needs migration V23, trusted college issuance/delivery, and a protected, separately approved activation path. Do not use real accounts or student records in the development environment.
