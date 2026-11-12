CREATE TABLE student_complaints (
 id UUID PRIMARY KEY,
 reference VARCHAR(35) NOT NULL UNIQUE CHECK (reference ~ '^CR-[0-9a-f]{32}$'),
 college_id UUID NOT NULL,
 student_profile_id UUID NOT NULL,
 category VARCHAR(20) NOT NULL CHECK (category IN ('BUS_SERVICE','ROUTE_OR_STOP','STAFF_CONDUCT','SAFETY','OTHER')),
 description TEXT NOT NULL CHECK (char_length(description) BETWEEN 10 AND 2000),
 idempotency_key UUID NOT NULL,
 payload_fingerprint CHAR(64) NOT NULL CHECK (payload_fingerprint ~ '^[0-9a-f]{64}$'),
 created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
 UNIQUE (college_id,id), UNIQUE (college_id,student_profile_id,idempotency_key),
 FOREIGN KEY (college_id,student_profile_id) REFERENCES student_profiles(college_id,id)
);
CREATE INDEX student_complaints_history_idx ON student_complaints(college_id,student_profile_id,created_at DESC,id DESC);
CREATE TABLE complaint_events (
 id UUID PRIMARY KEY,
 college_id UUID NOT NULL,
 complaint_id UUID NOT NULL,
 sequence INTEGER NOT NULL CHECK (sequence>0),
 event_type VARCHAR(16) NOT NULL CHECK (event_type IN ('SUBMITTED','REPLY','STATUS')),
 status VARCHAR(16) CHECK (status IN ('OPEN','IN_PROGRESS','RESOLVED','CLOSED')),
 message TEXT CHECK (message IS NULL OR char_length(message) BETWEEN 1 AND 2000),
 origin VARCHAR(16) NOT NULL CHECK (origin IN ('STUDENT','LOCAL_DEMO')),
 source_key VARCHAR(120),
 created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
 UNIQUE (college_id,complaint_id,sequence),
 UNIQUE (college_id,complaint_id,source_key),
 FOREIGN KEY (college_id,complaint_id) REFERENCES student_complaints(college_id,id),
 CHECK ((event_type='SUBMITTED' AND sequence=1 AND status IS NOT NULL AND status='OPEN' AND message IS NULL AND origin='STUDENT' AND source_key IS NULL)
   OR (event_type='REPLY' AND sequence>1 AND status IS NULL AND message IS NOT NULL AND origin='LOCAL_DEMO' AND source_key IS NOT NULL AND length(btrim(source_key)) BETWEEN 1 AND 120)
   OR (event_type='STATUS' AND sequence>1 AND status IS NOT NULL AND origin='LOCAL_DEMO' AND source_key IS NOT NULL AND length(btrim(source_key)) BETWEEN 1 AND 120))
);
CREATE INDEX complaint_events_order_idx ON complaint_events(college_id,complaint_id,sequence);
CREATE FUNCTION protect_complaint_history() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 RAISE EXCEPTION 'Complaint history is immutable';
END $$;
CREATE TRIGGER complaint_immutable BEFORE UPDATE OR DELETE ON student_complaints FOR EACH ROW EXECUTE FUNCTION protect_complaint_history();
CREATE FUNCTION guard_complaint_event() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE latest_sequence INTEGER; current_status TEXT;
BEGIN
 IF TG_OP <> 'INSERT' THEN RAISE EXCEPTION 'Complaint history is immutable'; END IF;
 PERFORM 1 FROM student_complaints WHERE college_id=NEW.college_id AND id=NEW.complaint_id FOR NO KEY UPDATE;
 IF NOT FOUND THEN RAISE EXCEPTION 'Unknown complaint'; END IF;
 SELECT COALESCE(max(sequence),0) INTO latest_sequence FROM complaint_events WHERE college_id=NEW.college_id AND complaint_id=NEW.complaint_id;
 IF NEW.sequence<>latest_sequence+1 THEN RAISE EXCEPTION 'Invalid event sequence'; END IF;
 IF NEW.sequence>1 THEN
  SELECT status INTO current_status FROM complaint_events WHERE college_id=NEW.college_id AND complaint_id=NEW.complaint_id AND status IS NOT NULL ORDER BY sequence DESC LIMIT 1;
  IF current_status='CLOSED' THEN RAISE EXCEPTION 'Closed complaints are terminal'; END IF;
  IF NEW.event_type='STATUS' AND NOT ((current_status='OPEN' AND NEW.status IN ('IN_PROGRESS','RESOLVED','CLOSED')) OR (current_status='IN_PROGRESS' AND NEW.status IN ('RESOLVED','CLOSED')) OR (current_status='RESOLVED' AND NEW.status IN ('IN_PROGRESS','CLOSED'))) THEN RAISE EXCEPTION 'Invalid status transition'; END IF;
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER complaint_event_guard BEFORE INSERT OR UPDATE OR DELETE ON complaint_events FOR EACH ROW EXECUTE FUNCTION guard_complaint_event();
