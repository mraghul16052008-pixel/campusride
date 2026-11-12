package com.campusride.complaints;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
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
public class ComplaintService {
 private final JdbcTemplate jdbc;
 public ComplaintService(JdbcTemplate jdbc) {this.jdbc=jdbc;}
 private record Student(UUID college,UUID profile) {}
 public record Summary(String reference,String category,Instant createdAt,String status) {}
 public record Event(int sequence,String eventType,String status,String message,String origin,Instant createdAt) {}
 public record Detail(String reference,String category,String description,Instant createdAt,String status,List<Event> events) {}
 public record Page(List<Summary> complaints,String nextCursor) {}
 public record Submission(String reference,boolean created) {}
 public static class RateLimited extends RuntimeException {private final long seconds; public RateLimited(long seconds){this.seconds=seconds;} public long seconds(){return seconds;}}
 private Student student(UUID user) {
  return jdbc.query("SELECT s.college_id,s.id FROM student_profiles s JOIN users u ON u.college_id=s.college_id AND u.id=s.user_id JOIN colleges c ON c.id=s.college_id JOIN user_roles r ON r.college_id=u.college_id AND r.user_id=u.id AND r.role_code='STUDENT' WHERE u.id=? AND u.status='ACTIVE' AND s.eligibility='APPROVED' AND c.status='ACTIVE'",(rs,n)->new Student(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class)),user).stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.FORBIDDEN));
 }
 @Transactional
 public Submission submit(UUID user,String category,String raw,String key) {
  if(category==null||!Set.of("BUS_SERVICE","ROUTE_OR_STOP","STAFF_CONDUCT","SAFETY","OTHER").contains(category)||raw==null||key==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  String description=raw.replaceAll("^[\\p{Z}\\x09-\\x0D\\uFEFF]+|[\\p{Z}\\x09-\\x0D\\uFEFF]+$","");int count=description.codePointCount(0,description.length());
  if(count<10||count>2000||description.indexOf('\0')>=0)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  UUID requestKey;try{requestKey=UUID.fromString(key);if(!requestKey.toString().equals(key.toLowerCase(java.util.Locale.ROOT)))throw new IllegalArgumentException();}catch(IllegalArgumentException ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST);}
  Student s=student(user);String fingerprint=hash(category+"\n"+description);
  jdbc.queryForObject("SELECT id FROM student_profiles WHERE college_id=? AND id=? FOR NO KEY UPDATE",UUID.class,s.college(),s.profile());
  var existing=jdbc.query("SELECT reference,payload_fingerprint FROM student_complaints WHERE college_id=? AND student_profile_id=? AND idempotency_key=?",(rs,n)->new String[]{rs.getString(1),rs.getString(2)},s.college(),s.profile(),requestKey);
  if(!existing.isEmpty()){if(!existing.getFirst()[1].equals(fingerprint))throw new ResponseStatusException(HttpStatus.CONFLICT);return new Submission(existing.getFirst()[0],false);}
  var seconds=jdbc.queryForObject("SELECT CASE WHEN count(*) >= 5 THEN GREATEST(1,ceil(extract(epoch FROM (min(created_at)+interval '10 minutes'-clock_timestamp())))::bigint) ELSE 0 END FROM student_complaints WHERE college_id=? AND student_profile_id=? AND created_at>clock_timestamp()-interval '10 minutes'",Long.class,s.college(),s.profile());
  if(seconds!=null&&seconds>0)throw new RateLimited(seconds);
  UUID id=UUID.randomUUID();String reference=null;int inserted=0;
  for(int attempt=0;attempt<3&&inserted==0;attempt++) {reference="CR-"+UUID.randomUUID().toString().replace("-","");inserted=jdbc.update("INSERT INTO student_complaints(id,reference,college_id,student_profile_id,category,description,idempotency_key,payload_fingerprint) VALUES(?,?,?,?,?,?,?,?) ON CONFLICT (reference) DO NOTHING",id,reference,s.college(),s.profile(),category,description,requestKey,fingerprint);}
  if(inserted==0)throw new IllegalStateException("Could not generate complaint reference");
  jdbc.update("INSERT INTO complaint_events(id,college_id,complaint_id,sequence,event_type,status,origin) VALUES(?,?,?,1,'SUBMITTED','OPEN','STUDENT')",UUID.randomUUID(),s.college(),id);
  return new Submission(reference,true);
 }
 @Transactional(readOnly=true)
 public Page list(UUID user,String cursor,int limit){
  if(limit<1||limit>50)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);Student s=student(user);Instant date=null;UUID id=null;
  if(cursor!=null)try{if(cursor.length()>200)throw new IllegalArgumentException();String[] parts=new String(Base64.getUrlDecoder().decode(cursor),StandardCharsets.UTF_8).split("\\|",-1);if(parts.length!=2)throw new IllegalArgumentException();date=Instant.parse(parts[0]);id=UUID.fromString(parts[1]);}catch(RuntimeException e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST);}
  String condition=date==null?"":" AND (c.created_at,c.id)<(?,?)";
  Object[] params=date==null?new Object[]{s.college(),s.profile(),limit+1}:new Object[]{s.college(),s.profile(),java.sql.Timestamp.from(date),id,limit+1};
  var rows=jdbc.query("SELECT c.id,c.reference,c.category,c.created_at,(SELECT e.status FROM complaint_events e WHERE e.college_id=c.college_id AND e.complaint_id=c.id AND e.status IS NOT NULL ORDER BY e.sequence DESC LIMIT 1) status FROM student_complaints c WHERE c.college_id=? AND c.student_profile_id=?"+condition+" ORDER BY c.created_at DESC,c.id DESC LIMIT ?",(rs,n)->new Row(rs.getObject("id",UUID.class),new Summary(rs.getString("reference"),rs.getString("category"),rs.getTimestamp("created_at").toInstant(),rs.getString("status"))),params);
  boolean more=rows.size()>limit;var page=rows.subList(0,Math.min(rows.size(),limit));String next=null;if(more){Row last=page.getLast();next=Base64.getUrlEncoder().withoutPadding().encodeToString((last.summary().createdAt()+"|"+last.id()).getBytes(StandardCharsets.UTF_8));}
  return new Page(page.stream().map(Row::summary).toList(),next);
 }
 private record Row(UUID id,Summary summary) {}
 @Transactional(readOnly=true)
 public Detail detail(UUID user,String reference){
  Student s=student(user);var rows=jdbc.query("SELECT c.id,c.category,c.description,c.created_at,(SELECT e.status FROM complaint_events e WHERE e.college_id=c.college_id AND e.complaint_id=c.id AND e.status IS NOT NULL ORDER BY e.sequence DESC LIMIT 1) status FROM student_complaints c WHERE c.college_id=? AND c.student_profile_id=? AND c.reference=?",(rs,n)->new Object[]{rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),rs.getTimestamp(4).toInstant(),rs.getString(5)},s.college(),s.profile(),reference);
  if(rows.isEmpty())throw new ResponseStatusException(HttpStatus.NOT_FOUND);Object[] row=rows.getFirst();
  var events=jdbc.query("SELECT sequence,event_type,status,message,origin,created_at FROM complaint_events WHERE college_id=? AND complaint_id=? ORDER BY sequence",(rs,n)->new Event(rs.getInt(1),rs.getString(2),rs.getString(3),rs.getString(4),rs.getString(5),rs.getTimestamp(6).toInstant()),s.college(),row[0]);
  return new Detail(reference,(String)row[1],(String)row[2],(Instant)row[3],(String)row[4],events);
 }
 private static String hash(String value){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
}
