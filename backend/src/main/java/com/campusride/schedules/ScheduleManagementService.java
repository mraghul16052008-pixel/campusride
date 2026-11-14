package com.campusride.schedules;

import com.campusride.staff.StaffIdentityStore;
import com.campusride.staff.StaffPrincipal;
import java.sql.SQLException;
import java.util.*;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@Service
public class ScheduleManagementService {
 private final JdbcTemplate jdbc;private final StaffIdentityStore staff;private final TransactionTemplate writes,reads;
 private final JsonMapper json=JsonMapper.builder().build();
 public ScheduleManagementService(JdbcTemplate jdbc,StaffIdentityStore staff,PlatformTransactionManager manager){
  this.jdbc=jdbc;this.staff=staff;writes=new TransactionTemplate(manager);writes.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);writes.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);writes.setTimeout(8);
  reads=new TransactionTemplate(manager);reads.setReadOnly(true);reads.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
 }
 public static class Problem extends RuntimeException {public final int status;public final String code;public Problem(int status,String code){super(code);this.status=status;this.code=code;}}
 private StaffIdentityStore.Account actor(StaffPrincipal p){return staff.byId(p.staffId()).filter(a->a.sessionVersion()==p.sessionVersion()).orElseThrow(()->new Problem(401,"UNAUTHENTICATED"));}
 public record Page(List<Map<String,Object>> items,UUID nextCursor){}
 private int limit(int limit){if(limit<1||limit>100)throw new Problem(400,"INVALID_LIMIT");return limit;}
 private Page page(List<Map<String,Object>> rows,int limit){var items=List.copyOf(rows.subList(0,Math.min(limit,rows.size())));return new Page(items,rows.size()>limit?(UUID)items.getLast().get("id"):null);}
 private String base(){return """
  SELECT s.id,s.route_id AS "routeId",r.code AS "routeCode",r.name AS "routeName",r.status AS "routeStatus",s.direction,s.status,
  s.withdrawn_at AS "withdrawnAt",s.superseded_by_schedule_id AS "successorId",
  (SELECT predecessor.id FROM public.transport_schedules predecessor WHERE predecessor.college_id=s.college_id AND predecessor.superseded_by_schedule_id=s.id) AS "predecessorId",
  s.management_version AS "managementVersion",s.managed_by_staff AS "managedByStaff",to_char(s.effective_from,'YYYY-MM-DD') AS "effectiveFrom",to_char(s.effective_through,'YYYY-MM-DD') AS "effectiveThrough",
  c.timezone,to_char(clock_timestamp() AT TIME ZONE c.timezone,'YYYY-MM-DD') AS "serviceDate",
  CASE WHEN s.withdrawn_at IS NOT NULL THEN 'WITHDRAWN' WHEN s.status='DRAFT' THEN 'DRAFT' WHEN s.effective_from>(clock_timestamp() AT TIME ZONE c.timezone)::date THEN 'FUTURE' WHEN s.effective_through<(clock_timestamp() AT TIME ZONE c.timezone)::date THEN 'EXPIRED' ELSE 'EFFECTIVE' END AS applicability
  FROM transport_schedules s JOIN colleges c ON c.id=s.college_id JOIN routes r ON (r.college_id,r.id)=(s.college_id,s.route_id) WHERE s.college_id=?
  """;}
 public Page list(StaffPrincipal p,int limit,UUID cursor,String state,UUID route,String direction){
  var a=actor(p);limit(limit);if(state!=null&&!Set.of("DRAFT","PUBLISHED").contains(state)||direction!=null&&!Set.of("INBOUND","OUTBOUND").contains(direction))throw new Problem(400,"INVALID_FILTER");
  return page(jdbc.queryForList(base()+" AND (CAST(? AS uuid) IS NULL OR s.id>?) AND (CAST(? AS text) IS NULL OR s.status=?) AND (CAST(? AS uuid) IS NULL OR s.route_id=?) AND (CAST(? AS text) IS NULL OR s.direction=?) ORDER BY s.id LIMIT ?",a.collegeId(),cursor,cursor,state,state,route,route,direction,direction,limit+1),limit);
 }
 public Map<String,Object> detail(StaffPrincipal p,UUID id){return reads.execute(tx->{var a=actor(p);var rows=jdbc.queryForList(base()+" AND s.id=?",a.collegeId(),id);if(rows.size()!=1)throw new Problem(404,"NOT_FOUND");var out=new LinkedHashMap<>(rows.getFirst());out.put("weekdays",jdbc.queryForList("SELECT weekday FROM transport_schedule_days WHERE college_id=? AND schedule_id=? ORDER BY weekday",Integer.class,a.collegeId(),id));out.put("stops",jdbc.queryForList("""
  SELECT rs.id AS "routeStopId",st.code,st.name,st.status,rs.stop_order AS "stopOrder",t.planned_time::text AS "plannedTime"
  FROM route_stops rs JOIN stops st ON (st.college_id,st.id)=(rs.college_id,rs.stop_id)
  LEFT JOIN transport_schedule_stop_times t ON (t.college_id,t.schedule_id,t.route_stop_id)=(rs.college_id,CAST(? AS uuid),rs.id)
  WHERE rs.college_id=? AND rs.route_id=? ORDER BY rs.stop_order
  """,id,a.collegeId(),out.get("routeId")));return out;});}
 public Page routes(StaffPrincipal p,int limit,UUID cursor){var a=actor(p);limit(limit);return page(jdbc.queryForList("SELECT id,code,name,intended_direction AS direction FROM routes WHERE college_id=? AND status='ACTIVE' AND intended_direction IS NOT NULL AND (CAST(? AS uuid) IS NULL OR id>?) ORDER BY id LIMIT ?",a.collegeId(),cursor,cursor,limit+1),limit);}
 public List<Map<String,Object>> stops(StaffPrincipal p,UUID id){var a=actor(p);if(!Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM routes WHERE college_id=? AND id=? AND status='ACTIVE' AND intended_direction IS NOT NULL)",Boolean.class,a.collegeId(),id)))throw new Problem(404,"ROUTE_NOT_FOUND");return jdbc.queryForList("SELECT rs.id AS \"routeStopId\",s.code,s.name,s.status,rs.stop_order AS \"stopOrder\" FROM route_stops rs JOIN stops s ON (s.college_id,s.id)=(rs.college_id,rs.stop_id) WHERE rs.college_id=? AND rs.route_id=? ORDER BY rs.stop_order",a.collegeId(),id);}
 public record Events(List<Map<String,Object>> items,Long nextVersion){}
 public Events events(StaffPrincipal p,UUID id,Long before){var a=actor(p);if(before!=null&&before<0)throw new Problem(400,"INVALID_CURSOR");if(!Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM transport_schedules WHERE college_id=? AND id=?)",Boolean.class,a.collegeId(),id)))throw new Problem(404,"NOT_FOUND");var rows=jdbc.queryForList("SELECT e.id,e.action,e.decision_at AS \"decisionAt\",e.resulting_version AS \"resultingVersion\",e.reason,e.related_schedule_id AS \"relatedScheduleId\",e.before_snapshot::text AS \"beforeSnapshot\",e.after_snapshot::text AS \"afterSnapshot\",a.display_name AS \"actorName\" FROM schedule_management_events e JOIN staff_accounts a ON (a.college_id,a.id)=(e.college_id,e.actor_staff_id) WHERE e.college_id=? AND e.schedule_id=? AND (CAST(? AS bigint) IS NULL OR e.resulting_version<?) ORDER BY e.resulting_version DESC LIMIT 26",a.collegeId(),id,before,before);var items=List.copyOf(rows.subList(0,Math.min(25,rows.size())));return new Events(items,rows.size()>25?((Number)items.getLast().get("resultingVersion")).longValue():null);}
 public Map<String,Object> change(StaffPrincipal p,UUID id,String action,UUID key,Map<String,Object> body){
  if(key==null||body==null)throw new Problem(400,"INVALID_INPUT");
  final Map<String,Object> input=validateLifecycle(action,body);
  for(int attempt=0;attempt<3;attempt++)try{return writes.execute(tx->{var a=actor(p);jdbc.execute("SET LOCAL lock_timeout='2s'");jdbc.execute("SET LOCAL statement_timeout='6s'");String result=jdbc.queryForObject("SELECT public.manage_planned_schedule(?,?,?,?,?,?,?::jsonb)::text",String.class,a.collegeId(),a.id(),p.sessionVersion(),id,action,key,json.writeValueAsString(input));@SuppressWarnings("unchecked") Map<String,Object> value=json.readValue(result,Map.class);return value;});}
  catch(DataAccessException e){String state=state(e);if(Set.of("40P01","40001").contains(state)&&attempt<2){try{Thread.sleep(java.util.concurrent.ThreadLocalRandom.current().nextLong(15,50));}catch(InterruptedException ex){Thread.currentThread().interrupt();throw new Problem(409,"RETRYABLE_CONFLICT");}continue;}throw map(e);}
  throw new Problem(409,"RETRYABLE_CONFLICT");
 }
 private Map<String,Object> validateLifecycle(String action,Map<String,Object> body){
  if(!Set.of("CLOSE","WITHDRAW","SUPERSEDE").contains(action))return body;
  Set<String> fields=new HashSet<>(Set.of("confirmed","expectedVersion","reason"));
  if(action.equals("CLOSE"))fields.add("lastEffectiveDate");
  if(action.equals("SUPERSEDE"))fields.addAll(Set.of("successorDraftId","expectedSuccessorVersion"));
  if(!body.keySet().equals(fields)||!Boolean.TRUE.equals(body.get("confirmed"))||!version(body.get("expectedVersion")))throw new Problem(400,"INVALID_LIFECYCLE_INPUT");
  if(!(body.get("reason") instanceof String reason))throw new Problem(400,"INVALID_LIFECYCLE_INPUT");
  reason=reason.strip();if(reason.codePointCount(0,reason.length())<3||reason.codePointCount(0,reason.length())>500||reason.codePoints().anyMatch(Character::isISOControl))throw new Problem(400,"INVALID_LIFECYCLE_INPUT");
  try{
   if(action.equals("CLOSE")){if(!(body.get("lastEffectiveDate") instanceof String date)||!date.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))throw new IllegalArgumentException();java.time.LocalDate.parse(date);}
   if(action.equals("SUPERSEDE")){if(!version(body.get("expectedSuccessorVersion"))||!(body.get("successorDraftId") instanceof String id)||!id.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))throw new IllegalArgumentException();UUID.fromString(id);}
  }catch(IllegalArgumentException|java.time.DateTimeException e){throw new Problem(400,"INVALID_LIFECYCLE_INPUT");}
  var result=new HashMap<>(body);result.put("reason",reason);return Map.copyOf(result);
 }
 private boolean version(Object value){if(!(value instanceof Number)||!value.toString().matches("[0-9]+"))return false;try{return Long.parseLong(value.toString())>=0;}catch(NumberFormatException e){return false;}}
 public static String state(Throwable e){while(e!=null){if(e instanceof SQLException s)return s.getSQLState();e=e.getCause();}return "";}
 public static Problem map(DataAccessException e){return switch(state(e)){
  case "P2101"->new Problem(409,"LIFECYCLE_NOT_ELIGIBLE");case "P2102"->new Problem(409,"STALE_SUCCESSOR");case "P2103"->new Problem(409,"PUBLISHED_SPECIAL_CONFLICT");case "P2104"->new Problem(409,"LIFECYCLE_DATE_CONFLICT");
  case "P2001"->new Problem(401,"UNAUTHENTICATED");case "P2002"->new Problem(404,"NOT_FOUND");case "P2003"->new Problem(409,"STALE_SCHEDULE");case "P2004"->new Problem(400,"INVALID_SCHEDULE");case "P2005"->new Problem(409,"ROUTE_OR_STOP_UNAVAILABLE");case "P2006"->new Problem(409,"IDEMPOTENCY_KEY_REUSED");case "P2007"->new Problem(409,"TIMEZONE_NOT_CONFIGURED");case "P2008"->new Problem(409,"NOT_EDITABLE");case "23P01"->new Problem(409,"SCHEDULE_OVERLAP");case "40P01","40001","55P03","57014"->new Problem(409,"RETRYABLE_CONFLICT");case "23514","23503","23505"->new Problem(409,"SCHEDULE_CONFLICT");default->new Problem(503,"UNAVAILABLE");};}
}
