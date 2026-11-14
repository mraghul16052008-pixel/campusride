package com.campusride.assignments;

import com.campusride.staff.StaffIdentityStore;
import com.campusride.staff.StaffPrincipal;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.*;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.json.JsonMapper;

/** Each retry starts a complete new transaction; shared DB credentials do not attest human identity. */
@Service
public class AssignmentLifecycleService {
 private final JdbcTemplate jdbc; private final StaffIdentityStore staff; private final TransactionTemplate transaction;
 private final JsonMapper json=JsonMapper.builder().build();
 public AssignmentLifecycleService(JdbcTemplate jdbc,StaffIdentityStore staff,PlatformTransactionManager manager){
  this.jdbc=jdbc;this.staff=staff;this.transaction=new TransactionTemplate(manager);
  transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
  transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);transaction.setTimeout(8);
 }
 public record Input(long expectedVersion,String reason,boolean confirmed,LocalDate lastValidDate,UUID busId,UUID routeId,UUID boardingRouteStopId,UUID alightingRouteStopId,LocalDate validFrom,LocalDate validThrough){}
 public static class Problem extends RuntimeException {
  public final int status;public final String code;
  public Problem(int status,String code){super(code);this.status=status;this.code=code;}
 }
 private StaffIdentityStore.Account actor(StaffPrincipal p){return staff.byId(p.staffId()).filter(a->a.sessionVersion()==p.sessionVersion()).orElseThrow(()->new Problem(401,"UNAUTHENTICATED"));}
 public Map<String,Object> change(StaffPrincipal principal,UUID assignment,String action,UUID key,Input input){
  if(key==null||input==null||input.expectedVersion()<0||!input.confirmed()||input.reason()==null||input.reason().strip().length()<3||input.reason().length()>500||input.reason().codePoints().anyMatch(Character::isISOControl))throw new Problem(400,"INVALID_LIFECYCLE_INPUT");
  for(int attempt=0;attempt<3;attempt++){
   try{return transaction.execute(status->{
    var a=actor(principal);
    jdbc.execute("SET LOCAL lock_timeout='2s'");jdbc.execute("SET LOCAL statement_timeout='6s'");
    String result=jdbc.queryForObject("SELECT public.change_assignment_lifecycle(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)::text",String.class,
     a.collegeId(),a.id(),principal.sessionVersion(),assignment,action,input.expectedVersion(),key,input.reason().strip(),input.lastValidDate(),input.busId(),input.routeId(),input.boardingRouteStopId(),input.alightingRouteStopId(),input.validFrom(),input.validThrough(),input.confirmed());
    @SuppressWarnings("unchecked") Map<String,Object> value=json.readValue(result,Map.class);return value;
   });}catch(DataAccessException e){
    String state=sqlState(e);
    if(("40P01".equals(state)||"40001".equals(state))&&attempt<2){
     try{Thread.sleep(java.util.concurrent.ThreadLocalRandom.current().nextLong(15,50));}catch(InterruptedException interrupted){Thread.currentThread().interrupt();throw new Problem(409,"RETRYABLE_CONFLICT");}continue;
    }
    throw map(e);
   }
  }
  throw new Problem(409,"RETRYABLE_CONFLICT");
 }
 public record EventPage(List<Map<String,Object>> items, Long nextVersion){}
 public List<Map<String,Object>> events(StaffPrincipal p,UUID id){return history(p,id,null).items();}
 public EventPage history(StaffPrincipal p,UUID id,Long before){
  if(before!=null&&before<1)throw new Problem(400,"INVALID_CURSOR");
  var a=actor(p);if(!Boolean.TRUE.equals(jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM student_bus_assignments WHERE college_id=? AND id=?)",Boolean.class,a.collegeId(),id)))throw new Problem(404,"NOT_FOUND");
  // Lifecycle history is small but bounded; no transport records from other students are joined.
  var rows=jdbc.queryForList("""
   SELECT e.id,e.action,e.reason,e.decision_at AS "decisionAt",s.display_name AS "actorName",e.previous_version AS "previousVersion",e.resulting_version AS "resultingVersion",
    e.successor_id AS "successorId",e.before_snapshot->>'valid_through' AS "previousValidThrough",e.after_snapshot->>'valid_through' AS "validThrough",
    e.before_snapshot->>'valid_from' AS "originalValidFrom",e.after_snapshot->>'cancelled_at' AS "cancelledAt"
   FROM assignment_lifecycle_events e JOIN staff_accounts s ON (s.college_id,s.id)=(e.college_id,e.actor_staff_id)
   WHERE e.college_id=? AND e.assignment_id=? AND (CAST(? AS bigint) IS NULL OR e.resulting_version<CAST(? AS bigint)) ORDER BY e.resulting_version DESC LIMIT 26
   """,a.collegeId(),id,before,before);
  var items=List.copyOf(rows.subList(0,Math.min(25,rows.size())));
  return new EventPage(items,rows.size()>25?((Number)items.getLast().get("resultingVersion")).longValue():null);
 }
 static String sqlState(Throwable e){while(e!=null){if(e instanceof SQLException s)return s.getSQLState();e=e.getCause();}return "";}
 static Problem map(DataAccessException e){
  String state=sqlState(e);
  return switch(state){
   case "P1901"->new Problem(401,"UNAUTHENTICATED");case "P1902"->new Problem(404,"NOT_FOUND");
   case "P1903"->new Problem(409,"STALE_ASSIGNMENT");case "P1904"->new Problem(400,"INVALID_LIFECYCLE_INPUT");
   case "P1905"->new Problem(409,"STUDENT_INELIGIBLE");case "P1906"->new Problem(409,"IDEMPOTENCY_KEY_REUSED");
   case "P1907"->new Problem(409,"LIFECYCLE_CONFLICT");case "23P01"->new Problem(409,"ASSIGNMENT_OVERLAP");
   case "40P01","40001","55P03","57014"->new Problem(409,"RETRYABLE_CONFLICT");
   case "23514","23503","23505"->new Problem(409,"ASSIGNMENT_CONFLICT");default->new Problem(503,"UNAVAILABLE");
  };
 }
}
