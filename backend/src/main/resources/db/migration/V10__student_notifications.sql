-- Published notices and their recipient snapshots are immutable. Only read_at may change.
CREATE TABLE transport_notices (
 id UUID PRIMARY KEY,
 college_id UUID NOT NULL REFERENCES colleges(id),
 idempotency_key VARCHAR(120) NOT NULL CHECK (length(btrim(idempotency_key)) BETWEEN 1 AND 120),
 title VARCHAR(160) NOT NULL CHECK (length(btrim(title)) BETWEEN 1 AND 160),
 message VARCHAR(4000) NOT NULL CHECK (length(btrim(message)) BETWEEN 1 AND 4000),
 audience VARCHAR(16) NOT NULL CHECK (audience IN ('COLLEGE','ROUTE','STUDENT')),
 route_id UUID,
 student_profile_id UUID,
 status VARCHAR(16) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','PUBLISHED')),
 published_at TIMESTAMPTZ,
 UNIQUE (college_id,id), UNIQUE (college_id,idempotency_key),
 FOREIGN KEY (college_id,route_id) REFERENCES routes(college_id,id),
 FOREIGN KEY (college_id,student_profile_id) REFERENCES student_profiles(college_id,id),
 CHECK ((audience='COLLEGE' AND route_id IS NULL AND student_profile_id IS NULL) OR
        (audience='ROUTE' AND route_id IS NOT NULL AND student_profile_id IS NULL) OR
        (audience='STUDENT' AND route_id IS NULL AND student_profile_id IS NOT NULL)),
 CHECK ((status='DRAFT' AND published_at IS NULL) OR (status='PUBLISHED' AND published_at IS NOT NULL))
);
CREATE TABLE student_notification_deliveries (
 id UUID PRIMARY KEY,
 college_id UUID NOT NULL,
 notice_id UUID NOT NULL,
 student_profile_id UUID NOT NULL,
 read_at TIMESTAMPTZ,
 UNIQUE (college_id,notice_id,student_profile_id),
 FOREIGN KEY (college_id,notice_id) REFERENCES transport_notices(college_id,id),
 FOREIGN KEY (college_id,student_profile_id) REFERENCES student_profiles(college_id,id)
);
CREATE INDEX notification_student_idx ON student_notification_deliveries(college_id,student_profile_id,notice_id);
CREATE FUNCTION notice_history_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF TG_OP='DELETE' THEN
  IF OLD.status='PUBLISHED' THEN RAISE EXCEPTION 'Published notice is immutable'; END IF;
  RETURN OLD;
 END IF;
 IF TG_OP='INSERT' THEN
  IF NEW.status <> 'DRAFT' OR NEW.published_at IS NOT NULL THEN RAISE EXCEPTION 'Notice must be created as a draft'; END IF;
 ELSIF OLD.status='PUBLISHED' THEN
  RAISE EXCEPTION 'Published notice is immutable';
 ELSIF NEW.status='PUBLISHED' THEN
  IF NEW.id<>OLD.id OR NEW.college_id<>OLD.college_id OR NEW.idempotency_key<>OLD.idempotency_key OR NEW.title<>OLD.title OR NEW.message<>OLD.message OR NEW.audience<>OLD.audience OR NEW.route_id IS DISTINCT FROM OLD.route_id OR NEW.student_profile_id IS DISTINCT FROM OLD.student_profile_id THEN RAISE EXCEPTION 'Cannot change a notice while publishing'; END IF;
  NEW.published_at := clock_timestamp();
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER notice_history BEFORE INSERT OR UPDATE OR DELETE ON transport_notices FOR EACH ROW EXECUTE FUNCTION notice_history_guard();
CREATE FUNCTION notice_snapshot() RETURNS trigger LANGUAGE plpgsql AS $$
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
    OR (NEW.audience='ROUTE' AND EXISTS (SELECT 1 FROM student_bus_assignments a WHERE a.college_id=s.college_id AND a.student_profile_id=s.id AND a.route_id=NEW.route_id AND a.valid_from<=service_date AND (a.valid_through IS NULL OR a.valid_through>=service_date))));
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER notice_create_snapshot AFTER UPDATE ON transport_notices FOR EACH ROW EXECUTE FUNCTION notice_snapshot();
CREATE FUNCTION delivery_history_guard() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF TG_OP='INSERT' THEN
  IF pg_trigger_depth()<2 THEN RAISE EXCEPTION 'Deliveries may only be created during publication'; END IF;
  RETURN NEW;
 ELSIF TG_OP='DELETE' THEN RAISE EXCEPTION 'Delivery history is immutable';
 ELSE
  IF NEW.id<>OLD.id OR NEW.college_id<>OLD.college_id OR NEW.notice_id<>OLD.notice_id OR NEW.student_profile_id<>OLD.student_profile_id OR (OLD.read_at IS NOT NULL AND NEW.read_at IS DISTINCT FROM OLD.read_at) OR (OLD.read_at IS NULL AND NEW.read_at IS NULL) THEN RAISE EXCEPTION 'Delivery history is immutable'; END IF;
  RETURN NEW;
 END IF;
END $$;
CREATE TRIGGER delivery_history BEFORE INSERT OR UPDATE OR DELETE ON student_notification_deliveries FOR EACH ROW EXECUTE FUNCTION delivery_history_guard();
