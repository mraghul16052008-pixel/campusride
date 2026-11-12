-- Version bumps make concurrent child edits visible as row conflicts at repeatable read,
-- rather than relying solely on a row lock and an older transaction snapshot.
ALTER TABLE transport_schedules ADD COLUMN detail_guard BIGINT NOT NULL DEFAULT 0;
ALTER TABLE transport_schedule_exceptions ADD COLUMN detail_guard BIGINT NOT NULL DEFAULT 0;

CREATE OR REPLACE FUNCTION guard_schedule() RETURNS TRIGGER LANGUAGE plpgsql AS $$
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
  IF (NEW.id,NEW.college_id,NEW.route_id,NEW.direction,NEW.effective_from,NEW.effective_through,NEW.status,NEW.created_at)
     IS NOT DISTINCT FROM (OLD.id,OLD.college_id,OLD.route_id,OLD.direction,OLD.effective_from,OLD.effective_through,OLD.status,OLD.created_at)
     AND NEW.detail_guard=OLD.detail_guard+1 THEN RETURN NEW; END IF;
  today:=schedule_local_today(OLD.college_id);
  IF (NEW.id,NEW.college_id,NEW.route_id,NEW.direction,NEW.effective_from,NEW.status,NEW.created_at,NEW.detail_guard)
    IS DISTINCT FROM (OLD.id,OLD.college_id,OLD.route_id,OLD.direction,OLD.effective_from,OLD.status,OLD.created_at,OLD.detail_guard)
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
  IF EXISTS (SELECT 1 FROM (SELECT t.planned_time,lag(t.planned_time) OVER (ORDER BY rs.stop_order) previous_time
   FROM transport_schedule_stop_times t JOIN route_stops rs ON (rs.college_id,rs.route_id,rs.id)=(t.college_id,t.route_id,t.route_stop_id)
   WHERE t.college_id=NEW.college_id AND t.schedule_id=NEW.id) ordered WHERE planned_time<=previous_time) THEN
   RAISE EXCEPTION 'Stop times must strictly increase in route order' USING ERRCODE='23514'; END IF;
 END IF;
 RETURN NEW;
END $$;

CREATE OR REPLACE FUNCTION guard_schedule_children() RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE cid UUID; sid UUID; state TEXT;
BEGIN
 IF TG_OP='DELETE' THEN cid:=OLD.college_id; sid:=OLD.schedule_id; ELSE cid:=NEW.college_id; sid:=NEW.schedule_id; END IF;
 IF TG_OP='UPDATE' AND (NEW.college_id,NEW.schedule_id) IS DISTINCT FROM (OLD.college_id,OLD.schedule_id) THEN
  RAISE EXCEPTION 'Moving schedule children is not allowed' USING ERRCODE='23514'; END IF;
 UPDATE transport_schedules SET detail_guard=detail_guard+1 WHERE college_id=cid AND id=sid RETURNING status INTO state;
 IF state='PUBLISHED' THEN RAISE EXCEPTION 'Published schedule details are immutable' USING ERRCODE='23514'; END IF;
 IF TG_OP='DELETE' THEN RETURN OLD; ELSE RETURN NEW; END IF;
END $$;

CREATE OR REPLACE FUNCTION guard_exception_times() RETURNS TRIGGER LANGUAGE plpgsql AS $$
DECLARE cid UUID; eid UUID; state TEXT;
BEGIN
 IF TG_OP='DELETE' THEN cid:=OLD.college_id; eid:=OLD.exception_id; ELSE cid:=NEW.college_id; eid:=NEW.exception_id; END IF;
 IF TG_OP='UPDATE' AND (NEW.college_id,NEW.exception_id) IS DISTINCT FROM (OLD.college_id,OLD.exception_id) THEN
  RAISE EXCEPTION 'Moving exception times is not allowed' USING ERRCODE='23514'; END IF;
 UPDATE transport_schedule_exceptions SET detail_guard=detail_guard+1 WHERE college_id=cid AND id=eid RETURNING status INTO state;
 IF state='PUBLISHED' THEN RAISE EXCEPTION 'Published exception times are immutable' USING ERRCODE='23514'; END IF;
 IF TG_OP='DELETE' THEN RETURN OLD; ELSE RETURN NEW; END IF;
END $$;

CREATE OR REPLACE FUNCTION guard_schedule_exception() RETURNS TRIGGER LANGUAGE plpgsql AS $$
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
   UPDATE transport_schedules SET detail_guard=detail_guard+1 WHERE college_id=NEW.college_id AND route_id=NEW.route_id AND direction=NEW.direction AND id=NEW.schedule_id RETURNING * INTO s;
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
