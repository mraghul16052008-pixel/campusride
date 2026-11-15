-- Staff-recorded operations, not proof of vehicle movement. Forward-only; V1-V21 unchanged.
SET LOCAL search_path=pg_catalog,public,pg_temp;
SET LOCAL lock_timeout='2s';
DO $$ BEGIN
 IF current_user<>'campusride_migrator' OR NOT EXISTS(SELECT FROM pg_roles WHERE rolname=current_user AND NOT rolsuper AND NOT rolinherit AND NOT rolcreaterole AND NOT rolcreatedb AND NOT rolbypassrls)
 OR NOT EXISTS(SELECT FROM pg_roles WHERE rolname='campusride_trip_writer' AND NOT rolcanlogin AND NOT rolinherit AND NOT rolsuper AND NOT rolcreatedb AND NOT rolcreaterole AND NOT rolbypassrls)
 OR NOT pg_has_role(current_user,'campusride_trip_writer','MEMBER')
 OR EXISTS(SELECT FROM pg_auth_members WHERE member='campusride_trip_writer'::regrole)
 OR pg_has_role('campusride_runtime','campusride_trip_writer','MEMBER')
 OR has_schema_privilege('campusride_trip_writer','public','CREATE')
 OR EXISTS(SELECT FROM pg_namespace WHERE nspowner='campusride_trip_writer'::regrole)
 OR EXISTS(SELECT FROM pg_class WHERE relowner='campusride_trip_writer'::regrole)
 OR EXISTS(SELECT FROM pg_proc WHERE proowner='campusride_trip_writer'::regrole)
 THEN RAISE EXCEPTION 'Reviewed restricted trip-writer bootstrap required before V22'; END IF;
END $$;

CREATE TABLE public.transport_personnel(
 id uuid PRIMARY KEY,college_id uuid NOT NULL REFERENCES public.colleges(id),code varchar(64) NOT NULL,
 display_name varchar(200) NOT NULL CHECK(length(btrim(display_name)) BETWEEN 1 AND 200 AND display_name !~ '[[:cntrl:]]'),
 duties text[] NOT NULL CHECK(cardinality(duties)>0 AND duties=array_remove(ARRAY[CASE WHEN 'CONDUCTOR'=ANY(duties) THEN 'CONDUCTOR' END,CASE WHEN 'DRIVER'=ANY(duties) THEN 'DRIVER' END],NULL)),
 status text NOT NULL CHECK(status IN('ACTIVE','INACTIVE')),management_version bigint NOT NULL DEFAULT 0 CHECK(management_version>=0),
 created_at timestamptz NOT NULL,UNIQUE(college_id,id),UNIQUE(college_id,code),
 CHECK(code=upper(btrim(code)) AND code ~ '^[A-Z0-9][A-Z0-9_-]{0,63}$')
);
CREATE TABLE public.transport_trip_resources(
 id uuid PRIMARY KEY,college_id uuid NOT NULL,kind text NOT NULL CHECK(kind IN('BUS','PERSONNEL')),bus_id uuid,personnel_id uuid,
 available_after timestamptz NOT NULL DEFAULT '-infinity',UNIQUE(college_id,id),UNIQUE(college_id,id,kind),UNIQUE(college_id,bus_id),UNIQUE(college_id,personnel_id),
 CHECK((kind='BUS' AND bus_id IS NOT NULL AND personnel_id IS NULL) OR(kind='PERSONNEL' AND personnel_id IS NOT NULL AND bus_id IS NULL)),
 FOREIGN KEY(college_id,bus_id) REFERENCES public.buses(college_id,id),FOREIGN KEY(college_id,personnel_id) REFERENCES public.transport_personnel(college_id,id)
);
CREATE TABLE public.transport_trips(
 id uuid PRIMARY KEY,college_id uuid NOT NULL,bus_id uuid NOT NULL,route_id uuid NOT NULL,direction text NOT NULL CHECK(direction IN('INBOUND','OUTBOUND')),
 service_date date NOT NULL CHECK(isfinite(service_date) AND service_date BETWEEN DATE '2000-01-01' AND DATE '9999-12-31'),timezone text NOT NULL,
 source_schedule_id uuid NOT NULL,source_publication_event_id uuid NOT NULL,source_exception_id uuid,
 source_management_version bigint NOT NULL CHECK(source_management_version>=0),source_snapshot jsonb NOT NULL CHECK(jsonb_typeof(source_snapshot)='object'),
 source_fingerprint char(64) NOT NULL CHECK(source_fingerprint ~ '^[0-9a-f]{64}$'),snapshot_version integer NOT NULL DEFAULT 1 CHECK(snapshot_version=1),
 policy_version integer NOT NULL DEFAULT 1 CHECK(policy_version=1),scheduled_departure timestamptz NOT NULL,scheduled_arrival timestamptz NOT NULL,
 reservation_window tstzrange NOT NULL,state text NOT NULL CHECK(state IN('PLANNED','ACTIVE','COMPLETED','CANCELLED','ABORTED')),
 management_version bigint NOT NULL DEFAULT 0 CHECK(management_version>=0),
 driver_id uuid,conductor_id uuid,conductor_choice text NOT NULL DEFAULT 'UNREVIEWED' CHECK(conductor_choice IN('UNREVIEWED','ASSIGNED','NO_CONDUCTOR')),
 crew_snapshot jsonb,started_at timestamptz,ended_at timestamptz,created_at timestamptz NOT NULL,bus_snapshot jsonb NOT NULL,
 UNIQUE(college_id,id),UNIQUE(college_id,id,route_id),
 CHECK(scheduled_arrival-scheduled_departure BETWEEN interval '5 minutes' AND interval '6 hours'),
 CHECK(reservation_window=tstzrange(scheduled_departure-interval '10 minutes',scheduled_arrival+interval '10 minutes','[)')),
 CHECK((conductor_choice='ASSIGNED')=(conductor_id IS NOT NULL)),CHECK(conductor_id IS NULL OR conductor_id<>driver_id),
 CHECK((state IN('ACTIVE','COMPLETED','ABORTED'))=(started_at IS NOT NULL)),
 CHECK((state IN('COMPLETED','ABORTED'))=(ended_at IS NOT NULL)),CHECK(ended_at IS NULL OR ended_at>=started_at),
 CHECK(state NOT IN('ACTIVE','COMPLETED','ABORTED') OR (driver_id IS NOT NULL AND conductor_choice<>'UNREVIEWED' AND crew_snapshot IS NOT NULL)),
 FOREIGN KEY(college_id,bus_id) REFERENCES public.buses(college_id,id),
 FOREIGN KEY(college_id,route_id,direction,source_schedule_id) REFERENCES public.transport_schedules(college_id,route_id,direction,id),
 FOREIGN KEY(college_id,source_publication_event_id) REFERENCES public.schedule_management_events(college_id,id),
 FOREIGN KEY(college_id,route_id,source_exception_id) REFERENCES public.transport_schedule_exceptions(college_id,route_id,id),
 FOREIGN KEY(college_id,driver_id) REFERENCES public.transport_personnel(college_id,id),FOREIGN KEY(college_id,conductor_id) REFERENCES public.transport_personnel(college_id,id)
);
CREATE TABLE public.transport_trip_stops(
 college_id uuid NOT NULL,trip_id uuid NOT NULL,route_id uuid NOT NULL,route_stop_id uuid NOT NULL,stop_id uuid NOT NULL,
 stop_order integer NOT NULL CHECK(stop_order>0),code_snapshot text NOT NULL,name_snapshot text NOT NULL,scheduled_time time,scheduled_instant timestamptz,
 PRIMARY KEY(college_id,trip_id,route_stop_id),UNIQUE(college_id,trip_id,stop_order),
 CHECK((scheduled_time IS NULL)=(scheduled_instant IS NULL)),
 FOREIGN KEY(college_id,trip_id,route_id) REFERENCES public.transport_trips(college_id,id,route_id),
 FOREIGN KEY(college_id,route_id,route_stop_id) REFERENCES public.route_stops(college_id,route_id,id),FOREIGN KEY(college_id,stop_id) REFERENCES public.stops(college_id,id)
);
CREATE TABLE public.transport_trip_resource_reservations(
 id uuid PRIMARY KEY,college_id uuid NOT NULL,trip_id uuid NOT NULL,resource_id uuid NOT NULL,resource_kind text NOT NULL,duty text NOT NULL CHECK(duty IN('BUS','DRIVER','CONDUCTOR')),
 reservation_window tstzrange NOT NULL CHECK(NOT isempty(reservation_window) AND NOT lower_inf(reservation_window) AND NOT upper_inf(reservation_window) AND lower_inc(reservation_window) AND NOT upper_inc(reservation_window)),
 active boolean NOT NULL DEFAULT false,released_at timestamptz,
 CHECK((duty='BUS')=(resource_kind='BUS')),CHECK(resource_kind IN('BUS','PERSONNEL')),CHECK(NOT active OR released_at IS NULL),
 FOREIGN KEY(college_id,trip_id) REFERENCES public.transport_trips(college_id,id),FOREIGN KEY(college_id,resource_id,resource_kind) REFERENCES public.transport_trip_resources(college_id,id,kind),
 EXCLUDE USING gist(college_id WITH =,resource_id WITH =,reservation_window WITH &&) WHERE(released_at IS NULL)
);
CREATE UNIQUE INDEX trip_one_active_resource ON public.transport_trip_resource_reservations(college_id,resource_id) WHERE active;
CREATE UNIQUE INDEX trip_one_current_duty ON public.transport_trip_resource_reservations(college_id,trip_id,duty) WHERE released_at IS NULL;
CREATE INDEX trip_reservation_lookup ON public.transport_trip_resource_reservations(college_id,trip_id);
CREATE INDEX trip_college_listing ON public.transport_trips(college_id,service_date DESC,created_at DESC,id DESC);
CREATE INDEX personnel_college_listing ON public.transport_personnel(college_id,status,code);

CREATE TABLE public.transport_personnel_events(
 id uuid PRIMARY KEY,college_id uuid NOT NULL,personnel_id uuid NOT NULL,actor_staff_id uuid NOT NULL,action text NOT NULL,
 reason varchar(500) NOT NULL CHECK(length(btrim(reason)) BETWEEN 3 AND 500 AND reason !~ '[[:cntrl:]]'),decision_at timestamptz NOT NULL,
 previous_version bigint,resulting_version bigint NOT NULL CHECK(resulting_version>=0),before_snapshot jsonb,after_snapshot jsonb NOT NULL,validation_snapshot jsonb,
 UNIQUE(college_id,id),UNIQUE(college_id,personnel_id,resulting_version),
 CHECK((previous_version IS NULL AND resulting_version=0 AND before_snapshot IS NULL) OR(previous_version>=0 AND resulting_version=previous_version+1 AND before_snapshot IS NOT NULL)),
 FOREIGN KEY(college_id,personnel_id) REFERENCES public.transport_personnel(college_id,id),FOREIGN KEY(college_id,actor_staff_id) REFERENCES public.staff_accounts(college_id,id)
);
CREATE TABLE public.transport_personnel_requests(
 college_id uuid NOT NULL,actor_staff_id uuid NOT NULL,request_key uuid NOT NULL,payload jsonb NOT NULL,event_id uuid NOT NULL,result jsonb NOT NULL,
 PRIMARY KEY(college_id,actor_staff_id,request_key),FOREIGN KEY(college_id,actor_staff_id) REFERENCES public.staff_accounts(college_id,id),
 FOREIGN KEY(college_id,event_id) REFERENCES public.transport_personnel_events(college_id,id)
);

CREATE TABLE public.transport_trip_events(
 id uuid PRIMARY KEY,college_id uuid NOT NULL,trip_id uuid NOT NULL,actor_staff_id uuid NOT NULL,action text NOT NULL,
 reason varchar(500) NOT NULL CHECK(length(btrim(reason)) BETWEEN 3 AND 500 AND reason !~ '[[:cntrl:]]'),decision_at timestamptz NOT NULL,
 previous_version bigint,resulting_version bigint NOT NULL CHECK(resulting_version>=0),before_snapshot jsonb,after_snapshot jsonb NOT NULL,validation_snapshot jsonb,
 UNIQUE(college_id,id),UNIQUE(college_id,trip_id,resulting_version),
 CHECK((previous_version IS NULL AND resulting_version=0 AND before_snapshot IS NULL) OR(previous_version>=0 AND resulting_version=previous_version+1 AND before_snapshot IS NOT NULL)),
 FOREIGN KEY(college_id,trip_id) REFERENCES public.transport_trips(college_id,id),FOREIGN KEY(college_id,actor_staff_id) REFERENCES public.staff_accounts(college_id,id)
);
CREATE TABLE public.transport_trip_requests(
 college_id uuid NOT NULL,actor_staff_id uuid NOT NULL,request_key uuid NOT NULL,payload jsonb NOT NULL,event_id uuid NOT NULL,result jsonb NOT NULL,
 PRIMARY KEY(college_id,actor_staff_id,request_key),FOREIGN KEY(college_id,actor_staff_id) REFERENCES public.staff_accounts(college_id,id),
 FOREIGN KEY(college_id,event_id) REFERENCES public.transport_trip_events(college_id,id)
);
CREATE TRIGGER transport_personnel_events_immutable BEFORE UPDATE OR DELETE ON public.transport_personnel_events FOR EACH ROW EXECUTE FUNCTION public.lifecycle_append_only();
CREATE TRIGGER transport_personnel_events_no_truncate BEFORE TRUNCATE ON public.transport_personnel_events FOR EACH STATEMENT EXECUTE FUNCTION public.lifecycle_append_only();
CREATE TRIGGER transport_personnel_requests_immutable BEFORE UPDATE OR DELETE ON public.transport_personnel_requests FOR EACH ROW EXECUTE FUNCTION public.lifecycle_append_only();
CREATE TRIGGER transport_personnel_requests_no_truncate BEFORE TRUNCATE ON public.transport_personnel_requests FOR EACH STATEMENT EXECUTE FUNCTION public.lifecycle_append_only();
CREATE TRIGGER transport_trip_events_immutable BEFORE UPDATE OR DELETE ON public.transport_trip_events FOR EACH ROW EXECUTE FUNCTION public.lifecycle_append_only();
CREATE TRIGGER transport_trip_events_no_truncate BEFORE TRUNCATE ON public.transport_trip_events FOR EACH STATEMENT EXECUTE FUNCTION public.lifecycle_append_only();
CREATE TRIGGER transport_trip_requests_immutable BEFORE UPDATE OR DELETE ON public.transport_trip_requests FOR EACH ROW EXECUTE FUNCTION public.lifecycle_append_only();
CREATE TRIGGER transport_trip_requests_no_truncate BEFORE TRUNCATE ON public.transport_trip_requests FOR EACH STATEMENT EXECUTE FUNCTION public.lifecycle_append_only();
CREATE TRIGGER transport_trip_stops_immutable BEFORE UPDATE OR DELETE ON public.transport_trip_stops FOR EACH ROW EXECUTE FUNCTION public.lifecycle_append_only();
CREATE TRIGGER transport_trip_stops_no_truncate BEFORE TRUNCATE ON public.transport_trip_stops FOR EACH STATEMENT EXECUTE FUNCTION public.lifecycle_append_only();

-- Private deterministic JSON canonicalization: UTF-8, C-sorted keys, no whitespace,
-- arrays ordered, JSON strings escaped by PostgreSQL, integral numeric domain fields.
CREATE FUNCTION public.trip_canonical(v jsonb) RETURNS text LANGUAGE plpgsql IMMUTABLE SET search_path=pg_catalog,public,pg_temp AS $$
DECLARE answer text;
BEGIN
 CASE jsonb_typeof(v)
 WHEN 'object' THEN SELECT '{'||coalesce(string_agg(to_jsonb(k)::text||':'||public.trip_canonical(x),',' ORDER BY k COLLATE "C"),'')||'}' INTO answer FROM jsonb_each(v) e(k,x);
 WHEN 'array' THEN SELECT '['||coalesce(string_agg(public.trip_canonical(x),',' ORDER BY n),'')||']' INTO answer FROM jsonb_array_elements(v) WITH ORDINALITY e(x,n);
 ELSE answer:=v::text;
 END CASE;
 RETURN answer;
END $$;
CREATE FUNCTION public.trip_fingerprint(v jsonb) RETURNS text LANGUAGE sql IMMUTABLE SET search_path=pg_catalog,public,pg_temp AS $$SELECT encode(sha256(convert_to(public.trip_canonical(v),'UTF8')),'hex')$$;
CREATE FUNCTION public.trip_decision_time() RETURNS timestamptz LANGUAGE sql VOLATILE SET search_path=pg_catalog AS $$SELECT clock_timestamp()$$;
CREATE FUNCTION public.trip_require_fields(body jsonb,fields text[]) RETURNS void LANGUAGE plpgsql IMMUTABLE SET search_path=pg_catalog AS $$
BEGIN
 IF body IS NULL OR jsonb_typeof(body)<>'object' OR NOT body ?& fields OR (SELECT count(*) FROM jsonb_object_keys(body))<>cardinality(fields)
 THEN RAISE EXCEPTION 'INVALID_INPUT' USING ERRCODE='P2304'; END IF;
END $$;
CREATE FUNCTION public.trip_require_review(body jsonb) RETURNS void LANGUAGE plpgsql IMMUTABLE SET search_path=pg_catalog AS $$
BEGIN
 IF jsonb_typeof(body->'reason') IS DISTINCT FROM 'string' OR length(btrim(body->>'reason')) NOT BETWEEN 3 AND 500 OR body->>'reason' ~ '[[:cntrl:]]'
 OR body->'confirmed' IS DISTINCT FROM 'true'::jsonb THEN RAISE EXCEPTION 'INVALID_REVIEW' USING ERRCODE='P2304'; END IF;
END $$;
CREATE FUNCTION public.trip_require_version(body jsonb,field text) RETURNS bigint LANGUAGE plpgsql IMMUTABLE SET search_path=pg_catalog AS $$
BEGIN
 IF jsonb_typeof(body->field) IS DISTINCT FROM 'number' OR body->>field !~ '^[0-9]+$' THEN RAISE EXCEPTION 'INVALID_VERSION' USING ERRCODE='P2304'; END IF;
 RETURN (body->>field)::bigint;
END $$;
-- Called only inside controlled entry points. Grant-before-account follows V15.
CREATE FUNCTION public.trip_authorize(cid uuid,actor uuid,sv bigint) RETURNS text LANGUAGE plpgsql SET search_path=pg_catalog,public,pg_temp AS $$
DECLARE zone text;account public.staff_accounts%ROWTYPE;g integer;
BEGIN
 SELECT c.timezone INTO zone FROM public.colleges c WHERE c.id=cid AND c.status='ACTIVE' FOR NO KEY UPDATE;
 IF NOT FOUND THEN RAISE EXCEPTION 'UNAUTHENTICATED' USING ERRCODE='P2301'; END IF;
 PERFORM 1 FROM public.staff_role_grants WHERE college_id=cid AND staff_id=actor AND role_code='TRANSPORT_ADMIN' AND revoked_at IS NULL FOR SHARE;GET DIAGNOSTICS g=ROW_COUNT;
 SELECT * INTO account FROM public.staff_accounts WHERE college_id=cid AND id=actor FOR SHARE;
 IF account.id IS NULL OR g<>1 OR account.status<>'ACTIVE' OR account.session_version IS DISTINCT FROM sv OR account.password_hash IS NULL OR account.email_verified_at IS NULL
 THEN RAISE EXCEPTION 'UNAUTHENTICATED' USING ERRCODE='P2301'; END IF;
 IF zone IS NULL OR NOT EXISTS(SELECT FROM pg_timezone_names WHERE name=zone) THEN RAISE EXCEPTION 'TIMEZONE_NOT_CONFIGURED' USING ERRCODE='P2307'; END IF;
 RETURN zone;
END $$;
-- IANA offsets/transitions have integral-second precision. Enumerate every UTC second
-- spanning all possible instants for this local date, once per occurrence (not per stop).
-- Round-trip each resulting candidate offset; zero=gap, multiple=overlap. No normalization.
CREATE FUNCTION public.trip_day_offsets(day date,zone text) RETURNS integer[] LANGUAGE sql STABLE SET search_path=pg_catalog AS $$
 SELECT array_agg(DISTINCT extract(epoch FROM ((u AT TIME ZONE zone)-(u AT TIME ZONE 'UTC')))::integer)
 FROM generate_series((day::timestamp AT TIME ZONE 'UTC')-interval '24 hours',(day::timestamp AT TIME ZONE 'UTC')+interval '48 hours',interval '1 second') u
$$;
CREATE FUNCTION public.trip_local_instant(local_time timestamp,zone text,offsets integer[]) RETURNS timestamptz LANGUAGE plpgsql STABLE SET search_path=pg_catalog AS $$
DECLARE matches timestamptz[];
BEGIN
 SELECT array_agg(DISTINCT candidate) INTO matches FROM(SELECT (local_time AT TIME ZONE 'UTC')-make_interval(secs=>off) candidate FROM unnest(offsets) off) q WHERE candidate AT TIME ZONE zone=local_time;
 IF coalesce(cardinality(matches),0)=0 THEN RAISE EXCEPTION 'NONEXISTENT_LOCAL_TIME' USING ERRCODE='P2310'; END IF;
 IF cardinality(matches)<>1 THEN RAISE EXCEPTION 'AMBIGUOUS_LOCAL_TIME' USING ERRCODE='P2310'; END IF;
 RETURN matches[1];
END $$;
CREATE FUNCTION public.trip_occurrence(cid uuid,rid uuid,dir text,day date) RETURNS jsonb LANGUAGE plpgsql SET search_path=pg_catalog,public,pg_temp AS $$
DECLARE s public.transport_schedules%ROWTYPE;e public.transport_schedule_exceptions%ROWTYPE;r public.routes%ROWTYPE;
 pub public.schedule_management_events%ROWTYPE;zone text;offsets integer[];stop_row record;stops jsonb:='[]';material jsonb;departure timestamptz;arrival timestamptz;instant timestamptz;previous_time time;n integer:=0;total integer;
BEGIN
 IF day IS NULL OR NOT isfinite(day) OR day NOT BETWEEN DATE '2000-01-01' AND DATE '9999-12-31' OR dir IS NULL OR dir NOT IN('INBOUND','OUTBOUND') THEN RAISE EXCEPTION 'INVALID_OCCURRENCE' USING ERRCODE='P2304'; END IF;
 SELECT timezone INTO zone FROM public.colleges WHERE id=cid;
 SELECT * INTO r FROM public.routes WHERE college_id=cid AND id=rid AND status='ACTIVE' AND intended_direction=dir FOR UPDATE;
 IF NOT FOUND THEN RAISE EXCEPTION 'ROUTE_UNAVAILABLE' USING ERRCODE='P2305'; END IF;
 PERFORM 1 FROM public.routes WHERE college_id=cid AND id=rid FOR UPDATE;
 PERFORM pg_advisory_xact_lock(hashtextextended(rid::text,17));
 PERFORM 1 FROM public.stops WHERE college_id=cid AND id IN(SELECT stop_id FROM public.route_stops WHERE college_id=cid AND route_id=rid) ORDER BY id FOR SHARE;
 IF EXISTS(SELECT FROM public.route_stops rs JOIN public.stops st ON(st.college_id,st.id)=(rs.college_id,rs.stop_id) WHERE rs.college_id=cid AND rs.route_id=rid AND st.status<>'ACTIVE') THEN RAISE EXCEPTION 'STOP_UNAVAILABLE' USING ERRCODE='P2305'; END IF;
 PERFORM 1 FROM public.transport_schedules WHERE college_id=cid AND route_id=rid ORDER BY id FOR SHARE;
 PERFORM 1 FROM public.transport_schedule_exceptions WHERE college_id=cid AND route_id=rid ORDER BY id FOR SHARE;
 IF EXISTS(SELECT FROM public.college_service_closures WHERE college_id=cid AND service_date=day AND status='PUBLISHED') THEN RAISE EXCEPTION 'NO_APPLICABLE_SERVICE' USING ERRCODE='P2308'; END IF;
 SELECT * INTO e FROM public.transport_schedule_exceptions WHERE college_id=cid AND route_id=rid AND direction=dir AND service_date=day AND status='PUBLISHED';
 IF e.kind='CANCELLED' THEN RAISE EXCEPTION 'NO_APPLICABLE_SERVICE' USING ERRCODE='P2308'; END IF;
 IF e.kind='SPECIAL' THEN
  SELECT * INTO s FROM public.transport_schedules WHERE college_id=cid AND route_id=rid AND direction=dir AND id=e.schedule_id AND status='PUBLISHED' AND withdrawn_at IS NULL AND day>=effective_from AND (effective_through IS NULL OR day<=effective_through);
 ELSE
  SELECT * INTO s FROM public.transport_schedules WHERE college_id=cid AND route_id=rid AND direction=dir AND status='PUBLISHED' AND withdrawn_at IS NULL AND day>=effective_from AND (effective_through IS NULL OR day<=effective_through) AND EXISTS(SELECT FROM public.transport_schedule_days d WHERE d.college_id=cid AND d.schedule_id=transport_schedules.id AND d.weekday=extract(isodow FROM day));
 END IF;
 IF s.id IS NULL THEN RAISE EXCEPTION 'NO_APPLICABLE_SERVICE' USING ERRCODE='P2308'; END IF;
 IF NOT s.managed_by_staff THEN RAISE EXCEPTION 'SOURCE_UNMANAGED' USING ERRCODE='P2308'; END IF;
 SELECT * INTO pub FROM public.schedule_management_events WHERE college_id=cid AND schedule_id=s.id AND action='PUBLISH' ORDER BY resulting_version LIMIT 1;
 IF pub.id IS NULL THEN RAISE EXCEPTION 'PUBLICATION_PROVENANCE_MISSING' USING ERRCODE='P2308'; END IF;
 offsets:=public.trip_day_offsets(day,zone);
 SELECT count(*) INTO total FROM public.route_stops WHERE college_id=cid AND route_id=rid;
 IF total NOT BETWEEN 2 AND 100 THEN RAISE EXCEPTION 'INVALID_ROUTE_STOPS' USING ERRCODE='P2308'; END IF;
 FOR stop_row IN SELECT rs.id,rs.stop_id,rs.stop_order,st.code,st.name,CASE WHEN e.kind='SPECIAL' THEN et.planned_time ELSE bt.planned_time END tm
 FROM public.route_stops rs JOIN public.stops st ON(st.college_id,st.id)=(rs.college_id,rs.stop_id)
 LEFT JOIN public.transport_schedule_stop_times bt ON(bt.college_id,bt.schedule_id,bt.route_stop_id)=(cid,s.id,rs.id)
 LEFT JOIN public.transport_schedule_exception_stop_times et ON(et.college_id,et.exception_id,et.route_stop_id)=(cid,e.id,rs.id)
 WHERE rs.college_id=cid AND rs.route_id=rid ORDER BY rs.stop_order LOOP
  n:=n+1;instant:=NULL;
  IF stop_row.tm IS NOT NULL THEN
   IF stop_row.tm>=time '24:00' OR(previous_time IS NOT NULL AND stop_row.tm<=previous_time) THEN RAISE EXCEPTION 'INVALID_STOP_TIME' USING ERRCODE='P2308'; END IF;
   instant:=public.trip_local_instant(day+stop_row.tm,zone,offsets);previous_time:=stop_row.tm;
  END IF;
  IF n=1 THEN departure:=instant;END IF;IF n=total THEN arrival:=instant;END IF;
  stops:=stops||jsonb_build_array(jsonb_build_object('routeStopId',stop_row.id,'stopId',stop_row.stop_id,'order',stop_row.stop_order,'code',stop_row.code,'name',stop_row.name,'time',CASE WHEN stop_row.tm IS NULL THEN NULL ELSE to_char(stop_row.tm,'HH24:MI:SS.US') END,'instant',CASE WHEN instant IS NULL THEN NULL ELSE to_char(instant AT TIME ZONE 'UTC','YYYY-MM-DD"T"HH24:MI:SS.US"Z"') END));
 END LOOP;
 IF departure IS NULL OR arrival IS NULL THEN RAISE EXCEPTION 'ENDPOINT_TIMES_REQUIRED' USING ERRCODE='P2308'; END IF;
 IF arrival-departure NOT BETWEEN interval '5 minutes' AND interval '6 hours' THEN RAISE EXCEPTION 'INVALID_OPERATING_WINDOW' USING ERRCODE='P2308'; END IF;
 material:=jsonb_build_object('format',1,'policy',1,'collegeId',cid,'routeId',rid,'routeCode',r.code,'routeName',r.name,'direction',dir,'serviceDate',to_char(day,'YYYY-MM-DD'),'timezone',zone,'scheduleId',s.id,'exceptionId',e.id,'resolution',CASE WHEN e.kind='SPECIAL' THEN 'SPECIAL' ELSE 'BASE' END,'stops',stops);
 RETURN jsonb_build_object('material',material,'fingerprint',public.trip_fingerprint(material),'managementVersion',s.management_version,'publicationEventId',pub.id,'publicationVersion',pub.resulting_version,'exception',CASE WHEN e.id IS NULL THEN NULL ELSE to_jsonb(e) END,'departure',departure,'arrival',arrival);
END $$;

CREATE FUNCTION public.trip_projection_guard() RETURNS trigger LANGUAGE plpgsql SET search_path=pg_catalog,public,pg_temp AS $$
BEGIN
 IF current_user<>'campusride_trip_writer' OR TG_OP IN('DELETE','TRUNCATE') THEN RAISE EXCEPTION 'CONTROLLED_TRIP_WRITER_REQUIRED' USING ERRCODE='42501'; END IF;
 IF TG_TABLE_NAME='transport_trips' THEN
  IF TG_OP='INSERT' THEN
   IF NEW.source_fingerprint IS DISTINCT FROM public.trip_fingerprint(NEW.source_snapshot->'material') OR NEW.state<>'PLANNED' OR NEW.management_version<>0 OR NEW.driver_id IS NOT NULL OR NEW.conductor_choice<>'UNREVIEWED' THEN RAISE EXCEPTION 'INVALID_INITIAL_TRIP' USING ERRCODE='23514'; END IF;
  ELSE
   IF (to_jsonb(NEW)-ARRAY['state','management_version','driver_id','conductor_id','conductor_choice','crew_snapshot','started_at','ended_at']) IS DISTINCT FROM (to_jsonb(OLD)-ARRAY['state','management_version','driver_id','conductor_id','conductor_choice','crew_snapshot','started_at','ended_at'])
    OR NEW.management_version<>OLD.management_version+1 OR OLD.state IN('COMPLETED','CANCELLED','ABORTED')
    OR NOT((OLD.state='PLANNED' AND NEW.state IN('PLANNED','ACTIVE','CANCELLED')) OR(OLD.state='ACTIVE' AND NEW.state IN('COMPLETED','ABORTED')))
    OR(OLD.state='ACTIVE' AND (NEW.driver_id,NEW.conductor_id,NEW.conductor_choice,NEW.crew_snapshot,NEW.started_at) IS DISTINCT FROM(OLD.driver_id,OLD.conductor_id,OLD.conductor_choice,OLD.crew_snapshot,OLD.started_at))
   THEN RAISE EXCEPTION 'IMMUTABLE_TRIP_DEFINITION_OR_TRANSITION' USING ERRCODE='23514'; END IF;
  END IF;
 ELSIF TG_TABLE_NAME='transport_personnel' THEN
  IF TG_OP='UPDATE' AND ((NEW.id,NEW.college_id,NEW.code,NEW.created_at) IS DISTINCT FROM(OLD.id,OLD.college_id,OLD.code,OLD.created_at) OR NEW.management_version<>OLD.management_version+1)
  THEN RAISE EXCEPTION 'IMMUTABLE_PERSONNEL_IDENTITY' USING ERRCODE='23514'; END IF;
 ELSIF TG_TABLE_NAME='transport_trip_resources' AND TG_OP='UPDATE' THEN
  IF (NEW.id,NEW.college_id,NEW.kind,NEW.bus_id,NEW.personnel_id) IS DISTINCT FROM(OLD.id,OLD.college_id,OLD.kind,OLD.bus_id,OLD.personnel_id) OR NEW.available_after<OLD.available_after THEN RAISE EXCEPTION 'IMMUTABLE_RESOURCE_IDENTITY' USING ERRCODE='23514'; END IF;
 ELSIF TG_TABLE_NAME='transport_trip_resource_reservations' AND TG_OP='UPDATE' THEN
  IF (NEW.id,NEW.college_id,NEW.trip_id,NEW.resource_id,NEW.resource_kind,NEW.duty,NEW.reservation_window) IS DISTINCT FROM(OLD.id,OLD.college_id,OLD.trip_id,OLD.resource_id,OLD.resource_kind,OLD.duty,OLD.reservation_window) OR OLD.released_at IS NOT NULL THEN RAISE EXCEPTION 'IMMUTABLE_RESERVATION' USING ERRCODE='23514'; END IF;
 END IF;
 RETURN NEW;
END $$;
DO $$ DECLARE t text;BEGIN
 FOREACH t IN ARRAY ARRAY['transport_personnel','transport_trip_resources','transport_trips','transport_trip_resource_reservations'] LOOP
  EXECUTE format('CREATE TRIGGER trip_projection_guard BEFORE INSERT OR UPDATE OR DELETE ON public.%I FOR EACH ROW EXECUTE FUNCTION public.trip_projection_guard()',t);
  EXECUTE format('CREATE TRIGGER trip_projection_no_truncate BEFORE TRUNCATE ON public.%I FOR EACH STATEMENT EXECUTE FUNCTION public.trip_projection_guard()',t);
 END LOOP;
END $$;
CREATE FUNCTION public.manage_transport_personnel(cid uuid,actor uuid,sv bigint,pid uuid,action text,key uuid,body jsonb) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog,public,pg_temp AS $$
DECLARE prior public.transport_personnel_requests%ROWTYPE;p public.transport_personnel%ROWTYPE;payload jsonb;result jsonb;before_state jsonb;event uuid:=gen_random_uuid();decision timestamptz;new_duties text[];expected bigint;zone text;
BEGIN
 IF cid IS NULL OR actor IS NULL OR sv IS NULL OR key IS NULL OR action IS NULL OR action NOT IN('REGISTER','UPDATE') THEN RAISE EXCEPTION 'INVALID_INPUT' USING ERRCODE='P2304'; END IF;
 IF action='REGISTER' THEN
  PERFORM public.trip_require_fields(body,ARRAY['code','displayName','duties','reason','confirmed']);IF pid IS NOT NULL THEN RAISE EXCEPTION 'INVALID_TARGET' USING ERRCODE='P2304'; END IF;
 ELSE
  PERFORM public.trip_require_fields(body,ARRAY['expectedVersion','displayName','duties','status','reason','confirmed']);expected:=public.trip_require_version(body,'expectedVersion');IF pid IS NULL THEN RAISE EXCEPTION 'INVALID_TARGET' USING ERRCODE='P2304'; END IF;
 END IF;
 PERFORM public.trip_require_review(body);
 IF jsonb_typeof(body->'displayName') IS DISTINCT FROM 'string' OR length(btrim(body->>'displayName')) NOT BETWEEN 1 AND 200 OR body->>'displayName' ~ '[[:cntrl:]]'
 OR jsonb_typeof(body->'duties') IS DISTINCT FROM 'array' OR jsonb_array_length(body->'duties') NOT BETWEEN 1 AND 2
 OR EXISTS(SELECT FROM jsonb_array_elements(body->'duties') d WHERE jsonb_typeof(d)<>'string' OR d#>>'{}' NOT IN('DRIVER','CONDUCTOR')) THEN RAISE EXCEPTION 'INVALID_PERSONNEL' USING ERRCODE='P2304'; END IF;
 SELECT array_agg(v ORDER BY v COLLATE "C") INTO new_duties FROM jsonb_array_elements_text(body->'duties') v;
 IF cardinality(new_duties)<>(SELECT count(DISTINCT v) FROM unnest(new_duties) v) THEN RAISE EXCEPTION 'DUPLICATE_DUTY' USING ERRCODE='P2304'; END IF;
 IF action='REGISTER' AND(jsonb_typeof(body->'code') IS DISTINCT FROM 'string' OR upper(btrim(body->>'code')) !~ '^[A-Z0-9][A-Z0-9_-]{0,63}$') THEN RAISE EXCEPTION 'INVALID_CODE' USING ERRCODE='P2304'; END IF;
 IF action='UPDATE' AND(body->>'status' IS NULL OR body->>'status' NOT IN('ACTIVE','INACTIVE')) THEN RAISE EXCEPTION 'INVALID_STATUS' USING ERRCODE='P2304'; END IF;
 payload:=jsonb_build_array(action,pid,body);
 PERFORM pg_advisory_xact_lock(hashtextextended('trip-personnel:'||cid||':'||actor||':'||key,223));zone:=public.trip_authorize(cid,actor,sv);
 SELECT * INTO prior FROM public.transport_personnel_requests q WHERE q.college_id=cid AND q.actor_staff_id=actor AND q.request_key=key;
 IF FOUND THEN IF prior.payload<>payload THEN RAISE EXCEPTION 'IDEMPOTENCY_KEY_REUSED' USING ERRCODE='P2306'; END IF;RETURN prior.result||'{"replay":true}'::jsonb;END IF;
 IF action='UPDATE' THEN
  SELECT * INTO p FROM public.transport_personnel WHERE college_id=cid AND id=pid FOR UPDATE;
  IF NOT FOUND THEN RAISE EXCEPTION 'NOT_FOUND' USING ERRCODE='P2302';END IF;
  IF p.management_version<>expected THEN RAISE EXCEPTION 'STALE_PERSONNEL' USING ERRCODE='P2303';END IF;before_state:=to_jsonb(p);
 END IF;
 decision:=public.trip_decision_time();
 IF action='REGISTER' THEN
  pid:=gen_random_uuid();INSERT INTO public.transport_personnel(id,college_id,code,display_name,duties,status,created_at) VALUES(pid,cid,upper(btrim(body->>'code')),btrim(body->>'displayName'),new_duties,'ACTIVE',decision);
  INSERT INTO public.transport_trip_resources(id,college_id,kind,personnel_id) VALUES(gen_random_uuid(),cid,'PERSONNEL',pid);
 ELSE UPDATE public.transport_personnel SET display_name=btrim(body->>'displayName'),duties=new_duties,status=body->>'status',management_version=management_version+1 WHERE college_id=cid AND id=pid;
 END IF;
 SELECT to_jsonb(saved) INTO result FROM public.transport_personnel saved WHERE college_id=cid AND id=pid;
 INSERT INTO public.transport_personnel_events VALUES(event,cid,pid,actor,action,btrim(body->>'reason'),decision,expected,(result->>'management_version')::bigint,before_state,result,NULL);
 result:=jsonb_build_object('personnelId',pid,'managementVersion',(result->>'management_version')::bigint,'eventId',event,'decisionAt',decision,'replay',false);
 INSERT INTO public.transport_personnel_requests VALUES(cid,actor,key,payload,event,result);RETURN result;
END $$;

CREATE FUNCTION public.manage_transport_trip(cid uuid,actor uuid,sv bigint,tid uuid,action text,key uuid,body jsonb) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog,public,pg_temp AS $$
DECLARE prior public.transport_trip_requests%ROWTYPE;t public.transport_trips%ROWTYPE;b public.buses%ROWTYPE;p public.transport_personnel%ROWTYPE;
 payload jsonb;result jsonb;before_state jsonb;validation jsonb;occ jsonb;crew jsonb;zone text;rid uuid;bid uuid;day date;dir text;expected bigint;expected_source bigint;expected_bus bigint;driver uuid;conductor uuid;
 event uuid:=gen_random_uuid();decision timestamptz;res uuid;resource uuid;person uuid;departure timestamptz;arrival timestamptz;window_range tstzrange;st jsonb;
BEGIN
 IF cid IS NULL OR actor IS NULL OR sv IS NULL OR key IS NULL OR action IS NULL OR action NOT IN('CREATE','CREW','START','CANCEL','COMPLETE','ABORT') THEN RAISE EXCEPTION 'INVALID_INPUT' USING ERRCODE='P2304';END IF;
 CASE action
 WHEN 'CREATE' THEN
  PERFORM public.trip_require_fields(body,ARRAY['busId','expectedBusVersion','routeId','direction','serviceDate','expectedSourceVersion','sourceFingerprint','reason','confirmed']);
  IF tid IS NOT NULL OR jsonb_typeof(body->'busId') IS DISTINCT FROM 'string' OR jsonb_typeof(body->'routeId') IS DISTINCT FROM 'string' OR jsonb_typeof(body->'serviceDate') IS DISTINCT FROM 'string' OR body->>'serviceDate' !~ '^[0-9]{4}-[0-9]{2}-[0-9]{2}$' OR body->>'direction' IS NULL OR body->>'direction' NOT IN('INBOUND','OUTBOUND') THEN RAISE EXCEPTION 'INVALID_INPUT' USING ERRCODE='P2304';END IF;
  bid:=(body->>'busId')::uuid;rid:=(body->>'routeId')::uuid;day:=(body->>'serviceDate')::date;dir:=body->>'direction';expected_source:=public.trip_require_version(body,'expectedSourceVersion');expected_bus:=public.trip_require_version(body,'expectedBusVersion');
 WHEN 'CREW' THEN
  PERFORM public.trip_require_fields(body,ARRAY['expectedVersion','driverId','expectedDriverVersion','conductorChoice','conductorId','expectedConductorVersion','noConductorReason','reason','confirmed']);
  expected:=public.trip_require_version(body,'expectedVersion');PERFORM public.trip_require_version(body,'expectedDriverVersion');
  IF jsonb_typeof(body->'driverId') IS DISTINCT FROM 'string' OR body->>'conductorChoice' IS NULL OR body->>'conductorChoice' NOT IN('ASSIGNED','NO_CONDUCTOR') THEN RAISE EXCEPTION 'INVALID_CREW' USING ERRCODE='P2304';END IF;
  driver:=(body->>'driverId')::uuid;
  IF body->>'conductorChoice'='ASSIGNED' THEN
   PERFORM public.trip_require_version(body,'expectedConductorVersion');
   IF jsonb_typeof(body->'conductorId') IS DISTINCT FROM 'string' OR body->'noConductorReason' IS DISTINCT FROM 'null'::jsonb THEN RAISE EXCEPTION 'INVALID_CREW' USING ERRCODE='P2304';END IF;conductor:=(body->>'conductorId')::uuid;
  ELSE
   IF body->'conductorId' IS DISTINCT FROM 'null'::jsonb OR body->'expectedConductorVersion' IS DISTINCT FROM 'null'::jsonb OR jsonb_typeof(body->'noConductorReason') IS DISTINCT FROM 'string' OR length(btrim(body->>'noConductorReason')) NOT BETWEEN 3 AND 500 OR body->>'noConductorReason' ~ '[[:cntrl:]]' THEN RAISE EXCEPTION 'CONDUCTOR_CHOICE_REQUIRED' USING ERRCODE='P2304';END IF;
  END IF;
  IF driver=conductor THEN RAISE EXCEPTION 'DUPLICATE_CREW' USING ERRCODE='P2304';END IF;
 WHEN 'START' THEN
  PERFORM public.trip_require_fields(body,ARRAY['expectedVersion','sourceFingerprint','reason','confirmed']);expected:=public.trip_require_version(body,'expectedVersion');
 ELSE
  PERFORM public.trip_require_fields(body,ARRAY['expectedVersion','reason','confirmed']);expected:=public.trip_require_version(body,'expectedVersion');
 END CASE;
 PERFORM public.trip_require_review(body);
 IF action IN('CREATE','START') AND(jsonb_typeof(body->'sourceFingerprint') IS DISTINCT FROM 'string' OR body->>'sourceFingerprint' !~ '^[0-9a-f]{64}$') THEN RAISE EXCEPTION 'INVALID_FINGERPRINT' USING ERRCODE='P2304';END IF;
 IF action<>'CREATE' AND tid IS NULL THEN RAISE EXCEPTION 'INVALID_TARGET' USING ERRCODE='P2304';END IF;
 payload:=jsonb_build_array(action,tid,body);
 PERFORM pg_advisory_xact_lock(hashtextextended('trip-operation:'||cid||':'||actor||':'||key,223));zone:=public.trip_authorize(cid,actor,sv);
 SELECT * INTO prior FROM public.transport_trip_requests q WHERE q.college_id=cid AND q.actor_staff_id=actor AND q.request_key=key;
 IF FOUND THEN IF prior.payload<>payload THEN RAISE EXCEPTION 'IDEMPOTENCY_KEY_REUSED' USING ERRCODE='P2306';END IF;RETURN prior.result||'{"replay":true}'::jsonb;END IF;
 IF action<>'CREATE' THEN
  SELECT * INTO t FROM public.transport_trips WHERE college_id=cid AND id=tid;
  IF NOT FOUND THEN RAISE EXCEPTION 'NOT_FOUND' USING ERRCODE='P2302';END IF;bid:=t.bus_id;rid:=t.route_id;day:=t.service_date;dir:=t.direction;
 END IF;
 SELECT * INTO b FROM public.buses WHERE college_id=cid AND id=bid FOR UPDATE;
 IF NOT FOUND THEN RAISE EXCEPTION 'NOT_FOUND' USING ERRCODE='P2302';END IF;
 IF action IN('CREATE','START') AND b.status<>'ACTIVE' THEN RAISE EXCEPTION 'BUS_UNAVAILABLE' USING ERRCODE='P2305';END IF;
 IF action='CREATE' AND b.fleet_version<>expected_bus THEN RAISE EXCEPTION 'STALE_BUS' USING ERRCODE='P2303';END IF;
 INSERT INTO public.transport_trip_resources(id,college_id,kind,bus_id) VALUES(gen_random_uuid(),cid,'BUS',bid) ON CONFLICT(college_id,bus_id) DO NOTHING;
 SELECT id INTO resource FROM public.transport_trip_resources WHERE college_id=cid AND bus_id=bid FOR UPDATE;
 -- Concrete personnel locks before their control rows, in stable UUID order. Covers old and new crew.
 FOR person IN SELECT DISTINCT x FROM unnest(ARRAY[t.driver_id,t.conductor_id,driver,conductor]) x WHERE x IS NOT NULL ORDER BY x LOOP
  PERFORM 1 FROM public.transport_personnel WHERE college_id=cid AND id=person FOR UPDATE;
  IF NOT FOUND THEN RAISE EXCEPTION 'NOT_FOUND' USING ERRCODE='P2302';END IF;
  PERFORM 1 FROM public.transport_trip_resources WHERE college_id=cid AND personnel_id=person FOR UPDATE;
 END LOOP;
 IF action IN('CREATE','START') THEN occ:=public.trip_occurrence(cid,rid,dir,day);END IF;
 IF action<>'CREATE' THEN
  SELECT * INTO t FROM public.transport_trips WHERE college_id=cid AND id=tid FOR UPDATE;
  IF t.management_version<>expected THEN RAISE EXCEPTION 'STALE_TRIP' USING ERRCODE='P2303';END IF;before_state:=to_jsonb(t);
 END IF;
 IF action IN('CREATE','START') THEN
  IF occ->>'fingerprint' IS DISTINCT FROM body->>'sourceFingerprint' OR(action='START' AND occ->>'fingerprint' IS DISTINCT FROM t.source_fingerprint) THEN RAISE EXCEPTION 'SOURCE_PLAN_CHANGED' USING ERRCODE='P2309';END IF;
  IF action='CREATE' AND (occ->>'managementVersion')::bigint<>expected_source THEN RAISE EXCEPTION 'SOURCE_REVIEW_STALE' USING ERRCODE='P2303';END IF;
 END IF;
 IF action='CREW' THEN
  IF t.state<>'PLANNED' THEN RAISE EXCEPTION 'INVALID_TRANSITION' USING ERRCODE='P2311';END IF;
  SELECT * INTO p FROM public.transport_personnel WHERE college_id=cid AND id=driver;
  IF p.status<>'ACTIVE' OR NOT 'DRIVER'=ANY(p.duties) THEN RAISE EXCEPTION 'DRIVER_UNAVAILABLE' USING ERRCODE='P2305';END IF;
  IF p.management_version<>(body->>'expectedDriverVersion')::bigint THEN RAISE EXCEPTION 'STALE_PERSONNEL' USING ERRCODE='P2303';END IF;
  crew:=jsonb_build_object('driver',to_jsonb(p),'conductorChoice',body->>'conductorChoice','noConductorReason',body->'noConductorReason','conductor',NULL);
  IF conductor IS NOT NULL THEN
   SELECT * INTO p FROM public.transport_personnel WHERE college_id=cid AND id=conductor;
   IF p.status<>'ACTIVE' OR NOT 'CONDUCTOR'=ANY(p.duties) THEN RAISE EXCEPTION 'CONDUCTOR_UNAVAILABLE' USING ERRCODE='P2305';END IF;
   IF p.management_version<>(body->>'expectedConductorVersion')::bigint THEN RAISE EXCEPTION 'STALE_PERSONNEL' USING ERRCODE='P2303';END IF;crew:=crew||jsonb_build_object('conductor',to_jsonb(p));
  END IF;
 END IF;
 IF action='START' THEN
  IF t.state<>'PLANNED' THEN RAISE EXCEPTION 'INVALID_TRANSITION' USING ERRCODE='P2311';END IF;
  IF t.driver_id IS NULL OR t.conductor_choice='UNREVIEWED' THEN RAISE EXCEPTION 'CREW_REVIEW_REQUIRED' USING ERRCODE='P2305';END IF;
  FOR person IN SELECT x FROM unnest(ARRAY[t.driver_id,t.conductor_id]) x WHERE x IS NOT NULL LOOP
   SELECT * INTO p FROM public.transport_personnel WHERE college_id=cid AND id=person;
   IF p.status<>'ACTIVE' OR NOT(CASE WHEN person=t.driver_id THEN 'DRIVER' ELSE 'CONDUCTOR' END)=ANY(p.duties) THEN RAISE EXCEPTION 'PERSONNEL_UNAVAILABLE' USING ERRCODE='P2305';END IF;
   IF p.management_version<>(t.crew_snapshot->CASE WHEN person=t.driver_id THEN 'driver' ELSE 'conductor' END->>'management_version')::bigint THEN RAISE EXCEPTION 'CREW_REVIEW_STALE' USING ERRCODE='P2303';END IF;
  END LOOP;
 END IF;
 -- One authoritative instant after all contested locks, resolution and validation.
 decision:=public.trip_decision_time();
 IF action='CREATE' THEN
  IF day<(decision AT TIME ZONE zone)::date THEN RAISE EXCEPTION 'SERVICE_DATE_ENDED' USING ERRCODE='P2312';END IF;
  tid:=gen_random_uuid();departure:=(occ->>'departure')::timestamptz;arrival:=(occ->>'arrival')::timestamptz;window_range:=tstzrange(departure-interval '10 minutes',arrival+interval '10 minutes','[)');
  INSERT INTO public.transport_trips(id,college_id,bus_id,route_id,direction,service_date,timezone,source_schedule_id,source_publication_event_id,source_exception_id,source_management_version,source_snapshot,source_fingerprint,scheduled_departure,scheduled_arrival,reservation_window,state,created_at,bus_snapshot)
  VALUES(tid,cid,bid,rid,dir,day,zone,(occ->'material'->>'scheduleId')::uuid,(occ->>'publicationEventId')::uuid,(occ->'material'->>'exceptionId')::uuid,(occ->>'managementVersion')::bigint,occ||jsonb_build_object('capturedAt',decision),occ->>'fingerprint',departure,arrival,window_range,'PLANNED',decision,to_jsonb(b));
  FOR st IN SELECT value FROM jsonb_array_elements(occ->'material'->'stops') LOOP
   INSERT INTO public.transport_trip_stops VALUES(cid,tid,rid,(st->>'routeStopId')::uuid,(st->>'stopId')::uuid,(st->>'order')::integer,st->>'code',st->>'name',(st->>'time')::time,(st->>'instant')::timestamptz);
  END LOOP;
  INSERT INTO public.transport_trip_resource_reservations(id,college_id,trip_id,resource_id,resource_kind,duty,reservation_window) VALUES(gen_random_uuid(),cid,tid,resource,'BUS','BUS',window_range);
 ELSIF action='CREW' THEN
  UPDATE public.transport_trip_resource_reservations SET released_at=decision WHERE college_id=cid AND trip_id=tid AND duty<>'BUS' AND released_at IS NULL;
  FOR person IN SELECT x FROM unnest(ARRAY[driver,conductor]) x WHERE x IS NOT NULL ORDER BY x LOOP
   SELECT id INTO res FROM public.transport_trip_resources WHERE college_id=cid AND personnel_id=person;
   INSERT INTO public.transport_trip_resource_reservations(id,college_id,trip_id,resource_id,resource_kind,duty,reservation_window) VALUES(gen_random_uuid(),cid,tid,res,'PERSONNEL',CASE WHEN person=driver THEN 'DRIVER' ELSE 'CONDUCTOR' END,t.reservation_window);
  END LOOP;
  UPDATE public.transport_trips SET driver_id=driver,conductor_id=conductor,conductor_choice=body->>'conductorChoice',crew_snapshot=crew,management_version=management_version+1 WHERE college_id=cid AND id=tid;
 ELSIF action='START' THEN
  IF (decision AT TIME ZONE t.timezone)::date<>t.service_date THEN RAISE EXCEPTION 'SERVICE_DATE_ENDED' USING ERRCODE='P2312';END IF;
  IF decision<t.scheduled_departure-interval '5 minutes' OR decision>t.scheduled_departure+interval '15 minutes' OR decision>=t.scheduled_arrival THEN RAISE EXCEPTION 'OUTSIDE_START_WINDOW' USING ERRCODE='P2312';END IF;
  IF EXISTS(SELECT FROM public.transport_trip_resource_reservations rr JOIN public.transport_trip_resources r ON(r.college_id,r.id)=(rr.college_id,rr.resource_id) WHERE rr.college_id=cid AND rr.trip_id=tid AND rr.released_at IS NULL AND r.available_after>decision) THEN RAISE EXCEPTION 'RESOURCE_TURNAROUND' USING ERRCODE='P2313';END IF;
  UPDATE public.transport_trip_resource_reservations SET active=true WHERE college_id=cid AND trip_id=tid AND released_at IS NULL;
  UPDATE public.transport_trips SET state='ACTIVE',started_at=decision,management_version=management_version+1 WHERE college_id=cid AND id=tid;
 ELSE
  IF(action='CANCEL' AND t.state<>'PLANNED') OR(action IN('COMPLETE','ABORT') AND t.state<>'ACTIVE') THEN RAISE EXCEPTION 'INVALID_TRANSITION' USING ERRCODE='P2311';END IF;
  IF action<>'CANCEL' THEN
   UPDATE public.transport_trip_resources SET available_after=greatest(available_after,decision+interval '10 minutes') WHERE college_id=cid AND id IN(SELECT resource_id FROM public.transport_trip_resource_reservations WHERE college_id=cid AND trip_id=tid AND released_at IS NULL);
  END IF;
  UPDATE public.transport_trip_resource_reservations SET active=false,released_at=decision WHERE college_id=cid AND trip_id=tid AND released_at IS NULL;
  UPDATE public.transport_trips SET state=CASE action WHEN 'CANCEL' THEN 'CANCELLED' WHEN 'COMPLETE' THEN 'COMPLETED' ELSE 'ABORTED' END,ended_at=CASE WHEN action='CANCEL' THEN NULL ELSE decision END,management_version=management_version+1 WHERE college_id=cid AND id=tid;
 END IF;
 SELECT to_jsonb(saved) INTO result FROM public.transport_trips saved WHERE college_id=cid AND id=tid;
 validation:=CASE WHEN action IN('CREATE','START') THEN occ ELSE NULL END;
 INSERT INTO public.transport_trip_events VALUES(event,cid,tid,actor,action,btrim(body->>'reason'),decision,expected,(result->>'management_version')::bigint,before_state,result,validation);
 result:=jsonb_build_object('tripId',tid,'managementVersion',(result->>'management_version')::bigint,'state',result->>'state','eventId',event,'decisionAt',decision,'replay',false);
 INSERT INTO public.transport_trip_requests VALUES(cid,actor,key,payload,event,result);RETURN result;
END $$;

CREATE FUNCTION public.inspect_transport_trip_occurrence(cid uuid,actor uuid,sv bigint,rid uuid,dir text,day date) RETURNS jsonb
LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog,public,pg_temp AS $$
BEGIN PERFORM public.trip_authorize(cid,actor,sv);RETURN public.trip_occurrence(cid,rid,dir,day);END $$;

ALTER TABLE public.transport_trip_events ADD CHECK(action IN('CREATE','CREW','START','CANCEL','COMPLETE','ABORT'));
ALTER TABLE public.transport_personnel_events ADD CHECK(action IN('REGISTER','UPDATE'));
-- Lock-only grants must never permit actual source identity writes.
DO $$ DECLARE t text;BEGIN
 FOREACH t IN ARRAY ARRAY['buses','routes','stops','transport_schedules','transport_schedule_exceptions'] LOOP
  EXECUTE format('CREATE TRIGGER trip_lock_key_immutable BEFORE UPDATE OF id ON public.%I FOR EACH ROW EXECUTE FUNCTION public.identity_lock_key_immutable()',t);
 END LOOP;
END $$;
-- Deferred checks see the final committed projection, not intermediate command steps.
-- Invoker reads only tables already readable by the restricted request identity.
CREATE FUNCTION public.trip_consistency_guard() RETURNS trigger LANGUAGE plpgsql SET search_path=pg_catalog,public,pg_temp AS $$
DECLARE t public.transport_trips%ROWTYPE;target uuid;bad integer;wanted integer;
BEGIN
 IF TG_TABLE_NAME='transport_trips' THEN target:=NEW.id;ELSE target:=NEW.trip_id;END IF;
 SELECT * INTO t FROM public.transport_trips WHERE college_id=NEW.college_id AND id=target;
 IF NOT FOUND THEN RAISE EXCEPTION 'MISSING_TRIP' USING ERRCODE='23514';END IF;
 IF t.state IN('CANCELLED','COMPLETED','ABORTED') THEN
  IF EXISTS(SELECT FROM public.transport_trip_resource_reservations WHERE college_id=t.college_id AND trip_id=t.id AND(released_at IS NULL OR active)) THEN RAISE EXCEPTION 'TERMINAL_RESOURCE_LEAK' USING ERRCODE='23514';END IF;
 ELSE
  wanted:=1+(CASE WHEN t.driver_id IS NULL THEN 0 ELSE 1 END)+(CASE WHEN t.conductor_id IS NULL THEN 0 ELSE 1 END);
  IF (SELECT count(*) FROM public.transport_trip_resource_reservations WHERE college_id=t.college_id AND trip_id=t.id AND released_at IS NULL)<>wanted
  OR EXISTS(SELECT FROM public.transport_trip_resource_reservations rr JOIN public.transport_trip_resources r ON(r.college_id,r.id)=(rr.college_id,rr.resource_id)
   WHERE rr.college_id=t.college_id AND rr.trip_id=t.id AND rr.released_at IS NULL AND
   (rr.reservation_window<>t.reservation_window OR rr.active<>(t.state='ACTIVE') OR
   (rr.duty='BUS' AND r.bus_id IS DISTINCT FROM t.bus_id) OR(rr.duty='DRIVER' AND r.personnel_id IS DISTINCT FROM t.driver_id) OR(rr.duty='CONDUCTOR' AND r.personnel_id IS DISTINCT FROM t.conductor_id)))
  THEN RAISE EXCEPTION 'TRIP_RESOURCE_INCONSISTENCY' USING ERRCODE='23514';END IF;
 END IF;
 IF NOT EXISTS(SELECT FROM public.transport_trip_events e WHERE e.college_id=t.college_id AND e.trip_id=t.id AND e.resulting_version=t.management_version AND e.after_snapshot->>'state'=t.state)
 OR(SELECT count(*) FROM public.transport_trip_stops WHERE college_id=t.college_id AND trip_id=t.id)<>jsonb_array_length(t.source_snapshot->'material'->'stops')
 THEN RAISE EXCEPTION 'TRIP_AUDIT_OR_STOP_INCONSISTENCY' USING ERRCODE='23514';END IF;
 RETURN NULL;
END $$;
DO $$ DECLARE t text;BEGIN
 FOREACH t IN ARRAY ARRAY['transport_trips','transport_trip_resource_reservations','transport_trip_stops','transport_trip_events'] LOOP
  EXECUTE format('CREATE CONSTRAINT TRIGGER trip_commit_consistency AFTER INSERT OR UPDATE ON public.%I DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION public.trip_consistency_guard()',t);
 END LOOP;
END $$;
GRANT SELECT ON public.colleges,public.staff_accounts,public.staff_role_grants,public.buses,public.routes,public.stops,public.route_stops,public.transport_schedules,public.transport_schedule_days,public.transport_schedule_stop_times,public.transport_schedule_exceptions,public.transport_schedule_exception_stop_times,public.college_service_closures,public.schedule_management_events TO campusride_trip_writer;
GRANT UPDATE(id) ON public.colleges,public.staff_accounts,public.staff_role_grants,public.buses,public.routes,public.stops,public.transport_schedules,public.transport_schedule_exceptions TO campusride_trip_writer;
GRANT SELECT ON public.transport_personnel,public.transport_personnel_events,public.transport_personnel_requests,public.transport_trip_resources,public.transport_trips,public.transport_trip_stops,public.transport_trip_resource_reservations,public.transport_trip_events,public.transport_trip_requests TO campusride_trip_writer,campusride_runtime;
GRANT INSERT ON public.transport_personnel,public.transport_personnel_events,public.transport_personnel_requests,public.transport_trip_resources,public.transport_trips,public.transport_trip_stops,public.transport_trip_resource_reservations,public.transport_trip_events,public.transport_trip_requests TO campusride_trip_writer;
GRANT UPDATE(display_name,duties,status,management_version) ON public.transport_personnel TO campusride_trip_writer;
GRANT UPDATE(available_after) ON public.transport_trip_resources TO campusride_trip_writer;
GRANT UPDATE(state,management_version,driver_id,conductor_id,conductor_choice,crew_snapshot,started_at,ended_at) ON public.transport_trips TO campusride_trip_writer;
GRANT UPDATE(active,released_at) ON public.transport_trip_resource_reservations TO campusride_trip_writer;
DO $$ DECLARE signature regprocedure;BEGIN
 FOREACH signature IN ARRAY ARRAY[
  'public.trip_canonical(jsonb)'::regprocedure,
  'public.trip_fingerprint(jsonb)'::regprocedure,
  'public.trip_decision_time()'::regprocedure,
  'public.trip_require_fields(jsonb,text[])'::regprocedure,
  'public.trip_require_review(jsonb)'::regprocedure,
  'public.trip_require_version(jsonb,text)'::regprocedure,
  'public.trip_authorize(uuid,uuid,bigint)'::regprocedure,
  'public.trip_day_offsets(date,text)'::regprocedure,
  'public.trip_local_instant(timestamp,text,integer[])'::regprocedure,
  'public.trip_occurrence(uuid,uuid,text,date)'::regprocedure,
  'public.trip_projection_guard()'::regprocedure,
  'public.trip_consistency_guard()'::regprocedure,
  'public.manage_transport_trip(uuid,uuid,bigint,uuid,text,uuid,jsonb)'::regprocedure,
  'public.manage_transport_personnel(uuid,uuid,bigint,uuid,text,uuid,jsonb)'::regprocedure,
  'public.inspect_transport_trip_occurrence(uuid,uuid,bigint,uuid,text,date)'::regprocedure] LOOP
  EXECUTE format('REVOKE ALL ON FUNCTION %s FROM PUBLIC',signature);
  EXECUTE format('GRANT EXECUTE ON FUNCTION %s TO campusride_trip_writer',signature);
 END LOOP;
END $$;
GRANT CREATE ON SCHEMA public TO campusride_trip_writer;
ALTER FUNCTION public.manage_transport_trip(uuid,uuid,bigint,uuid,text,uuid,jsonb) OWNER TO campusride_trip_writer;
ALTER FUNCTION public.manage_transport_personnel(uuid,uuid,bigint,uuid,text,uuid,jsonb) OWNER TO campusride_trip_writer;
ALTER FUNCTION public.inspect_transport_trip_occurrence(uuid,uuid,bigint,uuid,text,date) OWNER TO campusride_trip_writer;
SET LOCAL ROLE campusride_trip_writer;
GRANT EXECUTE ON FUNCTION public.manage_transport_trip(uuid,uuid,bigint,uuid,text,uuid,jsonb),public.manage_transport_personnel(uuid,uuid,bigint,uuid,text,uuid,jsonb),public.inspect_transport_trip_occurrence(uuid,uuid,bigint,uuid,text,date) TO campusride_runtime;
RESET ROLE;
REVOKE CREATE ON SCHEMA public FROM campusride_trip_writer;
