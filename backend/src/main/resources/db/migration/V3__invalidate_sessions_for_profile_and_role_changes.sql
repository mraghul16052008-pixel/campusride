-- Preserve session invalidation when a profile or role is removed and later restored.
CREATE FUNCTION invalidate_role_update_sessions() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF (NEW.user_id, NEW.college_id, NEW.role_code) IS DISTINCT FROM (OLD.user_id, OLD.college_id, OLD.role_code) THEN
        UPDATE users SET session_version=session_version+1 WHERE id IN (OLD.user_id, NEW.user_id);
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER role_update_access_changed AFTER UPDATE ON user_roles
    FOR EACH ROW EXECUTE FUNCTION invalidate_role_update_sessions();

CREATE FUNCTION invalidate_profile_insert_delete_sessions() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        UPDATE users SET session_version=session_version+1 WHERE id=OLD.user_id;
        RETURN OLD;
    END IF;
    UPDATE users SET session_version=session_version+1 WHERE id=NEW.user_id;
    RETURN NEW;
END;
$$;
CREATE TRIGGER profile_insert_delete_access_changed AFTER INSERT OR DELETE ON student_profiles
    FOR EACH ROW EXECUTE FUNCTION invalidate_profile_insert_delete_sessions();
