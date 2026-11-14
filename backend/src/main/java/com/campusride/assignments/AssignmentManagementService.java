package com.campusride.assignments;

import com.campusride.staff.StaffIdentityStore;
import com.campusride.staff.StaffPrincipal;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

/** College-scoped assignment creation; existing database guards remain authoritative. */
@Service
public class AssignmentManagementService {
 private final JdbcTemplate jdbc;
 private final StaffIdentityStore staff;
 public AssignmentManagementService(JdbcTemplate jdbc, StaffIdentityStore staff) { this.jdbc=jdbc; this.staff=staff; }
 public record Input(UUID studentId, String direction, UUID busId, UUID routeId, UUID boardingRouteStopId, UUID alightingRouteStopId, LocalDate validFrom, LocalDate validThrough) {}
 public record Created(UUID assignmentId, boolean replay) {}
 public static class Problem extends RuntimeException {
  public final int status; public final String code;
  public Problem(int status,String code) { super(code); this.status=status; this.code=code; }
 }
 private record Student(UUID userId,String eligibility) {}
 private record College(String status,String timezone,LocalDate today) {}
 private record StaffAccount(String status,long version,boolean activated) {}
 private static byte[] digest(String input) { try { return MessageDigest.getInstance("SHA-256").digest(input.getBytes(StandardCharsets.UTF_8)); } catch(java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); } }
 private static void part(StringBuilder out,Object value) { String s=value==null?"":value.toString(); out.append(s.length()).append(':').append(s); }
 private static String hash(Input x) { StringBuilder out=new StringBuilder();part(out,x.studentId());part(out,x.direction());part(out,x.busId());part(out,x.routeId());part(out,x.boardingRouteStopId());part(out,x.alightingRouteStopId());part(out,x.validFrom());part(out,x.validThrough());return HexFormat.of().formatHex(digest(out.toString())); }
 private StaffIdentityStore.Account actor(StaffPrincipal p) { return staff.byId(p.staffId()).filter(a->a.sessionVersion()==p.sessionVersion()).orElseThrow(()->new Problem(401,"UNAUTHENTICATED")); }
 private static <T> T one(List<T> rows,int status,String code) { if(rows.size()!=1) throw new Problem(status,code); return rows.getFirst(); }
 private void validate(Input x) {
  if(x==null||x.studentId()==null||x.busId()==null||x.routeId()==null||x.boardingRouteStopId()==null||x.alightingRouteStopId()==null||x.validFrom()==null||x.direction()==null||!Set.of("INBOUND","OUTBOUND").contains(x.direction())||x.boardingRouteStopId().equals(x.alightingRouteStopId())||(x.validThrough()!=null&&x.validThrough().isBefore(x.validFrom()))) throw new Problem(400,"INVALID_ASSIGNMENT");
 }

 public record Page(List<Map<String,Object>> items, boolean hasMore, UUID nextCursor) {}
 private static int pageLimit(int limit){if(limit<1||limit>50)throw new Problem(400,"INVALID_PAGINATION");return limit;}
 private Page page(List<Map<String,Object>> rows,int limit){var items=List.copyOf(rows.subList(0,Math.min(limit,rows.size())));boolean more=rows.size()>limit;return new Page(items,more,more?(UUID)items.getLast().get("id"):null);}
 public Page students(StaffPrincipal p,String query,int limit,UUID cursor){
  var a=actor(p);pageLimit(limit);if(query==null||query.strip().length()<2||query.length()>80||query.codePoints().anyMatch(Character::isISOControl))throw new Problem(400,"INVALID_SEARCH");
  return page(jdbc.queryForList("""
   SELECT sp.id,sp.student_number AS "studentNumber",sp.display_name AS "displayName",
    (u.status='ACTIVE' AND sp.eligibility='APPROVED' AND EXISTS(SELECT 1 FROM user_roles ur WHERE ur.college_id=sp.college_id AND ur.user_id=sp.user_id AND ur.role_code='STUDENT')) AS eligible
   FROM student_profiles sp JOIN users u ON (u.college_id,u.id)=(sp.college_id,sp.user_id)
   WHERE sp.college_id=? AND (position(lower(?) in lower(sp.student_number))>0 OR position(lower(?) in lower(sp.display_name))>0)
   AND (CAST(? AS uuid) IS NULL OR sp.id>CAST(? AS uuid)) ORDER BY sp.id LIMIT ?
   """,a.collegeId(),query.strip(),query.strip(),cursor,cursor,limit+1),limit);
 }
 private String assignmentQuery(){return """
 SELECT a.id,a.student_profile_id AS "studentId",sp.student_number AS "studentNumber",sp.display_name AS "studentName",
 a.lifecycle_version AS "lifecycleVersion",a.cancelled_at AS "cancelledAt",a.bus_id AS "busId",a.route_id AS "routeId",a.boarding_route_stop_id AS "boardingRouteStopId",a.alighting_route_stop_id AS "alightingRouteStopId",
 to_char(clock_timestamp() AT TIME ZONE c.timezone,'YYYY-MM-DD') AS "serviceDate",c.timezone,
 (SELECT le.successor_id FROM assignment_lifecycle_events le WHERE le.college_id=a.college_id AND le.assignment_id=a.id AND le.successor_id IS NOT NULL ORDER BY le.resulting_version DESC LIMIT 1) AS "successorId",
 (SELECT le.assignment_id FROM assignment_lifecycle_events le WHERE le.college_id=a.college_id AND le.successor_id=a.id) AS "predecessorId",a.direction,to_char(a.valid_from,'YYYY-MM-DD') AS "validFrom",to_char(a.valid_through,'YYYY-MM-DD') AS "validThrough",a.created_at AS "createdAt",
 CASE WHEN a.cancelled_at IS NOT NULL THEN 'CANCELLED' WHEN c.timezone IS NULL THEN 'UNKNOWN' WHEN a.valid_from > (clock_timestamp() AT TIME ZONE c.timezone)::date THEN 'FUTURE' WHEN a.valid_through IS NOT NULL AND a.valid_through < (clock_timestamp() AT TIME ZONE c.timezone)::date THEN 'HISTORICAL' ELSE 'CURRENT' END AS "assignmentStatus",
 b.code AS "busCode",b.display_name AS "busName",b.status AS "busStatus",r.code AS "routeCode",r.name AS "routeName",r.intended_direction AS "routeDirection",
 bs.name AS "boardingStop",als.name AS "alightingStop",e.occurred_at AS "auditAt",sa.display_name AS "actorName"
 FROM student_bus_assignments a JOIN colleges c ON c.id=a.college_id JOIN student_profiles sp ON (sp.college_id,sp.id)=(a.college_id,a.student_profile_id)
 JOIN buses b ON (b.college_id,b.id)=(a.college_id,a.bus_id) JOIN routes r ON (r.college_id,r.id)=(a.college_id,a.route_id)
 JOIN route_stops br ON (br.college_id,br.route_id,br.id)=(a.college_id,a.route_id,a.boarding_route_stop_id)
 JOIN stops bs ON (bs.college_id,bs.id)=(br.college_id,br.stop_id)
 JOIN route_stops ar ON (ar.college_id,ar.route_id,ar.id)=(a.college_id,a.route_id,a.alighting_route_stop_id)
 JOIN stops als ON (als.college_id,als.id)=(ar.college_id,ar.stop_id)
 LEFT JOIN assignment_creation_events e ON (e.college_id,e.assignment_id)=(a.college_id,a.id)
 LEFT JOIN staff_accounts sa ON (sa.college_id,sa.id)=(e.college_id,e.actor_staff_id)
 WHERE a.college_id=?
 """;}
 public Page history(StaffPrincipal p,UUID student,int limit,UUID cursor){var a=actor(p);pageLimit(limit);one(jdbc.query("SELECT id FROM student_profiles WHERE college_id=? AND id=?",(rs,n)->rs.getObject(1,UUID.class),a.collegeId(),student),404,"STUDENT_NOT_FOUND");LocalDate before=cursor==null?null:one(jdbc.query("SELECT valid_from FROM student_bus_assignments WHERE college_id=? AND student_profile_id=? AND id=?",(rs,n)->rs.getObject(1,LocalDate.class),a.collegeId(),student,cursor),400,"INVALID_CURSOR");return page(jdbc.queryForList(assignmentQuery()+" AND a.student_profile_id=? AND (CAST(? AS date) IS NULL OR (a.valid_from,a.id)<(CAST(? AS date),CAST(? AS uuid))) ORDER BY a.valid_from DESC,a.id DESC LIMIT ?",a.collegeId(),student,before,before,cursor,limit+1),limit);}
 public Map<String,Object> detail(StaffPrincipal p,UUID id){var a=actor(p);return one(jdbc.queryForList(assignmentQuery()+" AND a.id=?",a.collegeId(),id),404,"NOT_FOUND");}
 public Page buses(StaffPrincipal p,int limit,UUID cursor){var a=actor(p);pageLimit(limit);return page(jdbc.queryForList("SELECT id,code,display_name AS \"displayName\",capacity FROM buses WHERE college_id=? AND status='ACTIVE' AND (CAST(? AS uuid) IS NULL OR id>CAST(? AS uuid)) ORDER BY id LIMIT ?",a.collegeId(),cursor,cursor,limit+1),limit);}
 public Page routes(StaffPrincipal p,String direction,int limit,UUID cursor){var a=actor(p);pageLimit(limit);if(direction==null||!Set.of("INBOUND","OUTBOUND").contains(direction))throw new Problem(400,"INVALID_DIRECTION");return page(jdbc.queryForList("SELECT id,code,name,intended_direction AS direction FROM routes WHERE college_id=? AND status='ACTIVE' AND (intended_direction IS NULL OR intended_direction=?) AND (CAST(? AS uuid) IS NULL OR id>CAST(? AS uuid)) ORDER BY id LIMIT ?",a.collegeId(),direction,cursor,cursor,limit+1),limit);}
 public List<Map<String,Object>> stops(StaffPrincipal p,UUID route){var a=actor(p);one(jdbc.query("SELECT id FROM routes WHERE college_id=? AND id=? AND status='ACTIVE'",(rs,n)->rs.getObject(1,UUID.class),a.collegeId(),route),404,"ROUTE_NOT_FOUND");return jdbc.queryForList("SELECT rs.id,s.code,s.name,rs.stop_order AS \"stopOrder\" FROM route_stops rs JOIN stops s ON (s.college_id,s.id)=(rs.college_id,rs.stop_id) WHERE rs.college_id=? AND rs.route_id=? ORDER BY rs.stop_order",a.collegeId(),route);}
 @Transactional(isolation=Isolation.READ_COMMITTED)
 public Created create(StaffPrincipal principal, UUID key, Input input) {
  validate(input); if(key==null)throw new Problem(400,"INVALID_IDEMPOTENCY_KEY");
  var preflight=actor(principal); UUID college=preflight.collegeId();
  long keyLock=ByteBuffer.wrap(digest("assignment:"+college+":"+principal.staffId()+":"+key)).getLong();
  jdbc.query("SELECT pg_advisory_xact_lock(?)",rs->{},keyLock);
  // The order matches the identity invalidation triggers; do not acquire USER before PROFILE or ROLE.
  College c=one(jdbc.query("SELECT status,timezone,(clock_timestamp() AT TIME ZONE timezone)::date FROM colleges WHERE id=? FOR SHARE",(rs,n)->new College(rs.getString(1),rs.getString(2),rs.getObject(3,LocalDate.class)),college),401,"UNAUTHENTICATED");
  if(!"ACTIVE".equals(c.status()))throw new Problem(401,"UNAUTHENTICATED");
  var profiles=jdbc.query("SELECT user_id,eligibility FROM student_profiles WHERE college_id=? AND id=? FOR SHARE",(rs,n)->new Student(rs.getObject(1,UUID.class),rs.getString(2)),college,input.studentId());
  Student s=profiles.size()==1?profiles.getFirst():null;
  var roles=s==null?List.<String>of():jdbc.query("SELECT role_code FROM user_roles WHERE college_id=? AND user_id=? AND role_code='STUDENT' FOR SHARE",(rs,n)->rs.getString(1),college,s.userId());
  var users=s==null?List.<String>of():jdbc.query("SELECT status FROM users WHERE college_id=? AND id=? FOR SHARE",(rs,n)->rs.getString(1),college,s.userId());
  var grants=jdbc.query("SELECT id FROM staff_role_grants WHERE college_id=? AND staff_id=? AND role_code='TRANSPORT_ADMIN' AND revoked_at IS NULL FOR SHARE",(rs,n)->rs.getObject(1,UUID.class),college,principal.staffId());
  StaffAccount a=one(jdbc.query("SELECT status,session_version,(password_hash IS NOT NULL AND email_verified_at IS NOT NULL) FROM staff_accounts WHERE college_id=? AND id=? FOR SHARE",(rs,n)->new StaffAccount(rs.getString(1),rs.getLong(2),rs.getBoolean(3)),college,principal.staffId()),401,"UNAUTHENTICATED");
  if(grants.size()!=1||!"ACTIVE".equals(a.status())||!a.activated()||a.version()!=principal.sessionVersion())throw new Problem(401,"UNAUTHENTICATED");
  if(s==null)throw new Problem(404,"STUDENT_NOT_FOUND");
  if(!"APPROVED".equals(s.eligibility())||roles.size()!=1||users.size()!=1||!"ACTIVE".equals(users.getFirst()))throw new Problem(409,"STUDENT_INELIGIBLE");
  String hash=hash(input);
  var prior=jdbc.query("SELECT payload_hash,assignment_id FROM assignment_creation_requests WHERE college_id=? AND actor_staff_id=? AND request_key=?",(rs,n)->new Object[]{rs.getString(1),rs.getObject(2,UUID.class)},college,principal.staffId(),key);
  if(!prior.isEmpty()){if(!hash.equals(prior.getFirst()[0]))throw new Problem(409,"IDEMPOTENCY_KEY_REUSED");return new Created((UUID)prior.getFirst()[1],true);}
  if(c.timezone()==null||c.today()==null)throw new Problem(409,"TIMEZONE_NOT_CONFIGURED");
  LocalDate today=jdbc.queryForObject("SELECT (clock_timestamp() AT TIME ZONE timezone)::date FROM colleges WHERE id=?",LocalDate.class,college);
  if(today==null||input.validFrom().isBefore(today))throw new Problem(400,"START_DATE_IN_PAST");
  var buses=jdbc.query("SELECT status FROM buses WHERE college_id=? AND id=?",(rs,n)->rs.getString(1),college,input.busId());
  if(buses.isEmpty())throw new Problem(404,"BUS_NOT_FOUND");if(!"ACTIVE".equals(buses.getFirst()))throw new Problem(409,"BUS_INACTIVE");
  var routes=jdbc.query("SELECT status,intended_direction FROM routes WHERE college_id=? AND id=?",(rs,n)->new String[]{rs.getString(1),rs.getString(2)},college,input.routeId());
  if(routes.isEmpty())throw new Problem(404,"ROUTE_NOT_FOUND");var route=routes.getFirst();if(!"ACTIVE".equals(route[0]))throw new Problem(409,"ROUTE_INACTIVE");if(route[1]!=null&&!route[1].equals(input.direction()))throw new Problem(409,"DIRECTION_MISMATCH");
  var stops=jdbc.query("SELECT id,stop_order FROM route_stops WHERE college_id=? AND route_id=? AND id IN (?,?)",(rs,n)->Map.entry(rs.getObject(1,UUID.class),rs.getInt(2)),college,input.routeId(),input.boardingRouteStopId(),input.alightingRouteStopId());
  Map<UUID,Integer> order=new HashMap<>();for(var stop:stops)order.put(stop.getKey(),stop.getValue());
  if(order.size()!=2||order.get(input.boardingRouteStopId())>=order.get(input.alightingRouteStopId()))throw new Problem(409,"INVALID_STOP_ORDER");
  Boolean overlap=jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM student_bus_assignments WHERE college_id=? AND student_profile_id=? AND direction=? AND cancelled_at IS NULL AND daterange(valid_from,valid_through,'[]') && daterange(CAST(? AS date),CAST(? AS date),'[]'))",Boolean.class,college,input.studentId(),input.direction(),input.validFrom(),input.validThrough());
  if(Boolean.TRUE.equals(overlap))throw new Problem(409,"ASSIGNMENT_OVERLAP");
  UUID id=UUID.randomUUID();jdbc.update("INSERT INTO student_bus_assignments(id,college_id,student_profile_id,bus_id,route_id,boarding_route_stop_id,alighting_route_stop_id,direction,valid_from,valid_through) VALUES(?,?,?,?,?,?,?,?,?,?)",id,college,input.studentId(),input.busId(),input.routeId(),input.boardingRouteStopId(),input.alightingRouteStopId(),input.direction(),input.validFrom(),input.validThrough());
  jdbc.update("INSERT INTO assignment_creation_events(id,college_id,assignment_id,actor_staff_id,action) VALUES(?,?,?,?,'CREATED')",UUID.randomUUID(),college,id,principal.staffId());
  jdbc.update("INSERT INTO assignment_creation_requests(college_id,actor_staff_id,request_key,payload_hash,assignment_id) VALUES(?,?,?,?,?)",college,principal.staffId(),key,hash,id);
  return new Created(id,false);
 }
}
