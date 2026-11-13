package com.campusride.staff;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class StaffIdentityStore {
 private final JdbcTemplate jdbc;
 public StaffIdentityStore(JdbcTemplate jdbc) { this.jdbc=jdbc; }
 public record Account(UUID id, UUID collegeId, String collegeName, String email, String name, String passwordHash, long sessionVersion) {}
 private static final String ACTIVE = """
 SELECT a.id,a.college_id,c.name,a.email,a.display_name,a.password_hash,a.session_version
 FROM staff_accounts a JOIN colleges c ON c.id=a.college_id
 WHERE a.status='ACTIVE' AND c.status='ACTIVE' AND a.password_hash IS NOT NULL AND a.email_verified_at IS NOT NULL
 AND EXISTS (SELECT 1 FROM staff_role_grants g WHERE g.staff_id=a.id AND g.college_id=a.college_id AND g.role_code='TRANSPORT_ADMIN' AND g.revoked_at IS NULL)
 """;
 private Optional<Account> find(String sql, Object arg) {
  return jdbc.query(sql, (rs,n)->new Account(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),rs.getString(3),rs.getString(4),rs.getString(5),rs.getString(6),rs.getLong(7)),arg).stream().findFirst();
 }
 public Optional<Account> byEmail(String email) { return find(ACTIVE + " AND a.email=?",email); }
 public Optional<Account> byId(UUID id) { return find(ACTIVE + " AND a.id=?",id); }
}
