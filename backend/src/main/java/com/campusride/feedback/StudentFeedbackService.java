package com.campusride.feedback;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class StudentFeedbackService {
 private final JdbcTemplate jdbc;
 public StudentFeedbackService(JdbcTemplate jdbc){this.jdbc=jdbc;}
 private record Student(UUID college,UUID profile) {}
 private record Row(UUID id,Item item) {}
 public record Item(String category,String content,Instant createdAt) {}
 public record Page(List<Item> feedback,String nextCursor) {}
 public record Submission(boolean created) {}
 public static class RateLimited extends RuntimeException {private final long seconds;public RateLimited(long seconds){this.seconds=seconds;}public long seconds(){return seconds;}}
 private Student student(UUID user){return jdbc.query("SELECT s.college_id,s.id FROM student_profiles s JOIN users u ON u.college_id=s.college_id AND u.id=s.user_id JOIN colleges c ON c.id=s.college_id JOIN user_roles r ON r.college_id=u.college_id AND r.user_id=u.id AND r.role_code='STUDENT' WHERE u.id=? AND u.status='ACTIVE' AND s.eligibility='APPROVED' AND c.status='ACTIVE'",(rs,n)->new Student(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class)),user).stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.FORBIDDEN));}
 @Transactional
 public Submission submit(UUID user,String category,String raw,String key){
  if(category==null||!Set.of("BUS_SERVICE","ROUTE_OR_STOP","COMFORT","SAFETY_SUGGESTION","OTHER").contains(category)||raw==null||key==null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  String content=raw.replaceAll("^[\\p{Z}\\x09-\\x0D\\uFEFF]+|[\\p{Z}\\x09-\\x0D\\uFEFF]+$","");int count=content.codePointCount(0,content.length());
  if(count<10||count>2000||content.indexOf('\0')>=0||!validSurrogates(content))throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  UUID requestKey;try{requestKey=UUID.fromString(key);if(!requestKey.toString().equals(key.toLowerCase(Locale.ROOT)))throw new IllegalArgumentException();}catch(IllegalArgumentException e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST);}
  Student s=student(user);String fingerprint=hash(category+"\n"+content);
  jdbc.queryForObject("SELECT id FROM student_profiles WHERE college_id=? AND id=? FOR NO KEY UPDATE",UUID.class,s.college(),s.profile());
  var previous=jdbc.query("SELECT payload_fingerprint FROM student_feedback WHERE college_id=? AND student_profile_id=? AND idempotency_key=?",(rs,n)->rs.getString(1),s.college(),s.profile(),requestKey);
  if(!previous.isEmpty()){if(!previous.getFirst().equals(fingerprint))throw new ResponseStatusException(HttpStatus.CONFLICT);return new Submission(false);}
  Long seconds=jdbc.queryForObject("SELECT CASE WHEN count(*)>=5 THEN GREATEST(1,ceil(extract(epoch FROM (min(created_at)+interval '10 minutes'-clock_timestamp())))::bigint) ELSE 0 END FROM student_feedback WHERE college_id=? AND student_profile_id=? AND created_at>clock_timestamp()-interval '10 minutes'",Long.class,s.college(),s.profile());
  if(seconds!=null&&seconds>0)throw new RateLimited(seconds);
  jdbc.update("INSERT INTO student_feedback(id,college_id,student_profile_id,category,content,idempotency_key,payload_fingerprint) VALUES(?,?,?,?,?,?,?)",UUID.randomUUID(),s.college(),s.profile(),category,content,requestKey,fingerprint);
  return new Submission(true);
 }
 @Transactional(readOnly=true)
 public Page history(UUID user,String cursor,int limit){
  if(limit<1||limit>50)throw new ResponseStatusException(HttpStatus.BAD_REQUEST);Student s=student(user);Instant time=null;UUID id=null;
  if(cursor!=null)try{if(cursor.length()>200)throw new IllegalArgumentException();String[] parts=new String(Base64.getUrlDecoder().decode(cursor),StandardCharsets.UTF_8).split("\\|",-1);if(parts.length!=2)throw new IllegalArgumentException();time=Instant.parse(parts[0]);id=UUID.fromString(parts[1]);}catch(RuntimeException e){throw new ResponseStatusException(HttpStatus.BAD_REQUEST);}
  String condition=time==null?"":" AND (created_at,id)<(?,?)";Object[] params=time==null?new Object[]{s.college(),s.profile(),limit+1}:new Object[]{s.college(),s.profile(),java.sql.Timestamp.from(time),id,limit+1};
  var rows=jdbc.query("SELECT id,category,content,created_at FROM student_feedback WHERE college_id=? AND student_profile_id=?"+condition+" ORDER BY created_at DESC,id DESC LIMIT ?",(rs,n)->new Row(rs.getObject(1,UUID.class),new Item(rs.getString(2),rs.getString(3),rs.getTimestamp(4).toInstant())),params);
  boolean more=rows.size()>limit;var page=rows.subList(0,Math.min(limit,rows.size()));String next=null;if(more){Row last=page.getLast();next=Base64.getUrlEncoder().withoutPadding().encodeToString((last.item().createdAt()+"|"+last.id()).getBytes(StandardCharsets.UTF_8));}return new Page(page.stream().map(Row::item).toList(),next);
 }
 private static boolean validSurrogates(String s){for(int i=0;i<s.length();i++){char c=s.charAt(i);if(Character.isHighSurrogate(c)){if(i+1>=s.length()||!Character.isLowSurrogate(s.charAt(++i)))return false;}else if(Character.isLowSurrogate(c))return false;}return true;}
 private static String hash(String s){try{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));}catch(Exception e){throw new IllegalStateException(e);}}
}
