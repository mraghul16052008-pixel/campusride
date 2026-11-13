package com.campusride.routes;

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
public class RouteManagementService {
 private final JdbcTemplate jdbc; private final StaffIdentityStore staff;
 public RouteManagementService(JdbcTemplate jdbc,StaffIdentityStore staff){this.jdbc=jdbc;this.staff=staff;}
 public record Stop(UUID id,String code,String name,String status,int order) {}
 public record StopChoice(UUID id,String code,String name,String status,Instant createdAt) {}
 public record Route(UUID id,String code,String name,String status,String direction,Instant createdAt,List<Stop> stops) {}
 public record RouteRow(UUID id,String code,String name,String status,String direction,Instant createdAt) {}
 public record Page<T>(List<T> items,String nextCursor) {}
 public record Event(UUID id,Instant occurredAt,UUID actorStaffId,String actorName,String code,String name,String direction,String stopsSnapshot) {}
 public record StopSpec(UUID existingId,String code,String name) {}
 public record Created(Route route,boolean replay) {}
 public static class Problem extends RuntimeException {public final int status;public final String code;public Problem(int status,String code){this.status=status;this.code=code;}}
 private record Cursor(Instant time,UUID id) {}
 private StaffIdentityStore.Account account(StaffPrincipal p){return staff.byId(p.staffId()).filter(a->a.sessionVersion()==p.sessionVersion()).orElseThrow(()->new Problem(401,"UNAUTHENTICATED"));}
 private static int limit(int n){if(n<1||n>100)throw new Problem(400,"INVALID_LIMIT");return n;}
 private static String encode(Instant t,UUID id){return Base64.getUrlEncoder().withoutPadding().encodeToString((t+"|"+id).getBytes(StandardCharsets.UTF_8));}
 private static Cursor decode(String v){if(v==null||v.isBlank())return null;try{if(v.length()>180)throw new IllegalArgumentException();var p=new String(Base64.getUrlDecoder().decode(v),StandardCharsets.UTF_8).split("\\|",-1);if(p.length!=2)throw new IllegalArgumentException();return new Cursor(Instant.parse(p[0]),UUID.fromString(p[1]));}catch(RuntimeException e){throw new Problem(400,"INVALID_CURSOR");}}
 private RouteRow row(java.sql.ResultSet rs)throws java.sql.SQLException{return new RouteRow(rs.getObject("id",UUID.class),rs.getString("code"),rs.getString("name"),rs.getString("status"),rs.getString("intended_direction"),rs.getTimestamp("created_at").toInstant());}
 private Route detail(UUID college,UUID id){var r=jdbc.query("SELECT id,code,name,status,intended_direction,created_at FROM routes WHERE college_id=? AND id=?",(rs,n)->row(rs),college,id).stream().findFirst().orElseThrow(()->new Problem(404,"NOT_FOUND"));var stops=jdbc.query("SELECT s.id,s.code,s.name,s.status,rs.stop_order FROM route_stops rs JOIN stops s ON (s.college_id,s.id)=(rs.college_id,rs.stop_id) WHERE rs.college_id=? AND rs.route_id=? ORDER BY rs.stop_order",(rs,n)->new Stop(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),rs.getString(4),rs.getInt(5)),college,id);return new Route(r.id(),r.code(),r.name(),r.status(),r.direction(),r.createdAt(),stops);}
 public Route detail(StaffPrincipal p,UUID id){return detail(account(p).collegeId(),id);}
 public Page<RouteRow> list(StaffPrincipal p,int count,String cursor){var a=account(p);count=limit(count);Cursor c=decode(cursor);String q="SELECT id,code,name,status,intended_direction,created_at FROM routes WHERE college_id=?";List<RouteRow> rows=c==null?jdbc.query(q+" ORDER BY created_at,id LIMIT ?",(rs,n)->row(rs),a.collegeId(),count+1):jdbc.query(q+" AND (created_at,id)>(?,?) ORDER BY created_at,id LIMIT ?",(rs,n)->row(rs),a.collegeId(),Timestamp.from(c.time()),c.id(),count+1);boolean more=rows.size()>count;var items=List.copyOf(rows.subList(0,Math.min(count,rows.size())));return new Page<>(items,more?encode(items.getLast().createdAt(),items.getLast().id()):null);}
 public Page<StopChoice> stops(StaffPrincipal p,int count,String cursor){var a=account(p);count=limit(count);Cursor c=decode(cursor);String q="SELECT id,code,name,status,created_at FROM stops WHERE college_id=? AND status='ACTIVE'";org.springframework.jdbc.core.RowMapper<StopChoice> mapper=(rs,n)->new StopChoice(rs.getObject(1,UUID.class),rs.getString(2),rs.getString(3),rs.getString(4),rs.getTimestamp(5).toInstant());List<StopChoice> rows=c==null?jdbc.query(q+" ORDER BY created_at,id LIMIT ?",mapper,a.collegeId(),count+1):jdbc.query(q+" AND (created_at,id)>(?,?) ORDER BY created_at,id LIMIT ?",mapper,a.collegeId(),Timestamp.from(c.time()),c.id(),count+1);boolean more=rows.size()>count;var items=List.copyOf(rows.subList(0,Math.min(count,rows.size())));return new Page<>(items,more?encode(items.getLast().createdAt(),items.getLast().id()):null);}
 public Page<Event> events(StaffPrincipal p,UUID id,int count,String cursor){var a=account(p);detail(a.collegeId(),id);count=limit(count);Cursor c=decode(cursor);String q="SELECT e.id,e.occurred_at,e.actor_staff_id,s.display_name,e.route_code,e.route_name,e.direction,e.stops_snapshot::text FROM route_events e JOIN staff_accounts s ON (s.college_id,s.id)=(e.college_id,e.actor_staff_id) WHERE e.college_id=? AND e.route_id=?";org.springframework.jdbc.core.RowMapper<Event> mapper=(rs,n)->new Event(rs.getObject(1,UUID.class),rs.getTimestamp(2).toInstant(),rs.getObject(3,UUID.class),rs.getString(4),rs.getString(5),rs.getString(6),rs.getString(7),rs.getString(8));List<Event> rows=c==null?jdbc.query(q+" ORDER BY e.occurred_at,e.id LIMIT ?",mapper,a.collegeId(),id,count+1):jdbc.query(q+" AND (e.occurred_at,e.id)>(?,?) ORDER BY e.occurred_at,e.id LIMIT ?",mapper,a.collegeId(),id,Timestamp.from(c.time()),c.id(),count+1);boolean more=rows.size()>count;var items=List.copyOf(rows.subList(0,Math.min(count,rows.size())));return new Page<>(items,more?encode(items.getLast().occurredAt(),items.getLast().id()):null);}
 private static byte[] digest(String s){try{return MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));}catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}}
 private static void part(StringBuilder b,String s){b.append(s.length()).append(':').append(s);}
 @Transactional
 public Created create(StaffPrincipal p,UUID key,String code,String name,String direction,List<StopSpec> stops){
  var a=account(p);StringBuilder input=new StringBuilder();part(input,code);part(input,name);part(input,direction);for(var s:stops){part(input,s.existingId()==null?"new":"existing");part(input,s.existingId()==null?s.code():s.existingId().toString());if(s.existingId()==null)part(input,s.name());}
  String hash=HexFormat.of().formatHex(digest(input.toString()));long lock=ByteBuffer.wrap(digest(a.collegeId()+":"+a.id()+":"+key)).getLong();jdbc.query("SELECT pg_advisory_xact_lock(?)",rs->{},lock);
  var prior=jdbc.query("SELECT payload_hash,route_id FROM route_creation_requests WHERE college_id=? AND actor_staff_id=? AND request_key=?",(rs,n)->new Object[]{rs.getString(1),rs.getObject(2,UUID.class)},a.collegeId(),a.id(),key);
  if(!prior.isEmpty()){if(!hash.equals(prior.getFirst()[0]))throw new Problem(409,"IDEMPOTENCY_KEY_REUSED");Route original=detail(a.collegeId(),(UUID)prior.getFirst()[1]);return new Created(new Route(original.id(),original.code(),original.name(),"ACTIVE",original.direction(),original.createdAt(),original.stops().stream().map(s->new Stop(s.id(),s.code(),s.name(),"ACTIVE",s.order())).toList()),true);}
  var existing=stops.stream().map(StopSpec::existingId).filter(Objects::nonNull).sorted().toList();
  for(UUID id:existing){var eligible=jdbc.query("SELECT id FROM stops WHERE college_id=? AND id=? AND status='ACTIVE' FOR UPDATE",(rs,n)->rs.getObject(1,UUID.class),a.collegeId(),id);if(eligible.isEmpty())throw new Problem(404,"STOP_NOT_FOUND");}
  List<UUID> ids=new ArrayList<>();
  for(var s:stops){if(s.existingId()!=null){ids.add(s.existingId());continue;}UUID id=UUID.randomUUID();int added=jdbc.update("INSERT INTO stops(id,college_id,code,name,status) VALUES(?,?,?,?,'ACTIVE') ON CONFLICT DO NOTHING",id,a.collegeId(),s.code(),s.name());if(added!=1)throw new Problem(409,"DUPLICATE_STOP_CODE");ids.add(id);}
  UUID id=UUID.randomUUID();int added=jdbc.update("INSERT INTO routes(id,college_id,code,name,status,intended_direction) VALUES(?,?,?,?,'ACTIVE',?) ON CONFLICT DO NOTHING",id,a.collegeId(),code,name,direction);if(added!=1)throw new Problem(409,"DUPLICATE_ROUTE_CODE");
  for(int i=0;i<ids.size();i++)jdbc.update("INSERT INTO route_stops(id,college_id,route_id,stop_id,stop_order) VALUES(?,?,?,?,?)",UUID.randomUUID(),a.collegeId(),id,ids.get(i),i+1);
  jdbc.update("""
   INSERT INTO route_events(id,college_id,route_id,actor_staff_id,action,route_code,route_name,direction,stops_snapshot)
   SELECT ?,?,?,?,'CREATED',?,?,?,jsonb_agg(jsonb_build_object('id',s.id,'code',s.code,'name',s.name,'order',rs.stop_order) ORDER BY rs.stop_order)
   FROM route_stops rs JOIN stops s ON (s.college_id,s.id)=(rs.college_id,rs.stop_id) WHERE rs.college_id=? AND rs.route_id=?
   """,UUID.randomUUID(),a.collegeId(),id,a.id(),code,name,direction,a.collegeId(),id);
  jdbc.update("INSERT INTO route_creation_requests(college_id,actor_staff_id,request_key,payload_hash,route_id) VALUES(?,?,?,?,?)",a.collegeId(),a.id(),key,hash,id);
  return new Created(detail(a.collegeId(),id),false);
 }
}
