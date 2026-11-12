CREATE TABLE student_lost_reports (
 id UUID PRIMARY KEY,
 reference VARCHAR(35) NOT NULL UNIQUE CHECK (reference ~ '^LR-[0-9a-f]{32}$'),
 college_id UUID NOT NULL,
 student_profile_id UUID NOT NULL,
 category VARCHAR(20) NOT NULL CHECK (category IN ('BAG_OR_CLOTHING','ELECTRONICS','DOCUMENT_OR_CARD','KEYS','OTHER')),
 description TEXT NOT NULL CHECK (char_length(description) BETWEEN 10 AND 1000),
 approximate_loss_date DATE CHECK (approximate_loss_date IS NULL OR isfinite(approximate_loss_date)),
 idempotency_key UUID NOT NULL,
 payload_fingerprint CHAR(64) NOT NULL CHECK (payload_fingerprint ~ '^[0-9a-f]{64}$'),
 created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
 UNIQUE (college_id,id), UNIQUE (college_id,student_profile_id,idempotency_key),
 FOREIGN KEY (college_id,student_profile_id) REFERENCES student_profiles(college_id,id)
);
CREATE INDEX student_lost_reports_history_idx ON student_lost_reports(college_id,student_profile_id,created_at DESC,id DESC);
CREATE TABLE lost_report_events (
 id UUID PRIMARY KEY,
 college_id UUID NOT NULL,
 report_id UUID NOT NULL,
 sequence INTEGER NOT NULL CHECK (sequence>0),
 status VARCHAR(16) NOT NULL CHECK (status IN ('REPORTED','UNDER_REVIEW','FOUND','CLOSED')),
 origin VARCHAR(16) NOT NULL CHECK (origin IN ('STUDENT','LOCAL_DEMO')),
 source_key VARCHAR(120),
 created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
 UNIQUE (college_id,report_id,sequence), UNIQUE (college_id,report_id,source_key),
 FOREIGN KEY (college_id,report_id) REFERENCES student_lost_reports(college_id,id),
 CHECK ((sequence=1 AND status='REPORTED' AND origin='STUDENT' AND source_key IS NULL) OR
        (sequence>1 AND status<>'REPORTED' AND origin='LOCAL_DEMO' AND source_key IS NOT NULL AND length(btrim(source_key)) BETWEEN 1 AND 120))
);
CREATE INDEX lost_report_events_order_idx ON lost_report_events(college_id,report_id,sequence);
CREATE FUNCTION protect_lost_report_history() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN RAISE EXCEPTION 'Lost report history is immutable'; END $$;
CREATE TRIGGER lost_report_immutable BEFORE UPDATE OR DELETE ON student_lost_reports FOR EACH ROW EXECUTE FUNCTION protect_lost_report_history();
CREATE FUNCTION guard_lost_report_event() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE latest_sequence INTEGER; current_status TEXT;
BEGIN
 IF TG_OP <> 'INSERT' THEN RAISE EXCEPTION 'Lost report history is immutable'; END IF;
 PERFORM 1 FROM student_lost_reports WHERE college_id=NEW.college_id AND id=NEW.report_id FOR NO KEY UPDATE;
 IF NOT FOUND THEN RAISE EXCEPTION 'Unknown report'; END IF;
 SELECT COALESCE(max(sequence),0) INTO latest_sequence FROM lost_report_events WHERE college_id=NEW.college_id AND report_id=NEW.report_id;
 IF NEW.sequence<>latest_sequence+1 THEN RAISE EXCEPTION 'Invalid event sequence'; END IF;
 IF NEW.sequence>1 THEN
  SELECT status INTO current_status FROM lost_report_events WHERE college_id=NEW.college_id AND report_id=NEW.report_id ORDER BY sequence DESC LIMIT 1;
  IF NOT ((current_status='REPORTED' AND NEW.status IN ('UNDER_REVIEW','CLOSED')) OR
          (current_status='UNDER_REVIEW' AND NEW.status IN ('FOUND','CLOSED')) OR
          (current_status='FOUND' AND NEW.status IN ('UNDER_REVIEW','CLOSED'))) THEN RAISE EXCEPTION 'Invalid status transition'; END IF;
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER lost_report_event_guard BEFORE INSERT OR UPDATE OR DELETE ON lost_report_events FOR EACH ROW EXECUTE FUNCTION guard_lost_report_event();
