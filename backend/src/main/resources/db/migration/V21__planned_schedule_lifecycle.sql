-- Forward-only Phase 2.21. Flyway owns the transaction; V1-V20 are immutable.
-- Deliberately independent of the connection's first schema. No fixture/clock hooks.
SET LOCAL search_path=pg_catalog,public,pg_temp;
DO $$ BEGIN
 IF current_user<>'campusride_migrator' OR NOT EXISTS(
  SELECT FROM pg_roles WHERE rolname=current_user AND NOT rolsuper AND NOT rolinherit
    AND NOT rolcreaterole AND NOT rolcreatedb AND NOT rolbypassrls)
 OR (SELECT proowner FROM pg_proc WHERE oid='public.manage_planned_schedule(uuid,uuid,bigint,uuid,text,uuid,jsonb)'::regprocedure)<>'campusride_schedule_writer'::regrole
 OR pg_has_role('campusride_runtime','campusride_schedule_writer','MEMBER')
 THEN RAISE EXCEPTION 'Reviewed non-superuser migration and restricted schedule-writer setup required'; END IF;
END $$;

SET LOCAL lock_timeout='2s';
ALTER TABLE public.transport_schedules
 ADD COLUMN withdrawn_at timestamptz,
 ADD COLUMN superseded_by_schedule_id uuid,
 ADD CONSTRAINT lifecycle_publish_only CHECK (
   (withdrawn_at IS NULL AND superseded_by_schedule_id IS NULL)
   OR (managed_by_staff AND status='PUBLISHED' AND
       (superseded_by_schedule_id IS NULL OR (withdrawn_at IS NULL AND superseded_by_schedule_id<>id)))),
 ADD CONSTRAINT successor_scope FOREIGN KEY(college_id,route_id,direction,superseded_by_schedule_id)
  REFERENCES public.transport_schedules(college_id,route_id,direction,id),
 ADD CONSTRAINT successor_once UNIQUE (college_id,superseded_by_schedule_id);
DO $ddl$
DECLARE old_name text;
BEGIN
 SELECT conname INTO STRICT old_name FROM pg_constraint
 WHERE conrelid='public.transport_schedules'::regclass AND contype='x';
 EXECUTE format('ALTER TABLE public.transport_schedules DROP CONSTRAINT %I',old_name);
END $ddl$;
ALTER TABLE public.transport_schedules ADD CONSTRAINT schedule_applicable_overlap EXCLUDE USING gist
 (college_id WITH =,route_id WITH =,direction WITH =,daterange(effective_from,effective_through,'[]') WITH &&)
 WHERE (status='PUBLISHED' AND withdrawn_at IS NULL);
DO $ddl$
DECLARE con record;
BEGIN
 FOR con IN SELECT conname FROM pg_constraint WHERE conrelid='public.schedule_management_events'::regclass
  AND contype='c' AND pg_get_constraintdef(oid) LIKE '%action%' LOOP
  EXECUTE format('ALTER TABLE public.schedule_management_events DROP CONSTRAINT %I',con.conname);
 END LOOP;
END $ddl$;
ALTER TABLE public.schedule_management_events ADD COLUMN related_schedule_id uuid,
 ADD CONSTRAINT event_related_schedule FOREIGN KEY(college_id,related_schedule_id) REFERENCES public.transport_schedules(college_id,id),
 ADD CONSTRAINT valid_event_action CHECK(
   (action='CREATE' AND previous_version IS NULL AND resulting_version=0 AND before_snapshot IS NULL AND reason IS NULL)
   OR (action IN ('UPDATE','PUBLISH','CLOSE','WITHDRAW','SUPERSEDE') AND previous_version IS NOT NULL
      AND previous_version>=0 AND resulting_version=previous_version+1 AND before_snapshot IS NOT NULL
      AND reason IS NOT NULL AND length(btrim(reason)) BETWEEN 3 AND 500 AND reason !~ '[[:cntrl:]]'));
GRANT UPDATE(withdrawn_at,superseded_by_schedule_id) ON public.transport_schedules TO campusride_schedule_writer;

CREATE OR REPLACE FUNCTION public.guard_managed_schedule() RETURNS trigger LANGUAGE plpgsql SET search_path=pg_catalog,public,pg_temp AS $$
BEGIN
 IF TG_OP='DELETE' THEN
  IF OLD.managed_by_staff THEN RAISE EXCEPTION 'Managed schedules cannot be deleted' USING ERRCODE='23514'; END IF;
  RETURN OLD;
 END IF;
 IF TG_OP='INSERT' THEN
  IF NEW.withdrawn_at IS NOT NULL OR NEW.superseded_by_schedule_id IS NOT NULL THEN
   RAISE EXCEPTION 'Lifecycle metadata must be initialized by a transition' USING ERRCODE='23514';
  END IF;
  IF NEW.managed_by_staff AND current_user<>'campusride_schedule_writer' THEN RAISE EXCEPTION 'Controlled schedule writer required' USING ERRCODE='42501'; END IF;
  RETURN NEW;
 END IF;
 IF NEW.managed_by_staff IS DISTINCT FROM OLD.managed_by_staff THEN RAISE EXCEPTION 'Schedule provenance is immutable' USING ERRCODE='23514'; END IF;
 IF OLD.managed_by_staff THEN
  IF (NEW.id,NEW.college_id,NEW.route_id,NEW.direction,NEW.created_at) IS DISTINCT FROM (OLD.id,OLD.college_id,OLD.route_id,OLD.direction,OLD.created_at)
  THEN RAISE EXCEPTION 'Managed schedule identity is immutable' USING ERRCODE='23514'; END IF;
  IF (NEW.effective_through,NEW.withdrawn_at,NEW.superseded_by_schedule_id,NEW.management_version)
       IS DISTINCT FROM (OLD.effective_through,OLD.withdrawn_at,OLD.superseded_by_schedule_id,OLD.management_version)
       AND OLD.status='PUBLISHED' THEN
   IF current_user<>'campusride_schedule_writer' OR OLD.withdrawn_at IS NOT NULL
       OR OLD.superseded_by_schedule_id IS NOT NULL OR NEW.management_version<>OLD.management_version+1
       OR NEW.status<>OLD.status OR NEW.effective_from<>OLD.effective_from OR NEW.detail_guard<>OLD.detail_guard
       OR NOT ((NEW.withdrawn_at IS NOT NULL AND NEW.effective_through=OLD.effective_through AND NEW.superseded_by_schedule_id IS NULL)
               OR (NEW.withdrawn_at IS NULL AND NEW.effective_through<OLD.effective_through)) THEN
    RAISE EXCEPTION 'Invalid managed lifecycle transition' USING ERRCODE='23514';
   END IF;
  ELSIF OLD.status='PUBLISHED' AND (NEW.effective_from,NEW.status) IS DISTINCT FROM (OLD.effective_from,OLD.status) THEN
   RAISE EXCEPTION 'Published managed schedule cannot be changed' USING ERRCODE='23514';
  END IF;
  IF NEW.management_version IS DISTINCT FROM OLD.management_version AND
   (current_user<>'campusride_schedule_writer' OR NEW.management_version<>OLD.management_version+1)
  THEN RAISE EXCEPTION 'Controlled version update required' USING ERRCODE='42501'; END IF;
 END IF;
 RETURN NEW;
END $$;
CREATE OR REPLACE FUNCTION public.guard_schedule() RETURNS TRIGGER LANGUAGE plpgsql SECURITY INVOKER SET search_path=pg_catalog,public,pg_temp AS $$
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
  IF OLD.managed_by_staff AND NEW.withdrawn_at IS NOT NULL AND OLD.withdrawn_at IS NULL
   AND current_user='campusride_schedule_writer'
   AND NEW.management_version=OLD.management_version+1
   AND (NEW.id,NEW.college_id,NEW.route_id,NEW.direction,NEW.effective_from,NEW.effective_through,NEW.status,NEW.created_at,NEW.detail_guard)
       IS NOT DISTINCT FROM (OLD.id,OLD.college_id,OLD.route_id,OLD.direction,OLD.effective_from,OLD.effective_through,OLD.status,OLD.created_at,OLD.detail_guard)
   AND NOT EXISTS(SELECT FROM public.transport_schedule_exceptions e WHERE e.college_id=OLD.college_id AND e.schedule_id=OLD.id AND e.status='PUBLISHED') THEN
   RETURN NEW;
  END IF;
  today:=public.schedule_local_today(OLD.college_id);
  IF (NEW.id,NEW.college_id,NEW.route_id,NEW.direction,NEW.effective_from,NEW.status,NEW.created_at,NEW.detail_guard)
    IS DISTINCT FROM (OLD.id,OLD.college_id,OLD.route_id,OLD.direction,OLD.effective_from,OLD.status,OLD.created_at,OLD.detail_guard)
    OR NEW.effective_through IS NULL OR NEW.effective_through<today
    OR (OLD.effective_through IS NOT NULL AND NEW.effective_through>=OLD.effective_through) THEN
   RAISE EXCEPTION 'Only future closure of published schedule is permitted' USING ERRCODE='23514';
  END IF;
  RETURN NEW;
 END IF;
 IF NEW.status='PUBLISHED' THEN
  UPDATE public.colleges SET schedule_guard=schedule_guard+1 WHERE id=NEW.college_id;
  today:=public.schedule_local_today(NEW.college_id);
  IF NEW.effective_from<today THEN RAISE EXCEPTION 'Cannot publish a schedule into the past' USING ERRCODE='23514'; END IF;
  UPDATE public.routes SET status=status WHERE college_id=NEW.college_id AND id=NEW.route_id;
  IF NOT EXISTS (SELECT 1 FROM public.transport_schedule_days WHERE college_id=NEW.college_id AND schedule_id=NEW.id) THEN
   RAISE EXCEPTION 'Published schedule needs a service day' USING ERRCODE='23514'; END IF;
  IF NOT EXISTS (SELECT 1 FROM public.transport_schedule_stop_times WHERE college_id=NEW.college_id AND schedule_id=NEW.id) THEN
   RAISE EXCEPTION 'Published schedule needs an explicit stop time' USING ERRCODE='23514'; END IF;
  IF EXISTS (SELECT 1 FROM (SELECT t.planned_time,lag(t.planned_time) OVER (ORDER BY rs.stop_order) previous_time
   FROM public.transport_schedule_stop_times t JOIN public.route_stops rs ON (rs.college_id,rs.route_id,rs.id)=(t.college_id,t.route_id,t.route_stop_id)
   WHERE t.college_id=NEW.college_id AND t.schedule_id=NEW.id) ordered WHERE planned_time<=previous_time) THEN
   RAISE EXCEPTION 'Stop times must strictly increase in route order' USING ERRCODE='23514'; END IF;
 END IF;
 RETURN NEW;
END $$;
CREATE OR REPLACE FUNCTION public.guard_schedule_exception() RETURNS TRIGGER LANGUAGE plpgsql SECURITY INVOKER SET search_path=pg_catalog,public,pg_temp AS $$
DECLARE s public.transport_schedules%ROWTYPE;
BEGIN
 IF TG_OP='DELETE' THEN
  IF OLD.status='PUBLISHED' THEN RAISE EXCEPTION 'Published exception is immutable' USING ERRCODE='23514'; END IF;
  RETURN OLD;
 END IF;
 IF TG_OP='INSERT' AND NEW.status<>'DRAFT' THEN RAISE EXCEPTION 'Create exception as draft' USING ERRCODE='23514'; END IF;
 IF TG_OP='UPDATE' AND OLD.status='PUBLISHED' THEN RAISE EXCEPTION 'Published exception is immutable' USING ERRCODE='23514'; END IF;
 IF NEW.status='PUBLISHED' THEN
  UPDATE public.colleges SET schedule_guard=schedule_guard+1 WHERE id=NEW.college_id;
  IF NEW.service_date<public.schedule_local_today(NEW.college_id) THEN RAISE EXCEPTION 'Cannot publish past exception' USING ERRCODE='23514'; END IF;
  IF NEW.kind='SPECIAL' THEN
   UPDATE public.transport_schedules SET detail_guard=detail_guard+1 WHERE college_id=NEW.college_id AND route_id=NEW.route_id AND direction=NEW.direction AND id=NEW.schedule_id RETURNING * INTO s;
   IF NOT FOUND OR s.status<>'PUBLISHED' OR s.withdrawn_at IS NOT NULL OR NEW.service_date<s.effective_from OR (s.effective_through IS NOT NULL AND NEW.service_date>s.effective_through) THEN
    RAISE EXCEPTION 'Special schedule requires an applicable published schedule' USING ERRCODE='23514'; END IF;
   IF NOT EXISTS (SELECT 1 FROM public.transport_schedule_exception_stop_times WHERE college_id=NEW.college_id AND exception_id=NEW.id) THEN
    RAISE EXCEPTION 'Special schedule needs explicit stop times' USING ERRCODE='23514'; END IF;
   IF EXISTS (SELECT 1 FROM (SELECT t.planned_time,lag(t.planned_time) OVER (ORDER BY rs.stop_order) previous_time
    FROM public.transport_schedule_exception_stop_times t JOIN public.route_stops rs ON (rs.college_id,rs.route_id,rs.id)=(t.college_id,t.route_id,t.route_stop_id)
    WHERE t.college_id=NEW.college_id AND t.exception_id=NEW.id) ordered WHERE planned_time<=previous_time) THEN
    RAISE EXCEPTION 'Special stop times must strictly increase' USING ERRCODE='23514'; END IF;
  ELSIF EXISTS (SELECT 1 FROM public.transport_schedule_exception_stop_times WHERE college_id=NEW.college_id AND exception_id=NEW.id) THEN
   RAISE EXCEPTION 'Cancellation cannot have stop times' USING ERRCODE='23514';
  END IF;
 END IF;
 RETURN NEW;
END $$;
GRANT CREATE ON SCHEMA public TO campusride_schedule_writer;
SET LOCAL ROLE campusride_schedule_writer;
CREATE OR REPLACE FUNCTION public.manage_planned_schedule(cid uuid,actor uuid,actor_version bigint,sid uuid,action text,key uuid,body jsonb)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog,public,pg_temp AS $$
DECLARE prior public.schedule_management_requests%ROWTYPE;s public.transport_schedules%ROWTYPE;
 staff public.staff_accounts%ROWTYPE;rid uuid;dir text;zone text;state text;grant_count integer;
 first_day date;last_day date;expected bigint;why text;decision timestamptz;today date;
 original jsonb;payload jsonb;result jsonb;event uuid:=gen_random_uuid();day_value jsonb;timing jsonb;
 successor public.transport_schedules%ROWTYPE; next_id uuid; next_version bigint; next_event uuid; next_before jsonb; lifecycle boolean; wanted integer;actual integer;route_direction text;stop_record record;
BEGIN
 IF cid IS NULL OR actor IS NULL OR actor_version IS NULL OR key IS NULL OR body IS NULL OR jsonb_typeof(body)<>'object'
 OR action NOT IN ('CREATE','UPDATE','PUBLISH','CLOSE','WITHDRAW','SUPERSEDE') OR action IS NULL THEN RAISE EXCEPTION 'INVALID_INPUT' USING ERRCODE='P2004'; END IF;
 IF (action='CREATE' AND (sid IS NOT NULL OR NOT body ?& ARRAY['routeId','direction','effectiveFrom','effectiveThrough','weekdays','stopTimes'] OR (SELECT count(*) FROM jsonb_object_keys(body))<>6))
 OR(action='UPDATE' AND (sid IS NULL OR NOT body ?& ARRAY['expectedVersion','reason','effectiveFrom','effectiveThrough','weekdays','stopTimes'] OR (SELECT count(*) FROM jsonb_object_keys(body))<>6))
 OR(action='PUBLISH' AND (sid IS NULL OR NOT body ?& ARRAY['expectedVersion','reason','confirmed'] OR (SELECT count(*) FROM jsonb_object_keys(body))<>3 OR body->'confirmed'<>'true'::jsonb))
 THEN RAISE EXCEPTION 'INVALID_INPUT' USING ERRCODE='P2004'; END IF;
 lifecycle:=action IN ('CLOSE','WITHDRAW','SUPERSEDE');
 IF lifecycle AND (sid IS NULL OR body->'confirmed' IS DISTINCT FROM 'true'::jsonb
   OR NOT body ?& ARRAY['confirmed','expectedVersion','reason']
   OR (SELECT count(*) FROM jsonb_object_keys(body))<>CASE action WHEN 'CLOSE' THEN 4 WHEN 'SUPERSEDE' THEN 5 ELSE 3 END
   OR (action='CLOSE' AND (jsonb_typeof(body->'lastEffectiveDate') IS DISTINCT FROM 'string' OR body->>'lastEffectiveDate' !~ '^\d{4}-\d{2}-\d{2}$'))
   OR (action='SUPERSEDE' AND (jsonb_typeof(body->'successorDraftId') IS DISTINCT FROM 'string'
     OR jsonb_typeof(body->'expectedSuccessorVersion') IS DISTINCT FROM 'number' OR body->>'expectedSuccessorVersion' !~ '^[0-9]+$')))
 THEN RAISE EXCEPTION 'INVALID_INPUT' USING ERRCODE='P2004'; END IF;
 IF action='SUPERSEDE' THEN next_id:=(body->>'successorDraftId')::uuid; END IF;
 payload:=jsonb_build_array(action,sid,body);
 PERFORM pg_advisory_xact_lock(hashtextextended('schedule:'||cid::text||':'||actor::text||':'||key::text,20));
 -- No shared-to-exclusive upgrade on college publication guard. Grant before account matches V15.
 SELECT c.status,c.timezone INTO state,zone FROM public.colleges c WHERE c.id=cid FOR NO KEY UPDATE;
 IF state IS DISTINCT FROM 'ACTIVE' THEN RAISE EXCEPTION 'UNAUTHENTICATED' USING ERRCODE='P2001'; END IF;
 PERFORM 1 FROM public.staff_role_grants g WHERE g.college_id=cid AND g.staff_id=actor AND g.role_code='TRANSPORT_ADMIN' AND g.revoked_at IS NULL FOR SHARE;
 GET DIAGNOSTICS grant_count=ROW_COUNT;
 SELECT * INTO staff FROM public.staff_accounts a WHERE a.college_id=cid AND a.id=actor FOR SHARE;
 IF NOT FOUND OR grant_count<>1 OR staff.status<>'ACTIVE' OR staff.session_version<>actor_version OR staff.password_hash IS NULL OR staff.email_verified_at IS NULL
 THEN RAISE EXCEPTION 'UNAUTHENTICATED' USING ERRCODE='P2001'; END IF;
 SELECT * INTO prior FROM public.schedule_management_requests q WHERE q.college_id=cid AND q.actor_staff_id=actor AND q.request_key=key;
 IF FOUND THEN
  IF prior.payload<>payload THEN RAISE EXCEPTION 'IDEMPOTENCY_KEY_REUSED' USING ERRCODE='P2006'; END IF;
  RETURN prior.result||jsonb_build_object('replay',true);
 END IF;
 IF zone IS NULL OR NOT EXISTS(SELECT 1 FROM pg_timezone_names WHERE name=zone) THEN RAISE EXCEPTION 'TIMEZONE_NOT_CONFIGURED' USING ERRCODE='P2007'; END IF;
 IF action='CREATE' THEN
  IF jsonb_typeof(body->'routeId')<>'string' OR jsonb_typeof(body->'direction')<>'string' THEN RAISE EXCEPTION 'INVALID_INPUT' USING ERRCODE='P2004'; END IF;
  rid:=(body->>'routeId')::uuid;dir:=body->>'direction';
 ELSE
  SELECT * INTO s FROM public.transport_schedules WHERE college_id=cid AND id=sid;
  IF NOT FOUND THEN RAISE EXCEPTION 'NOT_FOUND' USING ERRCODE='P2002'; END IF;
  rid:=s.route_id;dir:=s.direction;
  IF jsonb_typeof(body->'expectedVersion')<>'number' OR body->>'expectedVersion' !~ '^[0-9]+$'
  OR jsonb_typeof(body->'reason')<>'string' THEN RAISE EXCEPTION 'INVALID_INPUT' USING ERRCODE='P2004'; END IF;
  expected:=(body->>'expectedVersion')::bigint;why:=btrim(body->>'reason');
  IF length(why) NOT BETWEEN 3 AND 500 OR why ~ '[[:cntrl:]]' THEN RAISE EXCEPTION 'INVALID_REASON' USING ERRCODE='P2004'; END IF;
 END IF;
 SELECT r.status,r.intended_direction INTO state,route_direction FROM public.routes r WHERE r.college_id=cid AND r.id=rid FOR UPDATE;
 IF NOT FOUND THEN RAISE EXCEPTION 'ROUTE_NOT_FOUND' USING ERRCODE='P2002'; END IF;
 PERFORM pg_advisory_xact_lock(hashtextextended(rid::text,17));
 IF (NOT lifecycle OR action='SUPERSEDE') AND (state<>'ACTIVE' OR route_direction IS NULL OR route_direction<>dir) THEN RAISE EXCEPTION 'ROUTE_UNAVAILABLE' USING ERRCODE='P2005'; END IF;
 IF NOT lifecycle OR action='SUPERSEDE' THEN
 FOR stop_record IN SELECT st.id,st.status FROM public.stops st WHERE st.college_id=cid AND EXISTS
 (SELECT 1 FROM public.route_stops rs WHERE rs.college_id=cid AND rs.route_id=rid AND rs.stop_id=st.id) ORDER BY st.id FOR SHARE LOOP
  IF stop_record.status<>'ACTIVE' THEN RAISE EXCEPTION 'STOP_INACTIVE' USING ERRCODE='P2005'; END IF;
 END LOOP;
 END IF;
 IF action<>'CREATE' THEN
  PERFORM 1 FROM public.transport_schedules WHERE college_id=cid AND (id=sid OR id=next_id) ORDER BY id FOR UPDATE;
  SELECT * INTO s FROM public.transport_schedules WHERE college_id=cid AND id=sid;
  IF lifecycle THEN
   IF NOT s.managed_by_staff OR s.status<>'PUBLISHED' OR s.withdrawn_at IS NOT NULL OR s.superseded_by_schedule_id IS NOT NULL
   THEN RAISE EXCEPTION 'NOT_ELIGIBLE' USING ERRCODE='P2101'; END IF;
   IF s.management_version<>expected THEN RAISE EXCEPTION 'STALE_SCHEDULE' USING ERRCODE='P2003'; END IF;
   original:=public.planned_schedule_snapshot(cid,sid);
   IF action='SUPERSEDE' THEN
    SELECT * INTO successor FROM public.transport_schedules WHERE college_id=cid AND id=next_id;
    IF NOT FOUND THEN RAISE EXCEPTION 'NOT_FOUND' USING ERRCODE='P2002'; END IF;
    IF NOT successor.managed_by_staff OR successor.status<>'DRAFT' OR (successor.route_id,successor.direction) IS DISTINCT FROM (rid,dir)
     OR successor.effective_through<>s.effective_through THEN RAISE EXCEPTION 'INVALID_SUCCESSOR' USING ERRCODE='P2101'; END IF;
    next_version:=(body->>'expectedSuccessorVersion')::bigint;
    IF successor.management_version<>next_version THEN RAISE EXCEPTION 'STALE_SUCCESSOR' USING ERRCODE='P2102'; END IF;
    IF NOT EXISTS(SELECT FROM public.transport_schedule_days d WHERE d.college_id=cid AND d.schedule_id=next_id
     AND ((d.weekday-extract(isodow FROM successor.effective_from)::integer+7)%7)<=(successor.effective_through-successor.effective_from))
    THEN RAISE EXCEPTION 'INCOMPLETE_SCHEDULE' USING ERRCODE='P2004'; END IF;
    last_day:=successor.effective_from-1;
    next_before:=public.planned_schedule_snapshot(cid,next_id);
   ELSIF action='CLOSE' THEN
    last_day:=(body->>'lastEffectiveDate')::date;
   END IF;
   IF EXISTS(SELECT FROM public.transport_schedule_exceptions e WHERE e.college_id=cid AND e.schedule_id=sid AND e.status='PUBLISHED'
        AND (action='WITHDRAW' OR e.service_date>last_day)) THEN RAISE EXCEPTION 'SPECIAL_CONFLICT' USING ERRCODE='P2103'; END IF;
   UPDATE public.colleges SET schedule_guard=schedule_guard+1 WHERE id=cid;
   decision:=clock_timestamp(); today:=(decision AT TIME ZONE zone)::date;
   IF (action='WITHDRAW' AND s.effective_from<=today)
      OR (action<>'WITHDRAW' AND (s.effective_from>today OR today>s.effective_through OR last_day<today OR last_day>=s.effective_through))
    THEN RAISE EXCEPTION 'INVALID_LIFECYCLE_DATE' USING ERRCODE='P2104'; END IF;
   IF action='WITHDRAW' THEN
    UPDATE public.transport_schedules SET withdrawn_at=decision,management_version=expected+1 WHERE id=sid AND college_id=cid;
   ELSE
    UPDATE public.transport_schedules SET effective_through=last_day,superseded_by_schedule_id=next_id,management_version=expected+1 WHERE id=sid AND college_id=cid;
   END IF;
   IF action='SUPERSEDE' THEN
    UPDATE public.transport_schedules SET status='PUBLISHED',management_version=next_version+1 WHERE id=next_id AND college_id=cid;
   END IF;
   INSERT INTO public.schedule_management_events(id,college_id,schedule_id,actor_staff_id,action,decision_at,previous_version,resulting_version,reason,before_snapshot,after_snapshot,related_schedule_id) VALUES(event,cid,sid,actor,action,decision,expected,expected+1,why,original,public.planned_schedule_snapshot(cid,sid),next_id);
   result:=jsonb_build_object('scheduleId',sid,'managementVersion',expected+1,'eventId',event,'decisionAt',decision,'replay',false);
   IF action='SUPERSEDE' THEN
    next_event:=gen_random_uuid();
    INSERT INTO public.schedule_management_events(id,college_id,schedule_id,actor_staff_id,action,decision_at,previous_version,resulting_version,reason,before_snapshot,after_snapshot,related_schedule_id) VALUES(next_event,cid,next_id,actor,'PUBLISH',decision,next_version,next_version+1,why,next_before,public.planned_schedule_snapshot(cid,next_id),sid);
    result:=result||jsonb_build_object('successorId',next_id,'successorVersion',next_version+1,'successorEventId',next_event);
   END IF;
   INSERT INTO public.schedule_management_requests(college_id,actor_staff_id,request_key,payload,event_id,result) VALUES(cid,actor,key,payload,event,result);
   RETURN result;
  END IF;
  IF NOT s.managed_by_staff OR s.status<>'DRAFT' THEN RAISE EXCEPTION 'NOT_EDITABLE' USING ERRCODE='P2008'; END IF;
  IF s.management_version<>expected THEN RAISE EXCEPTION 'STALE_SCHEDULE' USING ERRCODE='P2003'; END IF;
  original:=public.planned_schedule_snapshot(cid,sid);
 END IF;
 IF action IN ('CREATE','UPDATE') THEN
  IF jsonb_typeof(body->'effectiveFrom')<>'string' OR jsonb_typeof(body->'effectiveThrough')<>'string'
  OR body->>'effectiveFrom' !~ '^\d{4}-\d{2}-\d{2}$' OR body->>'effectiveThrough' !~ '^\d{4}-\d{2}-\d{2}$'
  OR jsonb_typeof(body->'weekdays')<>'array' OR jsonb_typeof(body->'stopTimes')<>'array'
  OR jsonb_array_length(body->'weekdays')>7 OR jsonb_array_length(body->'stopTimes')>100
  THEN RAISE EXCEPTION 'INVALID_INPUT' USING ERRCODE='P2004'; END IF;
  first_day:=(body->>'effectiveFrom')::date;last_day:=(body->>'effectiveThrough')::date;
  IF NOT isfinite(first_day) OR NOT isfinite(last_day) OR last_day<first_day THEN RAISE EXCEPTION 'INVALID_DATES' USING ERRCODE='P2004'; END IF;
  FOR day_value IN SELECT value FROM jsonb_array_elements(body->'weekdays') LOOP
   IF jsonb_typeof(day_value)<>'number' OR day_value::text !~ '^[1-7]$' THEN RAISE EXCEPTION 'INVALID_WEEKDAY' USING ERRCODE='P2004'; END IF;
  END LOOP;
  IF (SELECT count(*)<>count(DISTINCT value) FROM jsonb_array_elements(body->'weekdays')) THEN RAISE EXCEPTION 'DUPLICATE_WEEKDAY' USING ERRCODE='P2004'; END IF;
  FOR timing IN SELECT value FROM jsonb_array_elements(body->'stopTimes') LOOP
   IF jsonb_typeof(timing)<>'object' OR NOT timing ?& ARRAY['routeStopId','plannedTime'] OR (SELECT count(*) FROM jsonb_object_keys(timing))<>2
   OR jsonb_typeof(timing->'routeStopId')<>'string' OR jsonb_typeof(timing->'plannedTime')<>'string'
   OR timing->>'plannedTime' !~ '^([01][0-9]|2[0-3]):[0-5][0-9]$'
   OR NOT EXISTS(SELECT 1 FROM public.route_stops WHERE college_id=cid AND route_id=rid AND id=(timing->>'routeStopId')::uuid)
   THEN RAISE EXCEPTION 'INVALID_STOP_TIME' USING ERRCODE='P2004'; END IF;
  END LOOP;
  IF (SELECT count(*)<>count(DISTINCT value->>'routeStopId') FROM jsonb_array_elements(body->'stopTimes')) THEN RAISE EXCEPTION 'DUPLICATE_STOP' USING ERRCODE='P2004'; END IF;
  IF action='CREATE' THEN
   sid:=gen_random_uuid();
   INSERT INTO public.transport_schedules(id,college_id,route_id,direction,effective_from,effective_through,managed_by_staff) VALUES(sid,cid,rid,dir,first_day,last_day,true);
  ELSE
   UPDATE public.transport_schedules SET effective_from=first_day,effective_through=last_day,management_version=management_version+1 WHERE college_id=cid AND id=sid;
   DELETE FROM public.transport_schedule_days WHERE college_id=cid AND schedule_id=sid;
   DELETE FROM public.transport_schedule_stop_times WHERE college_id=cid AND schedule_id=sid;
  END IF;
  INSERT INTO public.transport_schedule_days SELECT cid,sid,value::text::smallint FROM jsonb_array_elements(body->'weekdays');
  INSERT INTO public.transport_schedule_stop_times SELECT cid,rid,sid,(value->>'routeStopId')::uuid,(value->>'plannedTime')::time FROM jsonb_array_elements(body->'stopTimes');
 END IF;
 IF EXISTS(SELECT 1 FROM (SELECT t.planned_time,lag(t.planned_time) OVER(ORDER BY rs.stop_order) prev
 FROM public.transport_schedule_stop_times t JOIN public.route_stops rs ON (rs.college_id,rs.route_id,rs.id)=(t.college_id,t.route_id,t.route_stop_id)
 WHERE t.college_id=cid AND t.schedule_id=sid) ordered WHERE planned_time<=prev)
 THEN RAISE EXCEPTION 'INVALID_TIME_ORDER' USING ERRCODE='P2004'; END IF;
 -- Capture operation time only after all required locks and validation; no production clock hook.
 decision:=clock_timestamp();today:=(decision AT TIME ZONE zone)::date;
 IF action='PUBLISH' THEN
  IF s.effective_from<today THEN RAISE EXCEPTION 'START_DATE_IN_PAST' USING ERRCODE='P2004'; END IF;
  SELECT count(*) INTO wanted FROM public.transport_schedule_days WHERE college_id=cid AND schedule_id=sid;
  SELECT count(*) INTO actual FROM public.transport_schedule_stop_times WHERE college_id=cid AND schedule_id=sid;
  IF wanted=0 OR actual=0 OR NOT EXISTS(SELECT 1 FROM public.transport_schedule_days d WHERE d.college_id=cid AND d.schedule_id=sid
   AND ((d.weekday-extract(isodow FROM s.effective_from)::integer+7)%7)<=(s.effective_through-s.effective_from))
  THEN RAISE EXCEPTION 'INCOMPLETE_SCHEDULE' USING ERRCODE='P2004'; END IF;
  UPDATE public.transport_schedules SET status='PUBLISHED',management_version=management_version+1 WHERE college_id=cid AND id=sid;
 END IF;
 SELECT management_version INTO expected FROM public.transport_schedules WHERE college_id=cid AND id=sid;
 INSERT INTO public.schedule_management_events(id,college_id,schedule_id,actor_staff_id,action,decision_at,previous_version,resulting_version,reason,before_snapshot,after_snapshot) VALUES(event,cid,sid,actor,action,decision,CASE WHEN action='CREATE' THEN NULL ELSE expected-1 END,expected,why,original,public.planned_schedule_snapshot(cid,sid));
 result:=jsonb_build_object('scheduleId',sid,'managementVersion',expected,'replay',false);
 INSERT INTO public.schedule_management_requests(college_id,actor_staff_id,request_key,payload,event_id,result) VALUES(cid,actor,key,payload,event,result);
 RETURN result;
EXCEPTION WHEN invalid_text_representation OR datetime_field_overflow OR invalid_datetime_format OR numeric_value_out_of_range THEN
 RAISE EXCEPTION 'INVALID_INPUT' USING ERRCODE='P2004';
END $$;
REVOKE ALL ON FUNCTION public.manage_planned_schedule(uuid,uuid,bigint,uuid,text,uuid,jsonb) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.manage_planned_schedule(uuid,uuid,bigint,uuid,text,uuid,jsonb) TO campusride_runtime;
RESET ROLE;
REVOKE CREATE ON SCHEMA public FROM campusride_schedule_writer;

-- Existing trigger bindings are preserved; callers cannot invoke trigger guards as APIs.
REVOKE ALL ON FUNCTION public.guard_managed_schedule(), public.guard_schedule(), public.guard_schedule_exception() FROM PUBLIC;
CREATE INDEX schedule_predecessor_lookup ON public.transport_schedules(college_id,superseded_by_schedule_id) WHERE superseded_by_schedule_id IS NOT NULL;
DO $$ BEGIN
 IF has_schema_privilege('campusride_schedule_writer','public','CREATE')
 OR has_any_column_privilege('campusride_runtime','public.transport_schedules','INSERT,UPDATE')
 OR has_table_privilege('campusride_runtime','public.transport_schedules','DELETE,TRUNCATE')
 OR has_function_privilege('campusride_lifecycle_writer','public.manage_planned_schedule(uuid,uuid,bigint,uuid,text,uuid,jsonb)','EXECUTE')
 THEN RAISE EXCEPTION 'Unexpected lifecycle privileges'; END IF;
END $$;
