package com.campusride.trips;

import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.junit.jupiter.api.*;
import static org.assertj.core.api.Assertions.*;
import static com.campusride.trips.TripTestFixture.*;

/** Real PostgreSQL sessions; private fixture clock is installed/restored only in this test database. */
class TripFoundationIntegrationTest {
 static String originalClock;
 static Connection fixture()throws Exception{return TripFlywayVerificationTest.migration(TripFlywayVerificationTest.url());}
 @BeforeAll static void installClock()throws Exception{
  TripFlywayVerificationTest.flyway(TripFlywayVerificationTest.url(),"22").migrate();
  try(var c=fixture()){
   originalClock=scalar(c,"SELECT pg_get_functiondef('public.trip_decision_time()'::regprocedure)");
   sql(c,"CREATE SCHEMA trip_test; CREATE TABLE trip_test.clock(at_time timestamptz); INSERT INTO trip_test.clock VALUES(clock_timestamp()); GRANT USAGE ON SCHEMA trip_test TO campusride_trip_writer; GRANT SELECT ON trip_test.clock TO campusride_trip_writer");
   sql(c,"CREATE OR REPLACE FUNCTION public.trip_decision_time() RETURNS timestamptz LANGUAGE sql VOLATILE SET search_path=pg_catalog AS 'SELECT at_time FROM trip_test.clock'");
  }
 }
 @AfterAll static void restoreClock()throws Exception{if(originalClock!=null)try(var c=fixture()){sql(c,originalClock);sql(c,"DROP SCHEMA trip_test CASCADE");}}
 @BeforeEach void clock()throws Exception{setClock(LocalDate.now(ZoneOffset.UTC)+"T08:00:00Z");}
 static void setClock(String instant)throws Exception{try(var c=fixture()){sql(c,"UPDATE trip_test.clock SET at_time="+q(instant)+"::timestamptz");}}
 static void rejects(String state,Throwing work)throws Exception{try{work.run();fail("Expected SQLSTATE "+state);}catch(SQLException e){assertThat(e.getSQLState()).isEqualTo(state);}}
 interface Throwing{void run()throws Exception;}
 static void ordered(String label,Connection first,String win,Connection second,String lose,String expected)throws Exception{
  first.setAutoCommit(false);sql(first,win);int p1=Integer.parseInt(scalar(first,"SELECT pg_backend_pid()")),p2=Integer.parseInt(scalar(second,"SELECT pg_backend_pid()"));
  try(var pool=Executors.newSingleThreadExecutor()){
   var task=pool.submit(()->{try{sql(second,lose);return "OK";}catch(SQLException e){return e.getSQLState();}});boolean blocked=false;
   for(int i=0;i<250;i++){try(var observer=fixture()){if(scalar(observer,"SELECT "+p1+"=ANY(pg_blocking_pids("+p2+"))").equals("t")){blocked=true;break;}}if(task.isDone())break;Thread.sleep(10);}
   first.commit();String result=task.get(15,TimeUnit.SECONDS);System.out.println("TRIP_RACE "+label+" winner="+p1+" waiter="+p2+" blocked="+blocked+" SQLSTATE="+result);
   assertThat(blocked).as(label).isTrue();assertThat(result).isEqualTo(expected);
  }finally{first.rollback();first.setAutoCommit(true);}
 }
 static String count(String table,String cid)throws Exception{try(var c=fixture()){return scalar(c,"SELECT count(*) FROM "+table+" WHERE college_id="+q(cid));}}
 @Test void canonicalBytesMatchJavaIncludingEscapesUnicodeAndNulls()throws Exception{
  try(var c=fixture()){
   String input="{\"z\":null,\"a\":[\"தமிழ்\\n\\\"\",1,true],\"b\":{\"y\":2,\"x\":\"é\"}}";
   String expected="{\"a\":[\"தமிழ்\\n\\\"\",1,true],\"b\":{\"x\":\"é\",\"y\":2},\"z\":null}";
   assertThat(scalar(c,"SELECT public.trip_canonical("+q(input)+"::jsonb)")).isEqualTo(expected);
   assertThat(JSON.writeValueAsString(JSON.readTree(expected))).isEqualTo(expected);
   String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(expected.getBytes(StandardCharsets.UTF_8)));
   assertThat(scalar(c,"SELECT public.trip_fingerprint("+q(input)+"::jsonb)")).isEqualTo(hash);
  }
 }
 @Test void personnelAuditVersionDutyAndIdentityRules()throws Exception{
  var f=new TripTestFixture();assertThat(count("transport_personnel_events",f.cid)).isEqualTo("2");
  String body=JSON.writeValueAsString(Map.of("expectedVersion",0,"displayName","Corrected fictional name","duties",List.of("DRIVER","CONDUCTOR"),"status","INACTIVE","reason","Fictional duty review","confirmed",true));
  try(var c=f.runtime()){
   String k=id();String cmd="SELECT public.manage_transport_personnel("+q(f.cid)+","+q(f.actor)+","+f.sv()+","+q(f.driver)+",'UPDATE',"+q(k)+","+q(body)+"::jsonb)";sql(c,cmd);rejects("P2303",()->sql(c,cmd.replace(k,id())));
   rejects("42501",()->sql(c,"UPDATE transport_personnel SET status='ACTIVE'"));rejects("42501",()->sql(c,"DELETE FROM transport_personnel_events"));
  }
  try(var c=f.fixture()){rejects("23514",()->sql(c,"DELETE FROM transport_personnel_events WHERE college_id="+q(f.cid)));}
 }
 @Test void migrationPrivilegesAndOwnershipAreRestricted()throws Exception{
  try(var c=fixture()){
   assertThat(scalar(c,"SELECT has_schema_privilege('campusride_trip_writer','public','CREATE')")).isEqualTo("f");
   assertThat(scalar(c,"SELECT pg_has_role('campusride_runtime','campusride_trip_writer','MEMBER')")).isEqualTo("f");
   assertThat(scalar(c,"SELECT count(*) FROM pg_class t WHERE t.relnamespace='public'::regnamespace AND t.relname LIKE 'transport_trip%' AND (has_any_column_privilege('campusride_runtime',t.oid,'INSERT') OR has_any_column_privilege('campusride_runtime',t.oid,'UPDATE') OR has_table_privilege('campusride_runtime',t.oid,'DELETE') OR has_table_privilege('campusride_runtime',t.oid,'TRUNCATE'))")).isEqualTo("0");
   assertThat(scalar(c,"SELECT count(*) FROM pg_proc WHERE proowner='campusride_trip_writer'::regrole")).isEqualTo("3");
  }
 }
 @Test void creationSnapshotAndNoConductorAreExplicit()throws Exception{
  var f=new TripTestFixture();String t=f.create(0);rejects("P2305",()->f.command(t,"START",f.startBody(0)));f.crew(t,f.driver,null);f.command(t,"START",f.startBody(1));
  try(var c=f.fixture()){
   assertThat(scalar(c,"SELECT count(*) FROM transport_trip_stops WHERE trip_id="+q(t))).isEqualTo("2");
   assertThat(scalar(c,"SELECT source_snapshot->'material'->>'scheduleId' FROM transport_trips WHERE id="+q(t))).isEqualTo(f.schedule);
   assertThat(scalar(c,"SELECT conductor_choice FROM transport_trips WHERE id="+q(t))).isEqualTo("NO_CONDUCTOR");
  }
 }
 @Test void overlappingBusReservationsRollbackWholeCreation()throws Exception{
  var f=new TripTestFixture();String first=f.commandSql(null,"CREATE",id(),f.createBody(0)),second=f.commandSql(null,"CREATE",id(),f.createBody(0));
  try(var a=f.runtime();var b=f.runtime()){ordered("bus_overlap",a,first,b,second,"23P01");}
  assertThat(count("transport_trips",f.cid)).isEqualTo("1");assertThat(count("transport_trip_events",f.cid)).isEqualTo("1");assertThat(count("transport_trip_requests",f.cid)).isEqualTo("1");
 }
 @Test void independentBusesMayShareRoute()throws Exception{var f=new TripTestFixture();f.create(0);f.create(1);assertThat(count("transport_trips",f.cid)).isEqualTo("2");}
 @Test void driverAndOptionalConductorReservationsConflictAcrossTrips()throws Exception{
  for(boolean driverConflict:new boolean[]{true,false}){
   var f=new TripTestFixture();String a=f.create(0),b=f.create(1),other=f.register("DRIVER");
   try(var x=f.runtime();var y=f.runtime()){
    ordered(driverConflict?"driver_overlap":"conductor_overlap",x,f.commandSql(a,"CREW",id(),f.crewBody(0,f.driver,f.conductor)),y,f.commandSql(b,"CREW",id(),f.crewBody(0,driverConflict?f.driver:other,f.conductor)),"23P01");
   }
  }
 }
 @Test void sameKeyReplaysAndChangedPayloadConflicts()throws Exception{
  for(boolean changed:new boolean[]{false,true}){
   var f=new TripTestFixture();String k=id();var body=f.createBody(0);var other=new LinkedHashMap<>(body);if(changed)other.put("busId",f.buses.get(1));
   try(var a=f.runtime();var b=f.runtime()){ordered(changed?"key_reuse":"same_key",a,f.commandSql(null,"CREATE",k,body),b,f.commandSql(null,"CREATE",k,other),changed?"P2306":"OK");}
   assertThat(count("transport_trip_events",f.cid)).isEqualTo("1");
  }
 }
 @Test void startVersusCancellationInBothOrders()throws Exception{
  for(boolean startFirst:new boolean[]{true,false}){
   var f=new TripTestFixture();String t=f.create(0);f.crew(t,f.driver,null);String start=f.commandSql(t,"START",id(),f.startBody(1)),cancel=f.commandSql(t,"CANCEL",id(),f.review(1));
   try(var a=f.runtime();var b=f.runtime()){ordered("start_cancel_"+startFirst,a,startFirst?start:cancel,b,startFirst?cancel:start,"P2303");}
  }
 }
 @Test void maintenanceRouteStopPersonnelAndAccessChangesSerializeBothWays()throws Exception{
  for(String kind:List.of("bus","route","stop","personnel","staff","grant","college"))for(boolean changeFirst:new boolean[]{true,false}){
   var f=new TripTestFixture();String t=f.create(0);f.crew(t,f.driver,null);String update=switch(kind){
    case "bus"->"UPDATE buses SET status='MAINTENANCE' WHERE id="+q(f.buses.getFirst());case "route"->"UPDATE routes SET status='INACTIVE' WHERE id="+q(f.route);case "stop"->"UPDATE stops SET status='INACTIVE' WHERE id="+q(f.first);
    case "staff"->"UPDATE staff_accounts SET status='SUSPENDED' WHERE id="+q(f.actor);case "grant"->"UPDATE staff_role_grants SET revoked_at=clock_timestamp() WHERE id="+q(f.grant);case "college"->"UPDATE colleges SET status='SUSPENDED' WHERE id="+q(f.cid);
    default->"SELECT public.manage_transport_personnel("+q(f.cid)+","+q(f.actor)+","+f.sv()+","+q(f.driver)+",'UPDATE',"+q(id())+",'{\"expectedVersion\":0,\"displayName\":\"Fictional personnel\",\"duties\":[\"DRIVER\"],\"status\":\"INACTIVE\",\"reason\":\"Fictional deactivation\",\"confirmed\":true}'::jsonb)";
   };String start=f.commandSql(t,"START",id(),f.startBody(1));
   try(var a=f.runtime();var b=f.fixture()){
    // Personnel changes exercise the actual controlled writer, rather than bypassing its guard.
    if(kind.equals("personnel")){try(var p=f.runtime()){if(changeFirst)ordered(kind+"_first",p,update,a,start,"P2305");else ordered("start_before_"+kind,a,start,p,update,"OK");}}
    else if(changeFirst)ordered(kind+"_first",b,update,a,start,List.of("staff","grant","college").contains(kind)?"P2301":"P2305");
    else ordered("start_before_"+kind,a,start,b,update,"OK");
   }
  }
 }
 @Test void terminalRecordingSurvivesUnavailableResourcesAndRejectsReopening()throws Exception{
  var f=new TripTestFixture();String t=f.create(0);f.crew(t,f.driver,null);f.command(t,"START",f.startBody(1));
  try(var c=f.fixture()){sql(c,"UPDATE buses SET status='MAINTENANCE' WHERE id="+q(f.buses.getFirst()));sql(c,"UPDATE routes SET status='INACTIVE' WHERE id="+q(f.route));}
  f.command(t,"ABORT",f.review(2));rejects("P2311",()->f.command(t,"COMPLETE",f.review(3)));
  try(var c=f.fixture()){assertThat(scalar(c,"SELECT count(*) FROM transport_trip_resource_reservations WHERE trip_id="+q(t)+" AND(active OR released_at IS NULL)")).isEqualTo("0");}
 }
 @Test void auditFailureRollsBackStateReservationsAndRequest()throws Exception{
  var f=new TripTestFixture();String t=f.create(0);f.crew(t,f.driver,null);
  try(var c=f.fixture()){
   sql(c,"CREATE FUNCTION trip_test.audit_fault() RETURNS trigger LANGUAGE plpgsql AS $$BEGIN RAISE EXCEPTION 'Fictional audit failure' USING ERRCODE='P2399';END$$; CREATE TRIGGER trip_test_audit_fault BEFORE INSERT ON transport_trip_events FOR EACH ROW EXECUTE FUNCTION trip_test.audit_fault()");
   try{rejects("P2399",()->f.command(t,"START",f.startBody(1)));}finally{sql(c,"DROP TRIGGER trip_test_audit_fault ON transport_trip_events; DROP FUNCTION trip_test.audit_fault()");}
   assertThat(scalar(c,"SELECT state FROM transport_trips WHERE id="+q(t))).isEqualTo("PLANNED");assertThat(scalar(c,"SELECT count(*) FROM transport_trip_resource_reservations WHERE trip_id="+q(t)+" AND active")).isEqualTo("0");
  }
  assertThat(count("transport_trip_requests",f.cid)).isEqualTo("2");
 }
 @Test void crossCollegeAndUnknownFieldsAreRejected()throws Exception{
  var a=new TripTestFixture();var b=new TripTestFixture();var body=a.createBody(0);body.put("busId",b.buses.getFirst());var foreign=body;rejects("P2302",()->a.command(null,"CREATE",foreign));
  body=a.createBody(0);body.put("collegeId",b.cid);var bad=body;rejects("P2304",()->a.command(null,"CREATE",bad));
 }
 @Test void authorizationIsCheckedBeforeIdenticalReplay()throws Exception{
  var f=new TripTestFixture();String sql=f.commandSql(null,"CREATE",id(),f.createBody(0));try(var c=f.runtime()){TripTestFixture.sql(c,sql);}
  try(var c=f.fixture()){TripTestFixture.sql(c,"UPDATE staff_role_grants SET revoked_at=clock_timestamp() WHERE id="+q(f.grant));}
  try(var c=f.runtime()){rejects("P2301",()->TripTestFixture.sql(c,sql));}
 }
 @Test void realSourceLifecycleAndSpecialPublicationSerializeBothWays()throws Exception{
  for(String kind:List.of("CLOSE","SUPERSEDE","SPECIAL","CANCELLED","COLLEGE_CLOSURE"))for(boolean sourceFirst:new boolean[]{true,false}){
   setClock(LocalDate.now(ZoneOffset.UTC)+"T08:00:00Z");var f=new TripTestFixture();LocalDate tripDay=List.of("SPECIAL","CANCELLED","COLLEGE_CLOSURE").contains(kind)?f.day:f.day.plusDays(1);String t=f.createOn(0,tripDay,true);f.crew(t,f.driver,null);String change;
   if(kind.equals("SPECIAL")){String e=f.special();change="UPDATE transport_schedule_exceptions SET status='PUBLISHED' WHERE id="+q(e);}
   else if(kind.equals("CANCELLED")){String e=id();try(var c=f.fixture()){sql(c,"INSERT INTO transport_schedule_exceptions(id,college_id,route_id,direction,service_date,kind) VALUES("+q(e)+","+q(f.cid)+","+q(f.route)+",'INBOUND',"+q(f.day.toString())+",'CANCELLED')");}change="UPDATE transport_schedule_exceptions SET status='PUBLISHED' WHERE id="+q(e);}
   else if(kind.equals("COLLEGE_CLOSURE")){String e=id();try(var c=f.fixture()){sql(c,"INSERT INTO college_service_closures(id,college_id,service_date) VALUES("+q(e)+","+q(f.cid)+","+q(f.day.toString())+")");}change="UPDATE college_service_closures SET status='PUBLISHED' WHERE id="+q(e);}
   else if(kind.equals("CLOSE"))change=f.scheduleSql(f.schedule,"CLOSE",Map.of("expectedVersion",1,"lastEffectiveDate",f.day.toString(),"reason","Fictional closure","confirmed",true));
   else{
    String draft=f.scheduleCommand(null,"CREATE",Map.of("routeId",f.route,"direction","INBOUND","effectiveFrom",tripDay.toString(),"effectiveThrough",f.day.plusDays(5).toString(),"weekdays",List.of(1,2,3,4,5,6,7),"stopTimes",List.of(Map.of("routeStopId",f.board,"plannedTime","08:00"),Map.of("routeStopId",f.alight,"plannedTime","09:00"))));
    change=f.scheduleSql(f.schedule,"SUPERSEDE",Map.of("expectedVersion",1,"successorDraftId",JSON.readTree(draft).get("scheduleId").asText(),"expectedSuccessorVersion",0,"reason","Fictional supersession","confirmed",true));
   }
   setClock(tripDay+"T08:00:00Z");String start=f.commandSql(t,"START",id(),f.startSaved(t,1));
   try(var a=f.runtime();var b=List.of("SPECIAL","CANCELLED","COLLEGE_CLOSURE").contains(kind)?f.fixture():f.runtime()){
    if(sourceFirst)ordered(kind+"_before_start",b,change,a,start,List.of("CLOSE","CANCELLED","COLLEGE_CLOSURE").contains(kind)?"P2308":"P2309");
    else{ordered("start_before_"+kind,a,start,b,change,"OK");f.command(t,"COMPLETE",f.review(2));}
   }
   try(var c=f.fixture()){assertThat(scalar(c,"SELECT source_snapshot->'material'->>'scheduleId' FROM transport_trips WHERE id="+q(t))).isEqualTo(f.schedule);}
  }
 }
 @Test void managementVersionAloneDoesNotChangeOccurrenceFingerprint()throws Exception{
  var f=new TripTestFixture();String t=f.create(0);f.crew(t,f.driver,null);String original=f.fp();f.scheduleCommand(f.schedule,"CLOSE",Map.of("expectedVersion",1,"lastEffectiveDate",f.day.plusDays(2).toString(),"reason","Fictional future shortening","confirmed",true));assertThat(f.fp()).isEqualTo(original);f.command(t,"START",f.startSaved(t,1));
  try(var c=f.fixture()){assertThat(scalar(c,"SELECT validation_snapshot->>'managementVersion' FROM transport_trip_events WHERE trip_id="+q(t)+" AND action='START'")).isEqualTo("2");assertThat(scalar(c,"SELECT source_management_version FROM transport_trips WHERE id="+q(t))).isEqualTo("1");}
 }
 @Test void cancellationReleasesPlannedReservationAtomically()throws Exception{
  var f=new TripTestFixture();String t=f.create(0);
  try(var a=f.runtime();var b=f.runtime()){ordered("cancel_releases",a,f.commandSql(t,"CANCEL",id(),f.review(0)),b,f.commandSql(null,"CREATE",id(),f.createBody(0)),"OK");}
 }
 @Test void activeOverrunAndTerminalCooldownDoNotContradictFutureReservations()throws Exception{
  for(String resourceKind:List.of("bus","driver","conductor")){
   boolean sameBus=resourceKind.equals("bus");setClock(LocalDate.now(ZoneOffset.UTC)+"T08:00:00Z");var f=new TripTestFixture();String a=f.create(0),b=f.createOn(sameBus?0:1,f.day.plusDays(1),true);f.crew(a,f.driver,resourceKind.equals("conductor")?f.conductor:null);f.crew(b,resourceKind.equals("conductor")?f.register("DRIVER"):f.driver,resourceKind.equals("conductor")?f.conductor:null);f.command(a,"START",f.startBody(1));
   setClock(f.day.plusDays(1)+"T08:00:00Z");rejects("23505",()->f.command(b,"START",f.startSaved(b,1)));
   try(var x=f.runtime();var y=f.runtime()){ordered("completion_cooldown_"+resourceKind,x,f.commandSql(a,"COMPLETE",id(),f.review(2)),y,f.commandSql(b,"START",id(),f.startSaved(b,1)),"P2313");}
   setClock(f.day.plusDays(1)+"T08:10:00Z");f.command(b,"START",f.startSaved(b,1));
   try(var c=f.fixture()){assertThat(scalar(c,"SELECT service_date FROM transport_trips WHERE id="+q(a))).isEqualTo(f.day.toString());}
  }
 }
 @Test void earlyEndReleasesOriginalWindowButKeepsExactTenMinuteCooldown()throws Exception{
  var f=new TripTestFixture();String t=f.create(0);f.crew(t,f.driver,null);f.command(t,"START",f.startBody(1));setClock(f.day+"T08:01:00Z");f.command(t,"COMPLETE",f.review(2));
  String next=f.create(0);f.crew(next,f.driver,null);setClock(f.day+"T08:10:59Z");rejects("P2313",()->f.command(next,"START",f.startSaved(next,1)));setClock(f.day+"T08:11:00Z");f.command(next,"START",f.startSaved(next,1));
 }
 @Test void suspensionRequiresRestoredCurrentAuthorizationToEnd()throws Exception{
  var f=new TripTestFixture();String t=f.create(0);f.crew(t,f.driver,null);f.command(t,"START",f.startBody(1));String old=f.commandSql(t,"COMPLETE",id(),f.review(2));
  try(var c=f.fixture()){sql(c,"UPDATE colleges SET status='SUSPENDED' WHERE id="+q(f.cid));}
  try(var c=f.runtime()){rejects("P2301",()->sql(c,old));}
  try(var c=f.fixture()){sql(c,"UPDATE colleges SET status='ACTIVE' WHERE id="+q(f.cid));}
  try(var c=f.runtime()){rejects("P2301",()->sql(c,old));}f.command(t,"COMPLETE",f.review(2));
 }
 @Test void authoritativeClockIsCapturedAfterWaitingAndBeforeCommitNotRechecked()throws Exception{
  var f=new TripTestFixture(TripFlywayVerificationTest.url(),LocalDate.now(ZoneOffset.UTC),"UTC","23:50","23:59");String t=f.create(0);f.crew(t,f.driver,null);setClock(f.day+"T23:58:59Z");String start=f.commandSql(t,"START",id(),f.startSaved(t,1));
  try(var gate=f.fixture();var caller=f.runtime();var pool=Executors.newSingleThreadExecutor()){
   gate.setAutoCommit(false);sql(gate,"SELECT id FROM colleges WHERE id="+q(f.cid)+" FOR NO KEY UPDATE");int p=Integer.parseInt(scalar(gate,"SELECT pg_backend_pid()")),waiter=Integer.parseInt(scalar(caller,"SELECT pg_backend_pid()"));
   var job=pool.submit(()->{try{sql(caller,start);return "OK";}catch(SQLException e){return e.getSQLState();}});waitFor(p,waiter);setClock(f.day.plusDays(1)+"T00:00:00Z");gate.commit();assertThat(job.get(15,TimeUnit.SECONDS)).isEqualTo("P2312");
  }
  setClock(f.day+"T23:58:59Z");
  try(var c=f.fixture()){
   sql(c,"CREATE FUNCTION trip_test.event_gate() RETURNS trigger LANGUAGE plpgsql AS $$BEGIN PERFORM pg_advisory_xact_lock(223999);RETURN NEW;END$$; CREATE TRIGGER trip_test_event_gate BEFORE INSERT ON transport_trip_events FOR EACH ROW EXECUTE FUNCTION trip_test.event_gate()");
   try(var gate=f.fixture();var caller=f.runtime();var pool=Executors.newSingleThreadExecutor()){
    gate.setAutoCommit(false);sql(gate,"SELECT pg_advisory_xact_lock(223999)");int p=Integer.parseInt(scalar(gate,"SELECT pg_backend_pid()")),waiter=Integer.parseInt(scalar(caller,"SELECT pg_backend_pid()"));var job=pool.submit(()->{sql(caller,start);return true;});waitFor(p,waiter);setClock(f.day.plusDays(1)+"T00:00:00Z");gate.commit();assertThat(job.get(15,TimeUnit.SECONDS)).isTrue();
   }finally{sql(c,"DROP TRIGGER trip_test_event_gate ON transport_trip_events; DROP FUNCTION trip_test.event_gate()");}
   assertThat(scalar(c,"SELECT to_char(started_at AT TIME ZONE 'UTC','HH24:MI:SS') FROM transport_trips WHERE id="+q(t))).isEqualTo("23:58:59");
  }
  f.command(t,"ABORT",f.review(2));
 }
 static void waitFor(int blocker,int waiter)throws Exception{for(int i=0;i<250;i++){try(var c=fixture()){if(scalar(c,"SELECT "+blocker+"=ANY(pg_blocking_pids("+waiter+"))").equals("t")){System.out.println("TRIP_WAIT blocker="+blocker+" waiter="+waiter);return;}}Thread.sleep(10);}fail("No observed blocking PID");}
 @Test void postgresAndJavaAgreeOnTimezoneInstantsAndRejectGapsOverlaps()throws Exception{
  for(String z:List.of("UTC","Asia/Kolkata","Pacific/Kiritimati","America/New_York","Australia/Lord_Howe")){
   LocalDate d=LocalDate.now(ZoneId.of(z)).plusDays(2);var f=new TripTestFixture(TripFlywayVerificationTest.url(),d,z,"08:00","09:00");var occ=JSON.readTree(f.occurrence());Instant expected=d.atTime(8,0).atZone(ZoneId.of(z)).toInstant();assertThat(Instant.parse(occ.get("material").get("stops").get(0).get("instant").asText())).isEqualTo(expected);
  }
  for(var pair:List.of(Map.entry(LocalDate.of(2027,3,14),"02:30"),Map.entry(LocalDate.of(2027,11,7),"01:30"))){
   var f=new TripTestFixture(TripFlywayVerificationTest.url(),pair.getKey(),"America/New_York",pair.getValue(),"03:30");assertThat(ZoneId.of(f.zone).getRules().getValidOffsets(f.day.atTime(LocalTime.parse(pair.getValue()))).size()).isNotEqualTo(1);rejects("P2310",f::occurrence);
  }
 }
 @Test void endpointDurationAndStartWindowPolicyAreEnforced()throws Exception{
  for(String end:List.of("08:04","14:01")){var f=new TripTestFixture(TripFlywayVerificationTest.url(),LocalDate.now(ZoneOffset.UTC),"UTC","08:00",end);rejects("P2308",f::occurrence);}
  var missing=new TripTestFixture(TripFlywayVerificationTest.url(),LocalDate.now(ZoneOffset.UTC),"UTC","08:00",null);rejects("P2308",missing::occurrence);
  for(String instant:List.of("07:54:59","08:15:01","09:00:00")){var f=new TripTestFixture();String t=f.create(0);f.crew(t,f.driver,null);setClock(f.day+"T"+instant+"Z");rejects("P2312",()->f.command(t,"START",f.startBody(1)));}
  for(String instant:List.of("07:55:00","08:15:00")){var f=new TripTestFixture();String t=f.create(0);f.crew(t,f.driver,null);setClock(f.day+"T"+instant+"Z");f.command(t,"START",f.startBody(1));}
 }
 @Test void actualV17DeadlockRetriesOriginalKeyInFreshTransaction()throws Exception{
  var f=new TripTestFixture();String key=id(),cmd=f.commandSql(null,"CREATE",key,f.createBody(0)),stop=id();
  try(var c=f.fixture()){sql(c,"INSERT INTO stops(id,college_id,code,name,status) VALUES("+q(stop)+","+q(f.cid)+",'S3','Fictional stop','ACTIVE')");}
  try(var runtime=f.runtime();var other=f.fixture();var pool=Executors.newSingleThreadExecutor()){
   runtime.setAutoCommit(false);other.setAutoCommit(false);sql(other,"SET LOCAL deadlock_timeout='10s'");sql(runtime,"SELECT id FROM routes WHERE id="+q(f.route)+" FOR UPDATE");String old=scalar(runtime,"SELECT pg_current_xact_id()::text");int r=Integer.parseInt(scalar(runtime,"SELECT pg_backend_pid()")),p=Integer.parseInt(scalar(other,"SELECT pg_backend_pid()"));
   var conflict=pool.submit(()->{try{sql(other,"INSERT INTO route_stops(id,college_id,route_id,stop_id,stop_order) VALUES("+q(id())+","+q(f.cid)+","+q(f.route)+","+q(stop)+",3)");other.commit();return "OK";}catch(SQLException e){other.rollback();return e.getSQLState();}});waitFor(r,p);
   rejects("40P01",()->sql(runtime,cmd));runtime.rollback();assertThat(conflict.get(15,TimeUnit.SECONDS)).isEqualTo("23514");
   try(var fresh=f.runtime()){fresh.setAutoCommit(false);String next=scalar(fresh,"SELECT pg_current_xact_id()::text");sql(fresh,cmd);fresh.commit();assertThat(next).isNotEqualTo(old);System.out.println("TRIP_REAL_DEADLOCK SQLSTATE=40P01 runtime="+r+" fixture="+p+" aborted_xid="+old+" retry_xid="+next+" original_key="+key);}
  }
  assertThat(count("transport_trip_events",f.cid)).isEqualTo("1");assertThat(count("transport_trip_requests",f.cid)).isEqualTo("1");
 }
 @Test void startupRejectsColumnOnlyMutationPrivilegeAndKeyLockRightsCannotMutate()throws Exception{
  var source=new org.springframework.jdbc.datasource.DriverManagerDataSource(TripFlywayVerificationTest.url(),TripFlywayVerificationTest.env("CAMPUSRIDE_DB_USER"),TripFlywayVerificationTest.env("CAMPUSRIDE_DB_PASSWORD"));
  var policy=new com.campusride.database.DatabaseIdentityPolicy(new org.springframework.jdbc.core.JdbcTemplate(source),new org.springframework.mock.env.MockEnvironment(),new org.springframework.boot.DefaultApplicationArguments());policy.afterPropertiesSet();
  try(var c=fixture()){
   sql(c,"GRANT INSERT(management_version) ON transport_trips TO campusride_runtime");
   try{assertThatThrownBy(policy::afterPropertiesSet).isInstanceOf(IllegalStateException.class);}finally{sql(c,"REVOKE INSERT(management_version) ON transport_trips FROM campusride_runtime");}
   policy.afterPropertiesSet();var f=new TripTestFixture();
   sql(c,"SET ROLE campusride_trip_writer");try{rejects("42501",()->sql(c,"UPDATE buses SET id=id WHERE id="+q(f.buses.getFirst())));}finally{sql(c,"RESET ROLE");}
  }
 }
 @Test void compositeResourceForeignKeysAndImmutableSnapshotsRejectTampering()throws Exception{
  var a=new TripTestFixture();var b=new TripTestFixture();String t=a.create(0);b.create(0);
  try(var c=fixture()){
   String foreign=scalar(c,"SELECT id FROM transport_trip_resources WHERE college_id="+q(b.cid)+" AND personnel_id="+q(b.driver));
   sql(c,"SET ROLE campusride_trip_writer");
   try{
    rejects("23503",()->sql(c,"INSERT INTO transport_trip_resource_reservations(id,college_id,trip_id,resource_id,resource_kind,duty,reservation_window) SELECT gen_random_uuid(),college_id,id,"+q(foreign)+",'PERSONNEL','DRIVER',reservation_window FROM transport_trips WHERE id="+q(t)));
    rejects("42501",()->sql(c,"UPDATE transport_trips SET source_snapshot='{}' WHERE id="+q(t)));
   }finally{sql(c,"RESET ROLE");}
   rejects("23514",()->sql(c,"TRUNCATE transport_trip_events CASCADE"));
  }
 }
 @Test void failedIdempotencyWriteRollsBackAndBoundedFreshRetriesKeepOriginalKey()throws Exception{
  var f=new TripTestFixture();String t=f.create(0);f.crew(t,f.driver,null);String key=id(),cmd=f.commandSql(t,"START",key,f.startBody(1));
  try(var c=f.fixture()){
   sql(c,"CREATE SEQUENCE trip_test.retry_attempt; GRANT USAGE ON SEQUENCE trip_test.retry_attempt TO campusride_trip_writer; CREATE FUNCTION trip_test.request_fault() RETURNS trigger LANGUAGE plpgsql AS $$BEGIN IF nextval('trip_test.retry_attempt')<3 THEN RAISE EXCEPTION 'Injected serialization fault, not real deadlock' USING ERRCODE='40001';END IF;RETURN NEW;END$$; CREATE TRIGGER trip_test_request_fault BEFORE INSERT ON transport_trip_requests FOR EACH ROW EXECUTE FUNCTION trip_test.request_fault()");
   Set<String>xids=new HashSet<>();int attempts=0;
   try{
    for(int attempt=0;attempt<3;attempt++){attempts++;try(var run=f.runtime()){
     run.setAutoCommit(false);sql(run,"SET LOCAL lock_timeout='2s'; SET LOCAL statement_timeout='6s'");xids.add(scalar(run,"SELECT pg_current_xact_id()::text"));
     try{sql(run,cmd);run.commit();break;}catch(SQLException ex){run.rollback();if(!Set.of("40P01","40001").contains(ex.getSQLState())||attempt==2)throw ex;}
    }}
    assertThat(attempts).isEqualTo(3);assertThat(xids).hasSize(3);
   }finally{sql(c,"DROP TRIGGER trip_test_request_fault ON transport_trip_requests; DROP FUNCTION trip_test.request_fault(); DROP SEQUENCE trip_test.retry_attempt");}
   assertThat(scalar(c,"SELECT count(*) FROM transport_trip_events WHERE trip_id="+q(t)+" AND action='START'")).isEqualTo("1");assertThat(scalar(c,"SELECT count(*) FROM transport_trip_requests WHERE request_key="+q(key))).isEqualTo("1");
  }
 }
 @Test void missingIntermediateTimesRemainNullAndBoundaryDurationsAreAccepted()throws Exception{
  for(String end:List.of("08:05","14:00")){var f=new TripTestFixture(TripFlywayVerificationTest.url(),LocalDate.now(ZoneOffset.UTC),"UTC","08:00",end);assertThat(f.fp()).hasSize(64);}
  var middle=new TripTestFixture(TripFlywayVerificationTest.url(),LocalDate.now(ZoneOffset.UTC),"UTC","08:00:30.123456","09:00:30.123456",true);String t=middle.create(0);
  try(var c=middle.fixture()){assertThat(scalar(c,"SELECT count(*) FROM transport_trip_stops WHERE trip_id="+q(t)+" AND scheduled_time IS NULL AND scheduled_instant IS NULL")).isEqualTo("1");assertThat(scalar(c,"SELECT source_snapshot->'material'->'stops'->0->>'time' FROM transport_trips WHERE id="+q(t))).isEqualTo("08:00:30.123456");}

  try(var c=fixture()){
   String offsets=scalar(c,"SELECT public.trip_day_offsets(DATE '2027-11-07','America/New_York')::text");assertThat(offsets).contains("-14400","-18000");
  }
 }
 @Test void competingStartsCommitExactlyOneTransition()throws Exception{
  var f=new TripTestFixture();String t=f.create(0);f.crew(t,f.driver,null);
  try(var a=f.runtime();var b=f.runtime()){ordered("competing_starts",a,f.commandSql(t,"START",id(),f.startSaved(t,1)),b,f.commandSql(t,"START",id(),f.startSaved(t,1)),"P2303");}
  try(var c=f.fixture()){assertThat(scalar(c,"SELECT count(*) FROM transport_trip_events WHERE trip_id="+q(t)+" AND action='START'")).isEqualTo("1");}
 }
 @Test void specialProvenanceAndClosurePrecedenceAndUnmanagedRejection()throws Exception{
  var f=new TripTestFixture();String e=f.special();try(var c=f.fixture()){sql(c,"UPDATE transport_schedule_exceptions SET status='PUBLISHED' WHERE id="+q(e));}
  var source=JSON.readTree(f.occurrence());assertThat(source.get("material").get("resolution").asText()).isEqualTo("SPECIAL");assertThat(source.get("material").get("exceptionId").asText()).isEqualTo(e);assertThat(source.get("material").get("scheduleId").asText()).isEqualTo(f.schedule);
  String t=f.create(0);try(var c=f.fixture()){
   rejects("23514",()->sql(c,"UPDATE transport_schedule_exception_stop_times SET planned_time='08:06' WHERE exception_id="+q(e)+" AND route_stop_id="+q(f.board)));
   String closure=id();sql(c,"INSERT INTO college_service_closures(id,college_id,service_date) VALUES("+q(closure)+","+q(f.cid)+","+q(f.day.toString())+")");sql(c,"UPDATE college_service_closures SET status='PUBLISHED' WHERE id="+q(closure));
   rejects("P2308",f::occurrence);
   String legacy=id();LocalDate next=f.day.plusDays(6);sql(c,"INSERT INTO transport_schedules(id,college_id,route_id,direction,effective_from,effective_through) VALUES("+q(legacy)+","+q(f.cid)+","+q(f.route)+",'INBOUND',"+q(next.toString())+","+q(next.plusDays(1).toString())+")");
   sql(c,"INSERT INTO transport_schedule_days SELECT "+q(f.cid)+"::uuid,"+q(legacy)+"::uuid,i FROM generate_series(1,7)i");sql(c,"INSERT INTO transport_schedule_stop_times VALUES("+q(f.cid)+","+q(f.route)+","+q(legacy)+","+q(f.board)+",'08:00'),("+q(f.cid)+","+q(f.route)+","+q(legacy)+","+q(f.alight)+",'09:00')");sql(c,"UPDATE transport_schedules SET status='PUBLISHED' WHERE id="+q(legacy));
   try(var runtime=f.runtime()){rejects("P2308",()->scalar(runtime,"SELECT public.inspect_transport_trip_occurrence("+q(f.cid)+","+q(f.actor)+","+f.sv()+","+q(f.route)+",'INBOUND',"+q(next.toString())+")"));}
   assertThat(scalar(c,"SELECT source_exception_id FROM transport_trips WHERE id="+q(t))).isEqualTo(e);
  }
 }
 @Test void deferredConstraintRejectsContradictoryClaimsAtCommit()throws Exception{
  var f=new TripTestFixture();String t=f.create(0);
  try(var c=f.fixture()){
   c.setAutoCommit(false);sql(c,"SET LOCAL ROLE campusride_trip_writer");sql(c,"UPDATE transport_trip_resource_reservations SET active=true WHERE trip_id="+q(t));
   try{rejects("23514",c::commit);}finally{c.rollback();}
   assertThat(scalar(c,"SELECT count(*) FROM transport_trip_resource_reservations WHERE trip_id="+q(t)+" AND active")).isEqualTo("0");
  }
 }
 @Test void reviewedCrewCannotBeChangedDuringActiveTrip()throws Exception{
  var f=new TripTestFixture();String t=f.create(0);f.crew(t,f.driver,null);f.command(t,"START",f.startBody(1));rejects("P2311",()->f.command(t,"CREW",f.crewBody(2,f.driver,f.conductor)));
  try(var c=f.fixture()){assertThat(scalar(c,"SELECT conductor_choice FROM transport_trips WHERE id="+q(t))).isEqualTo("NO_CONDUCTOR");}
 }
 @Test void temporarySchemaCannotShadowAuthorizationOrPrivateHelpers()throws Exception{
  var f=new TripTestFixture();String command=f.commandSql(null,"CREATE",id(),f.createBody(0));
  try(var c=f.runtime()){
   sql(c,"CREATE TEMP TABLE colleges(id uuid,status text); CREATE FUNCTION pg_temp.trip_authorize(uuid,uuid,bigint) RETURNS text LANGUAGE sql AS $$SELECT 'UTC'::text$$; SET search_path=pg_temp,public");
   rejects("42501",()->sql(c,"SELECT public.trip_fingerprint('{}'::jsonb)"));
   try(var owner=f.fixture()){sql(owner,"UPDATE staff_role_grants SET revoked_at=clock_timestamp() WHERE id="+q(f.grant));}
   rejects("P2301",()->sql(c,command));
  }
 }
}
