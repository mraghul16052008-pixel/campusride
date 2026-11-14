\set ON_ERROR_STOP on
-- Explicit operator-only bootstrap. Connect over loopback TCP to an initialized fictional database.
BEGIN;
DO $$ DECLARE r record; BEGIN
 IF current_database() !~ '^campusride_demo_[a-zA-Z0-9_]+$' OR inet_server_addr() IS NULL OR inet_server_addr() NOT IN ('127.0.0.1'::inet,'::1'::inet)
 THEN RAISE EXCEPTION 'Dedicated fictional loopback database required'; END IF;
 IF to_regclass('public.flyway_schema_history') IS NOT NULL THEN
  IF EXISTS(SELECT 1 FROM public.flyway_schema_history WHERE version='19' AND success) THEN RAISE EXCEPTION 'V19 is already installed; bootstrap must not rewrite controlled function ownership'; END IF;
 END IF;
 IF NOT EXISTS(SELECT 1 FROM pg_roles WHERE rolname='campusride_migrator') THEN CREATE ROLE campusride_migrator LOGIN NOINHERIT NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS; END IF;
 IF NOT EXISTS(SELECT 1 FROM pg_roles WHERE rolname='campusride_runtime') THEN CREATE ROLE campusride_runtime LOGIN NOINHERIT NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS; END IF;
 IF NOT EXISTS(SELECT 1 FROM pg_roles WHERE rolname='campusride_lifecycle_writer') THEN CREATE ROLE campusride_lifecycle_writer NOLOGIN NOINHERIT NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS; END IF;
 IF EXISTS(SELECT 1 FROM pg_roles WHERE rolname IN ('campusride_runtime','campusride_migrator','campusride_lifecycle_writer') AND (rolsuper OR rolcreaterole OR rolcreatedb OR rolbypassrls))
 OR EXISTS(SELECT 1 FROM pg_roles WHERE rolname='campusride_lifecycle_writer' AND rolcanlogin)
 OR EXISTS(SELECT 1 FROM pg_auth_members m WHERE m.member=(SELECT oid FROM pg_roles WHERE rolname='campusride_runtime'))
 THEN RAISE EXCEPTION 'Existing roles are broader than the approved identities; inspect manually'; END IF;
 EXECUTE format('ALTER DATABASE %I OWNER TO campusride_migrator',current_database());
 ALTER SCHEMA public OWNER TO campusride_migrator;
 REVOKE CREATE ON SCHEMA public FROM PUBLIC;
 -- Supports V18 upgrade in this disposable database only; no shared-object REASSIGN OWNED.
 FOR r IN SELECT tablename FROM pg_tables WHERE schemaname='public' LOOP EXECUTE format('ALTER TABLE public.%I OWNER TO campusride_migrator',r.tablename); END LOOP;
 FOR r IN SELECT p.oid::regprocedure AS f FROM pg_proc p WHERE p.pronamespace='public'::regnamespace AND p.prokind='f'
 AND NOT EXISTS(SELECT 1 FROM pg_depend d WHERE d.objid=p.oid AND d.deptype='e') LOOP
 EXECUTE format('ALTER FUNCTION %s OWNER TO campusride_migrator',r.f); END LOOP;
END $$;
GRANT campusride_lifecycle_writer TO campusride_migrator;
COMMIT;
-- Configure passwords interactively with psql \password where password authentication is used.
-- Never put credentials in this file or pass them as shell arguments.
