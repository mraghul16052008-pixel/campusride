package com.campusride.assignments;
import java.sql.*;import java.util.*;import java.util.concurrent.*;
import org.junit.jupiter.api.*;import org.springframework.beans.factory.annotation.*;import org.springframework.boot.test.context.SpringBootTest;import org.springframework.jdbc.core.JdbcTemplate;import org.springframework.security.crypto.password.PasswordEncoder;
import static org.assertj.core.api.Assertions.*;
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@org.springframework.context.annotation.Import(com.campusride.testing.PostgresTestSupport.class)
class AssignmentLifecycleConcurrencyTest {
 @Autowired @Qualifier("fixtureJdbc") JdbcTemplate jdbc;@Autowired @Qualifier("runtimeJdbc") JdbcTemplate runtime;@Autowired AssignmentLifecycleService lifecycle;@Autowired AssignmentManagementService creation;@Autowired PasswordEncoder passwords;
 AssignmentLifecycleIntegrationTest t;
 @BeforeEach void fixtureTools(){t=new AssignmentLifecycleIntegrationTest();t.jdbc=jdbc;t.runtime=runtime;t.lifecycle=lifecycle;t.creation=creation;t.passwords=passwords;}
 void replaceDefinition(String definition)throws Exception{try(var c=jdbc.getDataSource().getConnection();var q=c.createStatement()){c.setAutoCommit(false);q.execute("GRANT CREATE ON SCHEMA public TO campusride_lifecycle_writer");q.execute("SET LOCAL ROLE campusride_lifecycle_writer");q.execute(definition);q.execute("RESET ROLE");q.execute("REVOKE CREATE ON SCHEMA public FROM campusride_lifecycle_writer");c.commit();}}
 String definition(){return jdbc.queryForObject("select pg_get_functiondef(oid) from pg_proc where proname='change_assignment_lifecycle'",String.class);}
 void setupSchema(){jdbc.execute("create schema lifecycle_test");}
 @Test void postLockCollegeMidnightDecisionIsAuthoritative()throws Exception{
  String original=definition();setupSchema();jdbc.execute("create table lifecycle_test.clock(at_time timestamptz not null)");
  jdbc.execute("create function lifecycle_test.now() returns timestamptz language sql volatile set search_path=pg_catalog,lifecycle_test,pg_temp as 'select at_time from lifecycle_test.clock'");
  jdbc.execute("grant usage on schema lifecycle_test to campusride_lifecycle_writer");jdbc.execute("grant select on lifecycle_test.clock to campusride_lifecycle_writer");jdbc.execute("grant execute on function lifecycle_test.now() to campusride_lifecycle_writer");
  var f=t.fixture();jdbc.update("update colleges set timezone='Asia/Kolkata' where id=?",f.college());UUID id=t.initial(f,true);
  String boundary=jdbc.queryForObject("select (valid_from::timestamp at time zone 'Asia/Kolkata')::text from student_bus_assignments where id=?",String.class,id);
  jdbc.update("insert into lifecycle_test.clock values(?::timestamptz-interval '1 second')",boundary);
  try{replaceDefinition(original.replace("decision:=clock_timestamp()","decision:=lifecycle_test.now()"));
   try(var holder=jdbc.getDataSource().getConnection();var pool=Executors.newSingleThreadExecutor()){
    holder.setAutoCommit(false);try(var q=holder.prepareStatement("select id from buses where id=? for update")){q.setObject(1,f.bus());q.executeQuery().close();}
    var cancel=pool.submit(()->lifecycle.change(f.principal(),id,"CANCEL",UUID.randomUUID(),t.input("CANCEL",0)));t.blocked(t.pid(holder));jdbc.update("update lifecycle_test.clock set at_time=?::timestamptz",boundary);holder.commit();assertThatThrownBy(()->cancel.get(8,TimeUnit.SECONDS)).hasCauseInstanceOf(AssignmentLifecycleService.Problem.class);t.unchanged(id);
   }
   jdbc.update("update lifecycle_test.clock set at_time=?::timestamptz-interval '1 second'",boundary);
   jdbc.execute("create function lifecycle_midnight_gate() returns trigger language plpgsql as $$begin perform pg_advisory_xact_lock(219197);return NEW;end$$");jdbc.execute("create trigger lifecycle_midnight_gate before insert on assignment_lifecycle_events for each row execute function lifecycle_midnight_gate()");
   try(var commitGate=jdbc.getDataSource().getConnection();var pool=Executors.newSingleThreadExecutor()){
    commitGate.setAutoCommit(false);try(var q=commitGate.createStatement()){q.execute("select pg_advisory_xact_lock(219197)");}
    var accepted=pool.submit(()->lifecycle.change(f.principal(),id,"CANCEL",UUID.randomUUID(),t.input("CANCEL",0)));t.blocked(t.pid(commitGate));jdbc.update("update lifecycle_test.clock set at_time=?::timestamptz",boundary);commitGate.commit();accepted.get(8,TimeUnit.SECONDS);
   }finally{jdbc.execute("drop trigger lifecycle_midnight_gate on assignment_lifecycle_events");jdbc.execute("drop function lifecycle_midnight_gate()");}
   assertThat(jdbc.queryForObject("select cancelled_at=(?::timestamptz-interval '1 second') from student_bus_assignments where id=?",Boolean.class,boundary,id)).isTrue();
  }finally{replaceDefinition(original);jdbc.execute("drop schema lifecycle_test cascade");}
 }
 @Test void actualV17DeadlockRollsBackAndSameKeyRetriesWholeTransaction()throws Exception{
  String original=definition();setupSchema();jdbc.execute("create sequence lifecycle_test.attempts");jdbc.execute("grant usage on schema lifecycle_test to campusride_lifecycle_writer");jdbc.execute("grant usage on sequence lifecycle_test.attempts to campusride_lifecycle_writer");
  String patched=original.replace("decision:=clock_timestamp()","decision:=clock_timestamp()").replace("PERFORM pg_advisory_xact_lock(hashtextextended(p_route::text,17));","PERFORM nextval('lifecycle_test.attempts'); PERFORM pg_advisory_xact_lock(219199); PERFORM pg_advisory_xact_lock(hashtextextended(p_route::text,17));");
  var f=t.fixture();UUID id=t.initial(f,true),key=UUID.randomUUID(),extra=UUID.randomUUID();jdbc.update("insert into stops(id,college_id,code,name,status) values(?,?,?,'Fictional extra','ACTIVE')",extra,f.college(),"EXTRA-"+extra);
  try{replaceDefinition(patched);try(var gate=jdbc.getDataSource().getConnection();var stop=jdbc.getDataSource().getConnection();var pool=Executors.newFixedThreadPool(2)){
   gate.setAutoCommit(false);stop.setAutoCommit(false);try(var q=gate.createStatement()){q.execute("select pg_advisory_xact_lock(219199)");}try(var q=stop.createStatement()){q.execute("set local deadlock_timeout='10s'");}
   // Only a privileged test setup can alter deadlock_timeout; grant narrowly to the migrator for this test.
   int stopPid=t.pid(stop);var change=pool.submit(()->lifecycle.change(f.principal(),id,"REPLACE",key,t.replacement(f,f.bus(),true)));int lifePid=t.blocked(t.pid(gate));
   var alter=pool.submit(()->{try(var q=stop.prepareStatement("insert into route_stops(id,college_id,route_id,stop_id,stop_order) values(?,?,?,?,3)")){q.setObject(1,extra);q.setObject(2,f.college());q.setObject(3,f.route());q.setObject(4,extra);q.executeUpdate();stop.commit();return "OK";}catch(SQLException e){stop.rollback();return e.getSQLState();}});
   assertThat(t.blocked(lifePid)).isEqualTo(stopPid);gate.commit();change.get(12,TimeUnit.SECONDS);assertThat(alter.get(12,TimeUnit.SECONDS)).isEqualTo("23514");assertThat(jdbc.queryForObject("select last_value from lifecycle_test.attempts",Long.class)).isEqualTo(2);assertThat(t.count("assignment_lifecycle_events",f.college())).isEqualTo(1);assertThat(t.count("assignment_lifecycle_requests",f.college())).isEqualTo(1);assertThat(t.count("student_bus_assignments",f.college())).isEqualTo(2);
  }}finally{replaceDefinition(original);jdbc.execute("drop schema lifecycle_test cascade");}
 }
 @Test void injectedRetryableExhaustionLeavesNoPartialWrites(){var f=t.fixture();UUID id=t.initial(f,true),key=UUID.randomUUID();jdbc.execute("create sequence lifecycle_retry_attempts");jdbc.execute("grant usage on sequence lifecycle_retry_attempts to campusride_lifecycle_writer");jdbc.execute("create function lifecycle_retry_fault() returns trigger language plpgsql as $$begin perform nextval('public.lifecycle_retry_attempts');raise exception 'injected test fault' using errcode='40P01';end$$");jdbc.execute("create trigger lifecycle_retry_fault before insert on assignment_lifecycle_events for each row execute function lifecycle_retry_fault()");try{assertThatThrownBy(()->lifecycle.change(f.principal(),id,"REPLACE",key,t.replacement(f,f.bus(),true))).hasMessage("RETRYABLE_CONFLICT");assertThat(jdbc.queryForObject("select last_value from lifecycle_retry_attempts",Long.class)).isEqualTo(3);t.unchanged(id);assertThat(t.count("student_bus_assignments",f.college())).isEqualTo(1);assertThat(t.count("assignment_lifecycle_requests",f.college())).isZero();}finally{jdbc.execute("drop trigger lifecycle_retry_fault on assignment_lifecycle_events");jdbc.execute("drop function lifecycle_retry_fault()");jdbc.execute("drop sequence lifecycle_retry_attempts");}}
 @Test void replacementRacesSerializeWithRevocationMaintenanceAndCollegeSuspension()throws Exception{
  for(String type:List.of("profile","staff","grant","college","maintenance"))for(boolean writerFirst:new boolean[]{false,true}){
   var f=t.fixture();UUID id=t.initial(f,true);var b=t.base();String sql=switch(type){case "profile"->"update student_profiles set eligibility='REVOKED' where id=?";case "staff"->"update staff_accounts set status='SUSPENDED' where id=?";case "grant"->"update staff_role_grants set revoked_at=now() where id=?";case "college"->"update colleges set status='SUSPENDED' where id=?";default->"update buses set status='MAINTENANCE' where id=?";};UUID affected=switch(type){case "profile"->f.profile();case "staff"->f.staff();case "grant"->f.grant();case "college"->f.college();default->f.bus();};
   try(var gate=jdbc.getDataSource().getConnection();var revoker=jdbc.getDataSource().getConnection();var pool=Executors.newFixedThreadPool(2)){
    gate.setAutoCommit(false);revoker.setAutoCommit(false);int revokePid=t.pid(revoker);
    if(!writerFirst){try(var q=revoker.prepareStatement(sql)){q.setObject(1,affected);q.executeUpdate();}var result=pool.submit(()->lifecycle.change(f.principal(),id,"REPLACE",UUID.randomUUID(),t.replacement(f,f.bus(),true)));t.blocked(t.pid(revoker));revoker.commit();assertThatThrownBy(()->result.get(8,TimeUnit.SECONDS)).hasCauseInstanceOf(AssignmentLifecycleService.Problem.class);t.unchanged(id);}
    else {String hold=type.equals("maintenance")?"select id from routes where id=? for update":"select id from buses where id=? for update";try(var q=gate.prepareStatement(hold)){q.setObject(1,type.equals("maintenance")?f.route():f.bus());q.executeQuery().close();}var change=pool.submit(()->lifecycle.change(f.principal(),id,"REPLACE",UUID.randomUUID(),t.replacement(f,f.bus(),true)));int life=t.blocked(t.pid(gate));var revoke=pool.submit(()->{try(var q=revoker.prepareStatement(sql)){q.setObject(1,affected);q.executeUpdate();}revoker.commit();return true;});assertThat(t.blocked(life)).isEqualTo(revokePid);gate.commit();change.get(8,TimeUnit.SECONDS);assertThat(revoke.get(8,TimeUnit.SECONDS)).isTrue();assertThat(t.count("assignment_lifecycle_events",f.college())).isEqualTo(1);}
   }
  }
 }
}
