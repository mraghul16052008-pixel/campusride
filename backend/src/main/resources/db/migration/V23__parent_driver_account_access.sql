-- No self-registration and no connection to student or trip records.
CREATE TABLE public.portal_accounts (
    id uuid PRIMARY KEY,
    college_id uuid NOT NULL REFERENCES public.colleges(id),
    account_role text NOT NULL CHECK (account_role IN ('PARENT', 'DRIVER')),
    email text NOT NULL CHECK (email = lower(btrim(email)) AND length(email) BETWEEN 3 AND 254),
    display_name text NOT NULL CHECK (length(btrim(display_name)) BETWEEN 1 AND 200),
    status text NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','ACTIVE','DISABLED')),
    invite_hash text UNIQUE CHECK (invite_hash ~ '^[0-9a-f]{64}$'),
    invite_expires_at timestamptz,
    password_hash text,
    session_version bigint NOT NULL DEFAULT 0,
    UNIQUE (account_role, email),
    CHECK ((invite_hash IS NULL) = (invite_expires_at IS NULL)),
    CHECK (status <> 'ACTIVE' OR (password_hash IS NOT NULL AND invite_hash IS NULL))
);
REVOKE ALL ON TABLE public.portal_accounts FROM PUBLIC;
GRANT SELECT, UPDATE(status, invite_hash, invite_expires_at, password_hash)
ON TABLE public.portal_accounts TO campusride_runtime;

-- Prevent a previously signed-in session from reviving after any account change.
CREATE FUNCTION public.portal_account_session_change() RETURNS trigger
LANGUAGE plpgsql SET search_path=pg_catalog AS $$
BEGIN
    IF (OLD.status, OLD.password_hash, OLD.account_role, OLD.email, OLD.college_id)
        IS DISTINCT FROM (NEW.status, NEW.password_hash, NEW.account_role, NEW.email, NEW.college_id) THEN
        NEW.session_version := OLD.session_version + 1;
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER portal_account_session_change BEFORE UPDATE ON public.portal_accounts
FOR EACH ROW EXECUTE FUNCTION public.portal_account_session_change();
