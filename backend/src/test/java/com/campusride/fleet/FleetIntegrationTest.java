package com.campusride.fleet;
import com.campusride.staff.StaffPrincipal;
import java.net.*;
import java.net.http.*;
import java.util.*;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.assertj.core.api.Assertions.*;

@org.springframework.context.annotation.Import(com.campusride.testing.PostgresTestSupport.class)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@org.springframework.test.annotation.DirtiesContext(classMode=org.springframework.test.annotation.DirtiesContext.ClassMode.BEFORE_EACH_TEST_METHOD)
class FleetIntegrationTest {
 @Autowired @org.springframework.beans.factory.annotation.Qualifier("fixtureJdbc") JdbcTemplate jdbc; @Autowired FleetService fleet; @Autowired PasswordEncoder passwords; @LocalServerPort int port;
 record Fixture(UUID college,UUID staff,String email,StaffPrincipal principal){}
 Fixture fixture(){String suffix=UUID.randomUUID().toString();UUID college=UUID.randomUUID(),staff=UUID.randomUUID();String email=suffix+"@example.test";
  jdbc.update("INSERT INTO colleges(id,code,name,status,timezone) VALUES(?,?,?,'ACTIVE','UTC')",college,"FICTIONAL-"+suffix,"Fictional College");
  jdbc.update("INSERT INTO staff_accounts(id,college_id,email,display_name,status,password_hash,email_verified_at) VALUES(?,?,?,?,'ACTIVE',?,now())",staff,college,email,"Fictional Staff",passwords.encode("fictional test password 123"));
  jdbc.update("INSERT INTO staff_role_grants(id,college_id,staff_id,role_code) VALUES(?,?,?,'TRANSPORT_ADMIN')",UUID.randomUUID(),college,staff);
  long v=jdbc.queryForObject("SELECT session_version FROM staff_accounts WHERE id=?",Long.class,staff);return new Fixture(college,staff,email,new StaffPrincipal(staff,v));}
 HttpClient client(){return HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();}
 HttpResponse<String> req(HttpClient c,String method,String path,String json,String csrf,String key)throws Exception{var b=HttpRequest.newBuilder(URI.create("http://localhost:"+port+path));if(json!=null)b.header("Content-Type","application/json");if(csrf!=null)b.header("X-CSRF-TOKEN",csrf);if(key!=null)b.header("Idempotency-Key",key);return c.send(b.method(method,json==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(json)).build(),HttpResponse.BodyHandlers.ofString());}
 String csrf(HttpClient c)throws Exception{var m=Pattern.compile("\\\"token\\\":\\\"([^\\\"]+)\\\"").matcher(req(c,"GET","/api/v1/auth/csrf",null,null,null).body());assertThat(m.find()).isTrue();return m.group(1);}
 void login(HttpClient c,Fixture f)throws Exception{String body="{\"email\":\""+f.email()+"\",\"password\":\"fictional test password 123\"}";assertThat(req(c,"POST","/api/v1/staff/auth/login",body,csrf(c),null).statusCode()).isEqualTo(200);}
 @Test void apiAuthorizationValidationAndTenantIsolation()throws Exception{
  var a=fixture();var b=fixture();var foreign=fleet.create(b.principal(),UUID.randomUUID(),"FOREIGN","Other College Bus",30).bus();var c=client();login(c,a);String base="/api/v1/staff/fleet/buses";
  assertThat(req(c,"GET",base+"/"+foreign.id(),null,null,null).statusCode()).isEqualTo(404);
  assertThat(req(c,"POST",base+"/"+foreign.id()+"/status","{\"status\":\"MAINTENANCE\",\"reason\":\"Service\",\"expectedVersion\":0}",csrf(c),null).statusCode()).isEqualTo(404);
  assertThat(req(c,"GET",base,null,null,null).body()).doesNotContain("Other College Bus");
  String body="{\"code\":\" bus-a \",\"displayName\":\"Fictional Bus\",\"capacity\":40}";String key=UUID.randomUUID().toString();
  assertThat(req(c,"POST",base,body,null,key).statusCode()).isEqualTo(403);
  var created=req(c,"POST",base,body,csrf(c),key);assertThat(created.statusCode()).isEqualTo(201);assertThat(created.body()).contains("BUS-A");assertThat(created.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
  assertThat(req(c,"POST",base,body,csrf(c),key).statusCode()).isEqualTo(200);
  assertThat(req(c,"POST",base,body.replace("40","41"),csrf(c),key).statusCode()).isEqualTo(409);
  assertThat(req(c,"POST",base,body,csrf(c),UUID.randomUUID().toString()).statusCode()).isEqualTo(409);
  UUID own=jdbc.queryForObject("SELECT id FROM buses WHERE college_id=? AND code='BUS-A'",UUID.class,a.college());String statusBody="{\"status\":\"MAINTENANCE\",\"reason\":\"Inspection\",\"expectedVersion\":0}";
  assertThat(req(c,"POST",base+"/"+own+"/status",statusBody,null,null).statusCode()).isEqualTo(403);
  assertThat(req(c,"POST",base+"/"+own+"/status",statusBody.replace("Inspection","!!"),csrf(c),null).statusCode()).isEqualTo(400);
  assertThat(req(c,"POST",base+"/"+own+"/status",statusBody.replace("MAINTENANCE","RETIRED"),csrf(c),null).statusCode()).isEqualTo(400);
  assertThat(req(c,"POST",base+"/"+own+"/status",statusBody.replace("MAINTENANCE","ACTIVE"),csrf(c),null).statusCode()).isEqualTo(409);
  assertThat(req(c,"GET",base+"/"+own+"/events",null,null,null).body()).contains("REGISTERED").doesNotContain("Other College Bus");
  assertThat(req(c,"POST",base,"{\"code\":\"X\",\"displayName\":\"X\",\"capacity\":0}",csrf(c),UUID.randomUUID().toString()).statusCode()).isEqualTo(400);
  assertThat(req(c,"POST",base,"{\"code\":\"X\",\"displayName\":\"X\",\"capacity\":2,\"collegeId\":\"x\"}",csrf(c),UUID.randomUUID().toString()).statusCode()).isEqualTo(400);
  jdbc.update("UPDATE staff_accounts SET status='SUSPENDED' WHERE id=?",a.staff());assertThat(req(c,"GET",base,null,null,null).statusCode()).isEqualTo(401);
 }
 @Test void idempotencyImmutabilityAndConcurrentUpdates()throws Exception{
  var a=fixture();UUID key=UUID.randomUUID();FleetService.Created x,y;
  try(var pool=Executors.newFixedThreadPool(2)){var first=pool.submit(()->fleet.create(a.principal(),key,"CONCURRENT","Fictional bus",40));var second=pool.submit(()->fleet.create(a.principal(),key,"CONCURRENT","Fictional bus",40));x=first.get();y=second.get();}
  assertThat(x.bus().id()).isEqualTo(y.bus().id());assertThat(List.of(x.replay(),y.replay())).containsExactlyInAnyOrder(true,false);
  UUID id=x.bus().id();assertThat(jdbc.queryForObject("SELECT count(*) FROM fleet_events WHERE bus_id=?",Integer.class,id)).isEqualTo(1);
  assertThatThrownBy(()->jdbc.update("UPDATE buses SET capacity=10 WHERE id=?",id)).isInstanceOf(org.springframework.dao.DataAccessException.class);
  assertThatThrownBy(()->jdbc.update("UPDATE buses SET display_name='changed' WHERE id=?",id)).isInstanceOf(org.springframework.dao.DataAccessException.class);
  assertThatThrownBy(()->jdbc.update("DELETE FROM buses WHERE id=?",id)).isInstanceOf(org.springframework.dao.DataAccessException.class);
  assertThatThrownBy(()->jdbc.update("DELETE FROM fleet_events WHERE bus_id=?",id)).isInstanceOf(org.springframework.dao.DataAccessException.class);
  assertThatThrownBy(()->jdbc.execute("TRUNCATE fleet_events")).isInstanceOf(org.springframework.dao.DataAccessException.class);
  var changed=fleet.status(a.principal(),id,"MAINTENANCE","Inspection",0);assertThat(changed.version()).isEqualTo(1);
  assertThatThrownBy(()->fleet.status(a.principal(),id,"INACTIVE","Other reason",0)).isInstanceOf(FleetService.Problem.class).hasMessage(null);
  assertThatThrownBy(()->fleet.status(a.principal(),id,"MAINTENANCE","Inspection",1)).isInstanceOf(FleetService.Problem.class);
  assertThat(fleet.create(a.principal(),key,"CONCURRENT","Fictional bus",40).bus().status()).isEqualTo("ACTIVE");
  assertThat(jdbc.queryForObject("SELECT count(*) FROM fleet_events WHERE bus_id=?",Integer.class,id)).isEqualTo(2);
  assertThat(jdbc.queryForObject("SELECT actor_staff_id FROM fleet_events WHERE bus_id=? AND action='STATUS_CHANGED'",UUID.class,id)).isEqualTo(a.staff());
 }
 record RouteFixture(UUID student,UUID route,UUID first,UUID last){}
 RouteFixture route(UUID college){String s=UUID.randomUUID().toString();UUID user=UUID.randomUUID(),student=UUID.randomUUID(),route=UUID.randomUUID(),a=UUID.randomUUID(),b=UUID.randomUUID(),first=UUID.randomUUID(),last=UUID.randomUUID();
  jdbc.update("INSERT INTO users(id,college_id,email,status) VALUES(?,?,?,'PENDING')",user,college,s+"@example.test");jdbc.update("INSERT INTO student_profiles(id,college_id,user_id,student_number,display_name,eligibility) VALUES(?,?,?,?,?,'APPROVED')",student,college,user,s,"Fictional Student");
  jdbc.update("INSERT INTO routes(id,college_id,code,name,status) VALUES(?,?,?,?,'ACTIVE')",route,college,s,"Fictional Route");jdbc.update("INSERT INTO stops(id,college_id,code,name,status) VALUES(?,?,?,?,'ACTIVE'),(?,?,?,?,'ACTIVE')",a,college,"A-"+s,"A",b,college,"B-"+s,"B");
  jdbc.update("INSERT INTO route_stops(id,college_id,route_id,stop_id,stop_order) VALUES(?,?,?,?,1),(?,?,?,?,2)",first,college,route,a,last,college,route,b);return new RouteFixture(student,route,first,last);}
 void assign(java.sql.Connection conn,Fixture f,UUID bus,RouteFixture r)throws Exception{try(var q=conn.prepareStatement("INSERT INTO student_bus_assignments(id,college_id,student_profile_id,bus_id,route_id,boarding_route_stop_id,alighting_route_stop_id,direction,valid_from) VALUES(?,?,?,?,?,?,?,'INBOUND',current_date)")){q.setObject(1,UUID.randomUUID());q.setObject(2,f.college());q.setObject(3,r.student());q.setObject(4,bus);q.setObject(5,r.route());q.setObject(6,r.first());q.setObject(7,r.last());q.executeUpdate();}}
 @Test void assignmentAndMaintenanceSerializeInBothOrders()throws Exception{
  var f=fixture();var first=fleet.create(f.principal(),UUID.randomUUID(),"RACE-A","Bus A",40).bus();var r=route(f.college());
  try(var conn=Objects.requireNonNull(jdbc.getDataSource()).getConnection();var pool=Executors.newSingleThreadExecutor()){
   conn.setAutoCommit(false);assign(conn,f,first.id(),r);var changed=pool.submit(()->fleet.status(f.principal(),first.id(),"MAINTENANCE","Inspection",0));
   assertThatThrownBy(()->changed.get(200,TimeUnit.MILLISECONDS)).isInstanceOf(java.util.concurrent.TimeoutException.class);conn.commit();assertThat(changed.get().status()).isEqualTo("MAINTENANCE");
  }
  assertThat(jdbc.queryForObject("SELECT count(*) FROM student_bus_assignments WHERE bus_id=?",Integer.class,first.id())).isEqualTo(1);
  var second=fleet.create(f.principal(),UUID.randomUUID(),"RACE-B","Bus B",40).bus();var r2=route(f.college());
  try(var conn=Objects.requireNonNull(jdbc.getDataSource()).getConnection();var pool=Executors.newSingleThreadExecutor()){
   conn.setAutoCommit(false);try(var q=conn.prepareStatement("UPDATE buses SET status='MAINTENANCE' WHERE college_id=? AND id=?")){q.setObject(1,f.college());q.setObject(2,second.id());q.executeUpdate();}
   var attempt=pool.submit(()->{try(var other=Objects.requireNonNull(jdbc.getDataSource()).getConnection()){assign(other,f,second.id(),r2);}return true;});
   assertThatThrownBy(()->attempt.get(200,TimeUnit.MILLISECONDS)).isInstanceOf(java.util.concurrent.TimeoutException.class);conn.commit();assertThatThrownBy(attempt::get).hasCauseInstanceOf(java.sql.SQLException.class);
  }
  assertThat(jdbc.queryForObject("SELECT count(*) FROM student_bus_assignments WHERE bus_id=?",Integer.class,second.id())).isZero();
 }
 @Test void studentCannotAccessFleetDirectly()throws Exception{
  var f=fixture();String email=UUID.randomUUID()+"@example.test";UUID user=UUID.randomUUID(),profile=UUID.randomUUID();
  jdbc.update("INSERT INTO users(id,college_id,email,status,password_hash,email_verified_at) VALUES(?,?,?,'ACTIVE',?,now())",user,f.college(),email,passwords.encode("fictional student password 123"));
  jdbc.update("INSERT INTO student_profiles(id,college_id,user_id,student_number,display_name,eligibility) VALUES(?,?,?,?,?,'APPROVED')",profile,f.college(),user,UUID.randomUUID().toString(),"Fictional Student");jdbc.update("INSERT INTO user_roles(college_id,user_id,role_code) VALUES(?,?,'STUDENT')",f.college(),user);
  var c=client();String body="{\"email\":\""+email+"\",\"password\":\"fictional student password 123\"}";assertThat(req(c,"POST","/api/v1/auth/login",body,csrf(c),null).statusCode()).isEqualTo(200);
  assertThat(req(c,"GET","/api/v1/staff/fleet/buses",null,null,null).statusCode()).isEqualTo(403);
  assertThat(req(c,"POST","/api/v1/staff/fleet/buses","{}",csrf(c),UUID.randomUUID().toString()).statusCode()).isEqualTo(403);
 }
 @Test void allDistinctTransitionsAndConcurrentStatusChanges()throws Exception{
  var f=fixture();var bus=fleet.create(f.principal(),UUID.randomUUID(),"STATUS-TEST","Fictional Bus",40).bus();
  String[] transitions={"INACTIVE","MAINTENANCE","ACTIVE","MAINTENANCE","INACTIVE","ACTIVE"};long version=0;
  for(String next:transitions){bus=fleet.status(f.principal(),bus.id(),next,"Recorded change",version++);assertThat(bus.version()).isEqualTo(version);}
  assertThat(jdbc.queryForObject("SELECT count(*) FROM fleet_events WHERE bus_id=?",Integer.class,bus.id())).isEqualTo(7);
  UUID busId=bus.id();long expected=version;
  try(var pool=Executors.newFixedThreadPool(2)){
   var one=pool.submit(()->fleet.status(f.principal(),busId,"INACTIVE","First change",expected));var two=pool.submit(()->fleet.status(f.principal(),busId,"MAINTENANCE","Second change",expected));
   int successes=0,conflicts=0;for(var result:List.of(one,two)){try{result.get();successes++;}catch(java.util.concurrent.ExecutionException e){assertThat(e.getCause()).isInstanceOf(FleetService.Problem.class);assertThat(((FleetService.Problem)e.getCause()).code).isEqualTo("STALE_BUS_VERSION");conflicts++;}}
   assertThat(successes).isEqualTo(1);assertThat(conflicts).isEqualTo(1);
  }
  assertThat(jdbc.queryForObject("SELECT count(*) FROM fleet_events WHERE bus_id=?",Integer.class,busId)).isEqualTo(8);
 }
 @Test void registrationAndStatusRollBackWhenAuditFails(){
  var f=fixture();var bus=fleet.create(f.principal(),UUID.randomUUID(),"ROLLBACK-STATUS","Fictional Bus",40).bus();UUID key=UUID.randomUUID();
  jdbc.execute("CREATE FUNCTION fleet_test_reject_event() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.code_snapshot='ROLLBACK-CREATE' OR NEW.reason='Rollback test' THEN RAISE EXCEPTION 'fixture rejection'; END IF; RETURN NEW; END $$");jdbc.execute("CREATE TRIGGER fleet_test_reject BEFORE INSERT ON fleet_events FOR EACH ROW EXECUTE FUNCTION fleet_test_reject_event()");
  try{
   assertThatThrownBy(()->fleet.create(f.principal(),key,"ROLLBACK-CREATE","Fictional Bus",40)).isInstanceOf(org.springframework.dao.DataAccessException.class);
   assertThat(jdbc.queryForObject("SELECT count(*) FROM buses WHERE college_id=? AND code='ROLLBACK-CREATE'",Integer.class,f.college())).isZero();
   assertThat(jdbc.queryForObject("SELECT count(*) FROM fleet_creation_requests WHERE request_key=?",Integer.class,key)).isZero();
   assertThatThrownBy(()->fleet.status(f.principal(),bus.id(),"MAINTENANCE","Rollback test",0)).isInstanceOf(org.springframework.dao.DataAccessException.class);
   assertThat(jdbc.queryForObject("SELECT status FROM buses WHERE id=?",String.class,bus.id())).isEqualTo("ACTIVE");assertThat(jdbc.queryForObject("SELECT count(*) FROM fleet_events WHERE bus_id=?",Integer.class,bus.id())).isEqualTo(1);
  }finally{jdbc.execute("DROP TRIGGER fleet_test_reject ON fleet_events");jdbc.execute("DROP FUNCTION fleet_test_reject_event()");}
 }
 @Test void collegeSuspensionAndGrantRevocationRejectExistingFleetSessions()throws Exception{
  var f=fixture();var c=client();String path="/api/v1/staff/fleet/buses";login(c,f);
  jdbc.update("UPDATE colleges SET status='SUSPENDED' WHERE id=?",f.college());assertThat(req(c,"GET",path,null,null,null).statusCode()).isEqualTo(401);
  jdbc.update("UPDATE colleges SET status='ACTIVE' WHERE id=?",f.college());login(c,f);
  jdbc.update("UPDATE staff_role_grants SET revoked_at=now() WHERE college_id=? AND staff_id=? AND revoked_at IS NULL",f.college(),f.staff());
  assertThat(req(c,"GET",path,null,null,null).statusCode()).isEqualTo(401);
 }
}
