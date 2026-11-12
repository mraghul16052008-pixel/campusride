ALTER TABLE transport_schedules ADD CONSTRAINT schedule_route_direction_key UNIQUE (college_id,route_id,direction,id);
CREATE TABLE college_service_closures (
 id UUID PRIMARY KEY, college_id UUID NOT NULL REFERENCES colleges(id), service_date DATE NOT NULL CHECK (isfinite(service_date)),
 reason VARCHAR(200), status VARCHAR(16) NOT NULL DEFAULT 'DRAFT' CHECK(status IN ('DRAFT','PUBLISHED')),
 created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX one_published_closure ON college_service_closures(college_id,service_date) WHERE status='PUBLISHED';
CREATE TABLE transport_schedule_exceptions (
 id UUID PRIMARY KEY, college_id UUID NOT NULL, route_id UUID NOT NULL,
 direction VARCHAR(16) NOT NULL CHECK(direction IN ('INBOUND','OUTBOUND')),
 service_date DATE NOT NULL CHECK(isfinite(service_date)), kind VARCHAR(16) NOT NULL CHECK(kind IN ('CANCELLED','SPECIAL')),
 schedule_id UUID, reason VARCHAR(200), status VARCHAR(16) NOT NULL DEFAULT 'DRAFT' CHECK(status IN ('DRAFT','PUBLISHED')),
 created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 UNIQUE(college_id,route_id,id),
 CHECK ((kind='SPECIAL' AND schedule_id IS NOT NULL) OR (kind='CANCELLED' AND schedule_id IS NULL)),
 FOREIGN KEY (college_id,route_id) REFERENCES routes(college_id,id),
 FOREIGN KEY (college_id,route_id,direction,schedule_id) REFERENCES transport_schedules(college_id,route_id,direction,id)
);
CREATE UNIQUE INDEX one_published_exception ON transport_schedule_exceptions(college_id,route_id,direction,service_date) WHERE status='PUBLISHED';
CREATE TABLE transport_schedule_exception_stop_times (
 college_id UUID NOT NULL, route_id UUID NOT NULL, exception_id UUID NOT NULL, route_stop_id UUID NOT NULL,
 planned_time TIME WITHOUT TIME ZONE NOT NULL CHECK(planned_time < TIME '24:00:00'),
 PRIMARY KEY(college_id,exception_id,route_stop_id),
 FOREIGN KEY(college_id,route_id,exception_id) REFERENCES transport_schedule_exceptions(college_id,route_id,id),
 FOREIGN KEY(college_id,route_id,route_stop_id) REFERENCES route_stops(college_id,route_id,id)
);
CREATE FUNCTION guard_service_closure() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
 IF TG_OP='DELETE' THEN
  IF OLD.status='PUBLISHED' THEN RAISE EXCEPTION 'Published closure is immutable' USING ERRCODE='23514'; END IF;
  RETURN OLD;
 END IF;
 IF TG_OP='INSERT' AND NEW.status<>'DRAFT' THEN RAISE EXCEPTION 'Create closure as draft' USING ERRCODE='23514'; END IF;
 IF TG_OP='UPDATE' AND OLD.status='PUBLISHED' THEN RAISE EXCEPTION 'Published closure is immutable' USING ERRCODE='23514'; END IF;
 IF NEW.status='PUBLISHED' THEN
  UPDATE colleges SET schedule_guard=schedule_guard+1 WHERE id=NEW.college_id;
  IF NEW.service_date<schedule_local_today(NEW.college_id) THEN RAISE EXCEPTION 'Cannot publish past closure' USING ERRCODE='23514'; END IF;
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER closure_guard BEFORE INSERT OR UPDATE OR DELETE ON college_service_closures FOR EACH ROW EXECUTE FUNCTION guard_service_closure();
CREATE FUNCTION guard_schedule_exception() RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE s transport_schedules%ROWTYPE;
BEGIN
 IF TG_OP='DELETE' THEN
  IF OLD.status='PUBLISHED' THEN RAISE EXCEPTION 'Published exception is immutable' USING ERRCODE='23514'; END IF;
  RETURN OLD;
 END IF;
 IF TG_OP='INSERT' AND NEW.status<>'DRAFT' THEN RAISE EXCEPTION 'Create exception as draft' USING ERRCODE='23514'; END IF;
 IF TG_OP='UPDATE' AND OLD.status='PUBLISHED' THEN RAISE EXCEPTION 'Published exception is immutable' USING ERRCODE='23514'; END IF;
 IF NEW.status='PUBLISHED' THEN
  UPDATE colleges SET schedule_guard=schedule_guard+1 WHERE id=NEW.college_id;
  IF NEW.service_date<schedule_local_today(NEW.college_id) THEN RAISE EXCEPTION 'Cannot publish past exception' USING ERRCODE='23514'; END IF;
  IF NEW.kind='SPECIAL' THEN
   SELECT * INTO s FROM transport_schedules WHERE college_id=NEW.college_id AND route_id=NEW.route_id AND direction=NEW.direction AND id=NEW.schedule_id FOR UPDATE;
   IF NOT FOUND OR s.status<>'PUBLISHED' OR NEW.service_date<s.effective_from OR (s.effective_through IS NOT NULL AND NEW.service_date>s.effective_through) THEN
    RAISE EXCEPTION 'Special schedule requires an applicable published schedule' USING ERRCODE='23514'; END IF;
   IF NOT EXISTS (SELECT 1 FROM transport_schedule_exception_stop_times WHERE college_id=NEW.college_id AND exception_id=NEW.id) THEN
    RAISE EXCEPTION 'Special schedule needs explicit stop times' USING ERRCODE='23514'; END IF;
   IF EXISTS (SELECT 1 FROM (SELECT t.planned_time,lag(t.planned_time) OVER (ORDER BY rs.stop_order) previous_time
    FROM transport_schedule_exception_stop_times t JOIN route_stops rs ON (rs.college_id,rs.route_id,rs.id)=(t.college_id,t.route_id,t.route_stop_id)
    WHERE t.college_id=NEW.college_id AND t.exception_id=NEW.id) ordered WHERE planned_time<=previous_time) THEN
    RAISE EXCEPTION 'Special stop times must strictly increase' USING ERRCODE='23514'; END IF;
  ELSIF EXISTS (SELECT 1 FROM transport_schedule_exception_stop_times WHERE college_id=NEW.college_id AND exception_id=NEW.id) THEN
   RAISE EXCEPTION 'Cancellation cannot have stop times' USING ERRCODE='23514';
  END IF;
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER schedule_exception_guard BEFORE INSERT OR UPDATE OR DELETE ON transport_schedule_exceptions FOR EACH ROW EXECUTE FUNCTION guard_schedule_exception();
CREATE FUNCTION guard_exception_times() RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE cid UUID; eid UUID; state TEXT;
BEGIN
 IF TG_OP='DELETE' THEN cid:=OLD.college_id; eid:=OLD.exception_id; ELSE cid:=NEW.college_id; eid:=NEW.exception_id; END IF;
 IF TG_OP='UPDATE' AND (NEW.college_id,NEW.exception_id) IS DISTINCT FROM (OLD.college_id,OLD.exception_id) THEN
  RAISE EXCEPTION 'Moving exception times is not allowed' USING ERRCODE='23514'; END IF;
 SELECT status INTO state FROM transport_schedule_exceptions WHERE college_id=cid AND id=eid FOR UPDATE;
 IF state='PUBLISHED' THEN RAISE EXCEPTION 'Published exception times are immutable' USING ERRCODE='23514'; END IF;
 IF TG_OP='DELETE' THEN RETURN OLD; ELSE RETURN NEW; END IF;
END $$;
CREATE TRIGGER exception_times_guard BEFORE INSERT OR UPDATE OR DELETE ON transport_schedule_exception_stop_times FOR EACH ROW EXECUTE FUNCTION guard_exception_times();
CREATE FUNCTION guard_schedule_exception_history() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
 IF OLD.status='PUBLISHED' AND NEW.effective_through IS DISTINCT FROM OLD.effective_through AND EXISTS (
  SELECT 1 FROM transport_schedule_exceptions WHERE college_id=OLD.college_id AND schedule_id=OLD.id AND status='PUBLISHED' AND service_date>NEW.effective_through
 ) THEN RAISE EXCEPTION 'Schedule closure would invalidate a published special schedule' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER schedule_exception_history BEFORE UPDATE ON transport_schedules FOR EACH ROW EXECUTE FUNCTION guard_schedule_exception_history();
CREATE FUNCTION guard_schedule_timezone() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
 IF NEW.timezone IS DISTINCT FROM OLD.timezone AND (
  EXISTS (SELECT 1 FROM transport_schedules WHERE college_id=OLD.id AND status='PUBLISHED') OR
  EXISTS (SELECT 1 FROM college_service_closures WHERE college_id=OLD.id AND status='PUBLISHED') OR
  EXISTS (SELECT 1 FROM transport_schedule_exceptions WHERE college_id=OLD.id AND status='PUBLISHED')
 ) THEN RAISE EXCEPTION 'College time zone with published schedule history is immutable' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER schedule_timezone_guard BEFORE UPDATE OF timezone ON colleges FOR EACH ROW EXECUTE FUNCTION guard_schedule_timezone();
