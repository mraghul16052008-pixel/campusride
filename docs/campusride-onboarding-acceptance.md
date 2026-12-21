# Functional onboarding acceptance

Run against an isolated fictional database and a private email sink. These checks specify the next application slice; V24's SQL fixture is not a substitute for verifying a signed-in browser and real HTTP authorization.

1. **Create institution.** Open the Admin path from the current four-role picker. Create a new workspace without an invite and verify the founder email. The workspace is private and shows “Verification pending.” Another founder cannot claim this workspace by reusing its name. Real-data imports and active invitations remain unavailable until trusted institution verification.
2. **Create a personal account without a code.** A Student signs up, verifies email, and signs in. It shows “You’re not linked to a college or institution” and “Add invite code.” Repeat with an invalid or expired optional code: it can fail to link, but must not prevent successful signup or strand the personal account. Never retain a plaintext invite in browser storage or logs.
3. **Join the same account.** In a separate browser session use the test fixture to verify the workspace and have its authorized owner issue a role- and email-bound Student code. Redeem it while signed in; assert the same personal account identifier, and verify that only the linked fictional workspace is accessible. A different verified email, the wrong role, and a redeemed code cannot join. Use a second institution as the isolation control.
4. **Remove while the Student stays signed in.** With the Student tab still open, remove them from the owner’s session. The Student’s next protected read and write must return no workspace data and make no workspace change. Re-check membership at the API, not just in a route guard. The app clears the removed workspace’s data, selections, and pending actions before showing “Add invite code.” Check reload and browser Back; neither reopens a cached workspace. The personal account and its authenticated session still work.
5. **Rejoin.** The original and pre-removal unused codes cannot re-link. The owner issues a fresh code, which links the same personal account. Old transport assignments or verified guardian links must not be automatically restored.
6. **Other roles.** Repeat optional/no-code signup for Parent and Driver. Workspace membership alone cannot expose student records to Parent or the roster to Driver. Staff/delegated Admin are granted from within the workspace, not by the public signup selector.

Update all entrance copy in the same change that enables the behavior:

| Surface | Required state |
| --- | --- |
| Landing access | “Create an account now. Connect to your institution with an invite code whenever you’re ready.” Separate “Create institution” for the founding Admin. |
| Create account | “Invite code (optional)” for Student, Parent, and Driver; no invite field for the founding Admin. Preserve the role sheet and Back to landing. |
| Support | Explain linking now or later, where to get a new code, what removal does to the personal account, and distinguish founder email verification from institution verification. |
| Signed-in unlinked | One next action: “Add invite code.” Never show another institution’s data or historical relationship by default. |

Release evidence must distinguish local HTTP, browser, and hosted checks. Do not advertise functionality in the visual preview, or modify production, until the exact private hosted commit and test delivery flow have been verified.
