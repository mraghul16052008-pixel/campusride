package com.campusride.students;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class StudentNotificationService {
 private final JdbcTemplate jdbc;
 public StudentNotificationService(JdbcTemplate jdbc) { this.jdbc=jdbc; }
 private record Student(UUID college, UUID profile) {}
 public record Item(UUID id,String title,String message,Instant publishedAt,Instant readAt) {}
 public record Page(List<Item> items,String nextCursor,int unreadCount) {}
 private Student student(UUID user) {
  return jdbc.query("SELECT s.college_id,s.id FROM student_profiles s JOIN users u ON u.id=s.user_id AND u.college_id=s.college_id JOIN colleges c ON c.id=s.college_id JOIN user_roles r ON r.user_id=u.id AND r.college_id=u.college_id AND r.role_code='STUDENT' WHERE u.id=? AND u.status='ACTIVE' AND s.eligibility='APPROVED' AND c.status='ACTIVE'",(rs,n)->new Student(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class)),user).stream().findFirst().orElseThrow(()->new ResponseStatusException(HttpStatus.FORBIDDEN));
 }
 @Transactional(readOnly=true)
 public Page list(UUID user,String cursor,int limit) {
  if(limit<1||limit>50) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
  Student s=student(user); Instant date=null;UUID id=null;
  if(cursor!=null) try { if(cursor.length()>200) throw new IllegalArgumentException();String[] parts=new String(Base64.getUrlDecoder().decode(cursor),StandardCharsets.UTF_8).split("\\|",-1);if(parts.length!=2)throw new IllegalArgumentException();date=Instant.parse(parts[0]);id=UUID.fromString(parts[1]); } catch(RuntimeException ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid cursor"); }
  String where=date==null?"":" AND (n.published_at,d.id)<(?,?)";
  Object[] params=date==null?new Object[]{s.college(),s.profile(),limit+1}:new Object[]{s.college(),s.profile(),java.sql.Timestamp.from(date),id,limit+1};
  List<Item> rows=jdbc.query("SELECT d.id,n.title,n.message,n.published_at,d.read_at FROM student_notification_deliveries d JOIN transport_notices n ON n.college_id=d.college_id AND n.id=d.notice_id WHERE d.college_id=? AND d.student_profile_id=? AND n.status='PUBLISHED'"+where+" ORDER BY n.published_at DESC,d.id DESC LIMIT ?",(rs,n)->new Item(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),rs.getTimestamp(4).toInstant(),rs.getTimestamp(5)==null?null:rs.getTimestamp(5).toInstant()),params);
  boolean more=rows.size()>limit;List<Item> items=List.copyOf(rows.subList(0,Math.min(rows.size(),limit)));String next=null;
  if(more) { Item last=items.getLast();next=Base64.getUrlEncoder().withoutPadding().encodeToString((last.publishedAt()+"|"+last.id()).getBytes(StandardCharsets.UTF_8)); }
  Integer unread=jdbc.queryForObject("SELECT count(*) FROM student_notification_deliveries WHERE college_id=? AND student_profile_id=? AND read_at IS NULL",Integer.class,s.college(),s.profile());
  return new Page(items,next,unread==null?0:unread);
 }
 @Transactional
 public void markRead(UUID user,UUID id) {
  Student s=student(user);
  int updated=jdbc.update("UPDATE student_notification_deliveries SET read_at=now() WHERE id=? AND college_id=? AND student_profile_id=? AND read_at IS NULL",id,s.college(),s.profile());
  if(updated==0 && Boolean.FALSE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM student_notification_deliveries WHERE id=? AND college_id=? AND student_profile_id=?)",Boolean.class,id,s.college(),s.profile()))) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
 }
}
