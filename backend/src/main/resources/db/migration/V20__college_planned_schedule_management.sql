-- Existing schedule inventory, exclusion and V8 serialization remain authoritative.
DO $$ BEGIN
 IF NOT EXISTS(SELECT 1 FROM pg_roles WHERE rolname='campusride_schedule_writer' AND NOT rolcanlogin AND NOT rolinherit AND NOT rolsuper AND NOT rolcreaterole AND NOT rolcreatedb AND NOT rolbypassrls)
 OR pg_has_role('campusride_runtime','campusride_schedule_writer','MEMBER') THEN
  RAISE EXCEPTION 'Reviewed restricted schedule-writer setup required';
 END IF;
END $$;
ALTER TABLE public.transport_schedules
 ADD COLUMN management_version bigint NOT NULL DEFAULT 0 CHECK(management_version>=0),
 ADD COLUMN managed_by_staff boolean NOT NULL DEFAULT false,
 ADD CONSTRAINT managed_schedule_finite CHECK(NOT managed_by_staff OR effective_through IS NOT NULL);
CREATE TABLE public.schedule_management_events(
 id uuid PRIMARY KEY,college_id uuid NOT NULL,schedule_id uuid NOT NULL,actor_staff_id uuid NOT NULL,
 action varchar(16) NOT NULL CHECK(action IN ('CREATE','UPDATE','PUBLISH')),
 decision_at timestamptz NOT NULL,previous_version bigint,resulting_version bigint NOT NULL,
 reason varchar(500),before_snapshot jsonb,after_snapshot jsonb NOT NULL CHECK(jsonb_typeof(after_snapshot)='object'),
 UNIQUE(college_id,id),UNIQUE(college_id,schedule_id,resulting_version),
 CHECK((action='CREATE' AND previous_version IS NULL AND resulting_version=0 AND before_snapshot IS NULL AND reason IS NULL)
 OR(action IN ('UPDATE','PUBLISH') AND previous_version>=0 AND resulting_version=previous_version+1 AND before_snapshot IS NOT NULL
 AND reason IS NOT NULL AND length(btrim(reason)) BETWEEN 3 AND 500 AND reason !~ '[[:cntrl:]]')),
 FOREIGN KEY(college_id,schedule_id) REFERENCES public.transport_schedules(college_id,id),
 FOREIGN KEY(college_id,actor_staff_id) REFERENCES public.staff_accounts(college_id,id)
);
CREATE TABLE public.schedule_management_requests(
 college_id uuid NOT NULL,actor_staff_id uuid NOT NULL,request_key uuid NOT NULL,
 payload jsonb NOT NULL,event_id uuid NOT NULL,result jsonb NOT NULL,
 PRIMARY KEY(college_id,actor_staff_id,request_key),
 FOREIGN KEY(college_id,actor_staff_id) REFERENCES public.staff_accounts(college_id,id),
 FOREIGN KEY(college_id,event_id) REFERENCES public.schedule_management_events(college_id,id)
);
CREATE TRIGGER schedule_event_immutable BEFORE UPDATE OR DELETE ON public.schedule_management_events FOR EACH ROW EXECUTE FUNCTION public.lifecycle_append_only();
CREATE TRIGGER schedule_event_no_truncate BEFORE TRUNCATE ON public.schedule_management_events FOR EACH STATEMENT EXECUTE FUNCTION public.lifecycle_append_only();
CREATE TRIGGER schedule_request_immutable BEFORE UPDATE OR DELETE ON public.schedule_management_requests FOR EACH ROW EXECUTE FUNCTION public.lifecycle_append_only();
CREATE TRIGGER schedule_request_no_truncate BEFORE TRUNCATE ON public.schedule_management_requests FOR EACH STATEMENT EXECUTE FUNCTION public.lifecycle_append_only();
CREATE INDEX schedule_college_listing ON public.transport_schedules(college_id,created_at DESC,id DESC);
CREATE INDEX schedule_management_history ON public.schedule_management_events(college_id,schedule_id,resulting_version DESC);

CREATE FUNCTION public.guard_managed_schedule() RETURNS trigger LANGUAGE plpgsql SET search_path=pg_catalog,public,pg_temp AS $$
BEGIN
 IF TG_OP='DELETE' THEN
  IF OLD.managed_by_staff THEN RAISE EXCEPTION 'Managed schedules cannot be deleted' USING ERRCODE='23514'; END IF;
  RETURN OLD;
 END IF;
 IF TG_OP='INSERT' THEN
  IF NEW.managed_by_staff AND current_user<>'campusride_schedule_writer' THEN RAISE EXCEPTION 'Controlled schedule writer required' USING ERRCODE='42501'; END IF;
  RETURN NEW;
 END IF;
 IF NEW.managed_by_staff IS DISTINCT FROM OLD.managed_by_staff THEN RAISE EXCEPTION 'Schedule provenance is immutable' USING ERRCODE='23514'; END IF;
 IF OLD.managed_by_staff THEN
  IF (NEW.id,NEW.college_id,NEW.route_id,NEW.direction,NEW.created_at) IS DISTINCT FROM (OLD.id,OLD.college_id,OLD.route_id,OLD.direction,OLD.created_at)
  THEN RAISE EXCEPTION 'Managed schedule identity is immutable' USING ERRCODE='23514'; END IF;
  IF OLD.status='PUBLISHED' AND (NEW.effective_from,NEW.effective_through,NEW.status,NEW.management_version)
  IS DISTINCT FROM (OLD.effective_from,OLD.effective_through,OLD.status,OLD.management_version)
  THEN RAISE EXCEPTION 'Published managed schedule cannot be changed' USING ERRCODE='23514'; END IF;
  IF NEW.management_version IS DISTINCT FROM OLD.management_version AND
   (current_user<>'campusride_schedule_writer' OR NEW.management_version<>OLD.management_version+1)
  THEN RAISE EXCEPTION 'Controlled version update required' USING ERRCODE='42501'; END IF;
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER managed_schedule_guard BEFORE INSERT OR UPDATE OR DELETE ON public.transport_schedules FOR EACH ROW EXECUTE FUNCTION public.guard_managed_schedule();

CREATE FUNCTION public.planned_schedule_snapshot(cid uuid,sid uuid) RETURNS jsonb LANGUAGE sql STABLE SET search_path=pg_catalog,public,pg_temp AS $$
 SELECT to_jsonb(s)||jsonb_build_object('timezone',c.timezone,'routeCode',r.code,'routeName',r.name,
 'weekdays',coalesce((SELECT jsonb_agg(weekday ORDER BY weekday) FROM public.transport_schedule_days WHERE college_id=cid AND schedule_id=sid),'[]'::jsonb),
 'stops',coalesce((SELECT jsonb_agg(jsonb_build_object('routeStopId',rs.id,'code',st.code,'name',st.name,'order',rs.stop_order,'plannedTime',t.planned_time) ORDER BY rs.stop_order)
 FROM public.route_stops rs JOIN public.stops st ON (st.college_id,st.id)=(rs.college_id,rs.stop_id)
 LEFT JOIN public.transport_schedule_stop_times t ON (t.college_id,t.schedule_id,t.route_stop_id)=(cid,sid,rs.id)
 WHERE rs.college_id=cid AND rs.route_id=s.route_id),'[]'::jsonb))
 FROM public.transport_schedules s JOIN public.colleges c ON c.id=s.college_id
 JOIN public.routes r ON (r.college_id,r.id)=(s.college_id,s.route_id) WHERE s.college_id=cid AND s.id=sid
$$;
REVOKE ALL ON FUNCTION public.planned_schedule_snapshot(uuid,uuid) FROM PUBLIC;

-- Action-specific payloads; no arbitrary SQL, bus association or generic edit.
CREATE FUNCTION public.manage_planned_schedule(cid uuid,actor uuid,actor_version bigint,sid uuid,action text,key uuid,body jsonb)
RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog,public,pg_temp AS $$
DECLARE prior public.schedule_management_requests%ROWTYPE;s public.transport_schedules%ROWTYPE;
 staff public.staff_accounts%ROWTYPE;rid uuid;dir text;zone text;state text;grant_count integer;
 first_day date;last_day date;expected bigint;why text;decision timestamptz;today date;
 original jsonb;payload jsonb;result jsonb;event uuid:=gen_random_uuid();day_value jsonb;timing jsonb;
 wanted integer;actual integer;route_direction text;stop_record record;
BEGIN
 IF cid IS NULL OR actor IS NULL OR actor_version IS NULL OR key IS NULL OR body IS NULL OR jsonb_typeof(body)<>'object'
 OR action NOT IN ('CREATE','UPDATE','PUBLISH') OR action IS NULL THEN RAISE EXCEPTION 'INVALID_INPUT' USING ERRCODE='P2004'; END IF;
 IF (action='CREATE' AND (sid IS NOT NULL OR NOT body ?& ARRAY['routeId','direction','effectiveFrom','effectiveThrough','weekdays','stopTimes'] OR (SELECT count(*) FROM jsonb_object_keys(body))<>6))
 OR(action='UPDATE' AND (sid IS NULL OR NOT body ?& ARRAY['expectedVersion','reason','effectiveFrom','effectiveThrough','weekdays','stopTimes'] OR (SELECT count(*) FROM jsonb_object_keys(body))<>6))
 OR(action='PUBLISH' AND (sid IS NULL OR NOT body ?& ARRAY['expectedVersion','reason','confirmed'] OR (SELECT count(*) FROM jsonb_object_keys(body))<>3 OR body->'confirmed'<>'true'::jsonb))
 THEN RAISE EXCEPTION 'INVALID_INPUT' USING ERRCODE='P2004'; END IF;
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
 IF state<>'ACTIVE' OR route_direction IS NULL OR route_direction<>dir THEN RAISE EXCEPTION 'ROUTE_UNAVAILABLE' USING ERRCODE='P2005'; END IF;
 FOR stop_record IN SELECT st.id,st.status FROM public.stops st WHERE st.college_id=cid AND EXISTS
 (SELECT 1 FROM public.route_stops rs WHERE rs.college_id=cid AND rs.route_id=rid AND rs.stop_id=st.id) ORDER BY st.id FOR SHARE LOOP
  IF stop_record.status<>'ACTIVE' THEN RAISE EXCEPTION 'STOP_INACTIVE' USING ERRCODE='P2005'; END IF;
 END LOOP;
 IF action<>'CREATE' THEN
  SELECT * INTO s FROM public.transport_schedules WHERE college_id=cid AND id=sid FOR UPDATE;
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
 INSERT INTO public.schedule_management_events VALUES(event,cid,sid,actor,action,decision,CASE WHEN action='CREATE' THEN NULL ELSE expected-1 END,expected,why,original,public.planned_schedule_snapshot(cid,sid));
 result:=jsonb_build_object('scheduleId',sid,'managementVersion',expected,'replay',false);
 INSERT INTO public.schedule_management_requests VALUES(cid,actor,key,payload,event,result);
 RETURN result;
EXCEPTION WHEN invalid_text_representation OR datetime_field_overflow OR invalid_datetime_format OR numeric_value_out_of_range THEN
 RAISE EXCEPTION 'INVALID_INPUT' USING ERRCODE='P2004';
END $$;

GRANT USAGE ON SCHEMA public TO campusride_schedule_writer;
GRANT SELECT ON public.colleges,public.staff_accounts,public.staff_role_grants,public.routes,public.stops,public.route_stops,
 public.student_bus_assignments,public.route_events,public.transport_schedules,public.transport_schedule_days,public.transport_schedule_stop_times,public.transport_schedule_exceptions,
 public.schedule_management_events,public.schedule_management_requests TO campusride_schedule_writer;
GRANT UPDATE(schedule_guard) ON public.colleges TO campusride_schedule_writer;
GRANT UPDATE(id) ON public.staff_accounts,public.staff_role_grants TO campusride_schedule_writer;
GRANT UPDATE(status) ON public.routes TO campusride_schedule_writer;
GRANT UPDATE(route_guard) ON public.stops TO campusride_schedule_writer;
GRANT INSERT(id,college_id,route_id,direction,effective_from,effective_through,managed_by_staff) ON public.transport_schedules TO campusride_schedule_writer;
GRANT UPDATE(effective_from,effective_through,status,management_version,detail_guard) ON public.transport_schedules TO campusride_schedule_writer;
GRANT INSERT,DELETE ON public.transport_schedule_days,public.transport_schedule_stop_times TO campusride_schedule_writer;
GRANT INSERT ON public.schedule_management_events,public.schedule_management_requests TO campusride_schedule_writer;
GRANT EXECUTE ON FUNCTION public.planned_schedule_snapshot(uuid,uuid) TO campusride_schedule_writer;
GRANT SELECT ON public.schedule_management_events,public.schedule_management_requests TO campusride_runtime;
REVOKE ALL ON FUNCTION public.manage_planned_schedule(uuid,uuid,bigint,uuid,text,uuid,jsonb) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.manage_planned_schedule(uuid,uuid,bigint,uuid,text,uuid,jsonb) TO campusride_runtime;
GRANT CREATE ON SCHEMA public TO campusride_schedule_writer;
ALTER FUNCTION public.manage_planned_schedule(uuid,uuid,bigint,uuid,text,uuid,jsonb) OWNER TO campusride_schedule_writer;
REVOKE CREATE ON SCHEMA public FROM campusride_schedule_writer;
