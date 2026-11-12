package com.campusride.lostfound;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
@Service
public class LostReportService {
 private final JdbcTemplate jdbc;
 public LostReportService(JdbcTemplate jdbc){this.jdbc=jdbc;}
 private record Student(UUID college,UUID profile,String zone){}
 public record Summary(String reference,String category,LocalDate approximateLossDate,Instant createdAt,String status){}
 public record Event(int sequence,String status,String origin,Instant createdAt){}
 public record Detail(String reference,String category,String description,LocalDate approximateLossDate,Instant createdAt,String status,List<Event> events){}
 public record Page(List<Summary> reports,String nextCursor){}
 public record Submission(String reference,boolean created){}
 public static class RateLimited extends RuntimeException {private final long seconds;public RateLimited(long seconds){this.seconds=seconds;}public long seconds(){return seconds;}}
 private Student student(UUID user){return jdbc.query("SELECT s.college_id,s.id,c.timezone FROM student_profiles s JOIN users u ON u.college_id=s.college_id AND u.id=s.user_id JOIN colleges c ON c.id=s.college_id JOIN user_roles r ON r.college_id=u.college_id AND r.user_id=u.id AND r.role_code='STUDENT' WHERE u.id=? AND u.status='ACTIVE' AND s.eligibility='APPROVED' AND c.status='ACTIVE'",(rs,n)->new Student(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),rs.getString(3)),user).stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.FORBIDDEN));}
 @Transactional
 public Submission submit(UUID user,String category,String raw,String dateText,String key){
  if(category==null||!Set.of("BAG_OR_CLOTHING","ELECTRONICS","DOCUMENT_OR_CARD","KEYS","OTHER").contains(category)||raw==null||key==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  String description=raw.replaceAll("^[\\p{Z}\\x09-\\x0D\\uFEFF]+|[\\p{Z}\\x09-\\x0D\\uFEFF]+$","");int count=description.codePointCount(0,description.length());
  if(count<10||count>1000||description.indexOf('\0')>=0||!validSurrogates(description))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  UUID requestKey;LocalDate date=null;try{requestKey=UUID.fromString(key);if(!requestKey.toString().equals(key.toLowerCase(java.util.Locale.ROOT)))throw new IllegalArgumentException();if(dateText!=null){date=LocalDate.parse(dateText);if(!date.toString().equals(dateText))throw new IllegalArgumentException();}}catch(RuntimeException ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST);}
  Student s=student(user);
  String fingerprint=hash(category+"\n"+(date==null?"-":date.toString())+"\n"+description);
  jdbc.queryForObject("SELECT id FROM student_profiles WHERE college_id=? AND id=? FOR NO KEY UPDATE",UUID.class,s.college(),s.profile());
  var existing=jdbc.query("SELECT reference,payload_fingerprint FROM student_lost_reports WHERE college_id=? AND student_profile_id=? AND idempotency_key=?",(rs,n)->new String[]{rs.getString(1),rs.getString(2)},s.college(),s.profile(),requestKey);
  if(!existing.isEmpty()){if(!existing.getFirst()[1].equals(fingerprint))throw new ResponseStatusException(HttpStatus.CONFLICT);return new Submission(existing.getFirst()[0],false);}
  if(date!=null){if(s.zone()==null||!ZoneId.getAvailableZoneIds().contains(s.zone()))throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"College time zone unavailable");if(date.isAfter(LocalDate.now(ZoneId.of(s.zone()))))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);}
  Long seconds=jdbc.queryForObject("SELECT CASE WHEN count(*)>=5 THEN GREATEST(1,ceil(extract(epoch FROM (min(created_at)+interval '10 minutes'-clock_timestamp())))::bigint) ELSE 0 END FROM student_lost_reports WHERE college_id=? AND student_profile_id=? AND created_at>clock_timestamp()-interval '10 minutes'",Long.class,s.college(),s.profile());if(seconds!=null&&seconds>0)throw new RateLimited(seconds);
  UUID id=UUID.randomUUID();String ref=null;int inserted=0;for(int attempt=0;attempt<3&&inserted==0;attempt++){ref="LR-"+UUID.randomUUID().toString().replace("-","");inserted=jdbc.update("INSERT INTO student_lost_reports(id,reference,college_id,student_profile_id,category,description,approximate_loss_date,idempotency_key,payload_fingerprint) VALUES(?,?,?,?,?,?,?,?,?) ON CONFLICT (reference) DO NOTHING",id,ref,s.college(),s.profile(),category,description,date==null?null:java.sql.Date.valueOf(date),requestKey,fingerprint);}if(inserted==0)throw new IllegalStateException("Could not generate report reference");
  jdbc.update("INSERT INTO lost_report_events(id,college_id,report_id,sequence,status,origin) VALUES(?,?,?,1,'REPORTED','STUDENT')",UUID.randomUUID(),s.college(),id);return new Submission(ref,true);
 }
 @Transactional(readOnly=true)
 public Page list(UUID user,String cursor,int limit){
  if(limit<1||limit>50)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);Student s=student(user);Instant time=null;UUID id=null;
  if(cursor!=null)try{if(cursor.length()>200)throw new IllegalArgumentException();String[] parts=new String(Base64.getUrlDecoder().decode(cursor),StandardCharsets.UTF_8).split("\\|",-1);if(parts.length!=2)throw new IllegalArgumentException();time=Instant.parse(parts[0]);id=UUID.fromString(parts[1]);}catch(RuntimeException e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST);}
  String condition=time==null?"":" AND (r.created_at,r.id)<(?,?)";Object[] params=time==null?new Object[]{s.college(),s.profile(),limit+1}:new Object[]{s.college(),s.profile(),java.sql.Timestamp.from(time),id,limit+1};
  var rows=jdbc.query("SELECT r.id,r.reference,r.category,r.approximate_loss_date,r.created_at,(SELECT e.status FROM lost_report_events e WHERE e.college_id=r.college_id AND e.report_id=r.id ORDER BY e.sequence DESC LIMIT 1) status FROM student_lost_reports r WHERE r.college_id=? AND r.student_profile_id=?"+condition+" ORDER BY r.created_at DESC,r.id DESC LIMIT ?",(rs,n)->new Row(rs.getObject("id",UUID.class),new Summary(rs.getString("reference"),rs.getString("category"),rs.getDate("approximate_loss_date")==null?null:rs.getDate("approximate_loss_date").toLocalDate(),rs.getTimestamp("created_at").toInstant(),rs.getString("status"))),params);
  boolean more=rows.size()>limit;var page=rows.subList(0,Math.min(limit,rows.size()));String next=null;if(more){Row last=page.getLast();next=Base64.getUrlEncoder().withoutPadding().encodeToString((last.summary().createdAt()+"|"+last.id()).getBytes(StandardCharsets.UTF_8));}return new Page(page.stream().map(Row::summary).toList(),next);
 }
 private record Row(UUID id,Summary summary){}
 @Transactional(readOnly=true)
 public Detail detail(UUID user,String reference){
  Student s=student(user);var rows=jdbc.query("SELECT r.id,r.category,r.description,r.approximate_loss_date,r.created_at,(SELECT e.status FROM lost_report_events e WHERE e.college_id=r.college_id AND e.report_id=r.id ORDER BY e.sequence DESC LIMIT 1) status FROM student_lost_reports r WHERE r.college_id=? AND r.student_profile_id=? AND r.reference=?",(rs,n)->new Object[]{rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),rs.getDate(4)==null?null:rs.getDate(4).toLocalDate(),rs.getTimestamp(5).toInstant(),rs.getString(6)},s.college(),s.profile(),reference);
  if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);Object[] row=rows.getFirst();var events=jdbc.query("SELECT sequence,status,origin,created_at FROM lost_report_events WHERE college_id=? AND report_id=? ORDER BY sequence",(rs,n)->new Event(rs.getInt(1),rs.getString(2),rs.getString(3),rs.getTimestamp(4).toInstant()),s.college(),row[0]);return new Detail(reference,(String)row[1],(String)row[2],(LocalDate)row[3],(Instant)row[4],(String)row[5],events);
 }
 private static boolean validSurrogates(String s){for(int i=0;i<s.length();i++){char c=s.charAt(i);if(Character.isHighSurrogate(c)){if(i+1>=s.length()||!Character.isLowSurrogate(s.charAt(++i)))return false;}else if(Character.isLowSurrogate(c))return false;}return true;}
 private static String hash(String value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
}
