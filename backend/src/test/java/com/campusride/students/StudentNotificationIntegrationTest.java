package com.campusride.students;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.assertj.core.api.Assertions.*;

@org.springframework.context.annotation.Import(com.campusride.testing.PostgresTestSupport.class)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties="verification.notifications=true")
class StudentNotificationIntegrationTest {
 @Autowired @org.springframework.beans.factory.annotation.Qualifier("fixtureJdbc") JdbcTemplate jdbc; @Autowired StudentNotificationService service; @Autowired PasswordEncoder passwords; @org.springframework.boot.test.web.server.LocalServerPort int port;
 record Student(UUID college,UUID user,UUID profile) {}
 Student student(UUID college) {
  UUID user=UUID.randomUUID(),profile=UUID.randomUUID();String suffix=user.toString();
  jdbc.update("INSERT INTO users(id,college_id,email,status,password_hash,email_verified_at) VALUES(?,?,?,'ACTIVE',?,now())",user,college,suffix+"@example.test",passwords.encode("fictional testing password"));
  jdbc.update("INSERT INTO student_profiles(id,college_id,user_id,student_number,display_name,eligibility) VALUES(?,?,?,?,?,'APPROVED')",profile,college,user,suffix,"Fictional Student");
  jdbc.update("INSERT INTO user_roles(college_id,user_id,role_code) VALUES(?,?,'STUDENT')",college,user);return new Student(college,user,profile);
 }
 UUID college() { UUID id=UUID.randomUUID();jdbc.update("INSERT INTO colleges(id,code,name,status,timezone) VALUES(?,?,?,'ACTIVE','UTC')",id,id.toString(),"Fictional College");return id; }
 UUID notice(UUID college,String audience,UUID route,UUID student,String key) { UUID id=UUID.randomUUID();jdbc.update("INSERT INTO transport_notices(id,college_id,idempotency_key,title,message,audience,route_id,student_profile_id) VALUES(?,?,?,'Notice','Plain text',?,?,?)",id,college,key,audience,route,student);return id; }
 void publish(UUID id) { jdbc.update("UPDATE transport_notices SET status='PUBLISHED' WHERE id=?",id); }
 @Test void collegeStudentIsolationReadIdempotenceAndHistory() {
  UUID a=college(),b=college();Student alice=student(a),bob=student(a),other=student(b);
  UUID draft=notice(a,"COLLEGE",null,null,"college");assertThat(service.list(alice.user(),null,20).items()).isEmpty();publish(draft);
  UUID personal=notice(a,"STUDENT",null,alice.profile(),"personal");publish(personal);
  var page=service.list(alice.user(),null,1);assertThat(page.items()).hasSize(1);assertThat(page.unreadCount()).isEqualTo(2);assertThat(page.nextCursor()).isNotNull();assertThat(service.list(alice.user(),page.nextCursor(),1).items()).hasSize(1);
  assertThat(service.list(bob.user(),null,20).items()).hasSize(1);assertThat(service.list(other.user(),null,20).items()).isEmpty();
  var id=page.items().getFirst().id();service.markRead(alice.user(),id);var read=service.list(alice.user(),null,20).items().stream().filter(i->i.id().equals(id)).findFirst().orElseThrow().readAt();service.markRead(alice.user(),id);assertThat(service.list(alice.user(),null,20).items().stream().filter(i->i.id().equals(id)).findFirst().orElseThrow().readAt()).isEqualTo(read);
  assertThatThrownBy(()->service.markRead(other.user(),id)).hasMessageContaining("404");assertThatThrownBy(()->service.list(alice.user(),"bad cursor",20)).hasMessageContaining("400");
  assertThatThrownBy(()->jdbc.update("UPDATE transport_notices SET message='changed' WHERE id=?",draft)).isInstanceOf(DataAccessException.class);
  assertThatThrownBy(()->jdbc.update("DELETE FROM student_notification_deliveries WHERE id=?",id)).isInstanceOf(DataAccessException.class);
  assertThatThrownBy(()->notice(a,"STUDENT",null,other.profile(),"wrong-college")).isInstanceOf(DataAccessException.class);
  assertThatThrownBy(()->notice(a,"COLLEGE",null,null,"college")).isInstanceOf(DataAccessException.class);
 }
 @Test void routeSnapshotUsesCurrentDateAndDoesNotDuplicateDirections() {
  UUID c=college();Student alice=student(c),bob=student(c);UUID route=UUID.randomUUID(),bus=UUID.randomUUID(),stop1=UUID.randomUUID(),stop2=UUID.randomUUID(),rs1=UUID.randomUUID(),rs2=UUID.randomUUID();
  jdbc.update("INSERT INTO routes(id,college_id,code,name,status) VALUES(?,?,?,?,'ACTIVE')",route,c,route.toString(),"Route");jdbc.update("INSERT INTO buses(id,college_id,code,display_name,capacity,status) VALUES(?,?,?, ?,10,'ACTIVE')",bus,c,bus.toString(),"Bus");
  jdbc.update("INSERT INTO stops(id,college_id,code,name,status) VALUES(?,?,?,?,'ACTIVE'),(?,?,?,?,'ACTIVE')",stop1,c,stop1.toString(),"First",stop2,c,stop2.toString(),"Second");jdbc.update("INSERT INTO route_stops(id,college_id,route_id,stop_id,stop_order) VALUES(?,?,?,?,1),(?,?,?,?,2)",rs1,c,route,stop1,rs2,c,route,stop2);
  for(String direction:new String[]{"INBOUND","OUTBOUND"}) jdbc.update("INSERT INTO student_bus_assignments(id,college_id,student_profile_id,bus_id,route_id,boarding_route_stop_id,alighting_route_stop_id,direction,valid_from) VALUES(?,?,?,?,?,?,?,?,?)",UUID.randomUUID(),c,alice.profile(),bus,route,rs1,rs2,direction,java.sql.Date.valueOf(LocalDate.now(java.time.ZoneOffset.UTC)));
  jdbc.update("INSERT INTO student_bus_assignments(id,college_id,student_profile_id,bus_id,route_id,boarding_route_stop_id,alighting_route_stop_id,direction,valid_from) VALUES(?,?,?,?,?,?,?,?,?)",UUID.randomUUID(),c,bob.profile(),bus,route,rs1,rs2,"INBOUND",java.sql.Date.valueOf(LocalDate.now(java.time.ZoneOffset.UTC).plusDays(1)));
  UUID n=notice(c,"ROUTE",route,null,"route");publish(n);assertThat(service.list(alice.user(),null,20).items()).hasSize(1);assertThat(service.list(bob.user(),null,20).items()).isEmpty();
 }
 @Test void concurrentPublicationIsAtomicAndIdempotent() throws Exception {
  UUID college=college();Student student=student(college);var gate=new java.util.concurrent.CountDownLatch(1);
  try(var executor=java.util.concurrent.Executors.newFixedThreadPool(4)) {
   var results=new java.util.ArrayList<java.util.concurrent.Future<?>>();
   for(int i=0;i<4;i++) results.add(executor.submit(()->{gate.await();new org.springframework.transaction.support.TransactionTemplate(new org.springframework.jdbc.datasource.DataSourceTransactionManager(jdbc.getDataSource())).executeWithoutResult(tx->{UUID id=UUID.randomUUID();int inserted=jdbc.update("INSERT INTO transport_notices(id,college_id,idempotency_key,title,message,audience) VALUES(?,?,?,'Notice','Plain text','COLLEGE') ON CONFLICT (college_id,idempotency_key) DO NOTHING",id,college,"concurrent");if(inserted==1)publish(id);});return null;}));
   gate.countDown();for(var f:results)f.get();
  }
  assertThat(jdbc.queryForObject("SELECT count(*) FROM transport_notices WHERE college_id=? AND idempotency_key='concurrent'",Integer.class,college)).isEqualTo(1);
  assertThat(service.list(student.user(),null,20).items()).hasSize(1);
  UUID draft=notice(college,"COLLEGE",null,null,"rolled-back");
  try {new org.springframework.transaction.support.TransactionTemplate(new org.springframework.jdbc.datasource.DataSourceTransactionManager(jdbc.getDataSource())).executeWithoutResult(tx->{publish(draft);throw new IllegalStateException("rollback");});} catch(IllegalStateException expected) { /* transaction intentionally rolled back */ }
  assertThat(jdbc.queryForObject("SELECT status FROM transport_notices WHERE id=?",String.class,draft)).isEqualTo("DRAFT");assertThat(service.list(student.user(),null,20).items()).hasSize(1);
 }

 java.net.http.HttpResponse<String> request(java.net.http.HttpClient client,String method,String path,String body,String token) throws Exception {
  var request=java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://127.0.0.1:"+port+path));
  if(token!=null)request.header("X-CSRF-TOKEN",token);if(body!=null)request.header("Content-Type","application/json");
  return client.send(request.method(method,body==null?java.net.http.HttpRequest.BodyPublishers.noBody():java.net.http.HttpRequest.BodyPublishers.ofString(body)).build(),java.net.http.HttpResponse.BodyHandlers.ofString());
 }
 String csrf(java.net.http.HttpClient client) throws Exception {
  var response=request(client,"GET","/api/v1/auth/csrf",null,null);
  var match=java.util.regex.Pattern.compile("\"token\":\"([^\"]+)\"").matcher(response.body());assertThat(match.find()).isTrue();return match.group(1);
 }
 java.net.http.HttpClient login(Student student) throws Exception {
  var client=java.net.http.HttpClient.newBuilder().cookieHandler(new java.net.CookieManager(null,java.net.CookiePolicy.ACCEPT_ALL)).build();
  String email=jdbc.queryForObject("SELECT email FROM users WHERE id=?",String.class,student.user());
  assertThat(request(client,"POST","/api/v1/auth/login","{\"email\":\""+email+"\",\"password\":\"fictional testing password\"}",csrf(client)).statusCode()).isEqualTo(200);return client;
 }
 @Test void httpEnforcesSessionCsrfOwnershipAndNoStore() throws Exception {
  UUID college=college();Student alice=student(college),bob=student(college);UUID n=notice(college,"STUDENT",null,alice.profile(),"private");publish(n);
  UUID id=service.list(alice.user(),null,20).items().getFirst().id();var anon=java.net.http.HttpClient.newHttpClient();var first=login(alice);var second=login(bob);
  String path="/api/v1/students/me/notifications/"+id+"/read";
  assertThat(request(anon,"GET","/api/v1/students/me/notifications",null,null).statusCode()).isEqualTo(401);
  var listing=request(first,"GET","/api/v1/students/me/notifications",null,null);assertThat(listing.statusCode()).isEqualTo(200);assertThat(listing.headers().firstValue("cache-control")).hasValueSatisfying(v->assertThat(v).contains("no-store"));
  assertThat(request(first,"POST",path,null,null).statusCode()).isEqualTo(403);
  assertThat(request(second,"POST",path,null,csrf(second)).statusCode()).isEqualTo(404);
  assertThat(request(second,"POST","/api/v1/students/me/notifications/"+UUID.randomUUID()+"/read",null,csrf(second)).statusCode()).isEqualTo(404);
  assertThat(request(first,"POST",path,null,csrf(first)).statusCode()).isEqualTo(204);
  jdbc.update("UPDATE student_profiles SET eligibility='REVOKED' WHERE id=?",alice.profile());assertThat(request(first,"GET","/api/v1/students/me/notifications",null,null).statusCode()).isEqualTo(401);
 }

}
