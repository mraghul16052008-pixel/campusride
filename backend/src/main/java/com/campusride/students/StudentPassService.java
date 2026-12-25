package com.campusride.students;

import com.campusride.identity.IdentityStore;
import com.campusride.identity.LocalSessionRegistry;
import com.campusride.identity.PrincipalState;
import jakarta.servlet.http.HttpSession;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class StudentPassService {
 private static final Duration LIFETIME=Duration.ofSeconds(60);
 private final JdbcTemplate jdbc; private final IdentityStore identity; private final StudentTransportService transport; private final LocalSessionRegistry sessions;
 private final SecureRandom random=new SecureRandom(); private final Clock clock=Clock.systemUTC();
 public StudentPassService(JdbcTemplate jdbc,IdentityStore identity,StudentTransportService transport,LocalSessionRegistry sessions) { this.jdbc=jdbc;this.identity=identity;this.transport=transport;this.sessions=sessions; }
 public record Summary(String busName,String busCode,String busStatus,String routeName) {}
 public record Pass(boolean eligible,LocalDate serviceDate,String timezone,String displayName,String collegeName,Summary inbound,Summary outbound) {}
 public record Credential(String credential,Instant expiresAt,Instant refreshAfter,Instant serverTime) {
  @Override public String toString() { return "Credential[redacted]"; }
 }
 public record Verified(UUID collegeId,UUID userId,StudentTransportService.Assignments assignments) {}
 private record Row(UUID user,UUID college,UUID binding,long version,LocalDate date,Instant expires,Instant revoked) {}
 private IdentityStore.Account account(PrincipalState principal) {
  return identity.byId(principal.userId()).filter(a->a.sessionVersion()==principal.sessionVersion()).orElseThrow(()->new ResponseStatusException(HttpStatus.UNAUTHORIZED));
 }
 private Summary summary(StudentTransportService.Assignment a) { return a==null?null:new Summary(a.bus().name(),a.bus().code(),a.bus().status(),a.route().name()); }
 public Pass pass(PrincipalState principal) {
  account(principal);var p=transport.profile(principal.userId());var a=transport.assignments(principal.userId());
  return new Pass(a.inbound()!=null||a.outbound()!=null,a.serviceDate(),a.timezone(),p.name(),p.collegeName(),summary(a.inbound()),summary(a.outbound()));
 }
 @Transactional
 public Credential issue(PrincipalState principal,HttpSession session) {
  if(session==null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
  UUID binding=sessions.bindingFor(principal.userId(),session);
  if(binding==null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
  Instant now=clock.instant();
  if(!sessions.allowIssue(principal.userId(),binding,now)) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
  var a=account(principal);UUID profile=jdbc.queryForObject("SELECT id FROM student_profiles WHERE college_id=? AND user_id=? AND eligibility='APPROVED'",UUID.class,a.collegeId(),a.id());
  // Concurrent first issuance can conflict on either unique index. Lock and verify the full binding below.
  jdbc.update("INSERT INTO pass_session_guards(binding_id,college_id,student_profile_id) VALUES(?,?,?) ON CONFLICT DO NOTHING",binding,a.collegeId(),profile);
  int locked=jdbc.update("UPDATE pass_session_guards SET version=version+1 WHERE binding_id=? AND college_id=? AND student_profile_id=?",binding,a.collegeId(),profile);
  if(locked!=1 || !sessions.valid(a.id(),binding,clock.instant())) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
  account(principal);var assignments=transport.assignments(a.id());
  if(assignments.inbound()==null && assignments.outbound()==null) throw new ResponseStatusException(HttpStatus.CONFLICT,"No current official assignment");
  now=clock.instant();Timestamp issued=Timestamp.from(now);
  // Bounded cleanup removes only expired pass records, never identities or assignments.
  jdbc.update("DELETE FROM student_pass_credentials WHERE id IN (SELECT id FROM student_pass_credentials WHERE expires_at<? ORDER BY expires_at LIMIT 100)",Timestamp.from(now.minus(Duration.ofDays(1))));
  jdbc.update("""
    UPDATE student_pass_credentials SET revoked_at=? WHERE id IN (
      SELECT id FROM student_pass_credentials WHERE binding_id=? AND revoked_at IS NULL AND expires_at>? ORDER BY issued_at DESC,id DESC OFFSET 1
    )
    """,issued,binding,issued);
  byte[] bytes=new byte[32];random.nextBytes(bytes);String token="CR1."+Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  Instant expires=now.plus(LIFETIME);
  jdbc.update("INSERT INTO student_pass_credentials(id,binding_id,college_id,student_profile_id,token_hash,session_version,service_date,issued_at,expires_at) VALUES(?,?,?,?,?,?,?,?,?)",UUID.randomUUID(),binding,a.collegeId(),profile,hash(token),a.sessionVersion(),java.sql.Date.valueOf(assignments.serviceDate()),issued,Timestamp.from(expires));
  return new Credential(token,expires,now.plusSeconds(45),now);
 }
 static String hash(String token) {
  try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8))); }
  catch(NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
 }
 public Optional<Verified> verify(String token) { return verifyAt(token,clock.instant()); }
 // Test-only clock injection through a package-private method, never through an endpoint.
 Optional<Verified> verifyAt(String token,Instant now) {
  if(token==null || !token.matches("CR1\\.[A-Za-z0-9_-]{43}")) return Optional.empty();
  List<Row> found=jdbc.query("""
    SELECT p.user_id,c.college_id,c.binding_id,c.session_version,c.service_date,c.expires_at,c.revoked_at
    FROM student_pass_credentials c JOIN student_profiles p ON p.id=c.student_profile_id AND p.college_id=c.college_id
    WHERE c.token_hash=?
    """,(rs,n)->new Row(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),rs.getObject(3,UUID.class),rs.getLong(4),rs.getDate(5).toLocalDate(),rs.getTimestamp(6).toInstant(),rs.getTimestamp(7)==null?null:rs.getTimestamp(7).toInstant()),hash(token));
  if(found.size()!=1) return Optional.empty();Row row=found.getFirst();
  if(row.revoked()!=null || !now.isBefore(row.expires()) || !sessions.valid(row.user(),row.binding(),now)) return Optional.empty();
  var account=identity.byId(row.user());
  if(account.isEmpty() || !account.get().collegeId().equals(row.college()) || account.get().sessionVersion()!=row.version()) return Optional.empty();
  try {
   var a=transport.assignments(row.user());
   if(!row.date().equals(a.serviceDate()) || (a.inbound()==null && a.outbound()==null)) return Optional.empty();
   return Optional.of(new Verified(row.college(),row.user(),a));
  } catch(ResponseStatusException e) { return Optional.empty(); }
 }
}
