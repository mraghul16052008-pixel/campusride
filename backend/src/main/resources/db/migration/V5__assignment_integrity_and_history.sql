CREATE FUNCTION check_college_timezone() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.timezone IS NOT NULL AND NOT EXISTS (SELECT 1 FROM pg_timezone_names WHERE name=NEW.timezone) THEN
        RAISE EXCEPTION 'Unknown college time zone' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER college_timezone_valid BEFORE INSERT OR UPDATE OF timezone ON colleges
    FOR EACH ROW EXECUTE FUNCTION check_college_timezone();

CREATE FUNCTION guard_assignment() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE b buses%ROWTYPE; route_status TEXT; board_order INTEGER; alight_order INTEGER; current_peak BIGINT; local_today DATE;
BEGIN
    IF TG_OP='DELETE' THEN RAISE EXCEPTION 'Assignments are historical records' USING ERRCODE='23514'; END IF;
    IF TG_OP='UPDATE' THEN
        IF (NEW.id,NEW.college_id,NEW.student_profile_id,NEW.bus_id,NEW.route_id,NEW.boarding_route_stop_id,NEW.alighting_route_stop_id,NEW.direction,NEW.valid_from,NEW.created_at)
           IS DISTINCT FROM (OLD.id,OLD.college_id,OLD.student_profile_id,OLD.bus_id,OLD.route_id,OLD.boarding_route_stop_id,OLD.alighting_route_stop_id,OLD.direction,OLD.valid_from,OLD.created_at)
           OR NEW.valid_through IS NULL
           OR (OLD.valid_through IS NOT NULL AND NEW.valid_through >= OLD.valid_through) THEN
            RAISE EXCEPTION 'Only shortening an assignment is permitted' USING ERRCODE='23514';
        END IF;
        SELECT (now() AT TIME ZONE timezone)::date INTO local_today FROM colleges WHERE id=OLD.college_id;
        IF local_today IS NULL OR NEW.valid_through < local_today - 1 THEN
            RAISE EXCEPTION 'Assignment history cannot be rewritten' USING ERRCODE='23514';
        END IF;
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
        WHERE college_id=NEW.college_id AND bus_id=NEW.bus_id AND direction=NEW.direction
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
CREATE TRIGGER assignment_integrity BEFORE INSERT OR UPDATE OR DELETE ON student_bus_assignments
    FOR EACH ROW EXECUTE FUNCTION guard_assignment();

CREATE FUNCTION guard_referenced_bus() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (SELECT 1 FROM student_bus_assignments WHERE bus_id=OLD.id AND college_id=OLD.college_id)
      AND (NEW.college_id,NEW.code,NEW.display_name,NEW.capacity) IS DISTINCT FROM (OLD.college_id,OLD.code,OLD.display_name,OLD.capacity) THEN
        RAISE EXCEPTION 'Referenced bus identity and capacity are immutable' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER referenced_bus_immutable BEFORE UPDATE ON buses FOR EACH ROW EXECUTE FUNCTION guard_referenced_bus();

CREATE FUNCTION guard_referenced_route() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (SELECT 1 FROM student_bus_assignments WHERE route_id=OLD.id AND college_id=OLD.college_id)
      AND (NEW.college_id,NEW.code,NEW.name) IS DISTINCT FROM (OLD.college_id,OLD.code,OLD.name) THEN
        RAISE EXCEPTION 'Referenced route definition is immutable' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER referenced_route_immutable BEFORE UPDATE ON routes FOR EACH ROW EXECUTE FUNCTION guard_referenced_route();

CREATE FUNCTION guard_route_stops() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE cid UUID; rid UUID;
BEGIN
    IF TG_OP='INSERT' THEN cid:=NEW.college_id; rid:=NEW.route_id; ELSE cid:=OLD.college_id; rid:=OLD.route_id; END IF;
    PERFORM 1 FROM routes WHERE college_id=cid AND id=rid FOR UPDATE;
    IF EXISTS (SELECT 1 FROM student_bus_assignments WHERE college_id=cid AND route_id=rid) THEN
        RAISE EXCEPTION 'Referenced route stops are immutable' USING ERRCODE='23514';
    END IF;
    IF TG_OP='UPDATE' AND (NEW.college_id, NEW.route_id) IS DISTINCT FROM (OLD.college_id, OLD.route_id) THEN
        PERFORM 1 FROM routes WHERE college_id=NEW.college_id AND id=NEW.route_id FOR UPDATE;
        IF EXISTS (SELECT 1 FROM student_bus_assignments WHERE college_id=NEW.college_id AND route_id=NEW.route_id) THEN
            RAISE EXCEPTION 'Referenced route stops are immutable' USING ERRCODE='23514';
        END IF;
    END IF;
    IF TG_OP='DELETE' THEN RETURN OLD; END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER route_stops_immutable BEFORE INSERT OR UPDATE OR DELETE ON route_stops FOR EACH ROW EXECUTE FUNCTION guard_route_stops();

CREATE FUNCTION guard_referenced_stop() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE r RECORD;
BEGIN
    IF (NEW.college_id,NEW.code,NEW.name) IS NOT DISTINCT FROM (OLD.college_id,OLD.code,OLD.name) THEN RETURN NEW; END IF;
    FOR r IN SELECT DISTINCT route_id FROM route_stops WHERE college_id=OLD.college_id AND stop_id=OLD.id ORDER BY route_id LOOP
        PERFORM 1 FROM routes WHERE college_id=OLD.college_id AND id=r.route_id FOR UPDATE;
    END LOOP;
    IF EXISTS (SELECT 1 FROM route_stops rs JOIN student_bus_assignments a ON a.college_id=rs.college_id AND a.route_id=rs.route_id WHERE rs.college_id=OLD.college_id AND rs.stop_id=OLD.id) THEN
        RAISE EXCEPTION 'Referenced stop definition is immutable' USING ERRCODE='23514';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER referenced_stop_immutable BEFORE UPDATE ON stops FOR EACH ROW EXECUTE FUNCTION guard_referenced_stop();
