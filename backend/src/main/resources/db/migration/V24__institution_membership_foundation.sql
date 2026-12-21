-- Additive foundation only. No backfill and no new runtime privileges in this migration.
CREATE SCHEMA campusride_onboarding;
REVOKE ALL ON SCHEMA campusride_onboarding FROM PUBLIC, campusride_runtime;

CREATE TABLE campusride_onboarding.accounts (
    id uuid PRIMARY KEY,
    email varchar(254) NOT NULL UNIQUE CHECK (email = lower(btrim(email)) AND position('@' IN email) > 1),
    display_name varchar(200) NOT NULL CHECK (length(btrim(display_name)) > 0),
    password_hash text NOT NULL CHECK (length(password_hash)>0),
    verified_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp()
);

CREATE TABLE campusride_onboarding.workspaces (
    college_id uuid PRIMARY KEY REFERENCES public.colleges(id),
    owner_id uuid NOT NULL REFERENCES campusride_onboarding.accounts(id),
    verified_at timestamptz
);

CREATE TABLE campusride_onboarding.memberships (
    college_id uuid NOT NULL REFERENCES campusride_onboarding.workspaces(college_id),
    account_id uuid NOT NULL REFERENCES campusride_onboarding.accounts(id),
    membership_role text NOT NULL CHECK (membership_role IN ('STUDENT','PARENT','DRIVER','STAFF','ADMIN')),
    linked_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    removed_at timestamptz CHECK (removed_at IS NULL OR removed_at >= linked_at),
    PRIMARY KEY (college_id, account_id, membership_role)
);

CREATE TABLE campusride_onboarding.invites (
    secret_hash text PRIMARY KEY CHECK (secret_hash ~ '^[0-9a-f]{64}$'),
    college_id uuid NOT NULL REFERENCES campusride_onboarding.workspaces(college_id),
    issuer_id uuid NOT NULL REFERENCES campusride_onboarding.accounts(id),
    recipient_email varchar(254) NOT NULL CHECK (recipient_email = lower(btrim(recipient_email)) AND position('@' IN recipient_email) > 1),
    invite_role text NOT NULL CHECK (invite_role IN ('STUDENT','PARENT','DRIVER')),
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    expires_at timestamptz NOT NULL CHECK (expires_at > created_at),
    revoked_at timestamptz,
    redeemed_at timestamptz,
    redeemed_by uuid,
    CHECK ((redeemed_at IS NULL) = (redeemed_by IS NULL)),
    CHECK (redeemed_at IS NULL OR revoked_at IS NULL),
    FOREIGN KEY (college_id, redeemed_by, invite_role)
      REFERENCES campusride_onboarding.memberships(college_id, account_id, membership_role)
);

-- The caller must supply a trusted account ID. None of these functions are exposed to
-- the request role; HTTP wiring must bind actors to an authenticated session first.
CREATE FUNCTION campusride_onboarding.create_workspace(actor uuid, workspace_name text) RETURNS uuid
LANGUAGE plpgsql SET search_path = pg_catalog AS $$
DECLARE cid uuid := gen_random_uuid();
BEGIN
    IF workspace_name IS NULL OR length(btrim(workspace_name)) NOT BETWEEN 2 AND 200
       OR workspace_name ~ '[[:cntrl:]]' THEN RETURN NULL; END IF;
    PERFORM 1 FROM campusride_onboarding.accounts WHERE id=actor AND verified_at IS NOT NULL;
    IF NOT FOUND THEN RETURN NULL; END IF;
    -- No invite, no public claim, and no live college records before institution verification.
    INSERT INTO public.colleges(id, code, name, status) VALUES
      (cid, 'CRW_' || upper(replace(cid::text,'-','')), btrim(workspace_name), 'SUSPENDED');
    INSERT INTO campusride_onboarding.workspaces(college_id,owner_id) VALUES (cid,actor);
    RETURN cid;
END $$;

CREATE FUNCTION campusride_onboarding.issue_invite(actor uuid, cid uuid, target_email text, requested_role text,
                                                    code_hash text, expiry timestamptz) RETURNS boolean
LANGUAGE plpgsql SET search_path = pg_catalog AS $$
DECLARE owner_account uuid; normalized_email text := lower(btrim(target_email));
BEGIN
    IF requested_role IS NULL OR requested_role NOT IN ('STUDENT','PARENT','DRIVER')
       OR normalized_email IS NULL OR length(normalized_email)>254 OR position('@' IN normalized_email)<=1
       OR code_hash IS NULL OR code_hash !~ '^[0-9a-f]{64}$'
       OR expiry IS NULL OR expiry <= clock_timestamp() OR expiry > clock_timestamp()+interval '7 days'
       THEN RETURN false; END IF;
    SELECT w.owner_id INTO owner_account FROM campusride_onboarding.workspaces w
      JOIN public.colleges c ON c.id=w.college_id
      WHERE w.college_id=cid AND w.verified_at IS NOT NULL AND c.status='ACTIVE' FOR UPDATE OF w FOR SHARE OF c;
    IF NOT FOUND OR NOT EXISTS (SELECT 1 FROM campusride_onboarding.accounts a WHERE a.id=actor AND a.verified_at IS NOT NULL)
       THEN RETURN false; END IF;
    IF actor IS DISTINCT FROM owner_account AND NOT EXISTS (
      SELECT 1 FROM campusride_onboarding.memberships m WHERE m.college_id=cid AND m.account_id=actor
      AND m.membership_role='ADMIN' AND m.removed_at IS NULL
    ) THEN RETURN false; END IF;
    INSERT INTO campusride_onboarding.invites(secret_hash,college_id,issuer_id,recipient_email,invite_role,expires_at)
      VALUES (code_hash,cid,actor,normalized_email,requested_role,expiry) ON CONFLICT DO NOTHING;
    RETURN FOUND;
END $$;

CREATE FUNCTION campusride_onboarding.join_with_invite(actor uuid, requested_role text, code_hash text) RETURNS uuid
LANGUAGE plpgsql SET search_path = pg_catalog AS $$
DECLARE account_email text; cid uuid; owner_account uuid; invitation campusride_onboarding.invites%ROWTYPE;
BEGIN
    IF requested_role IS NULL OR requested_role NOT IN ('STUDENT','PARENT','DRIVER')
       OR code_hash IS NULL OR code_hash !~ '^[0-9a-f]{64}$' THEN RETURN NULL; END IF;
    SELECT a.email INTO account_email FROM campusride_onboarding.accounts a
      WHERE a.id=actor AND a.verified_at IS NOT NULL;
    IF NOT FOUND THEN RETURN NULL; END IF;
    SELECT i.college_id INTO cid FROM campusride_onboarding.invites i WHERE i.secret_hash=code_hash;
    IF NOT FOUND THEN RETURN NULL; END IF;
    -- Workspace-first ordering serializes joins and removals for the same institution.
    SELECT w.owner_id INTO owner_account FROM campusride_onboarding.workspaces w
      JOIN public.colleges c ON c.id=w.college_id
      WHERE w.college_id=cid AND w.verified_at IS NOT NULL AND c.status='ACTIVE' FOR UPDATE OF w FOR SHARE OF c;
    IF NOT FOUND THEN RETURN NULL; END IF;
    SELECT i.* INTO invitation FROM campusride_onboarding.invites i WHERE i.secret_hash=code_hash
      AND i.college_id=cid AND i.invite_role=requested_role AND i.recipient_email=account_email
      AND i.expires_at > clock_timestamp() AND i.revoked_at IS NULL AND i.redeemed_at IS NULL FOR UPDATE;
    IF NOT FOUND THEN RETURN NULL; END IF;
    IF invitation.issuer_id <> owner_account AND NOT EXISTS (
       SELECT 1 FROM campusride_onboarding.memberships m WHERE m.college_id=cid AND m.account_id=invitation.issuer_id
       AND m.membership_role='ADMIN' AND m.removed_at IS NULL
    ) THEN RETURN NULL; END IF;
    INSERT INTO campusride_onboarding.memberships AS m(college_id,account_id,membership_role)
      VALUES (cid,actor,requested_role)
      ON CONFLICT (college_id,account_id,membership_role) DO UPDATE
      SET linked_at=clock_timestamp(), removed_at=NULL WHERE m.removed_at IS NOT NULL;
    IF NOT FOUND THEN RETURN NULL; END IF;
    UPDATE campusride_onboarding.invites SET redeemed_by=actor, redeemed_at=clock_timestamp() WHERE secret_hash=code_hash;
    RETURN cid;
END $$;

CREATE FUNCTION campusride_onboarding.remove_member(actor uuid, cid uuid, member uuid, role_to_remove text) RETURNS boolean
LANGUAGE plpgsql SET search_path = pg_catalog AS $$
DECLARE owner_account uuid;
BEGIN
    SELECT w.owner_id INTO owner_account FROM campusride_onboarding.workspaces w
      WHERE w.college_id=cid FOR UPDATE;
    IF NOT FOUND OR NOT EXISTS (SELECT 1 FROM campusride_onboarding.accounts a WHERE a.id=actor AND a.verified_at IS NOT NULL)
       OR member=owner_account THEN RETURN false; END IF;
    IF actor IS DISTINCT FROM owner_account AND (
       role_to_remove NOT IN ('STUDENT','PARENT','DRIVER') OR NOT EXISTS (
          SELECT 1 FROM campusride_onboarding.memberships m WHERE m.college_id=cid AND m.account_id=actor
          AND m.membership_role='ADMIN' AND m.removed_at IS NULL
       )
    ) THEN RETURN false; END IF;
    UPDATE campusride_onboarding.memberships SET removed_at=clock_timestamp()
      WHERE college_id=cid AND account_id=member AND membership_role=role_to_remove AND removed_at IS NULL;
    IF NOT FOUND THEN RETURN false; END IF;
    -- An unclaimed code issued before removal must not silently restore the relationship.
    UPDATE campusride_onboarding.invites AS i SET revoked_at=clock_timestamp()
      FROM campusride_onboarding.accounts AS a
      WHERE a.id=member AND i.college_id=cid AND i.recipient_email=a.email AND i.invite_role=role_to_remove
      AND i.redeemed_at IS NULL AND i.revoked_at IS NULL;
    RETURN true;
END $$;

REVOKE ALL ON ALL TABLES IN SCHEMA campusride_onboarding FROM PUBLIC, campusride_runtime;
REVOKE EXECUTE ON ALL FUNCTIONS IN SCHEMA campusride_onboarding FROM PUBLIC, campusride_runtime;
