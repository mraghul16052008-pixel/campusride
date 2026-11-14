package com.campusride.fees;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.*;
@org.springframework.context.annotation.Import(com.campusride.testing.PostgresTestSupport.class)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT, properties="verification.fee.status=true")
class FeeStatusIntegrationTest {
 @Autowired @org.springframework.beans.factory.annotation.Qualifier("fixtureJdbc") JdbcTemplate jdbc;FeeStatusRecordingService service; @Autowired @org.springframework.beans.factory.annotation.Qualifier("fixtureTransactions") org.springframework.transaction.support.TransactionTemplate setupTransactions; @Autowired org.springframework.security.crypto.password.PasswordEncoder passwords; @org.springframework.boot.test.web.server.LocalServerPort int port;
 @org.junit.jupiter.api.BeforeEach void trustedSetupRecorder(){
  // College-controlled fictional setup is deliberately separate from request privileges.
  service=new FeeStatusRecordingService(jdbc){@Override public UUID record(Input input){return setupTransactions.execute(status->super.record(input));}};
 }
 record Student(UUID college,UUID profile) {}
 Student student() {UUID c=UUID.randomUUID(),u=UUID.randomUUID(),s=UUID.randomUUID();jdbc.update("INSERT INTO colleges(id,code,name,status,timezone) VALUES(?,?,?,'ACTIVE','UTC')",c,c.toString(),"Fictional College");jdbc.update("INSERT INTO users(id,college_id,email,status) VALUES(?,?,?,'PENDING')",u,c,u+"@example.test");jdbc.update("INSERT INTO student_profiles(id,college_id,user_id,student_number,display_name,eligibility) VALUES(?,?,?,?,?,'APPROVED')",s,c,u,s.toString(),"Fictional Student");return new Student(c,s);}
 FeeStatusRecordingService.Input input(Student s,String key,String status,String fee,String paid,String out,String reason) {return new FeeStatusRecordingService.Input(s.college(),s.profile(),"period","Fictional period",status,fee,paid,out,null,null,reason,"TEST",key);}
 @Test void missingValuesAndAllStatusesAndContradictions() {
  for(String status:new String[]{"PAID","PARTIALLY_PAID","UNPAID","NOT_AVAILABLE"}) {Student s=student();UUID id=service.record(input(s,"status",status,null,null,null,null));assertThat(jdbc.queryForObject("SELECT status FROM student_fee_status_records WHERE id=?",String.class,id)).isEqualTo(status);assertThat(jdbc.queryForObject("SELECT fee_amount FROM student_fee_status_records WHERE id=?",java.math.BigDecimal.class,id)).isNull();}
  Student s=student();assertThatThrownBy(()->service.record(input(s,"bad1","PAID","100.00","40.00",null,null))).isInstanceOf(DataAccessException.class);
  assertThatThrownBy(()->service.record(input(s,"bad2","UNPAID","100.00","1.00",null,null))).isInstanceOf(DataAccessException.class);
  assertThatThrownBy(()->service.record(input(s,"bad3","PARTIALLY_PAID","100.00","0.00",null,null))).isInstanceOf(DataAccessException.class);
  assertThatThrownBy(()->service.record(input(s,"bad4","PAID","1.005",null,null,null))).isInstanceOf(IllegalArgumentException.class);
  assertThatThrownBy(()->service.record(input(s,"bad5","UNPAID","0.00","0.00",null,null))).isInstanceOf(DataAccessException.class);
  assertThat(service.record(input(s,"zero","PAID","0.00","0.00","0.00",null))).isNotNull();
 }
 @Test void historyIsImmutableAndRetriesAreIdempotent() {
  Student s=student();var first=input(s,"key","UNPAID","100.00","0.00",null,null);UUID id=service.record(first);assertThat(service.record(first)).isEqualTo(id);
  assertThatThrownBy(()->service.record(input(s,"key","PAID","100.00","100.00",null,null))).isInstanceOf(IllegalArgumentException.class);
  UUID second=service.record(input(s,"second","PAID","100.00","100.00",null,"College correction"));assertThat(jdbc.queryForObject("SELECT supersedes_id FROM student_fee_status_records WHERE id=?",UUID.class,second)).isEqualTo(id);
  assertThatThrownBy(()->jdbc.update("UPDATE student_fee_status_records SET status='PAID' WHERE id=?",id)).isInstanceOf(DataAccessException.class);
  assertThatThrownBy(()->jdbc.update("DELETE FROM student_fee_status_records WHERE id=?",id)).isInstanceOf(DataAccessException.class);
  Student other=student();assertThatThrownBy(()->jdbc.update("INSERT INTO student_fee_status_records(id,college_id,student_profile_id,period_key,period_label,status,version,source,source_key,payload_fingerprint) VALUES(?,?,?,?,?,'UNPAID',1,'TEST',?,?)",UUID.randomUUID(),other.college(),s.profile(),"x","x","key","a".repeat(64))).isInstanceOf(DataAccessException.class);
 }
 @Test void concurrentIdenticalRetriesAndCorrections() throws Exception {
  Student s=student();var initial=input(s,"one","UNPAID","100.00","0.00",null,null);var start=new CountDownLatch(1);
  try(var pool=Executors.newFixedThreadPool(2)) {var a=pool.submit(()->{start.await();return service.record(initial);});var b=pool.submit(()->{start.await();return service.record(initial);});start.countDown();assertThat(a.get()).isEqualTo(b.get());}
  var gate=new CountDownLatch(1);try(var pool=Executors.newFixedThreadPool(2)) {var a=pool.submit(()->{gate.await();return service.record(input(s,"two","PAID","100.00","100.00",null,"Correction A"));});var b=pool.submit(()->{gate.await();return service.record(input(s,"three","PARTIALLY_PAID","100.00","40.00",null,"Correction B"));});gate.countDown();assertThat(a.get()).isNotEqualTo(b.get());}
  assertThat(jdbc.queryForObject("SELECT count(*) FROM student_fee_status_records WHERE student_profile_id=?",Integer.class,s.profile())).isEqualTo(3);
  assertThat(jdbc.queryForObject("SELECT max(version) FROM student_fee_status_records WHERE student_profile_id=?",Integer.class,s.profile())).isEqualTo(3);
 }
 java.net.http.HttpResponse<String> request(java.net.http.HttpClient client,String method,String path,String body,String token) throws Exception {
  var b=java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://127.0.0.1:"+port+path));if(token!=null)b.header("X-CSRF-TOKEN",token);if(body!=null)b.header("Content-Type","application/json");return client.send(b.method(method,body==null?java.net.http.HttpRequest.BodyPublishers.noBody():java.net.http.HttpRequest.BodyPublishers.ofString(body)).build(),java.net.http.HttpResponse.BodyHandlers.ofString());
 }
 @Test void studentApiUsesSessionOwnershipAndIsNotCacheable() throws Exception {
  Student s=student(),other=student();UUID user=jdbc.queryForObject("SELECT user_id FROM student_profiles WHERE id=?",UUID.class,s.profile());String email=jdbc.queryForObject("SELECT email FROM users WHERE id=?",String.class,user);
  jdbc.update("UPDATE users SET status='ACTIVE',password_hash=?,email_verified_at=now() WHERE id=?",passwords.encode("fictional testing password"),user);jdbc.update("INSERT INTO user_roles(college_id,user_id,role_code) VALUES(?,?,'STUDENT')",s.college(),user);
  service.record(input(other,"other","PAID","100.00","100.00",null,null));
  var client=java.net.http.HttpClient.newBuilder().cookieHandler(new java.net.CookieManager(null,java.net.CookiePolicy.ACCEPT_ALL)).build();assertThat(request(client,"GET","/api/v1/students/me/fee-status",null,null).statusCode()).isEqualTo(401);
  var csrf=request(client,"GET","/api/v1/auth/csrf",null,null);var matcher=java.util.regex.Pattern.compile("\"token\":\"([^\"]+)\"").matcher(csrf.body());assertThat(matcher.find()).isTrue();
  assertThat(request(client,"POST","/api/v1/auth/login","{\"email\":\""+email+"\",\"password\":\"fictional testing password\"}",matcher.group(1)).statusCode()).isEqualTo(200);
  var empty=request(client,"GET","/api/v1/students/me/fee-status?studentId="+other.profile(),null,null);assertThat(empty.statusCode()).isEqualTo(200);assertThat(empty.body()).contains("NOT_AVAILABLE").doesNotContain("100.00");assertThat(empty.headers().firstValue("cache-control")).hasValueSatisfying(v->assertThat(v).contains("no-store"));
  service.record(input(s,"own","UNPAID","100.00","0.00",null,null));assertThat(request(client,"GET","/api/v1/students/me/fee-status",null,null).body()).contains("UNPAID","100.00","CALCULATED");
  jdbc.update("UPDATE student_profiles SET eligibility='REVOKED' WHERE id=?",s.profile());assertThat(request(client,"GET","/api/v1/students/me/fee-status",null,null).statusCode()).isEqualTo(401);
 }

}
