package com.campusride.routes;
import com.campusride.staff.StaffPrincipal;
import java.net.*;
import java.net.http.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.*;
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
class RouteManagementIntegrationTest {
 @Autowired @org.springframework.beans.factory.annotation.Qualifier("fixtureJdbc") JdbcTemplate jdbc; @Autowired RouteManagementService service; @Autowired PasswordEncoder passwords; @LocalServerPort int port;
 record Fixture(UUID college,UUID staff,String email,StaffPrincipal principal){}
 Fixture fixture(){String suffix=UUID.randomUUID().toString();UUID college=UUID.randomUUID(),staff=UUID.randomUUID();String email=suffix+"@example.test";jdbc.update("INSERT INTO colleges(id,code,name,status,timezone) VALUES(?,?,?,'ACTIVE','UTC')",college,"FICTIONAL-"+suffix,"Fictional college");jdbc.update("INSERT INTO staff_accounts(id,college_id,email,display_name,status,password_hash,email_verified_at) VALUES(?,?,?,?,'ACTIVE',?,now())",staff,college,email,"Fictional staff",passwords.encode("fictional test password 123"));jdbc.update("INSERT INTO staff_role_grants(id,college_id,staff_id,role_code) VALUES(?,?,?,'TRANSPORT_ADMIN')",UUID.randomUUID(),college,staff);return new Fixture(college,staff,email,new StaffPrincipal(staff,jdbc.queryForObject("SELECT session_version FROM staff_accounts WHERE id=?",Long.class,staff)));}
 UUID stop(UUID college,String code){UUID id=UUID.randomUUID();jdbc.update("INSERT INTO stops(id,college_id,code,name,status) VALUES(?,?,?,?,'ACTIVE')",id,college,code,"Fictional stop");return id;}
 List<RouteManagementService.StopSpec> specs(UUID id){return List.of(new RouteManagementService.StopSpec(id,null,null),new RouteManagementService.StopSpec(null,"NEW-STOP","New stop"));}
 HttpClient client(){return HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();}
 HttpResponse<String> req(HttpClient c,String method,String path,String json,String csrf,String key)throws Exception{var b=HttpRequest.newBuilder(URI.create("http://localhost:"+port+path));if(json!=null)b.header("Content-Type","application/json");if(csrf!=null)b.header("X-CSRF-TOKEN",csrf);if(key!=null)b.header("Idempotency-Key",key);return c.send(b.method(method,json==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(json)).build(),HttpResponse.BodyHandlers.ofString());}
 String csrf(HttpClient c)throws Exception{var m=Pattern.compile("\\\"token\\\":\\\"([^\\\"]+)\\\"").matcher(req(c,"GET","/api/v1/auth/csrf",null,null,null).body());assertThat(m.find()).isTrue();return m.group(1);}
 void login(HttpClient c,Fixture f)throws Exception{String body="{\"email\":\""+f.email()+"\",\"password\":\"fictional test password 123\"}";assertThat(req(c,"POST","/api/v1/staff/auth/login",body,csrf(c),null).statusCode()).isEqualTo(200);}
 @Test void httpValidationAndCollegeIsolation()throws Exception{
  var a=fixture();var b=fixture();UUID own=stop(a.college(),"OWN"),foreign=stop(b.college(),"OTHER");var other=service.create(b.principal(),UUID.randomUUID(),"OTHER-ROUTE","Other route","OUTBOUND",specs(foreign)).route();var c=client();login(c,a);String base="/api/v1/staff/routes",key=UUID.randomUUID().toString();
  String body="{\"code\":\" north-in \",\"name\":\"Fictional route\",\"direction\":\"INBOUND\",\"stops\":[{\"existingStopId\":\""+own+"\"},{\"newStop\":{\"code\":\"NEW\",\"name\":\"New stop\"}}]}";
  assertThat(req(c,"GET",base+"/"+other.id(),null,null,null).statusCode()).isEqualTo(404);assertThat(req(c,"GET",base+"/stops",null,null,null).body()).doesNotContain("OTHER");
  assertThat(req(c,"POST",base,body,null,key).statusCode()).isEqualTo(403);var created=req(c,"POST",base,body,csrf(c),key);assertThat(created.statusCode()).isEqualTo(201);assertThat(created.body()).contains("NORTH-IN", "INBOUND", "NEW");assertThat(created.headers().firstValue("Cache-Control").orElse("")).contains("no-store");
  assertThat(req(c,"POST",base,body,csrf(c),key).statusCode()).isEqualTo(200);assertThat(req(c,"POST",base,body.replace("Fictional route","Different"),csrf(c),key).statusCode()).isEqualTo(409);
  assertThat(req(c,"POST",base,body.replace(own.toString(),foreign.toString()).replace(" north-in ","DIFFERENT"),csrf(c),UUID.randomUUID().toString()).statusCode()).isEqualTo(404);
  assertThat(req(c,"POST",base,body.replace("INBOUND","SIDEWAYS"),csrf(c),UUID.randomUUID().toString()).statusCode()).isEqualTo(400);
  assertThat(req(c,"POST",base,body.replace("\"direction\":\"INBOUND\"","\"direction\":\"INBOUND\",\"collegeId\":\"wrong\""),csrf(c),UUID.randomUUID().toString()).statusCode()).isEqualTo(400);
  String shortBody="{\"code\":\"ONE\",\"name\":\"One\",\"direction\":\"INBOUND\",\"stops\":[{\"existingStopId\":\""+own+"\"}]}";
  assertThat(req(c,"POST",base,shortBody,csrf(c),UUID.randomUUID().toString()).statusCode()).isEqualTo(400);
  String duplicate="{\"code\":\"DUP\",\"name\":\"Duplicate\",\"direction\":\"INBOUND\",\"stops\":[{\"existingStopId\":\""+own+"\"},{\"existingStopId\":\""+own+"\"}]}";
  assertThat(req(c,"POST",base,duplicate,csrf(c),UUID.randomUUID().toString()).statusCode()).isEqualTo(400);
  String oversized="{\"code\":\"MANY\",\"name\":\"Many\",\"direction\":\"INBOUND\",\"stops\":["+String.join(",",Collections.nCopies(101,"{\"existingStopId\":\""+own+"\"}"))+"]}";
  assertThat(req(c,"POST",base,oversized,csrf(c),UUID.randomUUID().toString()).statusCode()).isEqualTo(400);
  jdbc.update("UPDATE staff_accounts SET status='SUSPENDED' WHERE id=?",a.staff());assertThat(req(c,"GET",base,null,null,null).statusCode()).isEqualTo(401);
 }
 @Test void directionFreezeAndHistoricalCompatibility(){
  var a=fixture();UUID first=stop(a.college(),"FIRST");var route=service.create(a.principal(),UUID.randomUUID(),"IN-1","Inbound","INBOUND",specs(first)).route();
  assertThat(route.stops()).extracting(RouteManagementService.Stop::order).containsExactly(1,2);
  assertThatThrownBy(()->jdbc.update("UPDATE routes SET name='Changed' WHERE id=?",route.id())).isInstanceOf(org.springframework.dao.DataAccessException.class);
  assertThatThrownBy(()->jdbc.update("UPDATE routes SET intended_direction='OUTBOUND' WHERE id=?",route.id())).isInstanceOf(org.springframework.dao.DataAccessException.class);
  assertThatThrownBy(()->jdbc.update("UPDATE stops SET name='Changed' WHERE id=?",first)).isInstanceOf(org.springframework.dao.DataAccessException.class);
  assertThatThrownBy(()->jdbc.update("DELETE FROM routes WHERE id=?",route.id())).isInstanceOf(org.springframework.dao.DataAccessException.class);
  assertThatThrownBy(()->jdbc.update("DELETE FROM stops WHERE id=?",first)).isInstanceOf(org.springframework.dao.DataAccessException.class);
  UUID extra=stop(a.college(),"EXTRA");assertThatThrownBy(()->jdbc.update("INSERT INTO route_stops(id,college_id,route_id,stop_id,stop_order) VALUES(?,?,?,?,3)",UUID.randomUUID(),a.college(),route.id(),extra)).isInstanceOf(org.springframework.dao.DataAccessException.class);
  assertThatThrownBy(()->jdbc.update("UPDATE route_stops SET stop_order=3 WHERE route_id=? AND stop_order=1",route.id())).isInstanceOf(org.springframework.dao.DataAccessException.class);
  assertThatThrownBy(()->jdbc.update("DELETE FROM route_stops WHERE route_id=? AND stop_order=1",route.id())).isInstanceOf(org.springframework.dao.DataAccessException.class);
  assertThatThrownBy(()->jdbc.update("INSERT INTO transport_schedules(id,college_id,route_id,direction,effective_from) VALUES(?,?,?,'OUTBOUND',current_date)",UUID.randomUUID(),a.college(),route.id())).isInstanceOf(org.springframework.dao.DataAccessException.class);
  assertThatThrownBy(()->jdbc.update("INSERT INTO transport_schedule_exceptions(id,college_id,route_id,direction,service_date,kind) VALUES(?,?,?,'OUTBOUND',current_date,'CANCELLED')",UUID.randomUUID(),a.college(),route.id())).isInstanceOf(org.springframework.dao.DataAccessException.class);
  UUID user=UUID.randomUUID(),student=UUID.randomUUID(),bus=UUID.randomUUID();jdbc.update("INSERT INTO users(id,college_id,email,status) VALUES(?,?,?,'PENDING')",user,a.college(),UUID.randomUUID()+"@example.test");jdbc.update("INSERT INTO student_profiles(id,college_id,user_id,student_number,display_name,eligibility) VALUES(?,?,?,?,?,'APPROVED')",student,a.college(),user,UUID.randomUUID().toString(),"Fictional student");jdbc.update("INSERT INTO buses(id,college_id,code,display_name,capacity,status) VALUES(?,?,?,'Fictional bus',40,'ACTIVE')",bus,a.college(),"BUS-"+UUID.randomUUID());
  var ordered=jdbc.query("SELECT id FROM route_stops WHERE college_id=? AND route_id=? ORDER BY stop_order",(rs,n)->rs.getObject(1,UUID.class),a.college(),route.id());
  String sql="INSERT INTO student_bus_assignments(id,college_id,student_profile_id,bus_id,route_id,boarding_route_stop_id,alighting_route_stop_id,direction,valid_from) VALUES(?,?,?,?,?,?,?,?,current_date)";
  assertThatThrownBy(()->jdbc.update(sql,UUID.randomUUID(),a.college(),student,bus,route.id(),ordered.get(0),ordered.get(1),"OUTBOUND")).isInstanceOf(org.springframework.dao.DataAccessException.class);
  assertThatThrownBy(()->jdbc.update(sql,UUID.randomUUID(),a.college(),student,bus,route.id(),ordered.get(1),ordered.get(0),"INBOUND")).isInstanceOf(org.springframework.dao.DataAccessException.class);
  jdbc.update(sql,UUID.randomUUID(),a.college(),student,bus,route.id(),ordered.get(0),ordered.get(1),"INBOUND");
  UUID legacy=UUID.randomUUID();jdbc.update("INSERT INTO routes(id,college_id,code,name,status) VALUES(?,?,?,'Legacy','ACTIVE')",legacy,a.college(),"LEGACY");jdbc.update("INSERT INTO transport_schedules(id,college_id,route_id,direction,effective_from) VALUES(?,?,?,'OUTBOUND',current_date)",UUID.randomUUID(),a.college(),legacy);
  assertThat(jdbc.queryForObject("SELECT count(*) FROM route_events WHERE route_id=?",Integer.class,legacy)).isZero();assertThat(service.detail(a.principal(),legacy).direction()).isNull();
  assertThat(jdbc.queryForObject("SELECT actor_staff_id FROM route_events WHERE route_id=?",UUID.class,route.id())).isEqualTo(a.staff());
  assertThatThrownBy(()->jdbc.update("DELETE FROM route_events WHERE route_id=?",route.id())).isInstanceOf(org.springframework.dao.DataAccessException.class);
 }
 @Test void concurrentIdempotencyAndRollback()throws Exception{
  var a=fixture();UUID first=stop(a.college(),"REUSE"),key=UUID.randomUUID();try(var pool=Executors.newFixedThreadPool(2)){var x=pool.submit(()->service.create(a.principal(),key,"CONCURRENT","Fictional","INBOUND",specs(first)));var y=pool.submit(()->service.create(a.principal(),key,"CONCURRENT","Fictional","INBOUND",specs(first)));var one=x.get();var two=y.get();assertThat(one.route().id()).isEqualTo(two.route().id());assertThat(List.of(one.replay(),two.replay())).containsExactlyInAnyOrder(true,false);assertThat(jdbc.queryForObject("SELECT count(*) FROM route_events WHERE route_id=?",Integer.class,one.route().id())).isEqualTo(1);}
  UUID failed=UUID.randomUUID();jdbc.execute("CREATE FUNCTION reject_test_route_event() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.route_code='ROLLBACK' THEN RAISE EXCEPTION 'fixture'; END IF; RETURN NEW; END $$");jdbc.execute("CREATE TRIGGER reject_test_event BEFORE INSERT ON route_events FOR EACH ROW EXECUTE FUNCTION reject_test_route_event()");
  try{assertThatThrownBy(()->service.create(a.principal(),failed,"ROLLBACK","Fictional","OUTBOUND",List.of(new RouteManagementService.StopSpec(null,"ROLL-A","A"),new RouteManagementService.StopSpec(null,"ROLL-B","B")))).isInstanceOf(org.springframework.dao.DataAccessException.class);assertThat(jdbc.queryForObject("SELECT count(*) FROM routes WHERE college_id=? AND code='ROLLBACK'",Integer.class,a.college())).isZero();assertThat(jdbc.queryForObject("SELECT count(*) FROM stops WHERE college_id=? AND code IN ('ROLL-A','ROLL-B')",Integer.class,a.college())).isZero();assertThat(jdbc.queryForObject("SELECT count(*) FROM route_creation_requests WHERE request_key=?",Integer.class,failed)).isZero();}finally{jdbc.execute("DROP TRIGGER reject_test_event ON route_events");jdbc.execute("DROP FUNCTION reject_test_route_event()");}
 }
 @Test void freezeBlocksConcurrentInsertEvenWhenRouteWasUncommitted()throws Exception{
  for(int isolation:new int[]{Connection.TRANSACTION_READ_COMMITTED,Connection.TRANSACTION_REPEATABLE_READ}){
   var f=fixture();UUID first=stop(f.college(),"FIRST"),second=stop(f.college(),"SECOND"),extra=stop(f.college(),"EXTRA"),route=UUID.randomUUID();
   try(var creator=Objects.requireNonNull(jdbc.getDataSource()).getConnection();var other=Objects.requireNonNull(jdbc.getDataSource()).getConnection();var pool=Executors.newSingleThreadExecutor()){
    creator.setAutoCommit(false);other.setAutoCommit(false);other.setTransactionIsolation(isolation);try(var q=other.createStatement()){q.executeQuery("SELECT count(*) FROM routes").close();}
    try(var q=creator.prepareStatement("INSERT INTO routes(id,college_id,code,name,status,intended_direction) VALUES(?,?,?,'Fictional','ACTIVE','INBOUND')")){q.setObject(1,route);q.setObject(2,f.college());q.setString(3,"R-"+route);q.executeUpdate();}
    try(var q=creator.prepareStatement("INSERT INTO route_stops(id,college_id,route_id,stop_id,stop_order) VALUES(?,?,?,?,?),(?,?,?,?,?)")){q.setObject(1,UUID.randomUUID());q.setObject(2,f.college());q.setObject(3,route);q.setObject(4,first);q.setInt(5,1);q.setObject(6,UUID.randomUUID());q.setObject(7,f.college());q.setObject(8,route);q.setObject(9,second);q.setInt(10,2);q.executeUpdate();}
    try(var q=creator.prepareStatement("INSERT INTO route_events(id,college_id,route_id,actor_staff_id,action,route_code,route_name,direction,stops_snapshot) VALUES(?,?,?,?,'CREATED',?,'Fictional','INBOUND','[{},{}]'::jsonb)")){q.setObject(1,UUID.randomUUID());q.setObject(2,f.college());q.setObject(3,route);q.setObject(4,f.staff());q.setString(5,"R-"+route);q.executeUpdate();}
    var attempted=pool.submit(()->{try(var q=other.prepareStatement("INSERT INTO route_stops(id,college_id,route_id,stop_id,stop_order) VALUES(?,?,?,?,3)")){q.setObject(1,UUID.randomUUID());q.setObject(2,f.college());q.setObject(3,route);q.setObject(4,extra);q.executeUpdate();}return true;});
    assertThatThrownBy(()->attempted.get(250,TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);creator.commit();assertThatThrownBy(attempted::get).hasCauseInstanceOf(SQLException.class);other.rollback();
   }
   assertThat(jdbc.queryForObject("SELECT count(*) FROM route_stops WHERE route_id=?",Integer.class,route)).isEqualTo(2);
  }
 }
 @Test void studentCannotCallStaffRouteApis()throws Exception{
  var f=fixture();String email=UUID.randomUUID()+"@example.test";UUID user=UUID.randomUUID();
  jdbc.update("INSERT INTO users(id,college_id,email,status,password_hash,email_verified_at) VALUES(?,?,?,'ACTIVE',?,now())",user,f.college(),email,passwords.encode("fictional student password 123"));
  jdbc.update("INSERT INTO student_profiles(id,college_id,user_id,student_number,display_name,eligibility) VALUES(?,?,?,?,?,'APPROVED')",UUID.randomUUID(),f.college(),user,UUID.randomUUID().toString(),"Fictional student");jdbc.update("INSERT INTO user_roles(college_id,user_id,role_code) VALUES(?,?,'STUDENT')",f.college(),user);
  var c=client();String body="{\"email\":\""+email+"\",\"password\":\"fictional student password 123\"}";assertThat(req(c,"POST","/api/v1/auth/login",body,csrf(c),null).statusCode()).isEqualTo(200);
  assertThat(req(c,"GET","/api/v1/staff/routes",null,null,null).statusCode()).isEqualTo(403);assertThat(req(c,"POST","/api/v1/staff/routes","{}",csrf(c),UUID.randomUUID().toString()).statusCode()).isEqualTo(403);
 }
 @Test void suspendedCollegeAndRevokedGrantInvalidateRouteSession()throws Exception{
  var f=fixture();var c=client();login(c,f);jdbc.update("UPDATE colleges SET status='SUSPENDED' WHERE id=?",f.college());assertThat(req(c,"GET","/api/v1/staff/routes",null,null,null).statusCode()).isEqualTo(401);
  jdbc.update("UPDATE colleges SET status='ACTIVE' WHERE id=?",f.college());login(c,f);jdbc.update("UPDATE staff_role_grants SET revoked_at=now() WHERE college_id=? AND staff_id=? AND revoked_at IS NULL",f.college(),f.staff());assertThat(req(c,"GET","/api/v1/staff/routes",null,null,null).statusCode()).isEqualTo(401);
 }
 @Test void concurrentRouteCodesAreUniqueAndLosingStopsRollBack()throws Exception{
  var f=fixture();UUID shared=stop(f.college(),"SHARED");
  try(var pool=Executors.newFixedThreadPool(2)){
   var a=pool.submit(()->service.create(f.principal(),UUID.randomUUID(),"SAME-ROUTE","Route A","INBOUND",List.of(new RouteManagementService.StopSpec(shared,null,null),new RouteManagementService.StopSpec(null,"NEW-A","A"))));
   var b=pool.submit(()->service.create(f.principal(),UUID.randomUUID(),"SAME-ROUTE","Route B","INBOUND",List.of(new RouteManagementService.StopSpec(shared,null,null),new RouteManagementService.StopSpec(null,"NEW-B","B"))));
   int success=0,conflict=0;for(var result:List.of(a,b))try{result.get();success++;}catch(ExecutionException e){assertThat(e.getCause()).isInstanceOf(RouteManagementService.Problem.class);assertThat(((RouteManagementService.Problem)e.getCause()).code).isEqualTo("DUPLICATE_ROUTE_CODE");conflict++;}
   assertThat(success).isEqualTo(1);assertThat(conflict).isEqualTo(1);
  }
  assertThat(jdbc.queryForObject("SELECT count(*) FROM routes WHERE college_id=? AND code='SAME-ROUTE'",Integer.class,f.college())).isEqualTo(1);
  assertThat(jdbc.queryForObject("SELECT count(*) FROM stops WHERE college_id=? AND code IN ('NEW-A','NEW-B')",Integer.class,f.college())).isEqualTo(1);
 }
 @Test void concurrentStopRenameCannotBypassCreationFreeze()throws Exception{
  for(int isolation:new int[]{Connection.TRANSACTION_READ_COMMITTED,Connection.TRANSACTION_REPEATABLE_READ}){
   var f=fixture();UUID first=stop(f.college(),"FIRST"),second=stop(f.college(),"SECOND"),route=UUID.randomUUID();
   try(var creator=Objects.requireNonNull(jdbc.getDataSource()).getConnection();var other=Objects.requireNonNull(jdbc.getDataSource()).getConnection();var pool=Executors.newSingleThreadExecutor()){
    creator.setAutoCommit(false);other.setAutoCommit(false);other.setTransactionIsolation(isolation);try(var q=other.createStatement()){q.executeQuery("SELECT count(*) FROM stops").close();}
    try(var q=creator.prepareStatement("INSERT INTO routes(id,college_id,code,name,status,intended_direction) VALUES(?,?,?,'Fictional','ACTIVE','INBOUND')")){q.setObject(1,route);q.setObject(2,f.college());q.setString(3,"R-"+route);q.executeUpdate();}
    try(var q=creator.prepareStatement("INSERT INTO route_stops(id,college_id,route_id,stop_id,stop_order) VALUES(?,?,?,?,?),(?,?,?,?,?)")){q.setObject(1,UUID.randomUUID());q.setObject(2,f.college());q.setObject(3,route);q.setObject(4,first);q.setInt(5,1);q.setObject(6,UUID.randomUUID());q.setObject(7,f.college());q.setObject(8,route);q.setObject(9,second);q.setInt(10,2);q.executeUpdate();}
    try(var q=creator.prepareStatement("INSERT INTO route_events(id,college_id,route_id,actor_staff_id,action,route_code,route_name,direction,stops_snapshot) VALUES(?,?,?,?,'CREATED',?,'Fictional','INBOUND','[{},{}]'::jsonb)")){q.setObject(1,UUID.randomUUID());q.setObject(2,f.college());q.setObject(3,route);q.setObject(4,f.staff());q.setString(5,"R-"+route);q.executeUpdate();}
    var attempted=pool.submit(()->{try(var q=other.prepareStatement("UPDATE stops SET name='Changed' WHERE id=?")){q.setObject(1,first);q.executeUpdate();}return true;});
    assertThatThrownBy(()->attempted.get(250,TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);creator.commit();assertThatThrownBy(attempted::get).hasCauseInstanceOf(SQLException.class);other.rollback();
   }
   assertThat(jdbc.queryForObject("SELECT name FROM stops WHERE id=?",String.class,first)).isEqualTo("Fictional stop");
  }
 }
 @Test void uncommittedDirectedRouteCannotAcceptMismatchedSchedule()throws Exception{
  for(int isolation:new int[]{Connection.TRANSACTION_READ_COMMITTED,Connection.TRANSACTION_REPEATABLE_READ}){
   var f=fixture();UUID first=stop(f.college(),"FIRST"),second=stop(f.college(),"SECOND"),route=UUID.randomUUID();
   try(var creator=Objects.requireNonNull(jdbc.getDataSource()).getConnection();var other=Objects.requireNonNull(jdbc.getDataSource()).getConnection();var pool=Executors.newSingleThreadExecutor()){
    creator.setAutoCommit(false);other.setAutoCommit(false);other.setTransactionIsolation(isolation);try(var q=other.createStatement()){q.executeQuery("SELECT count(*) FROM routes").close();}
    try(var q=creator.prepareStatement("INSERT INTO routes(id,college_id,code,name,status,intended_direction) VALUES(?,?,?,'Fictional','ACTIVE','INBOUND')")){q.setObject(1,route);q.setObject(2,f.college());q.setString(3,"R-"+route);q.executeUpdate();}
    try(var q=creator.prepareStatement("INSERT INTO route_stops(id,college_id,route_id,stop_id,stop_order) VALUES(?,?,?,?,?),(?,?,?,?,?)")){q.setObject(1,UUID.randomUUID());q.setObject(2,f.college());q.setObject(3,route);q.setObject(4,first);q.setInt(5,1);q.setObject(6,UUID.randomUUID());q.setObject(7,f.college());q.setObject(8,route);q.setObject(9,second);q.setInt(10,2);q.executeUpdate();}
    try(var q=creator.prepareStatement("INSERT INTO route_events(id,college_id,route_id,actor_staff_id,action,route_code,route_name,direction,stops_snapshot) VALUES(?,?,?,?,'CREATED',?,'Fictional','INBOUND','[{},{}]'::jsonb)")){q.setObject(1,UUID.randomUUID());q.setObject(2,f.college());q.setObject(3,route);q.setObject(4,f.staff());q.setString(5,"R-"+route);q.executeUpdate();}
    var attempted=pool.submit(()->{try(var q=other.prepareStatement("INSERT INTO transport_schedules(id,college_id,route_id,direction,effective_from) VALUES(?,?,?,'OUTBOUND',current_date)")){q.setObject(1,UUID.randomUUID());q.setObject(2,f.college());q.setObject(3,route);q.executeUpdate();}return true;});
    assertThatThrownBy(()->attempted.get(250,TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);creator.commit();assertThatThrownBy(attempted::get).hasCauseInstanceOf(SQLException.class);other.rollback();
   }
   assertThat(jdbc.queryForObject("SELECT count(*) FROM transport_schedules WHERE route_id=?",Integer.class,route)).isZero();
  }
 }
}
