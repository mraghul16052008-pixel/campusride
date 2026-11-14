package com.campusride.complaints;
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
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties="verification.complaints=true")
@org.springframework.test.annotation.DirtiesContext(classMode=org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ComplaintIntegrationTest {
 @Autowired ComplaintService service;@Autowired @org.springframework.beans.factory.annotation.Qualifier("fixtureJdbc") JdbcTemplate jdbc;@Autowired PasswordEncoder passwords;@LocalServerPort int port;
 record Student(UUID college,UUID user,UUID profile,String email){}
 Student student(){UUID c=UUID.randomUUID(),u=UUID.randomUUID(),p=UUID.randomUUID();String email=u+"@example.test";jdbc.update("INSERT INTO colleges(id,code,name,status,timezone) VALUES(?,?,?,'ACTIVE','UTC')",c,c.toString(),"Fictional College");jdbc.update("INSERT INTO users(id,college_id,email,status,password_hash,email_verified_at) VALUES(?,?,?,'ACTIVE',?,now())",u,c,email,passwords.encode("fictional testing password"));jdbc.update("INSERT INTO student_profiles(id,college_id,user_id,student_number,display_name,eligibility) VALUES(?,?,?,?,?,'APPROVED')",p,c,u,p.toString(),"Fictional Student");jdbc.update("INSERT INTO user_roles(college_id,user_id,role_code) VALUES(?,?,'STUDENT')",c,u);return new Student(c,u,p,email);}
 Student sameCollege(Student base){UUID u=UUID.randomUUID(),p=UUID.randomUUID();String email=u+"@example.test";jdbc.update("INSERT INTO users(id,college_id,email,status,password_hash,email_verified_at) VALUES(?,?,?,'ACTIVE',?,now())",u,base.college(),email,passwords.encode("fictional testing password"));jdbc.update("INSERT INTO student_profiles(id,college_id,user_id,student_number,display_name,eligibility) VALUES(?,?,?,?,?,'APPROVED')",p,base.college(),u,p.toString(),"Other Fictional Student");jdbc.update("INSERT INTO user_roles(college_id,user_id,role_code) VALUES(?,?,'STUDENT')",base.college(),u);return new Student(base.college(),u,p,email);}
 HttpResponse<String> request(HttpClient client,String method,String path,String body,String csrf)throws Exception{var b=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+port+path));if(body!=null)b.header("Content-Type","application/json");if(csrf!=null)b.header("X-CSRF-TOKEN",csrf);return client.send(b.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());}
 String csrf(HttpClient c)throws Exception{var m=Pattern.compile("\\\"token\\\":\\\"([^\\\"]+)\\\"").matcher(request(c,"GET","/api/v1/auth/csrf",null,null).body());assertThat(m.find()).isTrue();return m.group(1);}
 HttpClient login(Student s)throws Exception{var c=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();assertThat(request(c,"POST","/api/v1/auth/login","{\"email\":\""+s.email()+"\",\"password\":\"fictional testing password\"}",csrf(c)).statusCode()).isEqualTo(200);return c;}
 @Test void submissionValidationIdempotencyOwnershipAndPagination(){
  Student a=student(),b=student(),same=sameCollege(a);String key=UUID.randomUUID().toString();var first=service.submit(a.user(),"SAFETY","A fictional concern about service.",key);assertThat(service.submit(a.user(),"SAFETY","A fictional concern about service.",key).reference()).isEqualTo(first.reference());
  assertThatThrownBy(()->service.submit(a.user(),"OTHER","A different fictional concern.",key)).hasMessageContaining("409");assertThatThrownBy(()->service.submit(a.user(),"INVALID","A fictional concern about service.",UUID.randomUUID().toString())).hasMessageContaining("400");assertThatThrownBy(()->service.submit(a.user(),"OTHER","short",UUID.randomUUID().toString())).hasMessageContaining("400");assertThatThrownBy(()->service.submit(a.user(),"OTHER","a".repeat(2001),UUID.randomUUID().toString())).hasMessageContaining("400");
  assertThatThrownBy(()->service.submit(a.user(),"OTHER","\u00a0".repeat(12),UUID.randomUUID().toString())).hasMessageContaining("400");
  assertThat(service.submit(a.user(),"OTHER","🙂".repeat(10),UUID.randomUUID().toString()).created()).isTrue();
  assertThatThrownBy(()->service.detail(b.user(),first.reference())).hasMessageContaining("404");assertThatThrownBy(()->service.detail(same.user(),first.reference())).hasMessageContaining("404");assertThat(service.list(same.user(),null,10).complaints()).isEmpty();assertThat(service.list(b.user(),null,10).complaints()).isEmpty();
  service.submit(a.user(),"OTHER","Another fictional concern.",UUID.randomUUID().toString());var page=service.list(a.user(),null,1);assertThat(page.complaints()).hasSize(1);assertThat(service.list(a.user(),page.nextCursor(),1).complaints()).hasSize(1);assertThatThrownBy(()->service.list(a.user(),"invalid",10)).hasMessageContaining("400");
  assertThat(service.detail(a.user(),first.reference()).events()).hasSize(1);assertThat(service.detail(a.user(),first.reference()).status()).isEqualTo("OPEN");
 }
 @Test void simultaneousSubmissionsRespectLimitAndRetries()throws Exception{
  Student s=student();String duplicateKey=UUID.randomUUID().toString();var gate=new CountDownLatch(1);
  try(var pool=Executors.newFixedThreadPool(2)){var a=pool.submit(()->{gate.await();return service.submit(s.user(),"OTHER","Fictional duplicate message",duplicateKey);});var b=pool.submit(()->{gate.await();return service.submit(s.user(),"OTHER","Fictional duplicate message",duplicateKey);});gate.countDown();assertThat(a.get().reference()).isEqualTo(b.get().reference());}
  var start=new CountDownLatch(1);try(var pool=Executors.newFixedThreadPool(6)){var futures=new java.util.ArrayList<java.util.concurrent.Future<String>>();for(int i=0;i<6;i++){final int n=i;futures.add(pool.submit(()->{start.await();try{return service.submit(s.user(),"OTHER","Fictional request number "+n,UUID.randomUUID().toString()).reference();}catch(ComplaintService.RateLimited e){return "limited";}}));}start.countDown();var values=new java.util.HashSet<String>();int limited=0;for(var f:futures){String value=f.get();if(value.equals("limited"))limited++;else values.add(value);}assertThat(limited).isEqualTo(2);assertThat(values).hasSize(4);}
  assertThat(service.submit(s.user(),"OTHER","Fictional duplicate message",duplicateKey).created()).isFalse();assertThat(jdbc.queryForObject("SELECT count(*) FROM student_complaints WHERE student_profile_id=?",Integer.class,s.profile())).isEqualTo(5);
 }
 @Test void eventOrderingImmutabilityTransitionsAndTenantConstraints(){
  Student s=student(),other=student();String ref=service.submit(s.user(),"BUS_SERVICE","Fictional bus service issue",UUID.randomUUID().toString()).reference();UUID id=jdbc.queryForObject("SELECT id FROM student_complaints WHERE reference=?",UUID.class,ref);
  jdbc.update("INSERT INTO complaint_events(id,college_id,complaint_id,sequence,event_type,status,origin,source_key) VALUES(?,?,?,2,'STATUS','IN_PROGRESS','LOCAL_DEMO','one')",UUID.randomUUID(),s.college(),id);
  jdbc.update("INSERT INTO complaint_events(id,college_id,complaint_id,sequence,event_type,message,origin,source_key) VALUES(?,?,?,3,'REPLY','Fictional reply','LOCAL_DEMO','two')",UUID.randomUUID(),s.college(),id);
  assertThatThrownBy(()->jdbc.update("INSERT INTO complaint_events(id,college_id,complaint_id,sequence,event_type,status,origin,source_key) VALUES(?,?,?,4,'STATUS','OPEN','LOCAL_DEMO','invalid')",UUID.randomUUID(),s.college(),id)).isInstanceOf(DataAccessException.class);
  assertThatThrownBy(()->jdbc.update("UPDATE student_complaints SET description='changed description' WHERE id=?",id)).isInstanceOf(DataAccessException.class);
  assertThatThrownBy(()->jdbc.update("DELETE FROM complaint_events WHERE complaint_id=?",id)).isInstanceOf(DataAccessException.class);
  assertThatThrownBy(()->jdbc.update("INSERT INTO complaint_events(id,college_id,complaint_id,sequence,event_type,status,origin,source_key) VALUES(?,?,?,4,'STATUS','CLOSED','LOCAL_DEMO','wrong')",UUID.randomUUID(),other.college(),id)).isInstanceOf(DataAccessException.class);
  jdbc.update("INSERT INTO complaint_events(id,college_id,complaint_id,sequence,event_type,status,origin,source_key) VALUES(?,?,?,4,'STATUS','CLOSED','LOCAL_DEMO','three')",UUID.randomUUID(),s.college(),id);assertThat(service.detail(s.user(),ref).events()).hasSize(4);assertThat(service.detail(s.user(),ref).status()).isEqualTo("CLOSED");
  assertThatThrownBy(()->jdbc.update("INSERT INTO complaint_events(id,college_id,complaint_id,sequence,event_type,status,origin,source_key) VALUES(?,?,?,5,'STATUS','IN_PROGRESS','LOCAL_DEMO','four')",UUID.randomUUID(),s.college(),id)).isInstanceOf(DataAccessException.class);
 }
 @Test void httpRequiresSessionCsrfAndRejectsProtectedFields()throws Exception{
  Student s=student(),other=student();var client=login(s);String path="/api/v1/students/me/complaints";String key=UUID.randomUUID().toString();String body="{\"category\":\"OTHER\",\"description\":\"Fictional complaint message\",\"idempotencyKey\":\""+key+"\"}";
  assertThat(request(HttpClient.newHttpClient(),"GET",path,null,null).statusCode()).isEqualTo(401);assertThat(request(client,"POST",path,body,null).statusCode()).isEqualTo(403);
  assertThat(request(client,"POST",path,"{\"category\":\"OTHER\",\"description\":\"Fictional complaint message\",\"idempotencyKey\":\""+key+"\",\"status\":\"CLOSED\"}",csrf(client)).statusCode()).isEqualTo(400);
  var response=request(client,"POST",path,body,csrf(client));assertThat(response.statusCode()).isEqualTo(201);assertThat(request(client,"POST",path,body,csrf(client)).statusCode()).isEqualTo(200);assertThat(response.headers().firstValue("cache-control")).hasValueSatisfying(v->assertThat(v).contains("no-store"));
  String otherRef=service.submit(other.user(),"OTHER","Another fictional complaint",UUID.randomUUID().toString()).reference();assertThat(request(client,"GET",path+"/"+otherRef,null,null).statusCode()).isEqualTo(404);assertThat(request(client,"GET",path+"/CR-"+"0".repeat(32),null,null).statusCode()).isEqualTo(404);
  for(int i=0;i<4;i++) assertThat(request(client,"POST",path,"{\"category\":\"OTHER\",\"description\":\"Fictional additional concern\",\"idempotencyKey\":\""+UUID.randomUUID()+"\"}",csrf(client)).statusCode()).isEqualTo(201);
  var limited=request(client,"POST",path,"{\"category\":\"OTHER\",\"description\":\"Fictional additional concern\",\"idempotencyKey\":\""+UUID.randomUUID()+"\"}",csrf(client));assertThat(limited.statusCode()).isEqualTo(429);assertThat(limited.headers().firstValue("retry-after")).isPresent();assertThat(request(client,"POST",path,body,csrf(client)).statusCode()).isEqualTo(200);
  jdbc.update("UPDATE student_profiles SET eligibility='REVOKED' WHERE id=?",s.profile());assertThat(request(client,"GET",path,null,null).statusCode()).isEqualTo(401);
 }
}
