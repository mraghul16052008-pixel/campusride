package com.campusride.staff;
import com.campusride.identity.LocalOutbox;
import com.campusride.identity.LocalSessionRegistry;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Service
public class StaffTokenService {
 private final JdbcTemplate jdbc; private final PasswordEncoder passwords; private final LocalOutbox outbox; private final LocalSessionRegistry sessions; private final SecureRandom random=new SecureRandom();
 public StaffTokenService(JdbcTemplate jdbc, PasswordEncoder passwords, LocalOutbox outbox, LocalSessionRegistry sessions) { this.jdbc=jdbc;this.passwords=passwords;this.outbox=outbox;this.sessions=sessions; }
 private String hash(String t) { try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(t.getBytes(StandardCharsets.UTF_8))); } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); } }
 @Transactional(rollbackFor=Exception.class)
 public void issue(UUID college, UUID id, String email, boolean activation) throws java.io.IOException {
  String table=activation?"staff_activation_tokens":"staff_reset_tokens";
  jdbc.queryForObject("SELECT id FROM staff_accounts WHERE id=? AND college_id=? FOR UPDATE",UUID.class,id,college);
  jdbc.update("UPDATE "+table+" SET revoked_at=now() WHERE college_id=? AND staff_id=? AND consumed_at IS NULL AND revoked_at IS NULL",college,id);
  byte[] bytes=new byte[32];random.nextBytes(bytes);String token=Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  jdbc.update("INSERT INTO "+table+"(id,college_id,staff_id,token_hash,expires_at) VALUES (?,?,?,?,?)",UUID.randomUUID(),college,id,hash(token),java.sql.Timestamp.from(Instant.now().plusSeconds(activation?86400:1800)));
  outbox.deliver(activation?"staff-activation":"staff-reset",email,token);
 }
 @Transactional
 public boolean redeem(boolean activation, String token, String password) {
  if(token==null||token.length()!=43||password==null||password.length()<12||password.length()>1024) return false;
  String table=activation?"staff_activation_tokens":"staff_reset_tokens";
  var ids=jdbc.query("SELECT staff_id FROM "+table+" WHERE token_hash=?",(rs,n)->rs.getObject(1,UUID.class),hash(token));
  if(ids.size()!=1) return false;
  UUID id=ids.getFirst();
  jdbc.queryForObject("SELECT id FROM staff_accounts WHERE id=? FOR UPDATE",UUID.class,id);
  var available=jdbc.query("SELECT id FROM "+table+" WHERE token_hash=? AND consumed_at IS NULL AND revoked_at IS NULL AND expires_at>now() FOR UPDATE",(rs,n)->rs.getObject(1,UUID.class),hash(token));
  if(available.size()!=1) return false;
  int updated=jdbc.update("""
   UPDATE staff_accounts a SET password_hash=?,status='ACTIVE',email_verified_at=COALESCE(email_verified_at,now())
   WHERE a.id=? AND a.status=? AND EXISTS (SELECT 1 FROM colleges c WHERE c.id=a.college_id AND c.status='ACTIVE')
   AND EXISTS (SELECT 1 FROM staff_role_grants g WHERE g.college_id=a.college_id AND g.staff_id=a.id AND g.role_code='TRANSPORT_ADMIN' AND g.revoked_at IS NULL)
   """,passwords.encode(password),id,activation?"PENDING":"ACTIVE");
  if(updated!=1) return false;
  jdbc.update("UPDATE "+table+" SET consumed_at=now() WHERE token_hash=?",hash(token));
  jdbc.update("UPDATE "+table+" SET revoked_at=now() WHERE staff_id=? AND consumed_at IS NULL AND revoked_at IS NULL",id);
  jdbc.update("INSERT INTO staff_access_events(id,college_id,staff_id,event_type,source) SELECT ?,college_id,id,?,'ACCOUNT_HOLDER' FROM staff_accounts WHERE id=?",UUID.randomUUID(),activation?"ACTIVATED":"PASSWORD_RESET",id);
  TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){ @Override public void afterCommit(){sessions.invalidateUser(id);} });
  return true;
 }
}
