package com.campusride.identity;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<UserEntity, UUID> {
    interface ActiveAccount {
        UUID getId(); UUID getCollegeId(); String getEmail(); String getPasswordHash();
        Long getSessionVersion(); String getName(); String getStudentNumber();
    }
    String ACTIVE_SQL = """
        SELECT u.id AS id, u.college_id AS "collegeId", u.email AS email,
               u.password_hash AS "passwordHash", u.session_version AS "sessionVersion",
               s.display_name AS name, s.student_number AS "studentNumber"
        FROM users u JOIN colleges c ON c.id=u.college_id
        JOIN student_profiles s ON s.user_id=u.id AND s.college_id=u.college_id
        JOIN user_roles ur ON ur.user_id=u.id AND ur.college_id=u.college_id AND ur.role_code='STUDENT'
        WHERE u.status='ACTIVE' AND c.status='ACTIVE' AND s.eligibility='APPROVED'
          AND u.email_verified_at IS NOT NULL AND u.password_hash IS NOT NULL
        """;
    @Query(value=ACTIVE_SQL + " AND u.email=:email", nativeQuery=true)
    Optional<ActiveAccount> activeByEmail(@Param("email") String email);
    @Query(value=ACTIVE_SQL + " AND u.id=:id", nativeQuery=true)
    Optional<ActiveAccount> activeById(@Param("id") UUID id);
}
