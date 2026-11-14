-- Forward-only lifecycle support. Roles are created by guarded local setup, never request startup.
DO $$ BEGIN
 IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname='campusride_runtime' AND NOT rolsuper AND NOT rolcreaterole AND NOT rolbypassrls)
 OR NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname='campusride_lifecycle_writer' AND NOT rolcanlogin AND NOT rolsuper AND NOT rolcreaterole AND NOT rolbypassrls)
 THEN RAISE EXCEPTION 'Run the reviewed local role bootstrap before V19'; END IF;
 IF pg_has_role('campusride_runtime','campusride_lifecycle_writer','MEMBER') THEN RAISE EXCEPTION 'Runtime must not be a writer member'; END IF;
END $$;
REVOKE CREATE ON SCHEMA public FROM PUBLIC;
ALTER TABLE public.student_bus_assignments
 ADD COLUMN cancelled_at timestamptz,
 ADD COLUMN lifecycle_version bigint NOT NULL DEFAULT 0 CHECK(lifecycle_version>=0),
 ADD COLUMN lifecycle_decided_at timestamptz,
 ADD CONSTRAINT assignment_cancellation_decision CHECK(cancelled_at IS NULL OR cancelled_at=lifecycle_decided_at),
 ADD CONSTRAINT assignment_lifecycle_link_key UNIQUE(college_id,student_profile_id,direction,id);
DO $$ DECLARE n text; BEGIN
 SELECT conname INTO STRICT n FROM pg_constraint WHERE conrelid='public.student_bus_assignments'::regclass AND contype='x';
 EXECUTE format('ALTER TABLE public.student_bus_assignments DROP CONSTRAINT %I',n);
END $$;
ALTER TABLE public.student_bus_assignments ADD CONSTRAINT assignment_non_cancelled_overlap EXCLUDE USING gist
 (student_profile_id WITH =,direction WITH =,daterange(valid_from,valid_through,'[]') WITH &&) WHERE(cancelled_at IS NULL);
CREATE INDEX assignment_live_bus_reservations ON public.student_bus_assignments(college_id,bus_id,direction,valid_from) WHERE cancelled_at IS NULL;
CREATE TABLE public.assignment_lifecycle_events(
 id uuid PRIMARY KEY, college_id uuid NOT NULL,student_profile_id uuid NOT NULL,direction varchar(16) NOT NULL,
 assignment_id uuid NOT NULL,successor_id uuid,actor_staff_id uuid NOT NULL,
 action varchar(16) NOT NULL CHECK(action IN ('CLOSE','CANCEL','REPLACE')),
 reason varchar(500) NOT NULL CHECK(length(btrim(reason)) BETWEEN 3 AND 500 AND reason !~ '[[:cntrl:]]'),
 decision_at timestamptz NOT NULL, previous_version bigint NOT NULL CHECK(previous_version>=0),
 resulting_version bigint NOT NULL CHECK(resulting_version=previous_version+1),
 before_snapshot jsonb NOT NULL CHECK(jsonb_typeof(before_snapshot)='object'),
 after_snapshot jsonb NOT NULL CHECK(jsonb_typeof(after_snapshot)='object'),
 UNIQUE(college_id,id),UNIQUE(college_id,assignment_id,resulting_version),UNIQUE(college_id,successor_id),
 CHECK((action='REPLACE')=(successor_id IS NOT NULL)),CHECK(successor_id IS NULL OR successor_id<>assignment_id),
 FOREIGN KEY(college_id,actor_staff_id) REFERENCES public.staff_accounts(college_id,id),
 FOREIGN KEY(college_id,student_profile_id,direction,assignment_id) REFERENCES public.student_bus_assignments(college_id,student_profile_id,direction,id),
 FOREIGN KEY(college_id,student_profile_id,direction,successor_id) REFERENCES public.student_bus_assignments(college_id,student_profile_id,direction,id)
);
CREATE INDEX assignment_lifecycle_history ON public.assignment_lifecycle_events(college_id,assignment_id,decision_at,id);
CREATE TABLE public.assignment_lifecycle_requests(
 college_id uuid NOT NULL,actor_staff_id uuid NOT NULL,request_key uuid NOT NULL,
 payload jsonb NOT NULL CHECK(jsonb_typeof(payload)='array'),event_id uuid NOT NULL,result jsonb NOT NULL,
 PRIMARY KEY(college_id,actor_staff_id,request_key),
 FOREIGN KEY(college_id,actor_staff_id) REFERENCES public.staff_accounts(college_id,id),
 FOREIGN KEY(college_id,event_id) REFERENCES public.assignment_lifecycle_events(college_id,id)
);
CREATE FUNCTION public.lifecycle_append_only() RETURNS trigger LANGUAGE plpgsql SET search_path=pg_catalog AS $$
BEGIN RAISE EXCEPTION 'Lifecycle history is append-only' USING ERRCODE='23514'; END $$;
CREATE TRIGGER lifecycle_event_immutable BEFORE UPDATE OR DELETE ON public.assignment_lifecycle_events FOR EACH ROW EXECUTE FUNCTION public.lifecycle_append_only();
CREATE TRIGGER lifecycle_event_no_truncate BEFORE TRUNCATE ON public.assignment_lifecycle_events FOR EACH STATEMENT EXECUTE FUNCTION public.lifecycle_append_only();
CREATE TRIGGER lifecycle_request_immutable BEFORE UPDATE OR DELETE ON public.assignment_lifecycle_requests FOR EACH ROW EXECUTE FUNCTION public.lifecycle_append_only();
CREATE TRIGGER lifecycle_request_no_truncate BEFORE TRUNCATE ON public.assignment_lifecycle_requests FOR EACH STATEMENT EXECUTE FUNCTION public.lifecycle_append_only();
-- PostgreSQL locking SELECT needs UPDATE on one column; actual key UPDATE is always rejected.
CREATE FUNCTION public.identity_lock_key_immutable() RETURNS trigger LANGUAGE plpgsql SET search_path=pg_catalog AS $$
BEGIN RAISE EXCEPTION 'Identity key is immutable' USING ERRCODE='42501'; END $$;
DO $$ DECLARE t text; BEGIN
 FOREACH t IN ARRAY ARRAY['colleges','student_profiles','users','staff_accounts','staff_role_grants','student_complaints','student_lost_reports'] LOOP
 EXECUTE format('CREATE TRIGGER lifecycle_identity_key_immutable BEFORE UPDATE OF id ON public.%I FOR EACH ROW EXECUTE FUNCTION public.identity_lock_key_immutable()',t);
 END LOOP;
END $$;
CREATE TRIGGER lifecycle_role_key_immutable BEFORE UPDATE OF user_id ON public.user_roles FOR EACH ROW EXECUTE FUNCTION public.identity_lock_key_immutable();

CREATE OR REPLACE FUNCTION public.guard_assignment() RETURNS trigger LANGUAGE plpgsql SET search_path=pg_catalog,public,pg_temp AS $$
DECLARE b buses%ROWTYPE; route_status TEXT; board_order INTEGER; alight_order INTEGER; current_peak BIGINT; local_today DATE;
BEGIN
    IF TG_OP='DELETE' THEN RAISE EXCEPTION 'Assignments are historical records' USING ERRCODE='23514'; END IF;
    IF TG_OP='INSERT' AND (NEW.cancelled_at IS NOT NULL OR NEW.lifecycle_version<>0 OR NEW.lifecycle_decided_at IS NOT NULL) THEN
      RAISE EXCEPTION 'New assignments cannot contain lifecycle changes' USING ERRCODE='23514'; END IF;
    IF TG_OP='UPDATE' THEN
      IF OLD.cancelled_at IS NOT NULL THEN RAISE EXCEPTION 'Canceled assignment is immutable' USING ERRCODE='23514'; END IF;
      IF (NEW.id,NEW.college_id,NEW.student_profile_id,NEW.bus_id,NEW.route_id,NEW.boarding_route_stop_id,NEW.alighting_route_stop_id,NEW.direction,NEW.valid_from,NEW.created_at)
       IS DISTINCT FROM (OLD.id,OLD.college_id,OLD.student_profile_id,OLD.bus_id,OLD.route_id,OLD.boarding_route_stop_id,OLD.alighting_route_stop_id,OLD.direction,OLD.valid_from,OLD.created_at)
      THEN RAISE EXCEPTION 'Assignment identity is immutable' USING ERRCODE='23514'; END IF;
      IF current_user='campusride_lifecycle_writer' THEN
       IF NEW.lifecycle_version<>OLD.lifecycle_version+1 OR NEW.lifecycle_decided_at IS NULL THEN RAISE EXCEPTION 'Invalid lifecycle version' USING ERRCODE='23514'; END IF;
       SELECT (NEW.lifecycle_decided_at AT TIME ZONE timezone)::date INTO local_today FROM public.colleges WHERE id=OLD.college_id;
       IF NEW.cancelled_at IS NOT NULL THEN
        IF NEW.cancelled_at<>NEW.lifecycle_decided_at OR NEW.valid_through IS DISTINCT FROM OLD.valid_through OR local_today IS NULL OR OLD.valid_from<=local_today THEN
         RAISE EXCEPTION 'Only future assignments may be canceled' USING ERRCODE='23514'; END IF;
        RETURN NEW;
       END IF;
       IF OLD.valid_from>local_today OR local_today IS NULL OR NEW.valid_through<local_today THEN RAISE EXCEPTION 'Invalid current closure date' USING ERRCODE='23514'; END IF;
      ELSE
       -- Trusted migration/setup owners retain legacy V5 shortening for controlled test/setup SQL.
       -- Ordinary runtime has NO assignment UPDATE privilege. Owners are outside audit tamper guarantees.
       IF NOT pg_has_role(current_user,(SELECT relowner FROM pg_class WHERE oid='public.student_bus_assignments'::regclass),'USAGE')
        OR (NEW.cancelled_at,NEW.lifecycle_version,NEW.lifecycle_decided_at) IS DISTINCT FROM (OLD.cancelled_at,OLD.lifecycle_version,OLD.lifecycle_decided_at)
       THEN RAISE EXCEPTION 'Controlled lifecycle writer required' USING ERRCODE='42501'; END IF;
       SELECT (clock_timestamp() AT TIME ZONE timezone)::date INTO local_today FROM public.colleges WHERE id=OLD.college_id;
       IF local_today IS NULL OR NEW.valid_through<local_today-1 THEN RAISE EXCEPTION 'Assignment history cannot be rewritten' USING ERRCODE='23514'; END IF;
      END IF;
      IF NEW.valid_through IS NULL OR (OLD.valid_through IS NOT NULL AND NEW.valid_through>=OLD.valid_through) THEN
       RAISE EXCEPTION 'Only genuine shortening is permitted' USING ERRCODE='23514'; END IF;
      RETURN NEW;
    END IF;

    IF NOT EXISTS (SELECT 1 FROM colleges c JOIN student_profiles s ON s.college_id=c.id WHERE c.id=NEW.college_id AND c.timezone IS NOT NULL AND s.id=NEW.student_profile_id AND s.eligibility='APPROVED') THEN
        RAISE EXCEPTION 'Assignment requires an approved student and college time zone' USING ERRCODE='23514';
    END IF;
    -- Updating the guard serializes capacity checks, including repeatable-read transactions.
    UPDATE buses SET capacity_guard=capacity_guard+1 WHERE id=NEW.bus_id AND college_id=NEW.college_id RETURNING * INTO b;
    IF NOT FOUND OR b.status <> 'ACTIVE' THEN RAISE EXCEPTION 'Assignment requires an active college bus' USING ERRCODE='23514'; END IF;
    SELECT status INTO route_status FROM routes WHERE id=NEW.route_id AND college_id=NEW.college_id FOR UPDATE;
    IF NOT FOUND OR route_status <> 'ACTIVE' THEN RAISE EXCEPTION 'Assignment requires an active college route' USING ERRCODE='23514'; END IF;
    SELECT stop_order INTO board_order FROM route_stops WHERE id=NEW.boarding_route_stop_id AND college_id=NEW.college_id AND route_id=NEW.route_id;
    SELECT stop_order INTO alight_order FROM route_stops WHERE id=NEW.alighting_route_stop_id AND college_id=NEW.college_id AND route_id=NEW.route_id;
    IF board_order IS NULL OR alight_order IS NULL OR board_order >= alight_order THEN
        RAISE EXCEPTION 'Boarding must precede alighting on the assigned route' USING ERRCODE='23514';
    END IF;
    WITH overlapping_assignments AS (
        SELECT greatest(valid_from, NEW.valid_from) AS start_date,
               least(coalesce(valid_through, 'infinity'::date), coalesce(NEW.valid_through, 'infinity'::date)) AS end_date
        FROM student_bus_assignments
        WHERE college_id=NEW.college_id AND bus_id=NEW.bus_id AND direction=NEW.direction AND cancelled_at IS NULL
          AND daterange(valid_from, valid_through, '[]') && daterange(NEW.valid_from, NEW.valid_through, '[]')
    ), events AS (
        SELECT start_date AS event_date, 1 AS delta FROM overlapping_assignments
        UNION ALL SELECT end_date + 1, -1 FROM overlapping_assignments WHERE isfinite(end_date)
    ), daily AS (SELECT event_date, sum(delta) AS delta FROM events GROUP BY event_date),
    occupancy AS (SELECT sum(delta) OVER (ORDER BY event_date) AS count FROM daily)
    SELECT coalesce(max(count),0) INTO current_peak FROM occupancy;
    IF current_peak >= b.capacity THEN RAISE EXCEPTION 'Bus assignment exceeds capacity' USING ERRCODE='23514'; END IF;
    RETURN NEW;
END;
$$;

CREATE FUNCTION public.change_assignment_lifecycle(
 p_college uuid,p_actor uuid,p_actor_version bigint,p_assignment uuid,p_action text,p_expected_version bigint,
 p_key uuid,p_reason text,p_last_date date,p_bus uuid,p_route uuid,p_board uuid,p_alight uuid,p_from date,p_through date,p_confirmed boolean)
 RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path=pg_catalog,public,pg_temp AS $$
DECLARE candidate public.student_bus_assignments%ROWTYPE; original public.student_bus_assignments%ROWTYPE;
 staff_row public.staff_accounts%ROWTYPE; prior public.assignment_lifecycle_requests%ROWTYPE;
 zone text; college_state text; student_user uuid; eligibility text; user_state text; role_count int; grant_count int;
 bus_lock uuid; decision timestamptz; today date; last_date date; successor uuid; event uuid; before_state jsonb; after_state jsonb; body jsonb; result jsonb;
BEGIN
 IF p_college IS NULL OR p_actor IS NULL OR p_actor_version IS NULL OR p_assignment IS NULL OR p_expected_version IS NULL OR p_expected_version<0
  OR p_key IS NULL OR p_confirmed IS DISTINCT FROM true OR p_action IS NULL OR p_action NOT IN ('CLOSE','CANCEL','REPLACE')
  OR p_reason IS NULL OR length(btrim(p_reason)) NOT BETWEEN 3 AND 500 OR p_reason ~ '[[:cntrl:]]'
 THEN RAISE EXCEPTION 'INVALID_LIFECYCLE_INPUT' USING ERRCODE='P1904'; END IF;
 IF (p_action='CLOSE' AND (p_last_date IS NULL OR NOT isfinite(p_last_date)))
  OR (p_action<>'CLOSE' AND p_last_date IS NOT NULL)
  OR (p_action<>'REPLACE' AND (p_bus IS NOT NULL OR p_route IS NOT NULL OR p_board IS NOT NULL OR p_alight IS NOT NULL OR p_from IS NOT NULL OR p_through IS NOT NULL))
  OR (p_action='REPLACE' AND (p_bus IS NULL OR p_route IS NULL OR p_board IS NULL OR p_alight IS NULL OR p_from IS NULL OR NOT isfinite(p_from) OR (p_through IS NOT NULL AND (NOT isfinite(p_through) OR p_through<p_from))))
 THEN RAISE EXCEPTION 'INVALID_LIFECYCLE_INPUT' USING ERRCODE='P1904'; END IF;
 SELECT * INTO candidate FROM public.student_bus_assignments a WHERE a.college_id=p_college AND a.id=p_assignment;
 IF NOT FOUND THEN RAISE EXCEPTION 'NOT_FOUND' USING ERRCODE='P1902'; END IF;
 body:=jsonb_build_array(p_assignment,p_action,p_expected_version,btrim(p_reason),p_last_date,p_bus,p_route,p_board,p_alight,p_from,p_through);
 PERFORM pg_advisory_xact_lock(hashtextextended('assignment-lifecycle:'||p_college||':'||p_actor||':'||p_key,219));
 -- Matches V18's identity lock sequence; do not reorder profile/role/user or grant/staff.
 SELECT c.status,c.timezone INTO college_state,zone FROM public.colleges c WHERE c.id=p_college FOR SHARE;
 IF college_state IS DISTINCT FROM 'ACTIVE' THEN RAISE EXCEPTION 'UNAUTHENTICATED' USING ERRCODE='P1901'; END IF;
 SELECT s.user_id,s.eligibility INTO student_user,eligibility FROM public.student_profiles s WHERE s.college_id=p_college AND s.id=candidate.student_profile_id FOR SHARE;
 PERFORM 1 FROM public.user_roles ur WHERE ur.college_id=p_college AND ur.user_id=student_user AND ur.role_code='STUDENT' FOR SHARE;
 GET DIAGNOSTICS role_count=ROW_COUNT;
 SELECT u.status INTO user_state FROM public.users u WHERE u.college_id=p_college AND u.id=student_user FOR SHARE;
 PERFORM 1 FROM public.staff_role_grants g WHERE g.college_id=p_college AND g.staff_id=p_actor AND g.role_code='TRANSPORT_ADMIN' AND g.revoked_at IS NULL FOR SHARE;
 GET DIAGNOSTICS grant_count=ROW_COUNT;
 SELECT * INTO staff_row FROM public.staff_accounts s WHERE s.college_id=p_college AND s.id=p_actor FOR SHARE;
 IF NOT FOUND OR grant_count<>1 OR staff_row.status<>'ACTIVE' OR staff_row.password_hash IS NULL OR staff_row.email_verified_at IS NULL OR staff_row.session_version<>p_actor_version
 THEN RAISE EXCEPTION 'UNAUTHENTICATED' USING ERRCODE='P1901'; END IF;
 IF zone IS NULL OR NOT EXISTS(SELECT 1 FROM pg_timezone_names WHERE name=zone) THEN RAISE EXCEPTION 'TIMEZONE_NOT_CONFIGURED' USING ERRCODE='P1907'; END IF;
 IF p_action='REPLACE' AND (eligibility IS DISTINCT FROM 'APPROVED' OR user_state IS DISTINCT FROM 'ACTIVE' OR role_count<>1)
 THEN RAISE EXCEPTION 'STUDENT_INELIGIBLE' USING ERRCODE='P1905'; END IF;
 SELECT * INTO prior FROM public.assignment_lifecycle_requests r WHERE r.college_id=p_college AND r.actor_staff_id=p_actor AND r.request_key=p_key;
 IF FOUND THEN
  IF prior.payload<>body THEN RAISE EXCEPTION 'IDEMPOTENCY_KEY_REUSED' USING ERRCODE='P1906'; END IF;
  RETURN prior.result||jsonb_build_object('replay',true);
 END IF;
 -- UPDATE the real capacity guards in PostgreSQL UUID order, before assignment row UPDATE locks.
 FOR bus_lock IN SELECT DISTINCT x FROM unnest(ARRAY[candidate.bus_id,p_bus]) x WHERE x IS NOT NULL ORDER BY x LOOP
  UPDATE public.buses SET capacity_guard=capacity_guard+1 WHERE college_id=p_college AND id=bus_lock;
  IF NOT FOUND THEN RAISE EXCEPTION 'BUS_NOT_FOUND' USING ERRCODE='P1907'; END IF;
 END LOOP;
 IF p_action='REPLACE' THEN
  PERFORM 1 FROM public.buses b WHERE b.college_id=p_college AND b.id=p_bus AND b.status='ACTIVE';
  IF NOT FOUND THEN RAISE EXCEPTION 'BUS_INACTIVE' USING ERRCODE='P1907'; END IF;
  PERFORM 1 FROM public.routes r WHERE r.college_id=p_college AND r.id=p_route AND r.status='ACTIVE' FOR UPDATE;
  IF NOT FOUND THEN RAISE EXCEPTION 'ROUTE_INACTIVE' USING ERRCODE='P1907'; END IF;
  -- Existing V17 order is row then advisory; its known opposite route-stop order can deadlock.
  PERFORM pg_advisory_xact_lock(hashtextextended(p_route::text,17));
 END IF;
 SELECT * INTO original FROM public.student_bus_assignments a WHERE a.college_id=p_college AND a.id=p_assignment FOR UPDATE;
 IF original.lifecycle_version<>p_expected_version OR original.cancelled_at IS NOT NULL THEN RAISE EXCEPTION 'STALE_ASSIGNMENT' USING ERRCODE='P1903'; END IF;
 -- The authoritative operation-time decision: one wall-clock capture, after contested locks.
 decision:=clock_timestamp();today:=(decision AT TIME ZONE zone)::date;before_state:=to_jsonb(original);
 IF p_action='CANCEL' OR (p_action='REPLACE' AND original.valid_from>today) THEN
  IF original.valid_from<=today OR (p_action='REPLACE' AND p_from<=today) THEN RAISE EXCEPTION 'ASSIGNMENT_NOT_FUTURE' USING ERRCODE='P1907'; END IF;
  UPDATE public.student_bus_assignments SET cancelled_at=decision,lifecycle_decided_at=decision,lifecycle_version=lifecycle_version+1 WHERE id=p_assignment;
 ELSE
  IF original.valid_from>today OR (original.valid_through IS NOT NULL AND original.valid_through<today) THEN RAISE EXCEPTION 'ASSIGNMENT_NOT_CURRENT' USING ERRCODE='P1907'; END IF;
  IF p_action='REPLACE' THEN last_date:=p_from-1; ELSE last_date:=p_last_date; END IF;
  IF last_date<today OR (original.valid_through IS NOT NULL AND last_date>=original.valid_through) THEN RAISE EXCEPTION 'INVALID_CLOSURE_DATE' USING ERRCODE='P1907'; END IF;
  UPDATE public.student_bus_assignments SET valid_through=last_date,lifecycle_decided_at=decision,lifecycle_version=lifecycle_version+1 WHERE id=p_assignment;
 END IF;
 IF p_action='REPLACE' THEN
  successor:=gen_random_uuid();
  INSERT INTO public.student_bus_assignments(id,college_id,student_profile_id,bus_id,route_id,boarding_route_stop_id,alighting_route_stop_id,direction,valid_from,valid_through)
   VALUES(successor,p_college,original.student_profile_id,p_bus,p_route,p_board,p_alight,original.direction,p_from,p_through);
  INSERT INTO public.assignment_creation_events(id,college_id,assignment_id,actor_staff_id,action) VALUES(gen_random_uuid(),p_college,successor,p_actor,'CREATED');
 END IF;
 SELECT to_jsonb(a) INTO after_state FROM public.student_bus_assignments a WHERE a.id=p_assignment;
 event:=gen_random_uuid();
 INSERT INTO public.assignment_lifecycle_events(id,college_id,student_profile_id,direction,assignment_id,successor_id,actor_staff_id,action,reason,decision_at,previous_version,resulting_version,before_snapshot,after_snapshot)
  VALUES(event,p_college,original.student_profile_id,original.direction,p_assignment,successor,p_actor,p_action,btrim(p_reason),decision,original.lifecycle_version,original.lifecycle_version+1,before_state,after_state);
 result:=jsonb_build_object('assignmentId',p_assignment,'successorId',successor,'eventId',event,'lifecycleVersion',original.lifecycle_version+1,'decisionAt',decision,'replay',false);
 INSERT INTO public.assignment_lifecycle_requests(college_id,actor_staff_id,request_key,payload,event_id,result) VALUES(p_college,p_actor,p_key,body,event,result);
 RETURN result;
END $$;

-- No dynamic SQL or arbitrary clock/actor session variables are used by the controlled writer.
GRANT USAGE ON SCHEMA public TO campusride_lifecycle_writer,campusride_runtime;
GRANT SELECT ON public.colleges,public.student_profiles,public.user_roles,public.users,public.staff_role_grants,public.staff_accounts,
 public.buses,public.routes,public.route_stops,public.student_bus_assignments,public.assignment_lifecycle_events,public.assignment_lifecycle_requests TO campusride_lifecycle_writer;
GRANT UPDATE(id) ON public.colleges,public.student_profiles,public.users,public.staff_accounts,public.staff_role_grants TO campusride_lifecycle_writer,campusride_runtime;
GRANT UPDATE(user_id) ON public.user_roles TO campusride_lifecycle_writer,campusride_runtime;
GRANT UPDATE(capacity_guard) ON public.buses TO campusride_lifecycle_writer;
GRANT UPDATE(definition_guard) ON public.routes TO campusride_lifecycle_writer;
GRANT UPDATE(valid_through,cancelled_at,lifecycle_decided_at,lifecycle_version) ON public.student_bus_assignments TO campusride_lifecycle_writer;
GRANT INSERT(id,college_id,student_profile_id,bus_id,route_id,boarding_route_stop_id,alighting_route_stop_id,direction,valid_from,valid_through) ON public.student_bus_assignments TO campusride_lifecycle_writer,campusride_runtime;
GRANT INSERT ON public.assignment_creation_events,public.assignment_lifecycle_events,public.assignment_lifecycle_requests TO campusride_lifecycle_writer;
-- Needed temporarily for a non-superuser migrator to transfer function ownership; removed in this transaction.
GRANT CREATE ON SCHEMA public TO campusride_lifecycle_writer;
REVOKE ALL ON FUNCTION public.change_assignment_lifecycle(uuid,uuid,bigint,uuid,text,bigint,uuid,text,date,uuid,uuid,uuid,uuid,date,date,boolean) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.change_assignment_lifecycle(uuid,uuid,bigint,uuid,text,bigint,uuid,text,date,uuid,uuid,uuid,uuid,date,date,boolean) TO campusride_runtime;
ALTER FUNCTION public.change_assignment_lifecycle(uuid,uuid,bigint,uuid,text,bigint,uuid,text,date,uuid,uuid,uuid,uuid,date,date,boolean) OWNER TO campusride_lifecycle_writer;
REVOKE CREATE ON SCHEMA public FROM campusride_lifecycle_writer;

-- Complete ordinary portal permission inventory: college-controlled provisioning/publication is separate.
GRANT SELECT ON ALL TABLES IN SCHEMA public TO campusride_runtime;
GRANT INSERT ON public.assignment_creation_events,public.assignment_creation_requests,
 public.buses,public.routes,public.stops,public.route_stops,public.fleet_events,public.fleet_creation_requests,public.route_events,public.route_creation_requests,
 public.account_activation_tokens,public.password_reset_tokens,public.staff_activation_tokens,public.staff_reset_tokens,public.staff_access_events,
 public.student_complaints,public.complaint_events,public.student_feedback,public.student_lost_reports,public.lost_report_events,
 public.pass_session_guards,public.student_pass_credentials TO campusride_runtime;
GRANT UPDATE(status,capacity_guard) ON public.buses TO campusride_runtime;
GRANT UPDATE(status,definition_guard) ON public.routes TO campusride_runtime;
GRANT UPDATE(route_guard) ON public.stops TO campusride_runtime;
GRANT UPDATE(password_hash,status,email_verified_at,session_version) ON public.users,public.staff_accounts TO campusride_runtime;
GRANT UPDATE(consumed_at,revoked_at) ON public.account_activation_tokens,public.password_reset_tokens,public.staff_activation_tokens,public.staff_reset_tokens TO campusride_runtime;
GRANT UPDATE(version) ON public.pass_session_guards TO campusride_runtime;
GRANT UPDATE(revoked_at) ON public.student_pass_credentials TO campusride_runtime;
GRANT DELETE ON public.student_pass_credentials TO campusride_runtime;
GRANT UPDATE(read_at) ON public.student_notification_deliveries TO campusride_runtime;
GRANT UPDATE(id) ON public.student_complaints,public.student_lost_reports TO campusride_runtime;

-- Existing deliveries are immutable snapshots; only NEW publications use this predicate.
CREATE OR REPLACE FUNCTION public.notice_snapshot() RETURNS trigger LANGUAGE plpgsql SET search_path=pg_catalog,public,pg_temp AS $$
DECLARE zone TEXT; service_date DATE;
BEGIN
 IF OLD.status='DRAFT' AND NEW.status='PUBLISHED' THEN
  SELECT timezone INTO zone FROM colleges WHERE id=NEW.college_id AND status='ACTIVE';
  IF zone IS NULL OR NOT EXISTS (SELECT 1 FROM pg_timezone_names WHERE name=zone) THEN RAISE EXCEPTION 'College timezone unavailable'; END IF;
  service_date := (NEW.published_at AT TIME ZONE zone)::date;
  INSERT INTO student_notification_deliveries(id,college_id,notice_id,student_profile_id)
  SELECT gen_random_uuid(), NEW.college_id,NEW.id,s.id
  FROM student_profiles s JOIN users u ON u.id=s.user_id AND u.college_id=s.college_id
  JOIN user_roles ur ON ur.college_id=u.college_id AND ur.user_id=u.id AND ur.role_code='STUDENT'
  WHERE s.college_id=NEW.college_id AND s.eligibility='APPROVED' AND u.status='ACTIVE'
   AND (NEW.audience='COLLEGE' OR (NEW.audience='STUDENT' AND s.id=NEW.student_profile_id)
    OR (NEW.audience='ROUTE' AND EXISTS (SELECT 1 FROM student_bus_assignments a WHERE a.college_id=s.college_id AND a.student_profile_id=s.id AND a.route_id=NEW.route_id AND a.cancelled_at IS NULL AND a.valid_from<=service_date AND (a.valid_through IS NULL OR a.valid_through>=service_date))));
 END IF;
 RETURN NEW;
END $$;
