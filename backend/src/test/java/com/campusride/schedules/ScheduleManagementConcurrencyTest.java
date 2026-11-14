package com.campusride.schedules;

import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.*;
import org.springframework.transaction.support.TransactionTemplate;
import com.campusride.assignments.*;
import com.campusride.students.StudentScheduleService;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@org.springframework.context.annotation.Import(com.campusride.testing.PostgresTestSupport.class)
class ScheduleManagementConcurrencyTest {
 @Autowired @Qualifier("fixtureJdbc") JdbcTemplate jdbc;
 @Autowired ScheduleManagementService service;@Autowired PasswordEncoder passwords;
 @Autowired StudentScheduleService student;@Autowired AssignmentManagementService assignments;@Autowired AssignmentLifecycleService lifecycle;
 @Autowired PlatformTransactionManager manager;
 ScheduleManagementIntegrationTest t;
 @BeforeEach void helpers(){t=new ScheduleManagementIntegrationTest();t.jdbc=jdbc;t.service=service;t.passwords=passwords;}
 int pid(Connection c)throws Exception{try(var q=c.createStatement();var r=q.executeQuery("select pg_backend_pid()")){r.next();return r.getInt(1);}}
 int blocked(int p){long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(6);while(System.nanoTime()<end){var ids=jdbc.queryForList("select pid from pg_stat_activity where datname=current_database() and ?=ANY(pg_blocking_pids(pid))",Integer.class,p);if(!ids.isEmpty())return ids.getFirst();Thread.onSpinWait();}throw new AssertionError("Expected PostgreSQL lock wait was not observed");}
 void lock(Connection c,String table,UUID id)throws Exception{try(var q=c.prepareStatement("select id from "+table+" where id=? for update")){q.setObject(1,id);q.executeQuery().close();}}
 @Test void competingPublicationsAndIdenticalConflictingRetries()throws Exception{
  for(String mode:List.of("competing","identical","changed")){
   var f=t.fixture();UUID a=t.create(f),b=mode.equals("competing")?t.create(f):a,key=UUID.randomUUID();
   try(var gate=jdbc.getDataSource().getConnection();var pool=Executors.newFixedThreadPool(2)){
    gate.setAutoCommit(false);int gatePid=pid(gate);lock(gate,"colleges",f.college());
    var first=pool.submit(()->service.change(f.principal(),a,"PUBLISH",key,t.publication(0)));blocked(gatePid);
    var body=new HashMap<>(t.publication(0));if(mode.equals("changed"))body.put("reason","Different fictional reason");
    var second=pool.submit(()->service.change(f.principal(),b,"PUBLISH",mode.equals("competing")?UUID.randomUUID():key,body));
    gate.commit();first.get(8,TimeUnit.SECONDS);
    if(mode.equals("identical"))assertThat(second.get(8,TimeUnit.SECONDS).get("replay")).isEqualTo(true);
    else assertThatThrownBy(()->second.get(8,TimeUnit.SECONDS)).hasCauseInstanceOf(ScheduleManagementService.Problem.class);
    assertThat(jdbc.queryForObject("select count(*) from transport_schedules where college_id=? and status='PUBLISHED'",Long.class,f.college())).isEqualTo(1);
    assertThat(jdbc.queryForObject("select count(*) from schedule_management_events where college_id=? and action='PUBLISH'",Long.class,f.college())).isEqualTo(1);
   }
  }
 }
 @Test void draftUpdateBeforePublicationMakesOlderConfirmationStale()throws Exception{
  var f=t.fixture();UUID id=t.create(f);
  try(var gate=jdbc.getDataSource().getConnection();var pool=Executors.newFixedThreadPool(2)){
   gate.setAutoCommit(false);int p=pid(gate);lock(gate,"routes",f.route());
   var update=pool.submit(()->service.change(f.principal(),id,"UPDATE",UUID.randomUUID(),t.update(f,0)));int writer=blocked(p);
   var publish=pool.submit(()->service.change(f.principal(),id,"PUBLISH",UUID.randomUUID(),t.publication(0)));blocked(writer);gate.commit();
   update.get(8,TimeUnit.SECONDS);assertThatThrownBy(()->publish.get(8,TimeUnit.SECONDS)).hasCauseInstanceOf(ScheduleManagementService.Problem.class);
   assertThat(service.detail(f.principal(),id).get("status")).isEqualTo("DRAFT");assertThat(service.detail(f.principal(),id).get("managementVersion")).isEqualTo(1L);
  }
 }
 @Test void authorizationAndRouteStopRacesSerializeInBothOrders()throws Exception{
  for(String kind:List.of("college","staff","grant","route","stop"))for(boolean writerFirst:new boolean[]{false,true}){
   var f=t.fixture();UUID id=t.create(f);
   UUID affected=switch(kind){case "college"->f.college();case "staff"->f.staff();case "grant"->f.grant();case "route"->f.route();default->jdbc.queryForObject("select stop_id from route_stops where id=?",UUID.class,f.alight());};
   String sql=switch(kind){case "college"->"update colleges set status='SUSPENDED' where id=?";case "staff"->"update staff_accounts set status='SUSPENDED' where id=?";case "grant"->"update staff_role_grants set revoked_at=now() where id=?";case "route"->"update routes set status='INACTIVE' where id=?";default->"update stops set status='INACTIVE' where id=?";};
   try(var gate=jdbc.getDataSource().getConnection();var revoker=jdbc.getDataSource().getConnection();var pool=Executors.newFixedThreadPool(2)){
    gate.setAutoCommit(false);revoker.setAutoCommit(false);int rp=pid(revoker),gp=pid(gate);
    if(!writerFirst){try(var q=revoker.prepareStatement(sql)){q.setObject(1,affected);q.executeUpdate();}var run=pool.submit(()->service.change(f.principal(),id,"PUBLISH",UUID.randomUUID(),t.publication(0)));blocked(rp);revoker.commit();assertThatThrownBy(()->run.get(8,TimeUnit.SECONDS)).hasCauseInstanceOf(ScheduleManagementService.Problem.class);assertThat(jdbc.queryForObject("select status from transport_schedules where id=?",String.class,id)).isEqualTo("DRAFT");}
    else{
     // Hold the schedule after authorization, route and stop locks have been acquired.
     lock(gate,"transport_schedules",id);var run=pool.submit(()->service.change(f.principal(),id,"PUBLISH",UUID.randomUUID(),t.publication(0)));int sp=blocked(gp);
     var change=pool.submit(()->{try(var q=revoker.prepareStatement(sql)){q.setObject(1,affected);q.executeUpdate();}revoker.commit();return true;});assertThat(blocked(sp)).isEqualTo(rp);gate.commit();run.get(8,TimeUnit.SECONDS);assertThat(change.get(8,TimeUnit.SECONDS)).isTrue();assertThat(jdbc.queryForObject("select status from transport_schedules where id=?",String.class,id)).isEqualTo("PUBLISHED");
    }
   }
  }
 }
 @Test void studentSnapshotDoesNotMixPublicationOrAssignmentReplacement()throws Exception{
  var f=t.fixture();UUID old=assignments.create(f.principal(),UUID.randomUUID(),new AssignmentManagementService.Input(f.profile(),"INBOUND",f.bus(),f.route(),f.board(),f.alight(),t.today(),null)).assignmentId();UUID id=t.create(f);
  var read=new TransactionTemplate(manager);read.setReadOnly(true);read.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
  try(var pool=Executors.newSingleThreadExecutor()){
   read.executeWithoutResult(tx->{assertThat(student.schedules(f.user()).inbound().state()).isEqualTo("NO_SCHEDULE");try{pool.submit(()->service.change(f.principal(),id,"PUBLISH",UUID.randomUUID(),t.publication(0))).get(8,TimeUnit.SECONDS);}catch(Exception e){throw new RuntimeException(e);}assertThat(student.schedules(f.user()).inbound().state()).isEqualTo("NO_SCHEDULE");});
   assertThat(student.schedules(f.user()).inbound().state()).isEqualTo("PLANNED");
   read.executeWithoutResult(tx->{var before=student.schedules(f.user());try{pool.submit(()->lifecycle.change(f.principal(),old,"REPLACE",UUID.randomUUID(),new AssignmentLifecycleService.Input(0,"Fictional future replacement",true,null,f.bus(),f.route(),f.board(),f.alight(),t.today().plusDays(2),null))).get(8,TimeUnit.SECONDS);}catch(Exception e){throw new RuntimeException(e);}assertThat(student.schedules(f.user())).isEqualTo(before);});
   assertThat(student.schedules(f.user()).inbound().assignment().validThrough()).isEqualTo(t.today().plusDays(1));
  }
 }
 @Test void publicationAndAssignmentReplacementSerializeWithoutChangingEachOther()throws Exception{
  for(boolean publicationFirst:new boolean[]{true,false}){
   var f=t.fixture();UUID old=assignments.create(f.principal(),UUID.randomUUID(),new AssignmentManagementService.Input(f.profile(),"INBOUND",f.bus(),f.route(),f.board(),f.alight(),t.today(),null)).assignmentId(),schedule=t.create(f);
   var replacement=new AssignmentLifecycleService.Input(0,"Fictional concurrent replacement",true,null,f.bus(),f.route(),f.board(),f.alight(),t.today().plusDays(2),null);
   try(var gate=jdbc.getDataSource().getConnection();var pool=Executors.newFixedThreadPool(2)){
    gate.setAutoCommit(false);int gp=pid(gate);
    if(publicationFirst){lock(gate,"transport_schedules",schedule);var publish=pool.submit(()->service.change(f.principal(),schedule,"PUBLISH",UUID.randomUUID(),t.publication(0)));int pp=blocked(gp);var replace=pool.submit(()->lifecycle.change(f.principal(),old,"REPLACE",UUID.randomUUID(),replacement));blocked(pp);gate.commit();publish.get(8,TimeUnit.SECONDS);replace.get(8,TimeUnit.SECONDS);}
    else{lock(gate,"buses",f.bus());var replace=pool.submit(()->lifecycle.change(f.principal(),old,"REPLACE",UUID.randomUUID(),replacement));int rp=blocked(gp);var publish=pool.submit(()->service.change(f.principal(),schedule,"PUBLISH",UUID.randomUUID(),t.publication(0)));blocked(rp);gate.commit();replace.get(8,TimeUnit.SECONDS);publish.get(8,TimeUnit.SECONDS);}
   }
   assertThat(student.schedules(f.user()).inbound().state()).isEqualTo("PLANNED");
   assertThat(student.schedules(f.user()).inbound().assignment().validThrough()).isEqualTo(t.today().plusDays(1));
   assertThat(jdbc.queryForObject("select count(*) from student_bus_assignments where college_id=?",Long.class,f.college())).isEqualTo(2);
   assertThat(jdbc.queryForObject("select count(*) from transport_notices where college_id=?",Long.class,f.college())).isZero();
  }
 }
 String definition(){return jdbc.queryForObject("select pg_get_functiondef(oid) from pg_proc where proname='manage_planned_schedule'",String.class);}
 void definition(String sql)throws Exception{try(var c=jdbc.getDataSource().getConnection();var q=c.createStatement()){c.setAutoCommit(false);q.execute("grant create on schema public to campusride_schedule_writer");q.execute("set local role campusride_schedule_writer");q.execute(sql);q.execute("reset role");q.execute("revoke create on schema public from campusride_schedule_writer");c.commit();}}
 @Test void authoritativePostLockMidnightAndAcceptedBeforeMidnightCommit()throws Exception{
  var f=t.fixture();UUID id=t.create(f);String original=definition();jdbc.execute("create schema schedule_test");jdbc.execute("create table schedule_test.clock(at_time timestamptz)");jdbc.execute("create function schedule_test.now() returns timestamptz language sql volatile as 'select at_time from schedule_test.clock'");jdbc.execute("grant usage on schema schedule_test to campusride_schedule_writer");jdbc.execute("grant select on schedule_test.clock to campusride_schedule_writer");jdbc.execute("grant execute on function schedule_test.now() to campusride_schedule_writer");jdbc.update("insert into schedule_test.clock values((?::date+time '23:59:59') AT TIME ZONE 'UTC')",t.today());
  try{definition(original.replace("decision:=clock_timestamp()","decision:=schedule_test.now()"));
   try(var gate=jdbc.getDataSource().getConnection();var pool=Executors.newSingleThreadExecutor()){gate.setAutoCommit(false);int p=pid(gate);lock(gate,"transport_schedules",id);var run=pool.submit(()->service.change(f.principal(),id,"PUBLISH",UUID.randomUUID(),t.publication(0)));blocked(p);jdbc.update("update schedule_test.clock set at_time=(?::date+interval '1 day') AT TIME ZONE 'UTC'",t.today());gate.commit();assertThatThrownBy(()->run.get(8,TimeUnit.SECONDS)).hasCauseInstanceOf(ScheduleManagementService.Problem.class);}
   jdbc.update("update schedule_test.clock set at_time=(?::date+time '23:59:59') AT TIME ZONE 'UTC'",t.today());jdbc.execute("create function schedule_midnight_gate() returns trigger language plpgsql as $$begin perform pg_advisory_xact_lock(220001);return NEW;end$$");jdbc.execute("create trigger schedule_midnight_gate before insert on schedule_management_events for each row execute function schedule_midnight_gate()");
   try(var gate=jdbc.getDataSource().getConnection();var pool=Executors.newSingleThreadExecutor()){gate.setAutoCommit(false);int p=pid(gate);try(var q=gate.createStatement()){q.execute("select pg_advisory_xact_lock(220001)");}var run=pool.submit(()->service.change(f.principal(),id,"PUBLISH",UUID.randomUUID(),t.publication(0)));blocked(p);jdbc.update("update schedule_test.clock set at_time=(?::date+interval '1 day') AT TIME ZONE 'UTC'",t.today());gate.commit();run.get(8,TimeUnit.SECONDS);}
   finally{jdbc.execute("drop trigger schedule_midnight_gate on schedule_management_events");jdbc.execute("drop function schedule_midnight_gate()");}
   assertThat(jdbc.queryForObject("select decision_at=((?::date+time '23:59:59') AT TIME ZONE 'UTC') from schedule_management_events where schedule_id=? and action='PUBLISH'",Boolean.class,t.today(),id)).isTrue();
  }finally{definition(original);jdbc.execute("drop schema schedule_test cascade");}
 }
 @Test void injectedRetryExhaustionRollsBackEveryAttempt(){var f=t.fixture();UUID id=t.create(f);jdbc.execute("create sequence schedule_retry_attempts");jdbc.execute("grant usage on sequence schedule_retry_attempts to campusride_schedule_writer");jdbc.execute("create function schedule_retry_fault() returns trigger language plpgsql as $$begin perform nextval('public.schedule_retry_attempts');raise exception 'injected test failure' using errcode='40001';end$$");jdbc.execute("create trigger schedule_retry_fault before insert on schedule_management_events for each row execute function schedule_retry_fault()");try{assertThatThrownBy(()->service.change(f.principal(),id,"PUBLISH",UUID.randomUUID(),t.publication(0))).hasMessage("RETRYABLE_CONFLICT");assertThat(jdbc.queryForObject("select last_value from schedule_retry_attempts",Long.class)).isEqualTo(3);assertThat(jdbc.queryForObject("select status from transport_schedules where id=?",String.class,id)).isEqualTo("DRAFT");assertThat(service.events(f.principal(),id,null).items()).hasSize(1);}finally{jdbc.execute("drop trigger schedule_retry_fault on schedule_management_events");jdbc.execute("drop function schedule_retry_fault()");jdbc.execute("drop sequence schedule_retry_attempts");}}
}
