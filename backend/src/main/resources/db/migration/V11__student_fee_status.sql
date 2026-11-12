CREATE TABLE student_fee_status_records (
 id UUID PRIMARY KEY,
 college_id UUID NOT NULL,
 student_profile_id UUID NOT NULL,
 period_key VARCHAR(80) NOT NULL CHECK (length(btrim(period_key)) BETWEEN 1 AND 80),
 period_label VARCHAR(160) NOT NULL CHECK (length(btrim(period_label)) BETWEEN 1 AND 160),
 status VARCHAR(16) NOT NULL CHECK (status IN ('PAID','PARTIALLY_PAID','UNPAID','NOT_AVAILABLE')),
 currency CHAR(3) NOT NULL DEFAULT 'INR' CHECK (currency='INR'),
 fee_amount NUMERIC(19,2), paid_amount NUMERIC(19,2), outstanding_amount NUMERIC(19,2),
 payment_date DATE CHECK (payment_date IS NULL OR isfinite(payment_date)),
 receipt_reference VARCHAR(160) CHECK (receipt_reference IS NULL OR length(btrim(receipt_reference)) BETWEEN 1 AND 160),
 version INTEGER NOT NULL CHECK (version>0),
 supersedes_id UUID,
 change_reason VARCHAR(500),
 source VARCHAR(60) NOT NULL CHECK (length(btrim(source)) BETWEEN 1 AND 60),
 source_key VARCHAR(120) NOT NULL CHECK (length(btrim(source_key)) BETWEEN 1 AND 120),
 payload_fingerprint CHAR(64) NOT NULL CHECK (payload_fingerprint ~ '^[0-9a-f]{64}$'),
 recorded_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
 UNIQUE (college_id,student_profile_id,period_key,version),
 UNIQUE (college_id,student_profile_id,period_key,id),
 UNIQUE (college_id,source,source_key),
 FOREIGN KEY (college_id,student_profile_id) REFERENCES student_profiles(college_id,id),
 FOREIGN KEY (college_id,student_profile_id,period_key,supersedes_id) REFERENCES student_fee_status_records(college_id,student_profile_id,period_key,id),
 CHECK ((version=1 AND supersedes_id IS NULL AND change_reason IS NULL) OR (version>1 AND supersedes_id IS NOT NULL AND change_reason IS NOT NULL AND length(btrim(change_reason)) BETWEEN 1 AND 500)),
 CHECK (fee_amount IS NULL OR (fee_amount >= 0 AND fee_amount <> 'NaN'::numeric)),
 CHECK (paid_amount IS NULL OR (paid_amount >= 0 AND paid_amount <> 'NaN'::numeric)),
 CHECK (outstanding_amount IS NULL OR (outstanding_amount >= 0 AND outstanding_amount <> 'NaN'::numeric)),
 CHECK (fee_amount IS NULL OR paid_amount IS NULL OR paid_amount <= fee_amount),
 CHECK (fee_amount IS NULL OR paid_amount IS NULL OR outstanding_amount IS NULL OR outstanding_amount=fee_amount-paid_amount),
 CHECK (status <> 'PAID' OR ((outstanding_amount IS NULL OR outstanding_amount=0) AND (fee_amount IS NULL OR paid_amount IS NULL OR fee_amount=paid_amount))),
 CHECK (status <> 'UNPAID' OR ((paid_amount IS NULL OR paid_amount=0) AND (fee_amount IS NULL OR fee_amount>0) AND (fee_amount IS NULL OR outstanding_amount IS NULL OR outstanding_amount=fee_amount))),
 CHECK (status <> 'PARTIALLY_PAID' OR ((fee_amount IS NULL OR fee_amount>0) AND (paid_amount IS NULL OR paid_amount>0) AND (outstanding_amount IS NULL OR outstanding_amount>0) AND (fee_amount IS NULL OR paid_amount IS NULL OR paid_amount<fee_amount) AND (fee_amount IS NULL OR outstanding_amount IS NULL OR outstanding_amount<fee_amount)))
);
CREATE INDEX fee_status_current_idx ON student_fee_status_records(college_id,student_profile_id,period_key,version DESC);
CREATE FUNCTION guard_fee_status_history() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE last_id UUID; last_version INTEGER;
BEGIN
 IF TG_OP <> 'INSERT' THEN RAISE EXCEPTION 'Fee status history is immutable'; END IF;
 PERFORM 1 FROM student_profiles WHERE college_id=NEW.college_id AND id=NEW.student_profile_id FOR NO KEY UPDATE;
 IF NOT FOUND THEN RAISE EXCEPTION 'Unknown student'; END IF;
 SELECT id,version INTO last_id,last_version FROM student_fee_status_records WHERE college_id=NEW.college_id AND student_profile_id=NEW.student_profile_id AND period_key=NEW.period_key ORDER BY version DESC LIMIT 1;
 IF last_id IS NULL THEN
  IF NEW.version<>1 OR NEW.supersedes_id IS NOT NULL THEN RAISE EXCEPTION 'Invalid first version'; END IF;
 ELSIF NEW.version<>last_version+1 OR NEW.supersedes_id IS DISTINCT FROM last_id THEN
  RAISE EXCEPTION 'Status must extend the latest version';
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER fee_status_history BEFORE INSERT OR UPDATE OR DELETE ON student_fee_status_records FOR EACH ROW EXECUTE FUNCTION guard_fee_status_history();
