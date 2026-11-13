-- Stop rather than rewriting existing fleet identities if normalization collides.
DO $$ BEGIN
 IF EXISTS (SELECT 1 FROM buses GROUP BY college_id, upper(btrim(code)) HAVING count(*) > 1) THEN
  RAISE EXCEPTION 'Existing fleet codes collide after normalization';
 END IF;
END $$;
CREATE UNIQUE INDEX buses_normalized_code_unique ON buses(college_id, upper(btrim(code)));
ALTER TABLE buses ADD COLUMN fleet_version BIGINT NOT NULL DEFAULT 0 CHECK (fleet_version >= 0);

CREATE FUNCTION guard_fleet_identity() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF TG_OP='DELETE' THEN RAISE EXCEPTION 'Fleet records cannot be deleted' USING ERRCODE='23514'; END IF;
 IF (NEW.id,NEW.college_id,NEW.code,NEW.display_name,NEW.capacity,NEW.created_at)
    IS DISTINCT FROM (OLD.id,OLD.college_id,OLD.code,OLD.display_name,OLD.capacity,OLD.created_at) THEN
  RAISE EXCEPTION 'Fleet identity and capacity are immutable' USING ERRCODE='23514'; END IF;
 IF NEW.status IS DISTINCT FROM OLD.status THEN
  IF NEW.fleet_version <> OLD.fleet_version THEN RAISE EXCEPTION 'Fleet version is managed by the database' USING ERRCODE='23514'; END IF;
  NEW.fleet_version := OLD.fleet_version + 1;
 ELSIF NEW.fleet_version <> OLD.fleet_version THEN
  RAISE EXCEPTION 'Fleet version changes only with status' USING ERRCODE='23514';
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER fleet_identity_guard BEFORE UPDATE OR DELETE ON buses FOR EACH ROW EXECUTE FUNCTION guard_fleet_identity();

CREATE TABLE fleet_events (
 id UUID PRIMARY KEY, college_id UUID NOT NULL, bus_id UUID NOT NULL, actor_staff_id UUID NOT NULL,
 action VARCHAR(24) NOT NULL CHECK (action IN ('REGISTERED','STATUS_CHANGED')),
 occurred_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 old_status VARCHAR(16), new_status VARCHAR(16) NOT NULL CHECK (new_status IN ('ACTIVE','INACTIVE','MAINTENANCE')),
 reason VARCHAR(500), code_snapshot VARCHAR(64), name_snapshot VARCHAR(200), capacity_snapshot INTEGER,
 FOREIGN KEY (college_id,bus_id) REFERENCES buses(college_id,id),
 FOREIGN KEY (college_id,actor_staff_id) REFERENCES staff_accounts(college_id,id),
 CHECK ((action='REGISTERED' AND old_status IS NULL AND new_status='ACTIVE' AND reason IS NULL AND code_snapshot IS NOT NULL AND name_snapshot IS NOT NULL AND capacity_snapshot IS NOT NULL AND capacity_snapshot > 0)
     OR (action='STATUS_CHANGED' AND old_status IS NOT NULL AND old_status IN ('ACTIVE','INACTIVE','MAINTENANCE') AND old_status<>new_status AND reason IS NOT NULL AND length(btrim(reason)) BETWEEN 3 AND 500 AND code_snapshot IS NULL AND name_snapshot IS NULL AND capacity_snapshot IS NULL))
);
CREATE INDEX fleet_events_bus_history ON fleet_events(college_id,bus_id,occurred_at DESC,id DESC);
CREATE FUNCTION fleet_events_append_only() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN RAISE EXCEPTION 'Fleet events are append-only' USING ERRCODE='23514'; END $$;
CREATE TRIGGER fleet_event_immutable BEFORE UPDATE OR DELETE ON fleet_events FOR EACH ROW EXECUTE FUNCTION fleet_events_append_only();
CREATE TRIGGER fleet_event_no_truncate BEFORE TRUNCATE ON fleet_events FOR EACH STATEMENT EXECUTE FUNCTION fleet_events_append_only();

CREATE TABLE fleet_creation_requests (
 college_id UUID NOT NULL, actor_staff_id UUID NOT NULL, request_key UUID NOT NULL,
 payload_hash CHAR(64) NOT NULL CHECK (payload_hash ~ '^[0-9a-f]{64}$'), bus_id UUID NOT NULL,
 created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 PRIMARY KEY (college_id,actor_staff_id,request_key),
 FOREIGN KEY (college_id,actor_staff_id) REFERENCES staff_accounts(college_id,id),
 FOREIGN KEY (college_id,bus_id) REFERENCES buses(college_id,id)
);
CREATE INDEX fleet_college_listing ON buses(college_id,created_at,id);
