\set ON_ERROR_STOP on
-- Operator-only setup; never run as part of the request process.
BEGIN;
DO $$ BEGIN
 IF current_database() !~ '^campusride_demo_[a-zA-Z0-9_]+$' OR inet_server_addr() IS NULL
 OR inet_server_addr() NOT IN ('127.0.0.1'::inet,'::1'::inet) THEN
  RAISE EXCEPTION 'Initialized dedicated fictional loopback database required';
 END IF;
 IF to_regclass('public.flyway_schema_history') IS NOT NULL THEN
 IF EXISTS(SELECT 1 FROM public.flyway_schema_history WHERE version='20' AND success) THEN
  RAISE EXCEPTION 'V20 already installed; inspect privileges rather than rerunning setup';
 END IF;
 END IF;
 IF NOT EXISTS(SELECT 1 FROM pg_roles WHERE rolname='campusride_migrator' AND NOT rolsuper AND NOT rolcreaterole AND NOT rolcreatedb AND NOT rolbypassrls)
 OR NOT EXISTS(SELECT 1 FROM pg_roles WHERE rolname='campusride_runtime' AND NOT rolsuper AND NOT rolcreaterole AND NOT rolcreatedb AND NOT rolbypassrls)
 THEN RAISE EXCEPTION 'Existing restricted migration and runtime identities required'; END IF;
 IF NOT EXISTS(SELECT 1 FROM pg_roles WHERE rolname='campusride_schedule_writer') THEN
  CREATE ROLE campusride_schedule_writer NOLOGIN NOINHERIT NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
 END IF;
 IF EXISTS(SELECT 1 FROM pg_roles WHERE rolname='campusride_schedule_writer' AND (rolcanlogin OR rolinherit OR rolsuper OR rolcreaterole OR rolcreatedb OR rolbypassrls))
 OR EXISTS(SELECT 1 FROM pg_auth_members WHERE member=(SELECT oid FROM pg_roles WHERE rolname IN ('campusride_runtime')))
 OR EXISTS(SELECT 1 FROM pg_auth_members WHERE member=(SELECT oid FROM pg_roles WHERE rolname='campusride_schedule_writer'))
 THEN RAISE EXCEPTION 'Unexpected role privileges or membership; inspect manually'; END IF;
END $$;
GRANT campusride_schedule_writer TO campusride_migrator;
COMMIT;
