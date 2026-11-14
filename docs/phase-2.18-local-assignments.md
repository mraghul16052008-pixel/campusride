# Local college assignment management

Transport Admins can search students in their own college, review assignments, and create a single official inbound or outbound assignment. Student identity and college come from the authenticated session; students cannot change assignments. The staff interface displays only student name, official number, and eligibility for new assignments.

Creation requires an active college and staff account, an unrevoked Transport Admin grant and current session, an active student account and STUDENT role, and an approved student profile. The transaction rechecks and locks these records. It then uses the existing assignment database guards. A bus and route must be active, in the same college, and have matching recorded direction; routes without recorded direction remain compatible and are labeled accordingly. Boarding must precede alighting on the route.

Start and end dates are inclusive. New assignments cannot start before the college-local current date. For a bus and direction, future dates reserve capacity for overlapping assignment periods; this is not a passenger count. The database checks peak overlapping load when the request is saved.

An idempotency key is scoped to the staff member and college. An identical authorized retry returns the original assignment. A changed payload is rejected. A retry after student eligibility or staff authorization is lost is rejected; it cannot create a second assignment. Creation, its staff-attributed event, and the idempotency record commit together. Deadlock or serialization failures roll back the entire transaction and return a retryable conflict; the server does not automatically retry. The client can retry the unchanged request with the same key. Assignments created before staff audit are labeled accordingly. Event immutability protects against ordinary application writes, not privileged database administrators.

This phase cannot correct, close, cancel, transfer, or replace assignments. Staff must review the confirmation carefully. Student pages refresh on revisit and provide a refresh action; they are not live broadcasts. Assignment creation does not create a trip, attendance, schedule, payment, or notification.

For local testing, use only an initialized, dedicated `campusride_demo_...` database and fictional `.test` accounts following the setup and safety checks in the backend README. Apply migrations through normal Flyway application startup. Never use real student records for demonstrations. No credentials or outbox messages belong in source control.
