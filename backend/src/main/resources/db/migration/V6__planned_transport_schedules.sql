-- College-local dates and strictly increasing, same-day stop times. Published periods never overlap.
ALTER TABLE colleges ADD COLUMN schedule_guard BIGINT NOT NULL DEFAULT 0;
CREATE TABLE transport_schedules (
 id UUID PRIMARY KEY, college_id UUID NOT NULL, route_id UUID NOT NULL,
 direction VARCHAR(16) NOT NULL CHECK (direction IN ('INBOUND','OUTBOUND')),
 effective_from DATE NOT NULL CHECK (isfinite(effective_from)),
 effective_through DATE CHECK (effective_through IS NULL OR (isfinite(effective_through) AND effective_through>=effective_from)),
 status VARCHAR(16) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','PUBLISHED')),
 created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 UNIQUE (college_id,id), UNIQUE (college_id,route_id,id),
 FOREIGN KEY (college_id,route_id) REFERENCES routes(college_id,id),
 EXCLUDE USING gist (college_id WITH =, route_id WITH =, direction WITH =,
   daterange(effective_from,effective_through,'[]') WITH &&) WHERE (status='PUBLISHED')
);
CREATE TABLE transport_schedule_days (
 college_id UUID NOT NULL, schedule_id UUID NOT NULL, weekday SMALLINT NOT NULL CHECK (weekday BETWEEN 1 AND 7),
 PRIMARY KEY (college_id,schedule_id,weekday),
 FOREIGN KEY (college_id,schedule_id) REFERENCES transport_schedules(college_id,id)
);
CREATE TABLE transport_schedule_stop_times (
 college_id UUID NOT NULL, route_id UUID NOT NULL, schedule_id UUID NOT NULL, route_stop_id UUID NOT NULL,
 planned_time TIME WITHOUT TIME ZONE NOT NULL CHECK (planned_time < TIME '24:00:00'),
 PRIMARY KEY (college_id,schedule_id,route_stop_id),
 FOREIGN KEY (college_id,route_id,schedule_id) REFERENCES transport_schedules(college_id,route_id,id),
 FOREIGN KEY (college_id,route_id,route_stop_id) REFERENCES route_stops(college_id,route_id,id)
);
CREATE FUNCTION schedule_local_today(cid UUID) RETURNS DATE LANGUAGE plpgsql STABLE AS $$
DECLARE result DATE;
BEGIN
 SELECT (now() AT TIME ZONE timezone)::date INTO result FROM colleges WHERE id=cid AND timezone IS NOT NULL;
 IF result IS NULL THEN RAISE EXCEPTION 'College time zone required' USING ERRCODE='23514'; END IF;
 RETURN result;
END $$;
CREATE FUNCTION guard_schedule() RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE today DATE;
BEGIN
 IF TG_OP='DELETE' THEN
  IF OLD.status='PUBLISHED' THEN RAISE EXCEPTION 'Published schedule is immutable' USING ERRCODE='23514'; END IF;
  RETURN OLD;
 END IF;
 IF TG_OP='INSERT' THEN
  IF NEW.status<>'DRAFT' THEN RAISE EXCEPTION 'Create schedule as draft' USING ERRCODE='23514'; END IF;
  RETURN NEW;
 END IF;
 IF OLD.status='PUBLISHED' THEN
  today:=schedule_local_today(OLD.college_id);
  IF (NEW.id,NEW.college_id,NEW.route_id,NEW.direction,NEW.effective_from,NEW.status,NEW.created_at)
    IS DISTINCT FROM (OLD.id,OLD.college_id,OLD.route_id,OLD.direction,OLD.effective_from,OLD.status,OLD.created_at)
    OR NEW.effective_through IS NULL OR NEW.effective_through<today
    OR (OLD.effective_through IS NOT NULL AND NEW.effective_through>=OLD.effective_through) THEN
   RAISE EXCEPTION 'Only future closure of published schedule is permitted' USING ERRCODE='23514';
  END IF;
  RETURN NEW;
 END IF;
 IF NEW.status='PUBLISHED' THEN
  UPDATE colleges SET schedule_guard=schedule_guard+1 WHERE id=NEW.college_id;
  today:=schedule_local_today(NEW.college_id);
  IF NEW.effective_from<today THEN RAISE EXCEPTION 'Cannot publish a schedule into the past' USING ERRCODE='23514'; END IF;
  UPDATE routes SET status=status WHERE college_id=NEW.college_id AND id=NEW.route_id;
  IF NOT EXISTS (SELECT 1 FROM transport_schedule_days WHERE college_id=NEW.college_id AND schedule_id=NEW.id) THEN
   RAISE EXCEPTION 'Published schedule needs a service day' USING ERRCODE='23514'; END IF;
  IF NOT EXISTS (SELECT 1 FROM transport_schedule_stop_times WHERE college_id=NEW.college_id AND schedule_id=NEW.id) THEN
   RAISE EXCEPTION 'Published schedule needs an explicit stop time' USING ERRCODE='23514'; END IF;
  IF EXISTS (SELECT 1 FROM (SELECT t.planned_time,lag(t.planned_time) OVER (ORDER BY rs.stop_order) AS previous_time
   FROM transport_schedule_stop_times t JOIN route_stops rs ON (rs.college_id,rs.route_id,rs.id)=(t.college_id,t.route_id,t.route_stop_id)
   WHERE t.college_id=NEW.college_id AND t.schedule_id=NEW.id) ordered WHERE planned_time<=previous_time) THEN
   RAISE EXCEPTION 'Stop times must strictly increase in route order' USING ERRCODE='23514'; END IF;
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER schedule_guard BEFORE INSERT OR UPDATE OR DELETE ON transport_schedules FOR EACH ROW EXECUTE FUNCTION guard_schedule();
CREATE FUNCTION guard_schedule_children() RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE cid UUID; sid UUID; state TEXT;
BEGIN
 IF TG_OP='DELETE' THEN cid:=OLD.college_id; sid:=OLD.schedule_id; ELSE cid:=NEW.college_id; sid:=NEW.schedule_id; END IF;
 IF TG_OP='UPDATE' AND (NEW.college_id,NEW.schedule_id) IS DISTINCT FROM (OLD.college_id,OLD.schedule_id) THEN
  RAISE EXCEPTION 'Moving schedule children is not allowed' USING ERRCODE='23514'; END IF;
 SELECT status INTO state FROM transport_schedules WHERE college_id=cid AND id=sid FOR UPDATE;
 IF state='PUBLISHED' THEN RAISE EXCEPTION 'Published schedule details are immutable' USING ERRCODE='23514'; END IF;
 IF TG_OP='DELETE' THEN RETURN OLD; ELSE RETURN NEW; END IF;
END $$;
CREATE TRIGGER schedule_days_guard BEFORE INSERT OR UPDATE OR DELETE ON transport_schedule_days FOR EACH ROW EXECUTE FUNCTION guard_schedule_children();
CREATE TRIGGER schedule_times_guard BEFORE INSERT OR UPDATE OR DELETE ON transport_schedule_stop_times FOR EACH ROW EXECUTE FUNCTION guard_schedule_children();

-- Route and stop definitions also become immutable when a published schedule refers to them,
-- even when no student assignment references the route yet.
CREATE FUNCTION guard_scheduled_route() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
 IF (NEW.college_id,NEW.code,NEW.name) IS DISTINCT FROM (OLD.college_id,OLD.code,OLD.name)
 AND EXISTS (SELECT 1 FROM transport_schedules WHERE college_id=OLD.college_id AND route_id=OLD.id AND status='PUBLISHED') THEN
  RAISE EXCEPTION 'Scheduled route definition is immutable' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER scheduled_route_guard BEFORE UPDATE ON routes FOR EACH ROW EXECUTE FUNCTION guard_scheduled_route();
CREATE FUNCTION guard_scheduled_route_stops() RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE cid UUID; rid UUID;
BEGIN
 IF TG_OP='INSERT' THEN cid:=NEW.college_id; rid:=NEW.route_id; ELSE cid:=OLD.college_id; rid:=OLD.route_id; END IF;
 PERFORM 1 FROM routes WHERE college_id=cid AND id=rid FOR UPDATE;
 IF EXISTS (SELECT 1 FROM transport_schedules WHERE college_id=cid AND route_id=rid AND status='PUBLISHED') THEN
  RAISE EXCEPTION 'Scheduled route stops are immutable' USING ERRCODE='23514'; END IF;
 IF TG_OP='UPDATE' AND (NEW.college_id,NEW.route_id) IS DISTINCT FROM (OLD.college_id,OLD.route_id) THEN
  PERFORM 1 FROM routes WHERE college_id=NEW.college_id AND id=NEW.route_id FOR UPDATE;
  IF EXISTS (SELECT 1 FROM transport_schedules WHERE college_id=NEW.college_id AND route_id=NEW.route_id AND status='PUBLISHED') THEN
   RAISE EXCEPTION 'Scheduled route stops are immutable' USING ERRCODE='23514'; END IF;
 END IF;
 IF TG_OP='DELETE' THEN RETURN OLD; ELSE RETURN NEW; END IF;
END $$;
CREATE TRIGGER scheduled_route_stops_guard BEFORE INSERT OR UPDATE OR DELETE ON route_stops FOR EACH ROW EXECUTE FUNCTION guard_scheduled_route_stops();
CREATE FUNCTION guard_scheduled_stop() RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE r RECORD;
BEGIN
 IF (NEW.college_id,NEW.code,NEW.name) IS NOT DISTINCT FROM (OLD.college_id,OLD.code,OLD.name) THEN RETURN NEW; END IF;
 FOR r IN SELECT DISTINCT route_id FROM route_stops WHERE college_id=OLD.college_id AND stop_id=OLD.id ORDER BY route_id LOOP
  PERFORM 1 FROM routes WHERE college_id=OLD.college_id AND id=r.route_id FOR UPDATE;
 END LOOP;
 IF EXISTS (SELECT 1 FROM route_stops rs JOIN transport_schedules s ON s.college_id=rs.college_id AND s.route_id=rs.route_id
   WHERE rs.college_id=OLD.college_id AND rs.stop_id=OLD.id AND s.status='PUBLISHED') THEN
  RAISE EXCEPTION 'Scheduled stop definition is immutable' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER scheduled_stop_guard BEFORE UPDATE ON stops FOR EACH ROW EXECUTE FUNCTION guard_scheduled_stop();
