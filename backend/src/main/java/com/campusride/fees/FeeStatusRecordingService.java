package com.campusride.fees;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Date;
import java.time.LocalDate;
import java.util.HexFormat;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Internal trusted recording service. It is not exposed through HTTP. */
@Service
public class FeeStatusRecordingService {
 private final JdbcTemplate jdbc;
 public FeeStatusRecordingService(JdbcTemplate jdbc) { this.jdbc=jdbc; }
 public record Input(UUID college,UUID student,String periodKey,String periodLabel,String status,String fee,String paid,String outstanding,LocalDate paymentDate,String reference,String reason,String source,String key) {}
 private record Existing(UUID id,String hash) {}
 private record Previous(UUID id,int version) {}
 @Transactional
 public UUID record(Input input) {
  if(input.college()==null||input.student()==null||!Set.of("PAID","PARTIALLY_PAID","UNPAID","NOT_AVAILABLE").contains(input.status())) throw new IllegalArgumentException("Invalid status or identity");
  required(input.periodKey(),80);required(input.periodLabel(),160);required(input.source(),60);required(input.key(),120);
  if(input.reference()!=null)required(input.reference(),160);
  if(input.reason()!=null)required(input.reason(),500);
  BigDecimal fee=CanonicalMoney.parseOptionalNonNegative(input.fee()),paid=CanonicalMoney.parseOptionalNonNegative(input.paid()),outstanding=CanonicalMoney.parseOptionalNonNegative(input.outstanding());
  String hash=fingerprint(input);
  jdbc.queryForObject("SELECT pg_advisory_xact_lock(hashtextextended(?,0)) IS NULL",Boolean.class,input.college()+"/"+input.source()+"/"+input.key());
  var existing=jdbc.query("SELECT id,payload_fingerprint FROM student_fee_status_records WHERE college_id=? AND source=? AND source_key=?",(rs,n)->new Existing(rs.getObject(1,UUID.class),rs.getString(2)),input.college(),input.source(),input.key());
  if(!existing.isEmpty()) { if(!existing.getFirst().hash().equals(hash)) throw new IllegalArgumentException("Idempotency key conflict");return existing.getFirst().id(); }
  var locked=jdbc.query("SELECT id FROM student_profiles WHERE college_id=? AND id=? FOR NO KEY UPDATE",(rs,n)->rs.getObject(1,UUID.class),input.college(),input.student());
  if(locked.size()!=1)throw new IllegalArgumentException("Student not found");
  var prev=jdbc.query("SELECT id,version FROM student_fee_status_records WHERE college_id=? AND student_profile_id=? AND period_key=? ORDER BY version DESC LIMIT 1",(rs,n)->new Previous(rs.getObject(1,UUID.class),rs.getInt(2)),input.college(),input.student(),input.periodKey());
  if(prev.isEmpty() && input.reason()!=null || !prev.isEmpty() && input.reason()==null)throw new IllegalArgumentException("Correction requires a reason");
  UUID id=UUID.randomUUID();
  jdbc.update("INSERT INTO student_fee_status_records(id,college_id,student_profile_id,period_key,period_label,status,fee_amount,paid_amount,outstanding_amount,payment_date,receipt_reference,version,supersedes_id,change_reason,source,source_key,payload_fingerprint) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",id,input.college(),input.student(),input.periodKey(),input.periodLabel(),input.status(),fee,paid,outstanding,input.paymentDate()==null?null:Date.valueOf(input.paymentDate()),input.reference(),prev.isEmpty()?1:prev.getFirst().version()+1,prev.isEmpty()?null:prev.getFirst().id(),input.reason(),input.source(),input.key(),hash);
  return id;
 }
 private static void required(String value,int max) { if(value==null||value.isBlank()||value.length()>max) throw new IllegalArgumentException("Invalid record field"); }
 private static String fingerprint(Input input) {
  try { var bytes=new ByteArrayOutputStream(); var data=new DataOutputStream(bytes);
   for(String value:new String[]{input.college().toString(),input.student().toString(),input.periodKey(),input.periodLabel(),input.status(),input.fee(),input.paid(),input.outstanding(),input.paymentDate()==null?null:input.paymentDate().toString(),input.reference(),input.reason(),input.source(),input.key()}) { if(value==null)data.writeInt(-1);else { byte[] encoded=value.getBytes(StandardCharsets.UTF_8);data.writeInt(encoded.length);data.write(encoded); } }
   return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
  } catch(Exception e) { throw new IllegalStateException(e); }
 }
}
