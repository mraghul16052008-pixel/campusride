package com.campusride.feedback;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import static org.assertj.core.api.Assertions.*;
@org.springframework.context.annotation.Import(com.campusride.testing.PostgresTestSupport.class)
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties="verification.feedback=true")
@org.springframework.test.annotation.DirtiesContext(classMode=org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class StudentFeedbackIntegrationTest {
 @Autowired StudentFeedbackService service;@Autowired @org.springframework.beans.factory.annotation.Qualifier("fixtureJdbc") JdbcTemplate jdbc;@Autowired PasswordEncoder passwords;@LocalServerPort int port;
 record Student(UUID college,UUID user,UUID profile,String email){}
 Student student(UUID college){UUID u=UUID.randomUUID(),p=UUID.randomUUID();String email=u+"@example.test";jdbc.update("INSERT INTO users(id,college_id,email,status,password_hash,email_verified_at) VALUES(?,?,?,'ACTIVE',?,now())",u,college,email,passwords.encode("fictional testing password"));jdbc.update("INSERT INTO student_profiles(id,college_id,user_id,student_number,display_name,eligibility) VALUES(?,?,?,?,?,'APPROVED')",p,college,u,p.toString(),"Fictional Student");jdbc.update("INSERT INTO user_roles(college_id,user_id,role_code) VALUES(?,?,'STUDENT')",college,u);return new Student(college,u,p,email);}
 UUID college(){UUID c=UUID.randomUUID();jdbc.update("INSERT INTO colleges(id,code,name,status,timezone) VALUES(?,?,?,'ACTIVE','UTC')",c,c.toString(),"Fictional College");return c;}
 HttpResponse<String> request(HttpClient client,String method,String path,String body,String csrf)throws Exception{var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path));if(body!=null)b.header("Content-Type","application/json");if(csrf!=null)b.header("X-CSRF-TOKEN",csrf);return client.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());}
 String csrf(HttpClient c)throws Exception{var m=Pattern.compile("\\\"token\\\":\\\"([^\\\"]+)\\\"").matcher(request(c,"GET","/api/v1/auth/csrf",null,null).body());assertThat(m.find()).isTrue();return m.group(1);}
 HttpClient login(Student s)throws Exception{var c=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();assertThat(request(c,"POST","/api/v1/auth/login","{\"email\":\""+s.email()+"\",\"password\":\"fictional testing password\"}",csrf(c)).statusCode()).isEqualTo(200);return c;}
 @Test void unicodeValidationAndAllCategories(){
  Student s=student(college());assertThatThrownBy(()->service.submit(s.user(),"OTHER","short",UUID.randomUUID().toString())).hasMessageContaining("400");assertThatThrownBy(()->service.submit(s.user(),"OTHER","\u00a0".repeat(20),UUID.randomUUID().toString())).hasMessageContaining("400");assertThatThrownBy(()->service.submit(s.user(),"OTHER","a".repeat(2001),UUID.randomUUID().toString())).hasMessageContaining("400");assertThatThrownBy(()->service.submit(s.user(),"OTHER","a".repeat(10)+"\uD800",UUID.randomUUID().toString())).hasMessageContaining("400");assertThatThrownBy(()->service.submit(s.user(),"OTHER","a".repeat(10)+"\uDC00",UUID.randomUUID().toString())).hasMessageContaining("400");assertThatThrownBy(()->service.submit(s.user(),"WRONG","valid fictional feedback",UUID.randomUUID().toString())).hasMessageContaining("400");
  String[] types={"BUS_SERVICE","ROUTE_OR_STOP","COMFORT","SAFETY_SUGGESTION","OTHER"};for(int i=0;i<types.length;i++){String value=i==0?"🙂".repeat(10):i==1?"🙂".repeat(2000):"Fictional transport feedback";assertThat(service.submit(s.user(),types[i],value,UUID.randomUUID().toString()).created()).isTrue();}
  assertThat(service.history(s.user(),null,10).feedback()).hasSize(5);
 }
 @Test void ownershipAppendOnlyAndPagination(){
  UUID c=college();Student s=student(c),same=student(c),other=student(college());String key=UUID.randomUUID().toString();assertThat(service.submit(s.user(),"OTHER","Fictional feedback message",key).created()).isTrue();assertThat(service.submit(s.user(),"OTHER","Fictional feedback message",key).created()).isFalse();assertThatThrownBy(()->service.submit(s.user(),"OTHER","Different fictional feedback",key)).hasMessageContaining("409");service.submit(s.user(),"COMFORT","Another fictional comment",UUID.randomUUID().toString());var page=service.history(s.user(),null,1);assertThat(page.feedback()).hasSize(1);assertThat(service.history(s.user(),page.nextCursor(),1).feedback()).hasSize(1);assertThat(service.history(same.user(),null,10).feedback()).isEmpty();assertThat(service.history(other.user(),null,10).feedback()).isEmpty();assertThatThrownBy(()->service.history(s.user(),"invalid",10)).hasMessageContaining("400");
  assertThatThrownBy(()->jdbc.update("UPDATE student_feedback SET content='changed value' WHERE student_profile_id=?",s.profile())).isInstanceOf(DataAccessException.class);assertThatThrownBy(()->jdbc.update("DELETE FROM student_feedback WHERE student_profile_id=?",s.profile())).isInstanceOf(DataAccessException.class);
  assertThatThrownBy(()->jdbc.update("INSERT INTO student_feedback(id,college_id,student_profile_id,category,content,idempotency_key,payload_fingerprint) VALUES(?,?,?,'OTHER','Fictional content',?,?)",UUID.randomUUID(),other.college(),s.profile(),UUID.randomUUID(),"a".repeat(64))).isInstanceOf(DataAccessException.class);
 }
 @Test void concurrencyLimitsAndIdempotentRetries()throws Exception{
  Student s=student(college());String key=UUID.randomUUID().toString();var gate=new CountDownLatch(1);try(var pool=Executors.newFixedThreadPool(2)){var a=pool.submit(()->{gate.await();return service.submit(s.user(),"OTHER","Fictional duplicate feedback",key);});var b=pool.submit(()->{gate.await();return service.submit(s.user(),"OTHER","Fictional duplicate feedback",key);});gate.countDown();assertThat(java.util.List.of(a.get().created(),b.get().created())).containsExactlyInAnyOrder(true,false);}
  var start=new CountDownLatch(1);try(var pool=Executors.newFixedThreadPool(6)){var results=new java.util.ArrayList<java.util.concurrent.Future<Boolean>>();for(int i=0;i<6;i++){final int n=i;results.add(pool.submit(()->{start.await();try{return service.submit(s.user(),"OTHER","Fictional message number "+n,UUID.randomUUID().toString()).created();}catch(StudentFeedbackService.RateLimited e){return false;}}));}start.countDown();int successes=0;for(var f:results)if(f.get())successes++;assertThat(successes).isEqualTo(4);}
  assertThat(service.submit(s.user(),"OTHER","Fictional duplicate feedback",key).created()).isFalse();assertThat(jdbc.queryForObject("SELECT count(*) FROM student_feedback WHERE student_profile_id=?",Integer.class,s.profile())).isEqualTo(5);
 }
 @Test void httpCsrfProtectedFieldsOwnershipAndRevocation()throws Exception{
  Student s=student(college()),other=student(college());var client=login(s);String path="/api/v1/students/me/feedback",key=UUID.randomUUID().toString();String body="{\"category\":\"OTHER\",\"content\":\"Fictional transport feedback\",\"idempotencyKey\":\""+key+"\"}";
  assertThat(request(HttpClient.newHttpClient(),"GET",path,null,null).statusCode()).isEqualTo(401);assertThat(request(client,"POST",path,body,null).statusCode()).isEqualTo(403);assertThat(request(client,"POST",path,"{\"category\":\"OTHER\",\"content\":\"Fictional feedback message\",\"idempotencyKey\":\""+key+"\",\"studentId\":\"other\"}",csrf(client)).statusCode()).isEqualTo(400);
  var response=request(client,"POST",path,body,csrf(client));assertThat(response.statusCode()).isEqualTo(201);assertThat(request(client,"POST",path,body,csrf(client)).statusCode()).isEqualTo(200);assertThat(response.headers().firstValue("cache-control")).hasValueSatisfying(v->assertThat(v).contains("no-store"));service.submit(other.user(),"OTHER","Private fictional other feedback",UUID.randomUUID().toString());assertThat(request(client,"GET",path+"?studentId="+other.profile(),null,null).body()).doesNotContain("Private fictional other feedback");
  for(int i=0;i<4;i++)assertThat(request(client,"POST",path,"{\"category\":\"OTHER\",\"content\":\"Another fictional feedback\",\"idempotencyKey\":\""+UUID.randomUUID()+"\"}",csrf(client)).statusCode()).isEqualTo(201);var limited=request(client,"POST",path,"{\"category\":\"OTHER\",\"content\":\"Another fictional feedback\",\"idempotencyKey\":\""+UUID.randomUUID()+"\"}",csrf(client));assertThat(limited.statusCode()).isEqualTo(429);assertThat(limited.headers().firstValue("retry-after")).isPresent();assertThat(request(client,"POST",path,body,csrf(client)).statusCode()).isEqualTo(200);
  jdbc.update("UPDATE student_profiles SET eligibility='REVOKED' WHERE id=?",s.profile());assertThat(request(client,"GET",path,null,null).statusCode()).isEqualTo(401);
 }
 @Test void removingStudentRoleRejectsAccess(){Student s=student(college());jdbc.update("DELETE FROM user_roles WHERE user_id=?",s.user());assertThatThrownBy(()->service.history(s.user(),null,10)).hasMessageContaining("403");}
}
