-- Assignments remain the authoritative historical records; these tables only
-- attribute staff creation and make retries safe. Existing records are not backfilled.
ALTER TABLE student_bus_assignments
    ADD CONSTRAINT assignments_college_id_id_unique UNIQUE (college_id, id);

CREATE TABLE assignment_creation_events (
    id UUID PRIMARY KEY,
    college_id UUID NOT NULL,
    assignment_id UUID NOT NULL,
    actor_staff_id UUID NOT NULL,
    action VARCHAR(16) NOT NULL CHECK (action = 'CREATED'),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    UNIQUE (college_id, assignment_id),
    FOREIGN KEY (college_id, assignment_id) REFERENCES student_bus_assignments (college_id, id),
    FOREIGN KEY (college_id, actor_staff_id) REFERENCES staff_accounts (college_id, id)
);
CREATE INDEX assignment_creation_events_actor_idx
    ON assignment_creation_events (college_id, actor_staff_id, occurred_at, id);

CREATE TABLE assignment_creation_requests (
    college_id UUID NOT NULL,
    actor_staff_id UUID NOT NULL,
    request_key UUID NOT NULL,
    payload_hash CHAR(64) NOT NULL CHECK (payload_hash ~ '^[0-9a-f]{64}$'),
    assignment_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY (college_id, actor_staff_id, request_key),
    FOREIGN KEY (college_id, actor_staff_id) REFERENCES staff_accounts (college_id, id),
    FOREIGN KEY (college_id, assignment_id) REFERENCES student_bus_assignments (college_id, id)
);
CREATE INDEX assignments_student_history_idx
    ON student_bus_assignments (college_id, student_profile_id, valid_from DESC, id DESC);

CREATE FUNCTION assignment_creation_event_append_only() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Assignment creation events are append-only' USING ERRCODE = '23514';
END;
$$;
CREATE TRIGGER assignment_creation_event_immutable
    BEFORE UPDATE OR DELETE ON assignment_creation_events
    FOR EACH ROW EXECUTE FUNCTION assignment_creation_event_append_only();
CREATE TRIGGER assignment_creation_event_no_truncate
    BEFORE TRUNCATE ON assignment_creation_events
    FOR EACH STATEMENT EXECUTE FUNCTION assignment_creation_event_append_only();
