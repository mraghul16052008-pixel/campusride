package com.campusride.trips;

import com.campusride.staff.StaffIdentityStore;
import com.campusride.identity.LocalSessionRegistry;
import org.springframework.web.context.request.*;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import com.campusride.staff.StaffPrincipal;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@Service
public class TripOperationService {
 private final JdbcTemplate jdbc;
 private final StaffIdentityStore staff;
 private final LocalSessionRegistry sessions;
 private final TransactionTemplate transactions;
 private final JsonMapper json=JsonMapper.builder().build();
 public static class Problem extends RuntimeException {
  public final int status;public final String code;
  public Problem(int status,String code){super(code);this.status=status;this.code=code;}
 }
 public record Page(List<Map<String,Object>> items,String nextCursor) {}
 public TripOperationService(JdbcTemplate jdbc,StaffIdentityStore staff,PlatformTransactionManager manager,LocalSessionRegistry sessions){
  this.jdbc=jdbc;this.staff=staff;this.sessions=sessions;transactions=new TransactionTemplate(manager);
  transactions.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
  transactions.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);transactions.setTimeout(8);
 }
 private StaffIdentityStore.Account actor(StaffPrincipal principal){return staff.byId(principal.staffId()).filter(a->a.sessionVersion()==principal.sessionVersion()).orElseThrow(()->new Problem(401,"UNAUTHENTICATED"));}
 static final String EXPECTED_SESSION_HEADER = "X-Expected-Staff-Session";
 private <T>T attempt(StaffPrincipal principal,Function<Void,T> work){
  var attributes=RequestContextHolder.getRequestAttributes();
  var request=attributes instanceof ServletRequestAttributes servlet?servlet.getRequest():null;
  return attempt(checkSession(principal,request,false),work);
 }
 private Runnable checkSession(StaffPrincipal principal,jakarta.servlet.http.HttpServletRequest request,boolean mutation){
  if(request==null)return ()->{};
  var session=request.getSession(false);
  UUID binding=session==null?null:sessions.bindingFor(principal.staffId(),session);
  if(binding==null)throw new Problem(401,"UNAUTHENTICATED");
  if(mutation){
   var values=Collections.list(request.getHeaders(EXPECTED_SESSION_HEADER));
   // Canonical equality to the registered UUID v4 also rejects malformed values.
   if(values.size()!=1||!binding.toString().equals(values.getFirst()))
    throw new Problem(409,"SESSION_CONTEXT_CHANGED");
  }
  // Keep the same authenticated request session through lock waits and retries.
  return ()->{
   if(!binding.equals(sessions.bindingFor(principal.staffId(),session)))
    throw new Problem(401,"UNAUTHENTICATED");
  };
 }
 private <T>T attempt(Runnable currentSession,Function<Void,T> work){
  for(int n=0;n<3;n++)try{return transactions.execute(tx->{
   currentSession.run();
   TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){@Override public void beforeCommit(boolean readOnly){currentSession.run();}});
   jdbc.execute("SET LOCAL lock_timeout='2s'");jdbc.execute("SET LOCAL statement_timeout='6s'");
   // PostgreSQL 18 is the accepted local foundation. This also bounds idle time and commit.
   jdbc.execute("SET LOCAL transaction_timeout='8s'");return work.apply(null);
  });}catch(Problem e){throw e;}catch(RuntimeException e){
   String state=sqlState(e);
   if(Set.of("40P01","40001").contains(state)&&n<2){try{Thread.sleep(ThreadLocalRandom.current().nextLong(15,51));}catch(InterruptedException interrupted){Thread.currentThread().interrupt();throw new Problem(409,"RETRYABLE_CONFLICT");}continue;}
   throw database(e);
  }
  throw new Problem(409,"RETRYABLE_CONFLICT");
 }
 static String sqlState(Throwable e){for(Throwable t=e;t!=null;t=t.getCause())if(t instanceof SQLException s&&s.getSQLState()!=null)return s.getSQLState();return "";}
 static Problem database(Throwable e){return switch(sqlState(e)){
  case "P2301"->new Problem(401,"UNAUTHENTICATED");case "P2302"->new Problem(404,"NOT_FOUND");
  case "P2303"->new Problem(409,"STALE_MANAGEMENT_VERSION");case "P2304","22007","22008","22P02","22003"->new Problem(400,"INVALID_REVIEW_REQUEST");
  case "P2305"->new Problem(409,"RESOURCE_UNAVAILABLE");case "P2306"->new Problem(409,"IDEMPOTENCY_KEY_REUSED");
  case "P2307"->new Problem(409,"TIMEZONE_NOT_CONFIGURED");case "P2308"->new Problem(409,"SOURCE_NOT_ELIGIBLE");
  case "P2309"->new Problem(409,"SOURCE_CHANGED");case "P2310"->new Problem(409,"LOCAL_TIME_NOT_UNIQUE");
  case "P2311"->new Problem(409,"INVALID_TRANSITION");case "P2312"->new Problem(409,"SERVICE_DATE_OR_START_WINDOW");
  case "P2313"->new Problem(409,"RESOURCE_TURNAROUND");case "23P01","23505"->new Problem(409,"RESOURCE_CONFLICT");
  case "23514","23503"->new Problem(409,"REVIEW_CONFLICT");
  case "40P01","40001","55P03","57014"->new Problem(409,"RETRYABLE_CONFLICT");
  default->new Problem(503,"OPERATIONS_UNAVAILABLE");
 };}
 @SuppressWarnings("unchecked") private Map<String,Object> object(String value){return json.readValue(value,Map.class);}
 Map<String,Object> changeHttp(StaffPrincipal principal,boolean personnel,UUID target,String action,UUID key,
  Map<String,Object> body,jakarta.servlet.http.HttpServletRequest request){
  return change(principal,personnel,target,action,key,body,checkSession(principal,Objects.requireNonNull(request),true));
 }
 Map<String,Object> change(StaffPrincipal principal,boolean personnel,UUID target,String action,UUID key,Map<String,Object> body){
  return change(principal,personnel,target,action,key,body,()->{});
 }
 private Map<String,Object> change(StaffPrincipal principal,boolean personnel,UUID target,String action,UUID key,
  Map<String,Object> body,Runnable currentSession){
  if(key==null)throw TripOperationInput.invalid();TripOperationInput.validate(personnel,action,body);
  // Freeze nested arrays, explicit JSON nulls and original ordering once for every complete attempt.
  final String payload=json.writeValueAsString(body);
  return attempt(currentSession,ignored->{var a=actor(principal);
   String function=personnel?"manage_transport_personnel":"manage_transport_trip";
   var receipt=object(jdbc.queryForObject("SELECT public."+function+"(?,?,?,?,?,?,?::jsonb)::text",String.class,a.collegeId(),a.id(),principal.sessionVersion(),target,action,key,payload));
   if(!personnel&&Set.of("CREATE","START").contains(action)){
    String snapshot=jdbc.queryForObject("SELECT validation_snapshot::text FROM transport_trip_events WHERE college_id=? AND id=?",String.class,a.collegeId(),UUID.fromString(receipt.get("eventId").toString()));
    // Validate the database's locked decision, inside its transaction: disagreement rolls back everything.
    TripTimezoneAgreement.verify(json.readTree(snapshot));
   }
   return receipt;
  });
 }
 public Map<String,Object> preview(StaffPrincipal principal,Map<String,Object> body){
  TripOperationInput.fields(body,"routeId","direction","serviceDate");UUID route=TripOperationInput.uuid(TripOperationInput.text(body.get("routeId"),36,36));
  TripOperationInput.choice(body.get("direction"),"INBOUND","OUTBOUND");LocalDate day=TripOperationInput.date(TripOperationInput.text(body.get("serviceDate"),10,10));String direction=(String)body.get("direction");
  return attempt(principal,ignored->{var a=actor(principal);String result=jdbc.queryForObject("SELECT public.inspect_transport_trip_occurrence(?,?,?,?,?,?)::text",String.class,a.collegeId(),a.id(),principal.sessionVersion(),route,direction,day);
   TripTimezoneAgreement.verify(json.readTree(result));var out=new LinkedHashMap<>(object(result));out.put("reservesResources",false);return out;
  });
 }
 // Lock current authority for reads too, using the same college / grant / account order as V22.
 private StaffIdentityStore.Account readActor(StaffPrincipal p){var a=actor(p);
  jdbc.queryForList("SELECT id FROM colleges WHERE id=? FOR NO KEY UPDATE",a.collegeId());
  jdbc.queryForList("SELECT id FROM staff_role_grants WHERE college_id=? AND staff_id=? AND role_code='TRANSPORT_ADMIN' AND revoked_at IS NULL FOR SHARE",a.collegeId(),a.id());
  jdbc.queryForList("SELECT id FROM staff_accounts WHERE college_id=? AND id=? FOR SHARE",a.collegeId(),a.id());return actor(p);
 }
 private int limit(int value){if(value<1||value>100)throw new Problem(400,"INVALID_LIMIT");return value;}
 private String scope(boolean personnel,UUID college,UUID id){return "1|"+(personnel?"personnel":"trips")+"|"+college+"|"+(id==null?"list":id.toString())+"|";}
 private String cursor(String scope,String value){return Base64.getUrlEncoder().withoutPadding().encodeToString((scope+value).getBytes(StandardCharsets.UTF_8));}
 private String decode(String scope,String value){if(value==null)return null;try{if(value.length()>300)throw new IllegalArgumentException();String raw=new String(Base64.getUrlDecoder().decode(value),StandardCharsets.UTF_8);if(!raw.startsWith(scope))throw new IllegalArgumentException();return raw.substring(scope.length());}catch(IllegalArgumentException e){throw new Problem(400,"INVALID_CURSOR");}}
 private Page page(List<Map<String,Object>> rows,int limit,String scope,String field){var items=List.copyOf(rows.subList(0,Math.min(limit,rows.size())));return new Page(items,rows.size()>limit?cursor(scope,items.getLast().get(field).toString()):null);}
 private String personnelSelect(){return "SELECT id,code,display_name AS \"displayName\",array_to_json(duties)::text AS duties,status,management_version AS \"managementVersion\",created_at::text AS \"createdAt\" FROM transport_personnel WHERE college_id=?";}
 private String tripSelect(){return """
  SELECT id,state,bus_id AS "busId",route_id AS "routeId",direction,service_date::text AS "serviceDate",timezone,
  source_schedule_id AS "sourceScheduleId",source_publication_event_id AS "sourcePublicationEventId",source_exception_id AS "sourceExceptionId",
  source_management_version AS "sourceManagementVersion",source_fingerprint AS "sourceFingerprint",policy_version AS "policyVersion",snapshot_version AS "snapshotVersion",
  scheduled_departure::text AS "scheduledDeparture",scheduled_arrival::text AS "scheduledArrival",started_at::text AS "startedAt",ended_at::text AS "endedAt",
  driver_id AS "driverId",conductor_id AS "conductorId",conductor_choice AS "conductorChoice",management_version AS "managementVersion",created_at::text AS "createdAt"
  FROM transport_trips WHERE college_id=?
  """;}
 private List<Map<String,Object>> personnelRows(String sql,Object... args){var rows=jdbc.queryForList(sql,args);for(var row:rows)row.put("duties",json.readValue((String)row.get("duties"),List.class));return rows;}
 public Page list(StaffPrincipal principal,boolean personnel,int count,String after,String status,UUID route,String direction,LocalDate serviceDate,String duty){
  limit(count);if(status!=null)TripOperationInput.choice(status,personnel?new String[]{"ACTIVE","INACTIVE"}:new String[]{"PLANNED","ACTIVE","COMPLETED","CANCELLED","ABORTED"});if(direction!=null)TripOperationInput.choice(direction,"INBOUND","OUTBOUND");if(duty!=null)TripOperationInput.choice(duty,"DRIVER","CONDUCTOR");
  if(personnel&&(route!=null||direction!=null||serviceDate!=null)||!personnel&&duty!=null)throw new Problem(400,"INVALID_FILTER");
  return attempt(principal,ignored->{var a=readActor(principal);String scope=scope(personnel,a.collegeId(),null),raw=decode(scope,after);UUID cursor=raw==null?null:TripOperationInput.uuid(raw);
   String tail=" AND (CAST(? AS uuid) IS NULL OR id>?) AND (CAST(? AS text) IS NULL OR "+(personnel?"status":"state")+"=?)";
   List<Map<String,Object>> rows;
   if(personnel)rows=personnelRows(personnelSelect()+tail+" AND (CAST(? AS text) IS NULL OR ?=ANY(duties)) ORDER BY id LIMIT ?",a.collegeId(),cursor,cursor,status,status,duty,duty,count+1);
   else rows=jdbc.queryForList(tripSelect()+tail+" AND (CAST(? AS uuid) IS NULL OR route_id=?) AND (CAST(? AS text) IS NULL OR direction=?) AND (CAST(? AS date) IS NULL OR service_date=?) ORDER BY id LIMIT ?",a.collegeId(),cursor,cursor,status,status,route,route,direction,direction,serviceDate,serviceDate,count+1);
   return page(rows,count,scope,"id");
  });
 }
 private void exists(boolean personnel,UUID college,UUID id){String table=personnel?"transport_personnel":"transport_trips";if(!Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT FROM "+table+" WHERE college_id=? AND id=?)",Boolean.class,college,id)))throw new Problem(404,"NOT_FOUND");}
 public Map<String,Object> detail(StaffPrincipal principal,boolean personnel,UUID id){return attempt(principal,ignored->{var a=readActor(principal);
  var rows=personnel?personnelRows(personnelSelect()+" AND id=?",a.collegeId(),id):jdbc.queryForList(tripSelect()+" AND id=?",a.collegeId(),id);if(rows.size()!=1)throw new Problem(404,"NOT_FOUND");var out=new LinkedHashMap<>(rows.getFirst());
  if(!personnel){var snapshots=jdbc.queryForMap("SELECT source_snapshot::text AS source,bus_snapshot::text AS bus,crew_snapshot::text AS crew FROM transport_trips WHERE college_id=? AND id=?",a.collegeId(),id);for(String key:List.of("source","bus","crew"))out.put(key+"Snapshot",snapshots.get(key)==null?null:object((String)snapshots.get(key)));
   out.put("stops",jdbc.queryForList("SELECT route_stop_id AS \"routeStopId\",stop_id AS \"stopId\",stop_order AS \"stopOrder\",code_snapshot AS code,name_snapshot AS name,scheduled_time::text AS \"scheduledTime\",scheduled_instant::text AS \"scheduledInstant\" FROM transport_trip_stops WHERE college_id=? AND trip_id=? ORDER BY stop_order LIMIT 100",a.collegeId(),id));
  }return out;
 });}
 public Page events(StaffPrincipal principal,boolean personnel,UUID id,int count,String before){limit(count);return attempt(principal,ignored->{var a=readActor(principal);exists(personnel,a.collegeId(),id);String scope=scope(personnel,a.collegeId(),id),raw=decode(scope,before);Long version=null;if(raw!=null)try{version=Long.valueOf(raw);if(version<0)throw new NumberFormatException();}catch(NumberFormatException e){throw new Problem(400,"INVALID_CURSOR");}
  String table=personnel?"transport_personnel_events":"transport_trip_events",target=personnel?"personnel_id":"trip_id";
  var rows=jdbc.queryForList("SELECT id,action,reason,actor_staff_id AS \"actorId\",decision_at::text AS \"decisionAt\",previous_version AS \"previousVersion\",resulting_version AS \"resultingVersion\",before_snapshot::text AS \"beforeSnapshot\",after_snapshot::text AS \"afterSnapshot\",validation_snapshot::text AS \"validationSnapshot\" FROM "+table+" WHERE college_id=? AND "+target+"=? AND (CAST(? AS bigint) IS NULL OR resulting_version<?) ORDER BY resulting_version DESC LIMIT ?",a.collegeId(),id,version,version,count+1);
  for(var row:rows)for(String k:List.of("beforeSnapshot","afterSnapshot","validationSnapshot"))if(row.get(k)!=null)row.put(k,object((String)row.get(k)));
  return page(rows,count,scope,"resultingVersion");
 });}
 public Page choices(StaffPrincipal principal,String kind,int count,String after){limit(count);TripOperationInput.choice(kind,"buses","routes");return attempt(principal,ignored->{var a=readActor(principal);String scope="1|choices|"+kind+"|"+a.collegeId()+"|",raw=decode(scope,after);UUID cursor=raw==null?null:TripOperationInput.uuid(raw);
  String sql=kind.equals("buses")?"SELECT id,code,display_name AS \"displayName\",fleet_version AS \"managementVersion\" FROM buses WHERE college_id=? AND status='ACTIVE'":"SELECT id,code,name,intended_direction AS direction FROM routes WHERE college_id=? AND status='ACTIVE' AND intended_direction IS NOT NULL";
  return page(jdbc.queryForList(sql+" AND (CAST(? AS uuid) IS NULL OR id>?) ORDER BY id LIMIT ?",a.collegeId(),cursor,cursor,count+1),count,scope,"id");
 });}
}
