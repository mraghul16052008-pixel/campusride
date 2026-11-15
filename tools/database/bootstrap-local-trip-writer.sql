\set ON_ERROR_STOP on
-- Explicit local operator bootstrap BEFORE V22. Never run from the request process.
BEGIN;
DO $$ BEGIN
 IF current_database() !~ '^campusride_demo_[a-zA-Z0-9_]+$' OR inet_server_addr() IS NULL
 OR inet_server_addr() NOT IN ('127.0.0.1'::inet,'::1'::inet) THEN
  RAISE EXCEPTION 'Dedicated fictional loopback database required';
 END IF;
 IF to_regclass('public.flyway_schema_history') IS NOT NULL THEN
 IF EXISTS(SELECT FROM public.flyway_schema_history WHERE version='22' AND success) THEN
  RAISE EXCEPTION 'V22 already installed; inspect existing ownership and privileges';
 END IF; END IF;
 IF NOT EXISTS(SELECT FROM pg_roles WHERE rolname='campusride_migrator' AND NOT rolsuper AND NOT rolinherit AND NOT rolcreaterole AND NOT rolcreatedb AND NOT rolbypassrls)
 OR NOT EXISTS(SELECT FROM pg_roles WHERE rolname='campusride_runtime' AND NOT rolsuper AND NOT rolcreaterole AND NOT rolcreatedb AND NOT rolbypassrls)
 THEN RAISE EXCEPTION 'Reviewed non-superuser migration/runtime bootstrap required'; END IF;
 IF NOT EXISTS(SELECT FROM pg_roles WHERE rolname='campusride_trip_writer') THEN
  CREATE ROLE campusride_trip_writer NOLOGIN NOINHERIT NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
 END IF;
 IF EXISTS(SELECT FROM pg_roles WHERE rolname='campusride_trip_writer' AND (rolcanlogin OR rolinherit OR rolsuper OR rolcreaterole OR rolcreatedb OR rolbypassrls))
 OR EXISTS(SELECT FROM pg_auth_members WHERE member='campusride_runtime'::regrole OR member='campusride_trip_writer'::regrole)
 OR EXISTS(SELECT FROM pg_class WHERE relowner='campusride_trip_writer'::regrole)
 OR EXISTS(SELECT FROM pg_namespace WHERE nspowner='campusride_trip_writer'::regrole)
 OR EXISTS(SELECT FROM pg_proc WHERE proowner='campusride_trip_writer'::regrole)
 OR has_schema_privilege('campusride_trip_writer','public','CREATE')
 THEN RAISE EXCEPTION 'Unexpected runtime or trip-writer membership/privileges'; END IF;
END $$;
GRANT campusride_trip_writer TO campusride_migrator;
COMMIT;
