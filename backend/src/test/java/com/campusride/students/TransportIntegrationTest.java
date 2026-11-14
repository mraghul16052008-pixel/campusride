package com.campusride.students;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Date;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionTemplate;
import static org.assertj.core.api.Assertions.*;

@org.springframework.context.annotation.Import(com.campusride.testing.PostgresTestSupport.class)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties="verification.transport=true")
class TransportIntegrationTest {
 @Autowired StudentTransportService transport; @Autowired StudentScheduleService schedules; @Autowired @org.springframework.beans.factory.annotation.Qualifier("fixtureJdbc") JdbcTemplate jdbc; @Autowired PasswordEncoder passwords; @Autowired @org.springframework.beans.factory.annotation.Qualifier("fixtureTransactions") TransactionTemplate transactions; @LocalServerPort int port;
 private record Fixture(UUID college,UUID profile,UUID bus,UUID route,UUID first,UUID last,String email) {}
 private Fixture fixture(int capacity) {
  String suffix=UUID.randomUUID().toString(); UUID college=UUID.randomUUID(),user=UUID.randomUUID(),profile=UUID.randomUUID(),bus=UUID.randomUUID(),route=UUID.randomUUID(),first=UUID.randomUUID(),last=UUID.randomUUID();
  String email="transport-"+suffix+"@example.test";
  jdbc.update("INSERT INTO colleges(id,code,name,status,timezone) VALUES(?,?,?,'ACTIVE','UTC')",college,"c-"+suffix,"Fictional College");
  jdbc.update("INSERT INTO users(id,college_id,email,status,password_hash,email_verified_at) VALUES(?,?,?,'ACTIVE',?,now())",user,college,email,passwords.encode("fictional passphrase for tests"));
  jdbc.update("INSERT INTO student_profiles(id,college_id,user_id,student_number,display_name,eligibility) VALUES(?,?,?,?,?,'APPROVED')",profile,college,user,"s-"+suffix,"Fictional Student");
  jdbc.update("INSERT INTO user_roles(college_id,user_id,role_code) VALUES(?,?,'STUDENT')",college,user);
  jdbc.update("INSERT INTO buses(id,college_id,code,display_name,capacity,status) VALUES(?,?,?, ?,?,'ACTIVE')",bus,college,"b-"+suffix,"Fictional Bus",capacity);
  jdbc.update("INSERT INTO routes(id,college_id,code,name,status) VALUES(?,?,?,?,'ACTIVE')",route,college,"r-"+suffix,"Fictional Route");
  UUID stop1=UUID.randomUUID(),stop2=UUID.randomUUID();
  jdbc.update("INSERT INTO stops(id,college_id,code,name,status) VALUES(?,?,?,?,'ACTIVE'),(?,?,?,?,'ACTIVE')",stop1,college,"first-"+suffix,"First Stop",stop2,college,"last-"+suffix,"Final Stop");
  jdbc.update("INSERT INTO route_stops(id,college_id,route_id,stop_id,stop_order) VALUES(?,?,?,?,1),(?,?,?,?,2)",first,college,route,stop1,last,college,route,stop2);
  return new Fixture(college,profile,bus,route,first,last,email);
 }
 private UUID additionalStudent(UUID college) {
  String suffix=UUID.randomUUID().toString();UUID user=UUID.randomUUID(),profile=UUID.randomUUID();
  jdbc.update("INSERT INTO users(id,college_id,email,status) VALUES(?,?,?,'PENDING')",user,college,"other-"+suffix+"@example.test");
  jdbc.update("INSERT INTO student_profiles(id,college_id,user_id,student_number,display_name,eligibility) VALUES(?,?,?,?,?,'APPROVED')",profile,college,user,"s-"+suffix,"Other Fictional Student");return profile;
 }
 private void assign(Fixture f, UUID student,UUID bus,UUID route,UUID first,UUID last,String direction,LocalDate from,LocalDate through) {
  jdbc.update("INSERT INTO student_bus_assignments(id,college_id,student_profile_id,bus_id,route_id,boarding_route_stop_id,alighting_route_stop_id,direction,valid_from,valid_through) VALUES(?,?,?,?,?,?,?,?,?,?)",UUID.randomUUID(),f.college(),student,bus,route,first,last,direction,Date.valueOf(from),through==null?null:Date.valueOf(through));
 }
 private HttpResponse<String> request(HttpClient client,String method,String path,String body,String csrf) throws Exception {
  var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path));if(csrf!=null)b.header("X-CSRF-TOKEN",csrf);if(body!=null)b.header("Content-Type","application/json");
  return client.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
 }
 private HttpClient login(Fixture f) throws Exception {
  HttpClient client=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();
  var response=request(client,"GET","/api/v1/auth/csrf",null,null);var m=Pattern.compile("\\\"token\\\":\\\"([^\\\"]+)\\\"").matcher(response.body());assertThat(m.find()).isTrue();
  String body="{\"email\":\""+f.email()+"\",\"password\":\"fictional passphrase for tests\"}";
  assertThat(request(client,"POST","/api/v1/auth/login",body,m.group(1)).statusCode()).isEqualTo(200);return client;
 }
 @Test void profileIsPrivateNoStoreAndReadOnly() throws Exception {
  Fixture first=fixture(2), second=fixture(2);
  jdbc.update("UPDATE student_profiles SET display_name='First Fictional Student' WHERE id=?",first.profile());
  jdbc.update("UPDATE student_profiles SET display_name='Second Fictional Student' WHERE id=?",second.profile());
  HttpClient client=login(first);
  assertThat(request(HttpClient.newHttpClient(),"GET","/api/v1/students/me",null,null).statusCode()).isEqualTo(401);
  var profile=request(client,"GET","/api/v1/students/me?studentId="+second.profile()+"&collegeId="+second.college(),null,null);
  assertThat(profile.statusCode()).isEqualTo(200);assertThat(profile.body()).contains("First Fictional Student").doesNotContain("Second Fictional Student");
  assertThat(profile.headers().firstValue("cache-control")).hasValueSatisfying(v->assertThat(v).contains("no-store"));
  assertThat(request(client,"PATCH","/api/v1/students/me","{\"name\":\"Changed\"}",null).statusCode()).isEqualTo(403);
  var token=Pattern.compile("\\\"token\\\":\\\"([^\\\"]+)\\\"").matcher(request(client,"GET","/api/v1/auth/csrf",null,null).body());assertThat(token.find()).isTrue();
  assertThat(request(client,"PATCH","/api/v1/students/me","{\"name\":\"Changed\"}",token.group(1)).statusCode()).isEqualTo(405);
  assertThat(jdbc.queryForObject("SELECT display_name FROM student_profiles WHERE id=?",String.class,first.profile())).isEqualTo("First Fictional Student");
  jdbc.update("UPDATE student_profiles SET eligibility='REVOKED' WHERE id=?",first.profile());
  assertThat(request(client,"GET","/api/v1/students/me",null,null).statusCode()).isEqualTo(401);
 }
 @Test void tenantConstraintsAndHistory() {
  Fixture a=fixture(3), b=fixture(3);LocalDate today=LocalDate.now(ZoneOffset.UTC);
  assertThatThrownBy(()->assign(a,a.profile(),b.bus(),a.route(),a.first(),a.last(),"INBOUND",today,null)).isInstanceOf(DataIntegrityViolationException.class);
  assertThatThrownBy(()->assign(a,a.profile(),a.bus(),b.route(),b.first(),b.last(),"INBOUND",today,null)).isInstanceOf(DataIntegrityViolationException.class);
  assertThatThrownBy(()->assign(a,a.profile(),a.bus(),a.route(),b.first(),a.last(),"INBOUND",today,null)).isInstanceOf(DataIntegrityViolationException.class);
  assertThatThrownBy(()->assign(a,a.profile(),a.bus(),a.route(),a.last(),a.first(),"INBOUND",today,null)).isInstanceOf(DataIntegrityViolationException.class);
  assertThatThrownBy(()->jdbc.update("INSERT INTO route_stops(id,college_id,route_id,stop_id,stop_order) SELECT ?,?,?,stop_id,99 FROM route_stops WHERE id=?",UUID.randomUUID(),a.college(),a.route(),b.first())).isInstanceOf(DataIntegrityViolationException.class);
  assign(a,a.profile(),a.bus(),a.route(),a.first(),a.last(),"INBOUND",today,null);
  assign(a,a.profile(),a.bus(),a.route(),a.first(),a.last(),"OUTBOUND",today,null);
  assertThatThrownBy(()->assign(a,a.profile(),a.bus(),a.route(),a.first(),a.last(),"INBOUND",today.plusDays(2),null)).isInstanceOf(DataIntegrityViolationException.class);
  assertThatThrownBy(()->jdbc.update("UPDATE routes SET name='Changed' WHERE id=?",a.route())).isInstanceOf(DataIntegrityViolationException.class);
  assertThatThrownBy(()->jdbc.update("UPDATE route_stops SET stop_order=99 WHERE id=?",a.first())).isInstanceOf(DataIntegrityViolationException.class);
  assertThatThrownBy(()->jdbc.update("UPDATE stops SET name='Changed' WHERE id=(SELECT stop_id FROM route_stops WHERE id=?)",a.first())).isInstanceOf(DataIntegrityViolationException.class);
  assertThatThrownBy(()->jdbc.update("DELETE FROM student_bus_assignments WHERE student_profile_id=?",a.profile())).isInstanceOf(DataIntegrityViolationException.class);
  jdbc.update("UPDATE buses SET status='INACTIVE' WHERE id=?",a.bus());
  assertThatThrownBy(()->assign(a,additionalStudent(a.college()),a.bus(),a.route(),a.first(),a.last(),"INBOUND",today,null)).isInstanceOf(DataIntegrityViolationException.class);
 }
 @Test void inclusiveDatesCanBeClosedWithoutRewritingHistory() {
  Fixture f=fixture(3); LocalDate today=LocalDate.now(ZoneOffset.UTC);
  assign(f,f.profile(),f.bus(),f.route(),f.first(),f.last(),"INBOUND",today.minusDays(2),today.plusDays(5));
  assertThatThrownBy(()->assign(f,f.profile(),f.bus(),f.route(),f.first(),f.last(),"INBOUND",today.plusDays(5),null)).isInstanceOf(DataIntegrityViolationException.class);
  jdbc.update("UPDATE student_bus_assignments SET valid_through=? WHERE student_profile_id=?",Date.valueOf(today),f.profile());
  assign(f,f.profile(),f.bus(),f.route(),f.first(),f.last(),"INBOUND",today.plusDays(1),null);
  assertThat(jdbc.queryForObject("SELECT count(*) FROM student_bus_assignments WHERE student_profile_id=?",Integer.class,f.profile())).isEqualTo(2);
  assertThatThrownBy(()->jdbc.update("UPDATE student_bus_assignments SET valid_through=? WHERE student_profile_id=? AND valid_through IS NOT NULL",Date.valueOf(today.minusDays(2)),f.profile())).isInstanceOf(DataIntegrityViolationException.class);
 }
 @Test void capacityAndConcurrentWriters() throws Exception {
  Fixture f=fixture(1);UUID other=additionalStudent(f.college()); LocalDate today=LocalDate.now(ZoneOffset.UTC);
  try(var executor=Executors.newFixedThreadPool(2)) {
   var start=new CountDownLatch(1);
   var first=executor.submit(()->{start.await();try{transactions.executeWithoutResult(tx->assign(f,f.profile(),f.bus(),f.route(),f.first(),f.last(),"INBOUND",today,null));return true;}catch(DataIntegrityViolationException e){return false;}});
   var second=executor.submit(()->{start.await();try{transactions.executeWithoutResult(tx->assign(f,other,f.bus(),f.route(),f.first(),f.last(),"INBOUND",today,null));return true;}catch(DataIntegrityViolationException e){return false;}});
   start.countDown();assertThat(java.util.List.of(first.get(),second.get())).containsExactlyInAnyOrder(true,false);
  }
  assertThat(jdbc.queryForObject("SELECT count(*) FROM student_bus_assignments WHERE bus_id=?",Integer.class,f.bus())).isEqualTo(1);
 }
 @Test void apiUsesSessionIdentityAndReportsCurrentBusStatus() throws Exception {
  Fixture a=fixture(2), b=fixture(2);LocalDate today=LocalDate.now(ZoneOffset.UTC);assign(a,a.profile(),a.bus(),a.route(),a.first(),a.last(),"INBOUND",today,null);
  HttpClient anonymous=HttpClient.newHttpClient();assertThat(request(anonymous,"GET","/api/v1/students/me/assignments",null,null).statusCode()).isEqualTo(401);
  HttpClient alice=login(a), other=login(b);
  assertThat(request(alice,"GET","/api/v1/students/me",null,null).body()).contains("Fictional Student");
  assertThat(request(alice,"POST","/api/v1/students/me/assignments","{}",null).statusCode()).isEqualTo(403);
  assertThat(request(alice,"GET","/api/v1/students/me/route?direction=UNKNOWN",null,null).statusCode()).isEqualTo(400);
  assertThat(request(anonymous,"GET","/api/v1/students/me/schedules",null,null).statusCode()).isEqualTo(401);
  assertThat(request(other,"GET","/api/v1/students/me/schedules?studentId="+a.profile(),null,null).body()).doesNotContain("Fictional Bus").contains("NO_ASSIGNMENT");
  assertThat(request(alice,"GET","/api/v1/students/me/schedules?studentId="+b.profile(),null,null).body()).contains("Fictional Bus","NO_SCHEDULE");
  var my=request(alice,"GET","/api/v1/students/me/assignments?studentId="+b.profile(),null,null);assertThat(my.statusCode()).isEqualTo(200);assertThat(my.body()).contains("Fictional Bus").contains("INBOUND").contains("\"outbound\":null");
  var theirs=request(other,"GET","/api/v1/students/me/assignments?studentId="+a.profile(),null,null);assertThat(theirs.statusCode()).isEqualTo(200);assertThat(theirs.body()).contains("\"inbound\":null").doesNotContain("Fictional Bus");
  assertThat(request(alice,"GET","/api/v1/students/me/route?direction=OUTBOUND",null,null).statusCode()).isEqualTo(404);
  assertThat(request(alice,"GET","/api/v1/students/me/route?direction=INBOUND",null,null).body()).contains("First Stop","Final Stop");
  jdbc.update("UPDATE buses SET status='MAINTENANCE' WHERE id=?",a.bus());
  assertThat(request(alice,"GET","/api/v1/students/me/assignments",null,null).body()).contains("MAINTENANCE");
  jdbc.update("UPDATE student_profiles SET eligibility='REVOKED' WHERE id=?",a.profile());
  assertThat(request(alice,"GET","/api/v1/students/me/assignments",null,null).statusCode()).isEqualTo(401);
 }
 private UUID draftSchedule(Fixture f, LocalDate from, LocalDate through, int weekday, String firstTime, String lastTime) {
  UUID id=UUID.randomUUID();
  jdbc.update("INSERT INTO transport_schedules(id,college_id,route_id,direction,effective_from,effective_through) VALUES(?,?,?,'INBOUND',?,?)",id,f.college(),f.route(),Date.valueOf(from),through==null?null:Date.valueOf(through));
  jdbc.update("INSERT INTO transport_schedule_days VALUES(?,?,?)",f.college(),id,weekday);
  jdbc.update("INSERT INTO transport_schedule_stop_times VALUES(?,?,?,?,?::time)",f.college(),f.route(),id,f.first(),firstTime);
  if(lastTime!=null) jdbc.update("INSERT INTO transport_schedule_stop_times VALUES(?,?,?,?,?::time)",f.college(),f.route(),id,f.last(),lastTime);
  return id;
 }
 private void publish(UUID id) { jdbc.update("UPDATE transport_schedules SET status='PUBLISHED' WHERE id=?",id); }
 private StudentTransportService.Assignment assignment(Fixture f,LocalDate today) {
  assign(f,f.profile(),f.bus(),f.route(),f.first(),f.last(),"INBOUND",today,null);
  UUID user=jdbc.queryForObject("SELECT user_id FROM student_profiles WHERE id=?",UUID.class,f.profile());
  return transport.assignments(user).inbound();
 }
 @Test void scheduleResolutionUsesControlledDatesAndExceptionPrecedence() {
  Fixture f=fixture(3); LocalDate today=LocalDate.now(ZoneOffset.UTC); var assignment=assignment(f,today);
  LocalDate date=today.plusDays(7); UUID schedule=draftSchedule(f,today,today.plusDays(14),date.getDayOfWeek().getValue(),"08:00",null);
  assertThat(schedules.resolve(f.college(),f.route(),assignment,date).state()).isEqualTo("NO_SCHEDULE");
  publish(schedule);
  var normal=schedules.resolve(f.college(),f.route(),assignment,date); assertThat(normal.state()).isEqualTo("PLANNED");
  assertThat(normal.stops()).hasSize(2);assertThat(normal.stops().getFirst().plannedTime()).isEqualTo(java.time.LocalTime.of(8,0));assertThat(normal.stops().getLast().plannedTime()).isNull();
  assertThat(schedules.resolve(f.college(),f.route(),assignment,date.plusDays(1)).state()).isEqualTo("NO_SERVICE");
  assertThat(schedules.resolve(f.college(),f.route(),assignment,today.plusDays(15)).state()).isEqualTo("NO_SCHEDULE");
  UUID exception=UUID.randomUUID(); LocalDate special=date.plusDays(1);
  jdbc.update("INSERT INTO transport_schedule_exceptions(id,college_id,route_id,direction,service_date,kind,schedule_id,reason) VALUES(?,?,?,'INBOUND',?,'SPECIAL',?,'Exam')",exception,f.college(),f.route(),Date.valueOf(special),schedule);
  jdbc.update("INSERT INTO transport_schedule_exception_stop_times VALUES(?,?,?,?,?::time)",f.college(),f.route(),exception,f.first(),"09:00");
  jdbc.update("UPDATE transport_schedule_exceptions SET status='PUBLISHED' WHERE id=?",exception);
  assertThat(schedules.resolve(f.college(),f.route(),assignment,special).state()).isEqualTo("SPECIAL");
  UUID closure=UUID.randomUUID();jdbc.update("INSERT INTO college_service_closures(id,college_id,service_date,reason) VALUES(?,?,?,'Holiday')",closure,f.college(),Date.valueOf(special));jdbc.update("UPDATE college_service_closures SET status='PUBLISHED' WHERE id=?",closure);
  assertThat(schedules.resolve(f.college(),f.route(),assignment,special).state()).isEqualTo("CLOSED");
  UUID cancel=UUID.randomUUID();jdbc.update("INSERT INTO transport_schedule_exceptions(id,college_id,route_id,direction,service_date,kind) VALUES(?,?,?,'INBOUND',?,'CANCELLED')",cancel,f.college(),f.route(),Date.valueOf(date));jdbc.update("UPDATE transport_schedule_exceptions SET status='PUBLISHED' WHERE id=?",cancel);
  assertThat(schedules.resolve(f.college(),f.route(),assignment,date).state()).isEqualTo("CANCELLED");
  assertThatThrownBy(()->jdbc.update("UPDATE transport_schedule_exceptions SET reason='changed' WHERE id=?",exception)).isInstanceOf(DataIntegrityViolationException.class);
  assertThatThrownBy(()->jdbc.update("UPDATE college_service_closures SET reason='changed' WHERE id=?",closure)).isInstanceOf(DataIntegrityViolationException.class);
  assertThatThrownBy(()->jdbc.update("UPDATE transport_schedule_exception_stop_times SET planned_time='10:00' WHERE exception_id=?",exception)).isInstanceOf(DataIntegrityViolationException.class);
 }
 @Test void scheduleIntegrityRejectsInvalidTimesTenantsAndHistoricalChanges() {
  Fixture f=fixture(3), other=fixture(3);LocalDate today=LocalDate.now(ZoneOffset.UTC);
  UUID bad=draftSchedule(f,today,null,1,"08:00","08:00");
  assertThatThrownBy(()->publish(bad)).isInstanceOf(DataIntegrityViolationException.class);
  jdbc.update("UPDATE transport_schedule_stop_times SET planned_time='07:59' WHERE schedule_id=? AND route_stop_id=?",bad,f.last());
  assertThatThrownBy(()->publish(bad)).isInstanceOf(DataIntegrityViolationException.class);
  jdbc.update("UPDATE transport_schedule_stop_times SET planned_time='08:30' WHERE schedule_id=? AND route_stop_id=?",bad,f.last());publish(bad);
  assertThatThrownBy(()->jdbc.update("UPDATE transport_schedule_stop_times SET planned_time='09:00' WHERE schedule_id=?",bad)).isInstanceOf(DataIntegrityViolationException.class);
  assertThatThrownBy(()->jdbc.update("UPDATE transport_schedules SET effective_from=? WHERE id=?",Date.valueOf(today.minusDays(1)),bad)).isInstanceOf(DataIntegrityViolationException.class);
  assertThatThrownBy(()->jdbc.update("UPDATE transport_schedules SET effective_through=? WHERE id=?",Date.valueOf(today.minusDays(1)),bad)).isInstanceOf(DataIntegrityViolationException.class);
  assertThatThrownBy(()->jdbc.update("UPDATE colleges SET timezone='Asia/Kolkata' WHERE id=?",f.college())).isInstanceOf(DataIntegrityViolationException.class);
  assertThatThrownBy(()->jdbc.update("INSERT INTO transport_schedule_stop_times VALUES(?,?,?,?,?::time)",f.college(),f.route(),bad,other.first(),"09:00")).isInstanceOf(DataIntegrityViolationException.class);
  assertThatThrownBy(()->jdbc.update("UPDATE routes SET name='changed' WHERE id=?",f.route())).isInstanceOf(DataIntegrityViolationException.class);
  assertThatThrownBy(()->jdbc.update("UPDATE route_stops SET stop_order=5 WHERE id=?",f.first())).isInstanceOf(DataIntegrityViolationException.class);
  jdbc.update("UPDATE transport_schedules SET effective_through=? WHERE id=?",Date.valueOf(today.plusDays(5)),bad);
  UUID replacement=draftSchedule(f,today.plusDays(6),null,1,"08:00","08:30");publish(replacement);
 }
 @Test void concurrentSchedulePublicationCannotOverlap() throws Exception {
  Fixture f=fixture(3);LocalDate today=LocalDate.now(ZoneOffset.UTC);
  UUID a=draftSchedule(f,today,null,1,"08:00","08:30"),b=draftSchedule(f,today,null,1,"09:00","09:30");
  try(var executor=Executors.newFixedThreadPool(2)) { var start=new CountDownLatch(1);
   var x=executor.submit(()->{start.await();try{transactions.executeWithoutResult(tx->publish(a));return true;}catch(DataIntegrityViolationException e){return false;}});
   var y=executor.submit(()->{start.await();try{transactions.executeWithoutResult(tx->publish(b));return true;}catch(DataIntegrityViolationException e){return false;}});
   start.countDown();assertThat(java.util.List.of(x.get(),y.get())).containsExactlyInAnyOrder(true,false);
  }
 }

 @Test void draftForeignKeysSpecialValidationAndConfiguration() throws Exception {
  Fixture f=fixture(3), other=fixture(3); LocalDate today=LocalDate.now(ZoneOffset.UTC);
  UUID schedule=draftSchedule(f,today,null,today.getDayOfWeek().getValue(),"08:00",null);
  assertThatThrownBy(()->jdbc.update("INSERT INTO transport_schedule_stop_times VALUES(?,?,?,?,?::time)",f.college(),f.route(),schedule,other.first(),"09:00")).isInstanceOf(DataIntegrityViolationException.class);
  assertThatThrownBy(()->jdbc.update("INSERT INTO transport_schedules(id,college_id,route_id,direction,effective_from) VALUES(?,?,?,'INBOUND',?)",UUID.randomUUID(),f.college(),other.route(),Date.valueOf(today))).isInstanceOf(DataIntegrityViolationException.class);
  assertThatThrownBy(()->jdbc.update("UPDATE transport_schedule_stop_times SET planned_time='24:00' WHERE schedule_id=?",schedule)).isInstanceOf(DataIntegrityViolationException.class);
  publish(schedule);
  UUID special=UUID.randomUUID();jdbc.update("INSERT INTO transport_schedule_exceptions(id,college_id,route_id,direction,service_date,kind,schedule_id) VALUES(?,?,?,'INBOUND',?,'SPECIAL',?)",special,f.college(),f.route(),Date.valueOf(today.plusDays(1)),schedule);
  assertThatThrownBy(()->jdbc.update("UPDATE transport_schedule_exceptions SET status='PUBLISHED' WHERE id=?",special)).isInstanceOf(DataIntegrityViolationException.class);
  jdbc.update("INSERT INTO transport_schedule_exception_stop_times VALUES(?,?,?,?,?::time),(?,?,?,?,?::time)",f.college(),f.route(),special,f.first(),"09:00",f.college(),f.route(),special,f.last(),"09:00");
  assertThatThrownBy(()->jdbc.update("UPDATE transport_schedule_exceptions SET status='PUBLISHED' WHERE id=?",special)).isInstanceOf(DataIntegrityViolationException.class);
  jdbc.update("UPDATE transport_schedule_exception_stop_times SET planned_time='09:30' WHERE exception_id=? AND route_stop_id=?",special,f.last());jdbc.update("UPDATE transport_schedule_exceptions SET status='PUBLISHED' WHERE id=?",special);
  assertThatThrownBy(()->jdbc.update("UPDATE transport_schedules SET effective_through=? WHERE id=?",Date.valueOf(today),schedule)).isInstanceOf(DataIntegrityViolationException.class);
  HttpClient client=login(other);jdbc.update("UPDATE colleges SET timezone=NULL WHERE id=?",other.college());
  assertThat(request(client,"GET","/api/v1/students/me/schedules",null,null).statusCode()).isEqualTo(503);
 }

 @Test void scheduleApiUsesCollegeTimezoneAndIgnoresStudentDateParameters() throws Exception {
  Fixture f=fixture(3);jdbc.update("UPDATE colleges SET timezone='Pacific/Kiritimati' WHERE id=?",f.college());
  HttpClient client=login(f);LocalDate collegeDate=LocalDate.now(java.time.ZoneId.of("Pacific/Kiritimati"));
  var response=request(client,"GET","/api/v1/students/me/schedules?date=2000-01-01",null,null);
  assertThat(response.statusCode()).isEqualTo(200);assertThat(response.body()).contains(collegeDate.toString(),"Pacific/Kiritimati").doesNotContain("2000-01-01");
  assertThat(request(client,"POST","/api/v1/students/me/schedules","{}",null).statusCode()).isEqualTo(403);
 }

 @Test void repeatableReadCannotPublishFromStaleChildSnapshot() throws Exception {
  Fixture f=fixture(3);LocalDate today=LocalDate.now(ZoneOffset.UTC);UUID draft=draftSchedule(f,today,null,1,"08:00",null);
  var repeatable=new TransactionTemplate(transactions.getTransactionManager());repeatable.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_REPEATABLE_READ);
  var snapshot=new CountDownLatch(1);var edited=new CountDownLatch(1);
  try(var executor=Executors.newFixedThreadPool(2)) {
   var publish=executor.submit(()->{try { repeatable.executeWithoutResult(tx->{jdbc.queryForObject("SELECT count(*) FROM transport_schedule_stop_times WHERE schedule_id=?",Integer.class,draft);snapshot.countDown();try {edited.await();} catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);} publish(draft);});return true;}catch(org.springframework.dao.DataAccessException e){return false;}});
   var edit=executor.submit(()->{snapshot.await();try {jdbc.update("INSERT INTO transport_schedule_stop_times VALUES(?,?,?,?,?::time)",f.college(),f.route(),draft,f.last(),"08:00");}finally{edited.countDown();}return true;});
   assertThat(edit.get()).isTrue();assertThat(publish.get()).isFalse();
  }
  assertThat(jdbc.queryForObject("SELECT status FROM transport_schedules WHERE id=?",String.class,draft)).isEqualTo("DRAFT");
 }

 @Test void repeatableReadCannotCloseScheduleOverNewPublishedSpecial() throws Exception {
  Fixture f=fixture(3);LocalDate today=LocalDate.now(ZoneOffset.UTC);UUID schedule=draftSchedule(f,today,null,1,"08:00",null);publish(schedule);
  UUID special=UUID.randomUUID();jdbc.update("INSERT INTO transport_schedule_exceptions(id,college_id,route_id,direction,service_date,kind,schedule_id) VALUES(?,?,?,'INBOUND',?,'SPECIAL',?)",special,f.college(),f.route(),Date.valueOf(today.plusDays(1)),schedule);
  jdbc.update("INSERT INTO transport_schedule_exception_stop_times VALUES(?,?,?,?,?::time)",f.college(),f.route(),special,f.first(),"09:00");
  var repeatable=new TransactionTemplate(transactions.getTransactionManager());repeatable.setIsolationLevel(org.springframework.transaction.TransactionDefinition.ISOLATION_REPEATABLE_READ);
  var snapshot=new CountDownLatch(1);var published=new CountDownLatch(1);
  try(var executor=Executors.newFixedThreadPool(2)) {
   var close=executor.submit(()->{try{repeatable.executeWithoutResult(tx->{jdbc.queryForObject("SELECT status FROM transport_schedules WHERE id=?",String.class,schedule);snapshot.countDown();try{published.await();}catch(InterruptedException e){Thread.currentThread().interrupt();throw new IllegalStateException(e);}jdbc.update("UPDATE transport_schedules SET effective_through=? WHERE id=?",Date.valueOf(today),schedule);});return true;}catch(org.springframework.dao.DataAccessException e){return false;}});
   var publication=executor.submit(()->{snapshot.await();try{jdbc.update("UPDATE transport_schedule_exceptions SET status='PUBLISHED' WHERE id=?",special);}finally{published.countDown();}return true;});
   assertThat(publication.get()).isTrue();assertThat(close.get()).isFalse();
  }
  assertThat(jdbc.queryForObject("SELECT effective_through FROM transport_schedules WHERE id=?",Date.class,schedule)).isNull();
 }

}
