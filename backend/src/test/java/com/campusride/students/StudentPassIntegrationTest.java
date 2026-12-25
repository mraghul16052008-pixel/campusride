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
import org.junit.jupiter.api.RepeatedTest;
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
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties="verification.pass=true")
@org.springframework.test.annotation.DirtiesContext(classMode=org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class StudentPassIntegrationTest {
 @Autowired StudentPassService passes; @Autowired StudentTransportService transport; @Autowired StudentScheduleService schedules; @Autowired @org.springframework.beans.factory.annotation.Qualifier("fixtureJdbc") JdbcTemplate jdbc; @Autowired PasswordEncoder passwords; @Autowired @org.springframework.beans.factory.annotation.Qualifier("fixtureTransactions") TransactionTemplate transactions; @LocalServerPort int port;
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
 private StudentTransportService.Assignment assignment(Fixture f,LocalDate today) {
  assign(f,f.profile(),f.bus(),f.route(),f.first(),f.last(),"INBOUND",today,null);
  UUID user=jdbc.queryForObject("SELECT user_id FROM student_profiles WHERE id=?",UUID.class,f.profile());
  return transport.assignments(user).inbound();
 }
 private String csrf(HttpClient client) throws Exception {
  var response=request(client,"GET","/api/v1/auth/csrf",null,null);var m=Pattern.compile("\\\"token\\\":\\\"([^\\\"]+)\\\"").matcher(response.body());assertThat(m.find()).isTrue();return m.group(1);
 }
 private String credential(HttpResponse<String> response) {
  assertThat(response.statusCode()).isEqualTo(200);assertThat(response.headers().firstValue("cache-control")).hasValueSatisfying(v->assertThat(v).contains("no-store"));
  var m=Pattern.compile("\\\"credential\\\":\\\"([^\\\"]+)\\\"").matcher(response.body());assertThat(m.find()).isTrue();return m.group(1);
 }
 @Test void passIssuesHashOnlyAndRejectsTamperingRevocationAndSessionLogout() throws Exception {
  Fixture f=fixture(3), other=fixture(3);LocalDate today=LocalDate.now(ZoneOffset.UTC);assignment(f,today);HttpClient alice=login(f), bob=login(other);
  assertThat(request(HttpClient.newHttpClient(),"GET","/api/v1/students/me/pass",null,null).statusCode()).isEqualTo(401);
  assertThat(request(alice,"POST","/api/v1/students/me/pass/credentials","{}",null).statusCode()).isEqualTo(403);
  assertThat(request(bob,"POST","/api/v1/students/me/pass/credentials","{}",csrf(bob)).statusCode()).isEqualTo(409);
  assertThat(request(bob,"GET","/api/v1/students/me/pass?studentId="+f.profile(),null,null).body()).doesNotContain("Fictional Bus").contains("\"eligible\":false");
  var response=request(alice,"POST","/api/v1/students/me/pass/credentials","{}",csrf(alice));String token=credential(response);
  assertThat(token.matches("CR1\\.[A-Za-z0-9_-]{43}")).isTrue();assertThat(java.util.Base64.getUrlDecoder().decode(token.substring(4)).length).isEqualTo(32);assertThat(passes.verify(token)).isPresent();assertThat(passes.verify(token).orElseThrow().collegeId()).isEqualTo(f.college());
  String altered=token.substring(0,4)+(token.charAt(4)=='A'?'B':'A')+token.substring(5);
  assertThat(passes.verify(altered)).isEmpty();assertThat(passes.verify(token+"x")).isEmpty();assertThat(passes.verify("CR1."+"a".repeat(43))).isEmpty();var expires=jdbc.queryForObject("SELECT expires_at FROM student_pass_credentials WHERE token_hash=?",java.sql.Timestamp.class,StudentPassService.hash(token)).toInstant();
  assertThat(passes.verifyAt(token,expires)).isEmpty();assertThat(passes.verifyAt(token,java.time.Instant.now().plusSeconds(61))).isEmpty();
  assertThat(jdbc.queryForObject("SELECT token_hash FROM student_pass_credentials WHERE college_id=?",String.class,f.college()).equals(StudentPassService.hash(token))).isTrue();
  String revoked=credential(request(alice,"POST","/api/v1/students/me/pass/credentials","{}",csrf(alice)));
  jdbc.update("UPDATE student_pass_credentials SET revoked_at=now() WHERE token_hash=?",StudentPassService.hash(revoked));assertThat(passes.verify(revoked)).isEmpty();
  assertThat(request(alice,"GET","/api/v1/students/me/pass/verify?token=ignored",null,null).statusCode()).isNotEqualTo(200);
  assertThat(request(alice,"POST","/api/v1/auth/logout",null,csrf(alice)).statusCode()).isEqualTo(204);assertThat(passes.verify(token)).isEmpty();
 }
 @RepeatedTest(8) void passConcurrentIssuanceCapsActiveTokensAndThrottles() throws Exception {
  Fixture f=fixture(3);assignment(f,LocalDate.now(ZoneOffset.UTC));HttpClient client=login(f);String csrf=csrf(client);
  try(var executor=Executors.newFixedThreadPool(5)) {
   var start=new CountDownLatch(1);var futures=new java.util.ArrayList<java.util.concurrent.Future<HttpResponse<String>>>();
   for(int i=0;i<5;i++) futures.add(executor.submit(()->{start.await();return request(client,"POST","/api/v1/students/me/pass/credentials","{}",csrf);}));
   start.countDown();java.util.Set<String> unique=new java.util.HashSet<>();for(var future:futures) unique.add(credential(future.get()));assertThat(unique.size()).isEqualTo(5);
   assertThat(unique.stream().filter(t->passes.verify(t).isPresent()).count()).isEqualTo(2);
  }
  assertThat(jdbc.queryForObject("SELECT count(*) FROM student_pass_credentials WHERE college_id=? AND revoked_at IS NULL AND expires_at>now()",Integer.class,f.college())).isEqualTo(2);
  for(int i=0;i<5;i++) assertThat(request(client,"POST","/api/v1/students/me/pass/credentials","{}",csrf).statusCode()).isEqualTo(200);
  assertThat(request(client,"POST","/api/v1/students/me/pass/credentials","{}",csrf).statusCode()).isEqualTo(429);
  assertThat(jdbc.queryForObject("SELECT version FROM pass_session_guards WHERE college_id=? AND student_profile_id=?",Long.class,f.college(),f.profile())).isEqualTo(10L);
 }
 @Test void passVerifierRechecksStudentEligibilityAndTenantIntegrity() throws Exception {
  Fixture f=fixture(3), other=fixture(3);assignment(f,LocalDate.now(ZoneOffset.UTC));HttpClient client=login(f);
  String token=credential(request(client,"POST","/api/v1/students/me/pass/credentials","{}",csrf(client)));
  assertThatThrownBy(()->jdbc.update("UPDATE student_pass_credentials SET college_id=? WHERE college_id=?",other.college(),f.college())).isInstanceOf(DataIntegrityViolationException.class);
  jdbc.update("UPDATE student_profiles SET eligibility='REVOKED' WHERE id=?",f.profile());assertThat(passes.verify(token)).isEmpty();
  assertThat(request(client,"GET","/api/v1/students/me/pass",null,null).statusCode()).isEqualTo(401);
 }

 @Test void passStopsVerifyingWhenCurrentAssignmentIsClosed() throws Exception {
  Fixture f=fixture(3);LocalDate today=LocalDate.now(ZoneOffset.UTC);
  assign(f,f.profile(),f.bus(),f.route(),f.first(),f.last(),"INBOUND",today.minusDays(1),null);
  HttpClient client=login(f);String token=credential(request(client,"POST","/api/v1/students/me/pass/credentials","{}",csrf(client)));
  assertThat(passes.verify(token)).isPresent();
  jdbc.update("UPDATE student_bus_assignments SET valid_through=? WHERE student_profile_id=?",Date.valueOf(today.minusDays(1)),f.profile());
  assertThat(passes.verify(token)).isEmpty();assertThat(request(client,"POST","/api/v1/students/me/pass/credentials","{}",csrf(client)).statusCode()).isEqualTo(409);
 }

 @Test
 void suspendedAccountImmediatelyInvalidatesPass() throws Exception {
  Fixture f=fixture(3);assignment(f,LocalDate.now(ZoneOffset.UTC));HttpClient client=login(f);
  String token=credential(request(client,"POST","/api/v1/students/me/pass/credentials","{}",csrf(client)));assertThat(passes.verify(token)).isPresent();
  jdbc.update("UPDATE users SET status='SUSPENDED' WHERE id=(SELECT user_id FROM student_profiles WHERE id=?)",f.profile());
  assertThat(passes.verify(token)).isEmpty();assertThat(request(client,"GET","/api/v1/students/me/pass",null,null).statusCode()).isEqualTo(401);
 }

 @Test void removingStudentRoleImmediatelyInvalidatesCredential() throws Exception {
  Fixture f=fixture(3);assignment(f,LocalDate.now(ZoneOffset.UTC));HttpClient client=login(f);
  String token=credential(request(client,"POST","/api/v1/students/me/pass/credentials","{}",csrf(client)));assertThat(passes.verify(token)).isPresent();
  jdbc.update("DELETE FROM user_roles WHERE user_id=(SELECT user_id FROM student_profiles WHERE id=?) AND role_code='STUDENT'",f.profile());
  assertThat(passes.verify(token)).isEmpty();
 }

}
