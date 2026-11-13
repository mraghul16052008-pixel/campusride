package com.campusride.fleet;

import com.campusride.staff.StaffIdentityStore;
import com.campusride.staff.StaffPrincipal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FleetService {
 private final JdbcTemplate jdbc; private final StaffIdentityStore staff;
 public FleetService(JdbcTemplate jdbc,StaffIdentityStore staff){this.jdbc=jdbc;this.staff=staff;}
 public record Bus(UUID id,String code,String displayName,int capacity,String status,long version,Instant createdAt) {}
 public record Event(UUID id,String action,Instant occurredAt,UUID actorStaffId,String actorName,String oldStatus,String newStatus,String reason,String codeSnapshot,String nameSnapshot,Integer capacitySnapshot) {}
 public record Page<T>(List<T> items,String nextCursor) {}
 public record Created(Bus bus,boolean replay) {}
 public static class Problem extends RuntimeException { public final int status; public final String code; public Problem(int status,String code){this.status=status;this.code=code;} }
 private record Cursor(Instant time,UUID id) {}
 private StaffIdentityStore.Account account(StaffPrincipal p){return staff.byId(p.staffId()).filter(a->a.sessionVersion()==p.sessionVersion()).orElseThrow(()->new Problem(401,"UNAUTHENTICATED"));}
 private Bus map(java.sql.ResultSet rs)throws java.sql.SQLException{return new Bus(rs.getObject("id",UUID.class),rs.getString("code"),rs.getString("display_name"),rs.getInt("capacity"),rs.getString("status"),rs.getLong("fleet_version"),rs.getTimestamp("created_at").toInstant());}
 private static String encode(Instant time,UUID id){return Base64.getUrlEncoder().withoutPadding().encodeToString((time+"|"+id).getBytes(StandardCharsets.UTF_8));}
 private static Cursor decode(String value){if(value==null||value.isBlank())return null;try{if(value.length()>180)throw new IllegalArgumentException();var parts=new String(Base64.getUrlDecoder().decode(value),StandardCharsets.UTF_8).split("\\|",-1);if(parts.length!=2)throw new IllegalArgumentException();return new Cursor(Instant.parse(parts[0]),UUID.fromString(parts[1]));}catch(RuntimeException e){throw new Problem(400,"INVALID_CURSOR");}}
 private static int limit(int n){if(n<1||n>100)throw new Problem(400,"INVALID_LIMIT");return n;}
 private Bus bus(UUID college,UUID id,boolean lock){return jdbc.query("SELECT id,code,display_name,capacity,status,fleet_version,created_at FROM buses WHERE college_id=? AND id=?"+(lock?" FOR UPDATE":""),(rs,n)->map(rs),college,id).stream().findFirst().orElseThrow(()->new Problem(404,"NOT_FOUND"));}
 public Bus detail(StaffPrincipal principal,UUID id){return bus(account(principal).collegeId(),id,false);}
 public Page<Bus> list(StaffPrincipal principal,int n,String cursor){
  var a=account(principal);n=limit(n);Cursor c=decode(cursor);
  List<Bus> rows=c==null?jdbc.query("SELECT id,code,display_name,capacity,status,fleet_version,created_at FROM buses WHERE college_id=? ORDER BY created_at,id LIMIT ?",(rs,i)->map(rs),a.collegeId(),n+1):jdbc.query("SELECT id,code,display_name,capacity,status,fleet_version,created_at FROM buses WHERE college_id=? AND (created_at,id)>(?,?) ORDER BY created_at,id LIMIT ?",(rs,i)->map(rs),a.collegeId(),Timestamp.from(c.time()),c.id(),n+1);
  boolean more=rows.size()>n;List<Bus> items=List.copyOf(rows.subList(0,Math.min(n,rows.size())));return new Page<>(items,more?encode(items.getLast().createdAt(),items.getLast().id()):null);
 }
 public Page<Event> events(StaffPrincipal principal,UUID id,int n,String cursor){
  var a=account(principal);bus(a.collegeId(),id,false);n=limit(n);Cursor c=decode(cursor);
  String q="SELECT e.id,e.action,e.occurred_at,e.actor_staff_id,s.display_name,e.old_status,e.new_status,e.reason,e.code_snapshot,e.name_snapshot,e.capacity_snapshot FROM fleet_events e JOIN staff_accounts s ON (s.college_id,s.id)=(e.college_id,e.actor_staff_id) WHERE e.college_id=? AND e.bus_id=?";
  org.springframework.jdbc.core.RowMapper<Event> mapper=(rs,i)->new Event(rs.getObject(1,UUID.class),rs.getString(2),rs.getTimestamp(3).toInstant(),rs.getObject(4,UUID.class),rs.getString(5),rs.getString(6),rs.getString(7),rs.getString(8),rs.getString(9),rs.getString(10),(Integer)rs.getObject(11));
  List<Event> rows=c==null?jdbc.query(q+" ORDER BY e.occurred_at DESC,e.id DESC LIMIT ?",mapper,a.collegeId(),id,n+1):jdbc.query(q+" AND (e.occurred_at,e.id)<(?,?) ORDER BY e.occurred_at DESC,e.id DESC LIMIT ?",mapper,a.collegeId(),id,Timestamp.from(c.time()),c.id(),n+1);
  boolean more=rows.size()>n;List<Event> items=List.copyOf(rows.subList(0,Math.min(n,rows.size())));return new Page<>(items,more?encode(items.getLast().occurredAt(),items.getLast().id()):null);
 }
 private static byte[] digest(String text){try{return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));}catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}}
 @Transactional
 public Created create(StaffPrincipal principal,UUID key,String code,String name,int capacity){
  var a=account(principal);String hash=HexFormat.of().formatHex(digest(code+"\u0000"+name+"\u0000"+capacity));
  long lock=ByteBuffer.wrap(digest(a.collegeId()+":"+a.id()+":"+key)).getLong();jdbc.query("SELECT pg_advisory_xact_lock(?)",rs->{},lock);
  var prior=jdbc.query("SELECT payload_hash,bus_id FROM fleet_creation_requests WHERE college_id=? AND actor_staff_id=? AND request_key=?",(rs,i)->new Object[]{rs.getString(1),rs.getObject(2,UUID.class)},a.collegeId(),a.id(),key);
  if(!prior.isEmpty()){if(!hash.equals(prior.getFirst()[0]))throw new Problem(409,"IDEMPOTENCY_KEY_REUSED");Bus existing=bus(a.collegeId(),(UUID)prior.getFirst()[1],false);return new Created(new Bus(existing.id(),existing.code(),existing.displayName(),existing.capacity(),"ACTIVE",0,existing.createdAt()),true);}
  UUID id=UUID.randomUUID();int inserted=jdbc.update("INSERT INTO buses(id,college_id,code,display_name,capacity,status) VALUES(?,?,?,?,?,'ACTIVE') ON CONFLICT DO NOTHING",id,a.collegeId(),code,name,capacity);
  if(inserted!=1)throw new Problem(409,"DUPLICATE_BUS_CODE");
  jdbc.update("INSERT INTO fleet_events(id,college_id,bus_id,actor_staff_id,action,new_status,code_snapshot,name_snapshot,capacity_snapshot,occurred_at) VALUES(?,?,?,?,'REGISTERED','ACTIVE',?,?,?,clock_timestamp())",UUID.randomUUID(),a.collegeId(),id,a.id(),code,name,capacity);
  jdbc.update("INSERT INTO fleet_creation_requests(college_id,actor_staff_id,request_key,payload_hash,bus_id) VALUES(?,?,?,?,?)",a.collegeId(),a.id(),key,hash,id);
  return new Created(bus(a.collegeId(),id,false),false);
 }
 @Transactional
 public Bus status(StaffPrincipal principal,UUID id,String status,String reason,long version){
  var a=account(principal);var previous=bus(a.collegeId(),id,true);
  if(previous.version()!=version)throw new Problem(409,"STALE_BUS_VERSION");
  if(previous.status().equals(status))throw new Problem(409,"STATUS_UNCHANGED");
  jdbc.update("UPDATE buses SET status=? WHERE college_id=? AND id=?",status,a.collegeId(),id);
  jdbc.update("INSERT INTO fleet_events(id,college_id,bus_id,actor_staff_id,action,old_status,new_status,reason,occurred_at) VALUES(?,?,?,?,'STATUS_CHANGED',?,?,?,clock_timestamp())",UUID.randomUUID(),a.collegeId(),id,a.id(),previous.status(),status,reason);
  return bus(a.collegeId(),id,false);
 }
}
