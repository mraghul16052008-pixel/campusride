-- Staff identities are independent of student profiles and student credentials.
CREATE TABLE staff_accounts (
    id UUID PRIMARY KEY,
    college_id UUID NOT NULL REFERENCES colleges(id),
    email VARCHAR(254) NOT NULL UNIQUE CHECK (email = lower(btrim(email)) AND length(email) > 3),
    display_name VARCHAR(200) NOT NULL CHECK (length(btrim(display_name)) > 0),
    password_hash VARCHAR(255),
    status VARCHAR(16) NOT NULL CHECK (status IN ('PENDING', 'ACTIVE', 'SUSPENDED')),
    session_version BIGINT NOT NULL DEFAULT 0 CHECK (session_version >= 0),
    email_verified_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (college_id, id),
    CHECK (status <> 'ACTIVE' OR (password_hash IS NOT NULL AND email_verified_at IS NOT NULL))
);

CREATE TABLE staff_role_grants (
    id UUID PRIMARY KEY,
    college_id UUID NOT NULL,
    staff_id UUID NOT NULL,
    role_code VARCHAR(32) NOT NULL CHECK (role_code = 'TRANSPORT_ADMIN'),
    granted_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    revoked_at TIMESTAMPTZ CHECK (revoked_at IS NULL OR revoked_at >= granted_at),
    FOREIGN KEY (college_id, staff_id) REFERENCES staff_accounts(college_id, id)
);
CREATE UNIQUE INDEX staff_one_active_grant ON staff_role_grants(college_id, staff_id, role_code) WHERE revoked_at IS NULL;

CREATE TABLE staff_activation_tokens (
    id UUID PRIMARY KEY, college_id UUID NOT NULL, staff_id UUID NOT NULL,
    token_hash CHAR(64) NOT NULL UNIQUE, expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ, revoked_at TIMESTAMPTZ, created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    FOREIGN KEY (college_id, staff_id) REFERENCES staff_accounts(college_id, id)
);
CREATE INDEX staff_activation_subject_idx ON staff_activation_tokens(college_id, staff_id);
CREATE TABLE staff_reset_tokens (
    id UUID PRIMARY KEY, college_id UUID NOT NULL, staff_id UUID NOT NULL,
    token_hash CHAR(64) NOT NULL UNIQUE, expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ, revoked_at TIMESTAMPTZ, created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    FOREIGN KEY (college_id, staff_id) REFERENCES staff_accounts(college_id, id)
);
CREATE INDEX staff_reset_subject_idx ON staff_reset_tokens(college_id, staff_id);

CREATE TABLE staff_access_events (
    id UUID PRIMARY KEY, college_id UUID NOT NULL, staff_id UUID NOT NULL,
    event_type VARCHAR(40) NOT NULL,
    source VARCHAR(24) NOT NULL CHECK (source IN ('LOCAL_SYSTEM', 'ACCOUNT_HOLDER', 'DATABASE_TRIGGER')),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    FOREIGN KEY (college_id, staff_id) REFERENCES staff_accounts(college_id, id)
);
CREATE INDEX staff_access_events_subject_idx ON staff_access_events(college_id, staff_id, occurred_at, id);

CREATE FUNCTION staff_prevent_event_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN RAISE EXCEPTION 'Staff access events are append-only'; END $$;
CREATE TRIGGER staff_event_immutable BEFORE UPDATE OR DELETE ON staff_access_events FOR EACH ROW EXECUTE FUNCTION staff_prevent_event_change();

CREATE FUNCTION staff_account_access_version() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF (NEW.status, NEW.college_id, NEW.password_hash, NEW.email_verified_at) IS DISTINCT FROM (OLD.status, OLD.college_id, OLD.password_hash, OLD.email_verified_at) THEN
        NEW.session_version := GREATEST(NEW.session_version, OLD.session_version + 1);
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER staff_account_access_changed BEFORE UPDATE ON staff_accounts FOR EACH ROW EXECUTE FUNCTION staff_account_access_version();

CREATE FUNCTION staff_account_status_audit() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.status IS DISTINCT FROM OLD.status THEN
        INSERT INTO staff_access_events(id,college_id,staff_id,event_type,source)
        VALUES (gen_random_uuid(),NEW.college_id,NEW.id,'STATUS_' || NEW.status,'DATABASE_TRIGGER');
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER staff_account_status_changed AFTER UPDATE OF status ON staff_accounts FOR EACH ROW EXECUTE FUNCTION staff_account_status_audit();

CREATE FUNCTION staff_grant_change() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN RAISE EXCEPTION 'Staff grants cannot be deleted'; END IF;
    IF TG_OP = 'UPDATE' AND ((NEW.id, NEW.college_id, NEW.staff_id, NEW.role_code, NEW.granted_at) IS DISTINCT FROM (OLD.id, OLD.college_id, OLD.staff_id, OLD.role_code, OLD.granted_at) OR OLD.revoked_at IS NOT NULL OR NEW.revoked_at IS NULL) THEN
        RAISE EXCEPTION 'Staff grants can only be revoked once';
    END IF;
    UPDATE staff_accounts SET session_version=session_version+1 WHERE college_id=NEW.college_id AND id=NEW.staff_id;
    INSERT INTO staff_access_events(id,college_id,staff_id,event_type,source) VALUES (gen_random_uuid(),NEW.college_id,NEW.staff_id,CASE WHEN TG_OP='INSERT' THEN 'ROLE_GRANTED' ELSE 'ROLE_REVOKED' END,'DATABASE_TRIGGER');
    RETURN NEW;
END $$;
CREATE TRIGGER staff_grant_changed BEFORE INSERT OR UPDATE OR DELETE ON staff_role_grants FOR EACH ROW EXECUTE FUNCTION staff_grant_change();

CREATE FUNCTION staff_college_access_changed() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.status IS DISTINCT FROM OLD.status THEN
        UPDATE staff_accounts SET session_version=session_version+1 WHERE college_id=NEW.id;
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER staff_college_status_changed AFTER UPDATE OF status ON colleges FOR EACH ROW EXECUTE FUNCTION staff_college_access_changed();
