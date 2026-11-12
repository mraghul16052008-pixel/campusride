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

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties="verification.transport=true")
class TransportIntegrationTest {
 @Autowired JdbcTemplate jdbc; @Autowired PasswordEncoder passwords; @Autowired TransactionTemplate transactions; @LocalServerPort int port;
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
  var my=request(alice,"GET","/api/v1/students/me/assignments?studentId="+b.profile(),null,null);assertThat(my.statusCode()).isEqualTo(200);assertThat(my.body()).contains("Fictional Bus").contains("INBOUND").contains("\"outbound\":null");
  var theirs=request(other,"GET","/api/v1/students/me/assignments?studentId="+a.profile(),null,null);assertThat(theirs.statusCode()).isEqualTo(200);assertThat(theirs.body()).contains("\"inbound\":null").doesNotContain("Fictional Bus");
  assertThat(request(alice,"GET","/api/v1/students/me/route?direction=OUTBOUND",null,null).statusCode()).isEqualTo(404);
  assertThat(request(alice,"GET","/api/v1/students/me/route?direction=INBOUND",null,null).body()).contains("First Stop","Final Stop");
  jdbc.update("UPDATE buses SET status='MAINTENANCE' WHERE id=?",a.bus());
  assertThat(request(alice,"GET","/api/v1/students/me/assignments",null,null).body()).contains("MAINTENANCE");
  jdbc.update("UPDATE student_profiles SET eligibility='REVOKED' WHERE id=?",a.profile());
  assertThat(request(alice,"GET","/api/v1/students/me/assignments",null,null).statusCode()).isEqualTo(401);
 }
}
