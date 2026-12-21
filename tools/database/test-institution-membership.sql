-- Run as the migration owner in a disposable fictional PostgreSQL database after V24.
BEGIN;
DO $$
DECLARE
  owner_account uuid := gen_random_uuid();
  learner uuid := gen_random_uuid();
  nonmember uuid := gen_random_uuid();
  delegated_admin uuid := gen_random_uuid();
  w uuid; other uuid;
  exp timestamptz := clock_timestamp()+interval '1 hour';
  first_code text := repeat('a',64); spare_code text := repeat('b',64); fresh_code text := repeat('c',64);
  admin_code text := repeat('d',64);
BEGIN
  IF current_database() !~ '^campusride_demo_[a-zA-Z0-9_]+$'
      OR inet_server_addr() IS NULL OR inet_server_addr() NOT IN ('127.0.0.1'::inet,'::1'::inet)
      THEN RAISE EXCEPTION 'Use a disposable fictional loopback database'; END IF;
  INSERT INTO campusride_onboarding.accounts(id,email,display_name,password_hash,verified_at) VALUES
   (owner_account,'founder@example.test','Fictional founder','test-placeholder',now()),
   (learner,'learner@example.test','Fictional learner','test-placeholder',now()),
   (nonmember,'other@example.test','Fictional outsider','test-placeholder',NULL),
   (delegated_admin,'admin@example.test','Fictional admin','test-placeholder',now());

  IF campusride_onboarding.create_workspace(nonmember,'Not verified') IS NOT NULL THEN RAISE EXCEPTION 'Unverified user created workspace'; END IF;
  w := campusride_onboarding.create_workspace(owner_account,'Fictional Workspace');
  other := campusride_onboarding.create_workspace(delegated_admin,'Another fictional campus');
  IF w IS NULL OR other IS NULL OR w=other THEN RAISE EXCEPTION 'Workspace creation failed'; END IF;
  IF (SELECT status FROM public.colleges WHERE id=w) <> 'SUSPENDED' THEN RAISE EXCEPTION 'An unverified workspace was opened'; END IF;
  IF EXISTS(SELECT FROM campusride_onboarding.memberships WHERE account_id=learner) THEN RAISE EXCEPTION 'An account already had membership'; END IF;
  IF campusride_onboarding.issue_invite(owner_account,w,'learner@example.test','STUDENT',first_code,exp) THEN RAISE EXCEPTION 'Unverified workspace issued invite'; END IF;

  -- Simulate trusted approval in the fixture; no HTTP or operational verification flow is enabled.
  UPDATE campusride_onboarding.workspaces SET verified_at=now() WHERE college_id IN (w, other);
  UPDATE public.colleges SET status='ACTIVE' WHERE id IN (w, other);
  IF campusride_onboarding.issue_invite(owner_account,w,'learner@example.test','ADMIN',first_code,exp) THEN RAISE EXCEPTION 'Admin invite issued from member function'; END IF;
  IF campusride_onboarding.issue_invite(owner_account,other,'learner@example.test','STUDENT',first_code,exp) THEN RAISE EXCEPTION 'Foreign workspace invited by wrong owner'; END IF;
  IF NOT campusride_onboarding.issue_invite(owner_account,w,'learner@example.test','STUDENT',first_code,exp) THEN RAISE EXCEPTION 'Student invite was not issued'; END IF;
  IF campusride_onboarding.join_with_invite(nonmember,'STUDENT',first_code) IS NOT NULL
     OR campusride_onboarding.join_with_invite(learner,'DRIVER',first_code) IS NOT NULL THEN RAISE EXCEPTION 'Code bypassed email/role binding'; END IF;
  IF campusride_onboarding.join_with_invite(learner,'STUDENT',first_code) IS DISTINCT FROM w THEN RAISE EXCEPTION 'Correct invite did not link'; END IF;
  IF campusride_onboarding.join_with_invite(learner,'STUDENT',first_code) IS NOT NULL THEN RAISE EXCEPTION 'Code replayed'; END IF;

  IF NOT campusride_onboarding.issue_invite(owner_account,w,'learner@example.test','STUDENT',spare_code,exp) THEN RAISE EXCEPTION 'Could not prepare spare invite'; END IF;
  IF campusride_onboarding.remove_member(delegated_admin,w,learner,'STUDENT') THEN RAISE EXCEPTION 'Cross-institution removal allowed'; END IF;
  IF NOT campusride_onboarding.remove_member(owner_account,w,learner,'STUDENT') THEN RAISE EXCEPTION 'Owner could not remove member'; END IF;
  IF NOT EXISTS(SELECT FROM campusride_onboarding.accounts WHERE id=learner) THEN RAISE EXCEPTION 'Removal deleted personal account'; END IF;
  IF EXISTS(SELECT FROM campusride_onboarding.memberships WHERE college_id=w AND account_id=learner AND removed_at IS NULL) THEN RAISE EXCEPTION 'Removed account still linked'; END IF;
  IF campusride_onboarding.join_with_invite(learner,'STUDENT',spare_code) IS NOT NULL THEN RAISE EXCEPTION 'Removal left a pre-existing code active'; END IF;
  IF NOT campusride_onboarding.issue_invite(owner_account,w,'learner@example.test','STUDENT',fresh_code,exp)
     OR campusride_onboarding.join_with_invite(learner,'STUDENT',fresh_code) IS DISTINCT FROM w THEN RAISE EXCEPTION 'Could not link again with a fresh invite'; END IF;

  -- Simulate a future, owner-approved delegated administrator. Their old invites
  -- stop working when that workspace permission is removed.
  INSERT INTO campusride_onboarding.memberships(college_id,account_id,membership_role) VALUES(w,delegated_admin,'ADMIN');
  IF NOT campusride_onboarding.issue_invite(delegated_admin,w,'learner@example.test','PARENT',admin_code,exp)
     THEN RAISE EXCEPTION 'Delegated admin could not issue scoped invite'; END IF;
  IF NOT campusride_onboarding.remove_member(owner_account,w,delegated_admin,'ADMIN') THEN RAISE EXCEPTION 'Could not revoke delegate'; END IF;
  IF campusride_onboarding.join_with_invite(learner,'PARENT',admin_code) IS NOT NULL THEN RAISE EXCEPTION 'Revoked administrator invite still worked'; END IF;

  IF has_schema_privilege('campusride_runtime','campusride_onboarding','USAGE')
     OR has_function_privilege('campusride_runtime','campusride_onboarding.create_workspace(uuid,text)','EXECUTE')
     OR has_table_privilege('campusride_runtime','campusride_onboarding.memberships','SELECT')
     THEN RAISE EXCEPTION 'The legacy runtime has premature onboarding access'; END IF;
END $$;
ROLLBACK;
