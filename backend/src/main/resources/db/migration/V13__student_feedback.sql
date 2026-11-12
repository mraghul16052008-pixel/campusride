CREATE TABLE student_feedback (
 id UUID PRIMARY KEY,
 college_id UUID NOT NULL,
 student_profile_id UUID NOT NULL,
 category VARCHAR(20) NOT NULL CHECK (category IN ('BUS_SERVICE','ROUTE_OR_STOP','COMFORT','SAFETY_SUGGESTION','OTHER')),
 content TEXT NOT NULL CHECK (char_length(content) BETWEEN 10 AND 2000),
 idempotency_key UUID NOT NULL,
 payload_fingerprint CHAR(64) NOT NULL CHECK (payload_fingerprint ~ '^[0-9a-f]{64}$'),
 created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
 UNIQUE (college_id,student_profile_id,idempotency_key),
 FOREIGN KEY (college_id,student_profile_id) REFERENCES student_profiles(college_id,id)
);
CREATE INDEX student_feedback_history_idx ON student_feedback(college_id,student_profile_id,created_at DESC,id DESC);
CREATE FUNCTION protect_student_feedback() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 RAISE EXCEPTION 'Student feedback is immutable';
END $$;
CREATE TRIGGER student_feedback_immutable BEFORE UPDATE OR DELETE ON student_feedback FOR EACH ROW EXECUTE FUNCTION protect_student_feedback();
