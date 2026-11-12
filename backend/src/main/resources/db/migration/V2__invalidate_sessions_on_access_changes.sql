-- Keep old sessions invalid even if access is later restored before the next request.
CREATE FUNCTION bump_user_session_version() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.status IS DISTINCT FROM OLD.status OR NEW.college_id IS DISTINCT FROM OLD.college_id THEN
        NEW.session_version := GREATEST(NEW.session_version, OLD.session_version + 1);
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER users_access_changed BEFORE UPDATE OF status, college_id ON users
    FOR EACH ROW EXECUTE FUNCTION bump_user_session_version();

CREATE FUNCTION invalidate_student_sessions() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.eligibility IS DISTINCT FROM OLD.eligibility OR NEW.college_id IS DISTINCT FROM OLD.college_id OR NEW.user_id IS DISTINCT FROM OLD.user_id THEN
        UPDATE users SET session_version=session_version+1 WHERE id IN (OLD.user_id, NEW.user_id);
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER student_access_changed AFTER UPDATE OF eligibility, college_id, user_id ON student_profiles
    FOR EACH ROW EXECUTE FUNCTION invalidate_student_sessions();

CREATE FUNCTION invalidate_role_sessions() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        UPDATE users SET session_version=session_version+1 WHERE id=OLD.user_id;
        RETURN OLD;
    END IF;
    UPDATE users SET session_version=session_version+1 WHERE id=NEW.user_id;
    RETURN NEW;
END;
$$;
CREATE TRIGGER role_access_changed AFTER INSERT OR DELETE ON user_roles
    FOR EACH ROW EXECUTE FUNCTION invalidate_role_sessions();

CREATE FUNCTION invalidate_college_sessions() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.status IS DISTINCT FROM OLD.status THEN
        UPDATE users SET session_version=session_version+1 WHERE college_id=NEW.id;
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER college_access_changed AFTER UPDATE OF status ON colleges
    FOR EACH ROW EXECUTE FUNCTION invalidate_college_sessions();
