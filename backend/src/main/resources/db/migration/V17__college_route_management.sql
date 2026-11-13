-- Existing routes and stops must not be silently renamed or merged.
DO $$ BEGIN
 IF EXISTS (SELECT 1 FROM routes GROUP BY college_id,upper(btrim(code)) HAVING count(*)>1) THEN
  RAISE EXCEPTION 'Existing route codes collide after normalization'; END IF;
 IF EXISTS (SELECT 1 FROM stops GROUP BY college_id,upper(btrim(code)) HAVING count(*)>1) THEN
  RAISE EXCEPTION 'Existing stop codes collide after normalization'; END IF;
END $$;
CREATE UNIQUE INDEX routes_normalized_code_unique ON routes(college_id,upper(btrim(code)));
CREATE UNIQUE INDEX stops_normalized_code_unique ON stops(college_id,upper(btrim(code)));
ALTER TABLE routes ADD COLUMN intended_direction VARCHAR(16) CHECK (intended_direction IN ('INBOUND','OUTBOUND'));
-- A changed parent row makes repeatable-read races conflict instead of seeing an old snapshot.
ALTER TABLE routes ADD COLUMN definition_guard BIGINT NOT NULL DEFAULT 0 CHECK (definition_guard>=0);
ALTER TABLE stops ADD COLUMN route_guard BIGINT NOT NULL DEFAULT 0 CHECK (route_guard>=0);

CREATE TABLE route_events (
 id UUID PRIMARY KEY, college_id UUID NOT NULL, route_id UUID NOT NULL, actor_staff_id UUID NOT NULL,
 action VARCHAR(16) NOT NULL CHECK (action='CREATED'), occurred_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
 route_code VARCHAR(64) NOT NULL, route_name VARCHAR(200) NOT NULL,
 direction VARCHAR(16) NOT NULL CHECK (direction IN ('INBOUND','OUTBOUND')),
 stops_snapshot JSONB NOT NULL CHECK (jsonb_typeof(stops_snapshot)='array' AND jsonb_array_length(stops_snapshot) BETWEEN 2 AND 100),
 UNIQUE (college_id,route_id),
 FOREIGN KEY (college_id,route_id) REFERENCES routes(college_id,id),
 FOREIGN KEY (college_id,actor_staff_id) REFERENCES staff_accounts(college_id,id)
);
CREATE INDEX route_events_history ON route_events(college_id,route_id,occurred_at,id);
CREATE TABLE route_creation_requests (
 college_id UUID NOT NULL, actor_staff_id UUID NOT NULL, request_key UUID NOT NULL,
 payload_hash CHAR(64) NOT NULL CHECK (payload_hash ~ '^[0-9a-f]{64}$'), route_id UUID NOT NULL,
 created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 PRIMARY KEY(college_id,actor_staff_id,request_key),
 FOREIGN KEY(college_id,actor_staff_id) REFERENCES staff_accounts(college_id,id),
 FOREIGN KEY(college_id,route_id) REFERENCES routes(college_id,id)
);
CREATE INDEX routes_college_listing ON routes(college_id,created_at,id);
CREATE INDEX stops_college_listing ON stops(college_id,created_at,id);

CREATE FUNCTION route_event_append_only() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN RAISE EXCEPTION 'Route events are append-only' USING ERRCODE='23514'; END $$;
CREATE TRIGGER route_event_immutable BEFORE UPDATE OR DELETE ON route_events FOR EACH ROW EXECUTE FUNCTION route_event_append_only();
CREATE TRIGGER route_event_no_truncate BEFORE TRUNCATE ON route_events FOR EACH STATEMENT EXECUTE FUNCTION route_event_append_only();

CREATE FUNCTION route_identity_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF TG_OP='DELETE' THEN RAISE EXCEPTION 'Route records cannot be deleted' USING ERRCODE='23514'; END IF;
 IF NEW.intended_direction IS DISTINCT FROM OLD.intended_direction THEN RAISE EXCEPTION 'Route direction is immutable' USING ERRCODE='23514'; END IF;
 IF (NEW.id,NEW.college_id,NEW.code,NEW.name,NEW.created_at) IS DISTINCT FROM (OLD.id,OLD.college_id,OLD.code,OLD.name,OLD.created_at)
  AND EXISTS (SELECT 1 FROM route_events WHERE college_id=OLD.college_id AND route_id=OLD.id) THEN
  RAISE EXCEPTION 'Managed route identity is immutable' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER managed_route_identity BEFORE UPDATE OR DELETE ON routes FOR EACH ROW EXECUTE FUNCTION route_identity_guard();

-- A route-stop insert must wait even when its parent route is still uncommitted.
CREATE FUNCTION route_creation_lock() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN PERFORM pg_advisory_xact_lock(hashtextextended(NEW.id::text,17)); RETURN NEW; END $$;
CREATE TRIGGER route_creation_serialization BEFORE INSERT ON routes FOR EACH ROW EXECUTE FUNCTION route_creation_lock();

-- Inserted last by the atomic creation workflow; serializes against stop changes.
CREATE FUNCTION route_event_freeze() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE count_stops INTEGER; max_order INTEGER; actual_direction TEXT;
BEGIN
 UPDATE routes SET definition_guard=definition_guard+1 WHERE college_id=NEW.college_id AND id=NEW.route_id RETURNING intended_direction INTO actual_direction;
 IF NOT FOUND OR actual_direction IS NULL OR actual_direction<>NEW.direction THEN RAISE EXCEPTION 'Managed route direction mismatch' USING ERRCODE='23514'; END IF;
 SELECT count(*),max(stop_order) INTO count_stops,max_order FROM route_stops WHERE college_id=NEW.college_id AND route_id=NEW.route_id;
 IF count_stops NOT BETWEEN 2 AND 100 OR max_order<>count_stops THEN RAISE EXCEPTION 'Managed route requires contiguous stops' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER managed_route_freeze BEFORE INSERT ON route_events FOR EACH ROW EXECUTE FUNCTION route_event_freeze();

CREATE FUNCTION managed_route_stop_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE ref RECORD;
BEGIN
 FOR ref IN SELECT DISTINCT c,s FROM (VALUES (CASE WHEN TG_OP='INSERT' THEN NEW.college_id ELSE OLD.college_id END,CASE WHEN TG_OP='INSERT' THEN NEW.stop_id ELSE OLD.stop_id END),
  (CASE WHEN TG_OP='DELETE' THEN OLD.college_id ELSE NEW.college_id END,CASE WHEN TG_OP='DELETE' THEN OLD.stop_id ELSE NEW.stop_id END)) v(c,s) ORDER BY c,s LOOP
  UPDATE stops SET route_guard=route_guard+1 WHERE college_id=ref.c AND id=ref.s;
  IF NOT FOUND THEN RAISE EXCEPTION 'Route stop is not visible' USING ERRCODE='23514'; END IF;
 END LOOP;
 FOR ref IN SELECT DISTINCT c,r FROM (VALUES (CASE WHEN TG_OP='INSERT' THEN NEW.college_id ELSE OLD.college_id END,CASE WHEN TG_OP='INSERT' THEN NEW.route_id ELSE OLD.route_id END),
  (CASE WHEN TG_OP='DELETE' THEN OLD.college_id ELSE NEW.college_id END,CASE WHEN TG_OP='DELETE' THEN OLD.route_id ELSE NEW.route_id END)) v(c,r) ORDER BY c,r LOOP
  PERFORM pg_advisory_xact_lock(hashtextextended(ref.r::text,17));
  UPDATE routes SET definition_guard=definition_guard+1 WHERE college_id=ref.c AND id=ref.r;
  IF NOT FOUND THEN RAISE EXCEPTION 'Route is not visible' USING ERRCODE='23514'; END IF;
  IF EXISTS (SELECT 1 FROM route_events WHERE college_id=ref.c AND route_id=ref.r) THEN RAISE EXCEPTION 'Managed route stops are immutable' USING ERRCODE='23514'; END IF;
 END LOOP;
 IF TG_OP='DELETE' THEN RETURN OLD; ELSE RETURN NEW; END IF;
END $$;
CREATE TRIGGER a_managed_route_stop_guard BEFORE INSERT OR UPDATE OR DELETE ON route_stops FOR EACH ROW EXECUTE FUNCTION managed_route_stop_guard();

CREATE FUNCTION managed_stop_identity_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE ref RECORD;
BEGIN
 IF TG_OP='DELETE' THEN RAISE EXCEPTION 'Stop records cannot be deleted' USING ERRCODE='23514'; END IF;
 IF (NEW.id,NEW.college_id,NEW.code,NEW.name,NEW.created_at) IS NOT DISTINCT FROM (OLD.id,OLD.college_id,OLD.code,OLD.name,OLD.created_at) THEN RETURN NEW; END IF;
 FOR ref IN SELECT DISTINCT rs.college_id,rs.route_id FROM route_stops rs WHERE rs.college_id=OLD.college_id AND rs.stop_id=OLD.id ORDER BY rs.college_id,rs.route_id LOOP
  UPDATE routes SET definition_guard=definition_guard+1 WHERE college_id=ref.college_id AND id=ref.route_id;
  IF EXISTS (SELECT 1 FROM route_events WHERE college_id=ref.college_id AND route_id=ref.route_id) THEN RAISE EXCEPTION 'Managed route stop identity is immutable' USING ERRCODE='23514'; END IF;
 END LOOP;
 RETURN NEW;
END $$;
CREATE TRIGGER a_managed_stop_identity BEFORE UPDATE OR DELETE ON stops FOR EACH ROW EXECUTE FUNCTION managed_stop_identity_guard();

CREATE FUNCTION route_reference_direction_guard() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE wanted TEXT;
BEGIN
 PERFORM pg_advisory_xact_lock(hashtextextended(NEW.route_id::text,17));
 SELECT intended_direction INTO wanted FROM routes WHERE college_id=NEW.college_id AND id=NEW.route_id;
 IF NOT FOUND THEN RAISE EXCEPTION 'Route is not visible' USING ERRCODE='23514'; END IF;
 IF wanted IS NOT NULL AND wanted<>NEW.direction THEN RAISE EXCEPTION 'Route direction mismatch' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER assignment_route_direction BEFORE INSERT OR UPDATE OF college_id,route_id,direction ON student_bus_assignments FOR EACH ROW EXECUTE FUNCTION route_reference_direction_guard();
CREATE TRIGGER schedule_route_direction BEFORE INSERT OR UPDATE OF college_id,route_id,direction ON transport_schedules FOR EACH ROW EXECUTE FUNCTION route_reference_direction_guard();
CREATE TRIGGER exception_route_direction BEFORE INSERT OR UPDATE OF college_id,route_id,direction ON transport_schedule_exceptions FOR EACH ROW EXECUTE FUNCTION route_reference_direction_guard();
